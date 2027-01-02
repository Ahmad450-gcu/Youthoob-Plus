package youthoob.windows

import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import org.eclipse.swt.SWT
import org.eclipse.swt.browser.Browser
import org.eclipse.swt.browser.BrowserFunction
import org.eclipse.swt.browser.LocationAdapter
import org.eclipse.swt.browser.LocationEvent
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.program.Program
import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Label
import org.eclipse.swt.widgets.Shell
import youthoob.core.SignInException
import youthoob.core.web.WebsiteScript
import youthoob.core.web.WebsiteSession

/**
 * A sign-in on YouTube's website, in the web component of Windows. The user types everything on Google's own page. The
 * session stays in that component and is never read here, because Google ties it to the browser that it began in.
 * The component also shows YouTube's own player, see [OfficialPlayer], and asks YouTube for the account's own pages.
 */
class WebAccount(private val dataDir: File, private val log: (String) -> Unit = {}) : AutoCloseable, WebsiteSession {
    private val mark = File(dataDir, "website-account")
    /** Tells the next start to delete what the component has stored, which is not possible while it runs. */
    private val leftovers = File(dataDir, "website-forget")
    private val store = File(dataDir, "official-player")
    @Volatile private var closed = false
    private var window: Shell? = null

    /** True after a sign-in that still held when YouTube was last open. */
    @Volatile override var signedIn = mark.exists()
        private set

    /** Which of the user's accounts and channels it is, as YouTube's page says. */
    @Volatile private var who = runCatching { mark.readText() }.getOrDefault("")

    /** Typed loosely, because naming the type here would load the web component with the app, which takes time. */
    private val started = lazy<Any> {
        if (leftovers.exists() && store.deleteRecursively()) leftovers.delete()
        System.setProperty("org.eclipse.swt.browser.EdgeDataDir", store.absolutePath)
        // The user has already clicked the video in our window, which the page cannot know.
        System.setProperty("org.eclipse.swt.browser.EdgeArgs", "--autoplay-policy=no-user-gesture-required")
        val ready = CompletableFuture<Display>()
        Thread({
            val display = runCatching { Display() }.onFailure(ready::completeExceptionally).getOrNull() ?: return@Thread
            ready.complete(display)
            while (!closed) {
                runCatching { if (!display.readAndDispatch()) display.sleep() }.onFailure { log("Problem with YouTube's page: $it") }
            }
            display.dispose()
        }, "official-player").apply { isDaemon = true }.start()
        ready.get()
    }

    /** SWT wants one thread that does nothing else. It starts when a page is needed. */
    internal val display: Display get() = started.value as Display

    /**
     * Opens Google's page in a window of its own. [onEnd] hears on that thread whether the user signed in. The window
     * then goes on to [next], if there is one, until [closeWindow]. The page there may ask for the [code].
     */
    fun signIn(next: String? = null, code: String? = null, onEnd: (Boolean) -> Unit) = run({ onEnd(false) }) {
        window?.takeIf { !it.isDisposed }?.let { return@run it.forceActive().let { } }
        val shell = Shell(display, SWT.SHELL_TRIM).apply {
            text = "Sign in to YouTube"
            setSize(1000, 820)
            layout = GridLayout(1, false)
        }
        window = shell
        // Nobody should type a password without seeing whose page it is.
        val address = Label(shell, SWT.NONE).apply { layoutData = GridData(SWT.FILL, SWT.CENTER, true, false) }
        val page = Browser(shell, SWT.EDGE).apply { layoutData = GridData(SWT.FILL, SWT.FILL, true, true) }
        page.addLocationListener(object : LocationAdapter() {
            override fun changing(event: LocationEvent) {
                if (!event.top || event.location == "about:blank" || isGooglePage(event.location)) return
                event.doit = false
                if (event.location.startsWith("https://")) Program.launch(event.location)
            }

            override fun changed(event: LocationEvent) {
                if (event.top) address.text = "https://" + hostOf(event.location)
            }
        })
        var done = false
        shell.addDisposeListener { if (!done) onEnd(false) }
        page.setUrl(SIGN_IN)
        shell.open()
        fun look() {
            if (shell.isDisposed) return
            val found = runCatching { page.evaluate("return /(^|\\.)youtube\\.com$/.test(location.hostname)?(${WebsiteScript.WHO}):null") as? String }.getOrNull()
            if (found != null) {
                who = found
                remember(true)
                done = true
                onEnd(true)
                if (next != null) { page.setUrl(next); if (code != null) shell.text = "Allow Youthoob+ on Google's page. Code: $code" } else shell.dispose()
            } else display.timerExec(700, ::look)
        }
        look()
    }

    fun closeWindow() = run({}) { window?.takeIf { !it.isDisposed }?.dispose() }

    private val answers = ConcurrentHashMap<Int, CompletableFuture<WebsiteSession.Reply>>()
    private val numbers = AtomicInteger()
    private var asking: Browser? = null
    private var lastAsked = 0L

