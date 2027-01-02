package youthoob.android

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import youthoob.core.SignInException
import youthoob.core.web.WebsiteScript
import youthoob.core.web.WebsiteSession

/**
 * A sign-in on YouTube's website, in the web component of Android. The user types everything on Google's own page. The
 * session stays in that component and is never read here.
 */
class PhoneWebsite(private val context: Context, private val log: (String) -> Unit) : WebsiteSession {
    private val mark = File(context.filesDir, "website-account")
    private val main = Handler(Looper.getMainLooper())
    private val answers = ConcurrentHashMap<Int, CompletableFuture<WebsiteSession.Reply>>()
    private val numbers = AtomicInteger()
    private var page: WebView? = null
    @Volatile private var lastAsked = 0L

    /** Which of the user's accounts and channels it is, as YouTube's page says. */
    @Volatile private var who = runCatching { mark.readText() }.getOrDefault("")
    @Volatile override var signedIn = mark.exists()
        private set

    fun began(who: String) {
        this.who = who
        signedIn = true
        runCatching { mark.writeText(who) }.onFailure { log("Sign-in could not be noted: $it") }
        CookieManager.getInstance().flush()
    }

    override fun ended() {
        signedIn = false
        mark.delete()
    }

    /** Ends the session on YouTube's website, in this app only. To be called on the main thread. */
    fun signOut() {
        if (!signedIn) return
        ended()
        close()
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
    }

    override fun ask(what: String, body: String): WebsiteSession.Reply {
        if (!signedIn) throw SignInException("Sign in to do this.")
        val id = numbers.incrementAndGet()
        val answer = CompletableFuture<WebsiteSession.Reply>()
        answers[id] = answer
        try {
            main.post {
                runCatching {
                    lastAsked = System.nanoTime()
                    whenReady(page ?: open(), 300, { answer.completeExceptionally(IOException("YouTube's page did not open.")) }) {
                        it.evaluateJavascript(WebsiteScript.ask(id, what, body, who, "youthoob.reply"), null)
                    }
                }.onFailure { answer.completeExceptionally(IOException("YouTube's page could not open.", it)) }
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

    private fun whenReady(view: WebView, tries: Int, failed: () -> Unit, then: (WebView) -> Unit) {
        if (view !== page || tries == 0) return failed()
        view.evaluateJavascript("location.pathname=='/robots.txt'&&document.readyState=='complete'") {
            if (it == "true") then(view) else main.postDelayed({ whenReady(view, tries - 1, failed, then) }, 60)
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun open(): WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        webViewClient = WebViewClient()
        // Only this one page of YouTube is ever open here.
        addJavascriptInterface(Receiver(), "youthoob")
        loadUrl(WebsiteScript.PAGE)
        page = this
        main.postDelayed(::rest, REST_MS)
    }

    /** Frees the memory after a while without questions. */
    private fun rest() {
        if (page == null) return
        if (answers.isEmpty() && System.nanoTime() - lastAsked > REST_MS * 1_000_000) close() else main.postDelayed(::rest, REST_MS)
    }

    private fun close() {
        page?.destroy()
        page = null
    }

    private inner class Receiver {
        @JavascriptInterface
        fun reply(id: Int, status: Int, text: String) {
            answers[id]?.complete(WebsiteSession.Reply(status, text))
        }
    }

    private companion object {
        const val ANSWER_SECONDS = 30L
        const val REST_MS = 180_000L
    }
}
