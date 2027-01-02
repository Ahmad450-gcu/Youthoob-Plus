package youthoob.windows

import youthoob.core.web.ORIGINAL_SOUND
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.Executors
import org.eclipse.swt.SWT
import org.eclipse.swt.browser.Browser
import org.eclipse.swt.browser.LocationAdapter
import org.eclipse.swt.browser.LocationEvent
import org.eclipse.swt.program.Program
import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Shell

/**
 * YouTube's own player, inside a window of ours, as YouTube made it, ads included. [onState] and [onFailure] are called
 * on a background thread.
 * Without a sign-in it is a page that uses YouTube's public player for other sites. With one in [account] it is the
 * video's page on youtube.com, where only the player shows. YouTube plays there what it refuses to unknown visitors.
 */
class OfficialPlayer(
    private val account: WebAccount,
    private val onState: (State) -> Unit,
    private val onFailure: (videoId: String, Problem) -> Unit,
    private val onPicked: (videoId: String) -> Unit = {},
    private val log: (String) -> Unit = {},
) : AutoCloseable {
    enum class Problem { NOT_ALLOWED, GONE, SIGNED_OUT, OTHER }

    data class State(
        val videoId: String, val position: Double, val duration: Double, val paused: Boolean, val waiting: Boolean, val ended: Boolean,
        val volume: Int, val muted: Boolean, val speed: Double, val title: String, val channel: String, val fullscreen: Boolean,
    )

    private class Session(val videoId: String, val start: Int, val volume: Int, val muted: Boolean, val onWebsite: Boolean) {
        val key = UUID.randomUUID().toString()
        @Volatile var last = 0
        @Volatile var heard = false
        var prepared = false
    }

    @Volatile private var session: Session? = null
    @Volatile private var closed = false
    private var shell: Shell? = null
    private var browser: Browser? = null

    private val workers = Executors.newCachedThreadPool { Thread(it, "official-player-page").apply { isDaemon = true } }
    private val server by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            executor = workers
            createContext("/", ::answer)
            start()
        }
    }

    private val display get() = account.display

    /** Plays the video in [window], a native window that belongs to this program. */
    fun play(window: Long, videoId: String, startSeconds: Double, volume: Int, muted: Boolean) {
        require(ID.matches(videoId)) { "Not a video ID" }
        val next = Session(videoId, startSeconds.toInt(), volume, muted, account.signedIn)
        session = next
        onDisplay {
            if (session !== next) return@onDisplay
            try {
                val page = browser?.takeIf { !it.isDisposed } ?: open(window)
                if (next.onWebsite) {
                    page.url = "https://www.youtube.com/watch?v=$videoId&t=${next.start}s"
                    display.timerExec(POLL_MS) { follow(next, page) }
                } else page.url = "http://127.0.0.1:${server.address.port}/${next.key}"
                display.timerExec(PATIENCE_MS) { if (session === next && !next.heard) fail(next, Problem.OTHER) }
            } catch (e: Throwable) { // SWT reports a missing web component as an Error.
                log("Official player could not start: $e")
                fail(next, Problem.OTHER)
            }
        }
    }

    fun stop() {
        if (session == null) return
        session = null
        onDisplay {
            shell?.takeIf { !it.isDisposed }?.dispose()
            browser = null
            shell = null
        }
    }

    /** Hears from YouTube's page, which cannot call us, and leaves only the player in view. */
    private fun follow(session: Session, page: Browser) {
        if (this.session !== session || page.isDisposed) return
        val said = runCatching { page.evaluate(WATCH_PAGE) as? String }.getOrNull()
        if (said != null) {
            val values = parse(said)
            if (values["in"] == "false") {
                account.remember(false)
                return fail(session, Problem.SIGNED_OUT)
            }
            when (values["status"]) {
                "OK", "LIVE_STREAM_OFFLINE", "", null -> Unit
                "ERROR" -> return fail(session, Problem.GONE)
                else -> return fail(session, Problem.OTHER).also { log("YouTube's page does not play this: ${values["status"]}") }
            }
            if (values["v"] == session.videoId && values["status"] == "OK") {
                if (!session.prepared) {
                    session.prepared = true
                    setVolume(session.volume)
                    setMuted(session.muted)
                }
                page.execute(ORIGINAL_SOUND)
                session.heard = true
                onState(stateOf(session.videoId, values + ("v" to values["volume"].orEmpty())))
            } else if (values["v"].orEmpty().isNotEmpty() && values["v"] != session.videoId) {
                // Something else was picked in YouTube's player. It opens as any other video does.
                page.execute("var p=document.getElementById('movie_player');if(p&&p.pauseVideo)p.pauseVideo()")
                if (values["clicked"] == "true" && ID.matches(values["v"]!!)) return onPicked(values["v"]!!)
            }
        }
        display.timerExec(POLL_MS) { follow(session, page) }
    }

    fun togglePause() = run("p.getPlayerState()==1?p.pauseVideo():p.playVideo()")
    fun seekTo(seconds: Double) = run("p.seekTo($seconds,true)")
    fun seekBy(seconds: Double) = run("p.seekTo(p.getCurrentTime()+($seconds),true)")
    fun setVolume(volume: Int) = run("p.setVolume($volume)")
    fun setMuted(muted: Boolean) = run(if (muted) "p.mute()" else "p.unMute()")
    fun setSpeed(speed: Double) = run("p.setPlaybackRate($speed)")

    private fun run(script: String) {
        if (session != null) onDisplay { browser?.takeIf { !it.isDisposed }?.execute("(function(){var p=${playerIn(session)};if(p&&p.getPlayerState){$script}})()") }
    }

    private fun onDisplay(action: () -> Unit) {
        if (closed) return
        runCatching { display.asyncExec { runCatching(action).onFailure { log("Official player problem: $it") } } }
            .onFailure { log("Official player could not start: $it"); session?.let { fail(it, Problem.OTHER) } }
    }

    private fun open(window: Long): Browser {
        val shell = Shell.win32_new(display, window)
        val browser = Browser(shell, SWT.EDGE)
        shell.isVisible = true // Edge does not run pages that nobody can see.
        this.shell = shell
        this.browser = browser
        val base = "http://127.0.0.1:${server.address.port}/"
        browser.addLocationListener(object : LocationAdapter() {
            override fun changing(event: LocationEvent) {
                // YouTube's player is a page inside ours, and may load what it needs.
                if (!event.top || event.location.startsWith(base) || event.location == "about:blank" || session?.onWebsite == true && WebAccount.isGooglePage(event.location)) return
                event.doit = false
                openOutside(event.location)
            }
        })
        // The YouTube logo and the like open a new window. That belongs in the user's own browser.
        browser.addOpenWindowListener { event ->
            event.required = true
            val hidden = Shell(display)
            event.browser = Browser(hidden, SWT.EDGE).apply {
                addLocationListener(object : LocationAdapter() {
                    override fun changing(event: LocationEvent) {
                        if (event.location == "about:blank") return
                        event.doit = false
                        openOutside(event.location)
                        display.asyncExec { hidden.dispose() }
                    }
                })
            }
        }
        fit(window, browser)
        return browser
    }

    private fun openOutside(address: String) {
        if (address.startsWith("https://")) Program.launch(address)
    }

    /** Keeps the page as large as its window. SWT does this wrongly on scaled screens. */
    private fun fit(window: Long, browser: Browser) {
        if (browser.isDisposed) return
        val outer = RECT()
        val inner = RECT()
        val page = HWND(Pointer(browser.handle))
        if (User32.INSTANCE.GetClientRect(HWND(Pointer(window)), outer) && User32.INSTANCE.GetClientRect(page, inner) &&
            (outer.right != inner.right || outer.bottom != inner.bottom)
        ) {
            // SWT puts a window of its own between ours and the page.
            for (each in listOf(HWND(Pointer(browser.shell.handle)), page)) {
                User32.INSTANCE.SetWindowPos(each, null, 0, 0, outer.right, outer.bottom, NO_ORDER_NO_FOCUS)
            }
        }
        display.timerExec(100) { fit(window, browser) }
    }

    private fun fail(session: Session, problem: Problem) {
        if (this.session !== session) return
        onFailure(session.videoId, problem)
    }

    private fun answer(exchange: HttpExchange) = exchange.use {
        val now = session
        val path = exchange.requestURI.path
        if (now == null || path.substringAfter('/').substringBefore('/') != now.key) {
            exchange.sendResponseHeaders(404, -1)
            return@use
        }
        if (path.endsWith("/state")) {
            hear(now, exchange.requestURI.rawQuery.orEmpty())
            exchange.sendResponseHeaders(204, -1)
        } else {
            val bytes = page(now.videoId, now.start, now.volume, now.muted, now.key).toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }

    private fun hear(session: Session, query: String) {
        val values = parse(query)
        val number = values["n"]?.toIntOrNull() ?: return
        synchronized(session) {
            if (number <= session.last) return
            session.last = number
        }
        session.heard = true
        values["error"]?.let { return fail(session, problemOf(it)) }
        if (this.session === session) onState(stateOf(session.videoId, values))
    }

    override fun close() {
        if (closed) return
        stop()
        closed = true
        account.close()
        workers.shutdownNow()
    }

    companion object {
        private const val PATIENCE_MS = 25_000
        private const val POLL_MS = 400
        private val ID = Regex("[\\w-]+")

        private fun playerIn(session: Session?) = if (session?.onWebsite == true) "document.getElementById('movie_player')" else "window.p"

        /** Lets the player fill the window, and answers what it is doing. Null while the page loads. The page counts our scripts as clicks, so real ones are noted. */
        private val WATCH_PAGE = """
if(location.hostname!='www.youtube.com'||!document.head||!window.ytcfg||!ytcfg.get)return null;
if(!document.getElementById('youthoob')){var c=document.createElement('style');c.id='youthoob';
 c.textContent='html,body{overflow:hidden!important;background:#000!important}#movie_player{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;z-index:2147483000!important;border-radius:0!important}';
 document.head.appendChild(c);document.addEventListener('click',function(e){if(e.isTrusted)window.youthoobClick=Date.now()},true);setTimeout(function(){window.dispatchEvent(new Event('resize'))},50)}
var p=document.getElementById('movie_player'),r=p&&p.getPlayerResponse?p.getPlayerResponse():null,i=p&&p.getVideoData?p.getVideoData():{};
var l=ytcfg.get('LOGGED_IN'),a={in:typeof l=='boolean'?l:'',v:new URLSearchParams(location.search).get('v')||'',clicked:Date.now()-(window.youthoobClick||0)<4000,status:r&&r.playabilityStatus?r.playabilityStatus.status:''};
if(p&&p.getPlayerState){a.t=p.getCurrentTime()||0;a.d=p.getDuration()||0;a.s=p.getPlayerState();a.volume=p.getVolume();a.m=p.isMuted();a.r=p.getPlaybackRate();a.title=i.title||'';a.author=i.author||'';a.full=!!document.fullscreenElement}
return new URLSearchParams(a).toString()""".trim()
        private const val NO_ORDER_NO_FOCUS = 0x0004 or 0x0010

        internal fun parse(query: String) = query.split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8) }

        /** YouTube's numbers for what went wrong. */
        internal fun problemOf(code: String) = when (code) {
            "101", "150", "153" -> Problem.NOT_ALLOWED
            "100", "2" -> Problem.GONE
            else -> Problem.OTHER
        }

        internal fun stateOf(videoId: String, values: Map<String, String>): State {
            fun number(name: String) = values[name]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
            val state = values["s"]?.toIntOrNull() ?: -1
            return State(
                videoId, number("t"), number("d"), paused = state == 2 || state == 5, waiting = state == -1 || state == 3, ended = state == 0,
                volume = number("v").toInt().coerceIn(0, 100), muted = values["m"] == "true", speed = number("r").takeIf { it > 0 } ?: 1.0,
                title = values["title"].orEmpty(), channel = values["author"].orEmpty(), fullscreen = values["full"] == "true",
            )
        }

        private fun page(videoId: String, start: Int, volume: Int, muted: Boolean, key: String): String {
            return """
<!DOCTYPE html><html><head><meta name="referrer" content="strict-origin-when-cross-origin"><title>Youthoob+</title>
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head><body><div id="p"></div>
<script>
var p,n=0;
const tell=x=>fetch('/$key/state?'+new URLSearchParams({n:++n,...x})).catch(()=>{});
const now=()=>{if(!p||!p.getPlayerState)return;const i=p.getVideoData?p.getVideoData():{};
 tell({t:p.getCurrentTime()||0,d:p.getDuration()||0,s:p.getPlayerState(),v:p.getVolume(),m:p.isMuted(),r:p.getPlaybackRate(),title:i.title||'',author:i.author||'',full:!!document.fullscreenElement})};
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:'$videoId',
 playerVars:{autoplay:1,playsinline:1,start:$start,origin:location.origin},
 events:{onReady:e=>{e.target.setVolume($volume);if($muted)e.target.mute();e.target.playVideo();now()},onError:e=>tell({error:e.data}),onStateChange:now}});
 setInterval(now,500)}
document.addEventListener('fullscreenchange',now);
</script><script src="https://www.youtube.com/iframe_api" onerror="tell({error:0})"></script></body></html>""".trim()
        }
    }
}