    override fun ask(what: String, body: String): WebsiteSession.Reply {
        if (!signedIn || closed) throw SignInException("Sign in to do this.")
        val id = numbers.incrementAndGet()
        val answer = CompletableFuture<WebsiteSession.Reply>()
        answers[id] = answer
        try {
            run({ answer.completeExceptionally(IOException("YouTube's page could not open.")) }) {
                val page = asking?.takeIf { !it.isDisposed } ?: openForAsking()
                lastAsked = System.nanoTime()
                fun whenReady(tries: Int) {
                    val ready = !page.isDisposed && runCatching { page.evaluate("return location.pathname=='/robots.txt'&&document.readyState=='complete'") }.getOrNull() == true
                    when {
                        ready -> page.execute(WebsiteScript.ask(id, what, body, who, REPLY))
                        tries == 0 || page.isDisposed -> answer.completeExceptionally(IOException("YouTube's page did not open."))
                        else -> display.timerExec(60) { whenReady(tries - 1) }
                    }
                }
                whenReady(300)
            }
            val reply = answer.get(ANSWER_SECONDS, TimeUnit.SECONDS)
            if (reply.status == 0) throw IOException("YouTube could not be reached.")
            return reply
        } catch (e: TimeoutException) {
            throw IOException("YouTube did not answer in time.", e)
        } catch (e: ExecutionException) {
            throw e.cause as? IOException ?: IOException(e.cause)
        } finally {
            answers.remove(id)
        }
    }

    override fun ended() = remember(false)

    /** A small page out of sight, because Edge does not run pages in hidden windows. It closes after a while without questions, to free its memory. */
    private fun openForAsking(): Browser {
        val shell = Shell(display, SWT.NO_TRIM or SWT.TOOL).apply { setBounds(-4000, 0, 200, 100) }
        keepUnseen(shell.handle)
        val page = Browser(shell, SWT.EDGE).apply { setSize(200, 100) }
        object : BrowserFunction(page, REPLY) {
            override fun function(arguments: Array<out Any?>): Any? {
                answers[(arguments[0] as Number).toInt()]?.complete(WebsiteSession.Reply((arguments[1] as Number).toInt(), arguments[2] as? String ?: ""))
                return null
            }
        }
        page.setUrl(WebsiteScript.PAGE)
        shell.isVisible = true
        asking = page
        fun rest() {
            if (shell.isDisposed) return
            if (answers.isEmpty() && System.nanoTime() - lastAsked > REST_NANOS) shell.dispose() else display.timerExec(30_000, ::rest)
        }
        display.timerExec(30_000, ::rest)
        return page
    }

    /** Ends the session on YouTube's website, in this app only. */
    fun signOut() {
        if (!signedIn) return
        remember(false)
        runCatching { leftovers.createNewFile() }
        if (!started.isInitialized()) {
            if (store.deleteRecursively()) leftovers.delete()
            return
        }
        run({}) {
            asking?.takeIf { !it.isDisposed }?.shell?.dispose()
            val shell = Shell(display, SWT.NO_TRIM or SWT.ON_TOP).apply { setBounds(-4000, 0, 400, 300) }
            Browser(shell, SWT.EDGE).apply { setSize(400, 300) }.setUrl("https://www.youtube.com/logout")
            shell.isVisible = true
            display.timerExec(8_000) { if (!shell.isDisposed) shell.dispose() }
        }
    }

    /** Notes what YouTube says about the session, which can end by itself. */
    internal fun remember(signedIn: Boolean) {
        this.signedIn = signedIn
        runCatching { if (signedIn) { dataDir.mkdirs(); leftovers.delete(); mark.writeText(who) } else mark.delete() }.onFailure { log("Sign-in could not be noted: $it") }
    }

    private fun run(failed: () -> Unit, action: () -> Unit) {
        if (closed) return
        runCatching { display.asyncExec { runCatching(action).onFailure { log("Problem with YouTube's page: $it"); failed() } } }
            .onFailure { log("YouTube's page could not open: $it"); failed() }
    }

    override fun close() {
        if (closed) return
        closed = true
        if (started.isInitialized()) runCatching { display.wake() }
    }

    internal companion object {
        private const val SIGN_IN = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26next%3D%252F"

        private const val REPLY = "youthoobReply"
        private const val ANSWER_SECONDS = 30L
        private const val REST_NANOS = 180_000_000_000L

        fun hostOf(address: String) = runCatching { java.net.URI(address.substringBefore('?').substringBefore('#')).host }.getOrNull().orEmpty().lowercase()

        /** Google finishes a sign-in on the address of the user's country, such as accounts.google.com.pk. */
        fun isGooglePage(address: String): Boolean {
            val host = hostOf(address)
            return address.startsWith("https://") &&
                (host == "youtube.com" || host.endsWith(".youtube.com") || host.endsWith(".google.com") || Regex("accounts\\.google\\.[a-z]{2,3}(\\.[a-z]{2})?").matches(host))
        }
    }
}
