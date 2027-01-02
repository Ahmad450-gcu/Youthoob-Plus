package youthoob.windows

import java.io.File
import java.util.concurrent.CompletableFuture
import org.eclipse.swt.SWT
import org.eclipse.swt.browser.Browser
import org.eclipse.swt.browser.LocationAdapter
import org.eclipse.swt.browser.LocationEvent
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.program.Program
import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Label
import org.eclipse.swt.widgets.Shell

/**
 * A sign-in on YouTube's website, in the web component of Windows. The user types everything on Google's own page. The
 * session stays in that component and is never read here, because Google ties it to the browser that it began in.
 * The component also shows YouTube's own player, see [OfficialPlayer].
 */
class WebAccount(private val dataDir: File, private val log: (String) -> Unit = {}) : AutoCloseable {
    private val mark = File(dataDir, "website-account")
    /** Tells the next start to delete what the component has stored, which is not possible while it runs. */
    private val leftovers = File(dataDir, "website-forget")
    private val store = File(dataDir, "official-player")
    @Volatile private var closed = false
    private var window: Shell? = null

    /** True after a sign-in that still held when YouTube was last open. */
    @Volatile var signedIn = mark.exists()
        private set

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

    /** Opens Google's page in a window of its own. [onEnd] hears on that thread whether the user signed in. */
    fun signIn(onEnd: (Boolean) -> Unit) = run({ onEnd(false) }) {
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
        shell.addDisposeListener { onEnd(done) }
        page.setUrl(SIGN_IN)
        shell.open()
        fun look() {
            if (shell.isDisposed) return
            if (isSignedIn(page) == true) {
                remember(true)
                done = true
                shell.dispose()
            } else display.timerExec(700, ::look)
        }
        look()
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
            val shell = Shell(display, SWT.NO_TRIM or SWT.ON_TOP).apply { setBounds(-4000, 0, 400, 300) }
            Browser(shell, SWT.EDGE).apply { setSize(400, 300) }.setUrl("https://www.youtube.com/logout")
            shell.isVisible = true
            display.timerExec(8_000) { if (!shell.isDisposed) shell.dispose() }
        }
    }

    /** Notes what YouTube says about the session, which can end by itself. */
    internal fun remember(signedIn: Boolean) {
        this.signedIn = signedIn
        runCatching { if (signedIn) { dataDir.mkdirs(); leftovers.delete(); mark.createNewFile() } else mark.delete() }.onFailure { log("Sign-in could not be noted: $it") }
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

        fun hostOf(address: String) = runCatching { java.net.URI(address.substringBefore('?').substringBefore('#')).host }.getOrNull().orEmpty().lowercase()

        /** Google finishes a sign-in on the address of the user's country, such as accounts.google.com.pk. */
        fun isGooglePage(address: String): Boolean {
            val host = hostOf(address)
            return address.startsWith("https://") &&
                (host == "youtube.com" || host.endsWith(".youtube.com") || host.endsWith(".google.com") || Regex("accounts\\.google\\.[a-z]{2,3}(\\.[a-z]{2})?").matches(host))
        }

        /** What YouTube's page says itself, or null on other pages and while it loads. */
        fun isSignedIn(page: Browser): Boolean? = runCatching {
            page.evaluate("return /(^|\\.)youtube\\.com$/.test(location.hostname)&&window.ytcfg&&ytcfg.get?ytcfg.get('LOGGED_IN')===true:null") as? Boolean
        }.getOrNull()
    }
}
