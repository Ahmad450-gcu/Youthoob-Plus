package youthoob.core.newpipe

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

internal const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private val TRACE = System.getenv("YOUTHOOB_TRACE") != null

/** The extractor rejects answers shorter than 50 characters. */
private const val EMPTY_PAGE = """{"contents": {}, "note": "left out so that playback can start sooner"}"""

/** [kept] holds the visitor numbers between two starts of the app. */
internal class HttpDownloader(private val kept: File? = null) : Downloader() {
    private val client = Web.client(followRedirects = true)

    /** Opens connections early so the first search or video does not wait for them. */
    fun warmUp() {
        for (host in listOf("www.youtube.com", "youtubei.googleapis.com")) {
            client.sendLater(WebRequest("https://$host/generate_204", keepBody = false))
        }
    }

    fun text(url: String): String {
        val response = download(Request.newBuilder().get(url).build())
        if (response.responseCode() != 200) throw IOException("YouTube refused this (error ${response.responseCode()}).")
        return response.responseBody()
    }

    private val mode = ThreadLocal<Mode?>()

    /** Runs [block] with the video page left out, and keeps YouTube's other answers in [recording]. */
    fun <T> recording(recording: Recording, block: () -> T): T = inMode(Mode(recording, replay = false), block)

    /** Runs [block] again using the kept answers. Anything not kept is downloaded as usual. */
    fun <T> replaying(recording: Recording, block: () -> T): T = inMode(Mode(recording, replay = true), block)

    private fun <T> inMode(newMode: Mode, block: () -> T): T {
        mode.set(newMode)
        try {
            return block()
        } finally {
            mode.remove()
        }
    }

    private class Visitor(val answer: Response, val at: Long)
    private val visitors by lazy { ConcurrentHashMap(readKept()) }

    /** Makes the next video ask YouTube for a new visitor number, in case the last one is no longer welcome. */
    fun forgetVisitor() {
        visitors.clear()
        forgetKept()
    }

    /** The next start of the app introduces itself anew. Until then, the visitor stays the same. */
    @Synchronized
    fun forgetKept() {
        kept?.delete()
        saved = emptySet()
    }

    private var saved = emptySet<String>()

    /**
     * Keeps the visitor numbers that work. A browser is the same visitor for months, while YouTube soon wants a sign-in
     * from a computer that brings a new visitor with every start.
     */
    @Synchronized
    fun keepVisitor() {
        val file = kept ?: return
        if (visitors.isEmpty() || visitors.keys == saved) return
        val rows = visitors.map { (kind, visitor) -> JsonArray(listOf(JsonPrimitive(kind), JsonPrimitive(visitor.at), JsonPrimitive(visitor.answer.responseBody()), JsonPrimitive(visitor.answer.latestUrl()))) }
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JsonArray(rows).toString())
            saved = visitors.keys.toSet()
        }
    }

    private fun readKept(): Map<String, Visitor> = runCatching {
        Json.parseToJsonElement(kept!!.readText()).jsonArray.associate {
            val (kind, at, body, url) = it.jsonArray.map { part -> part.jsonPrimitive }
            kind.content to Visitor(Response(200, "", emptyMap(), body.content, url.content), at.long)
        }
    }.getOrDefault(emptyMap()).also { saved = it.keys }

    /** The extractor asks for a new visitor number for every video. Browsers keep theirs, and so does this. */
    private fun visitor(request: Request): Response {
        val kind = CLIENT_NAME.find(request.dataToSend()?.decodeToString().orEmpty())?.value.orEmpty()
        visitors[kind]?.takeIf { System.currentTimeMillis() - it.at in 0..VISITOR_LIFETIME }?.let { return it.answer }
        return download(request).also { if (it.responseCode() == 200) visitors[kind] = Visitor(it, System.currentTimeMillis()) }
    }

    override fun execute(request: Request): Response {
        val path = request.url().substringBefore('?')
        if (path.endsWith("/youtubei/v1/visitor_id")) return visitor(request)
        val mode = mode.get() ?: return download(request)
        if (mode.replay) return mode.recording.take(path) ?: download(request).also { if (path.endsWith("/youtubei/v1/next")) mode.recording.page = it }
        if (path.endsWith("/youtubei/v1/next")) return Response(200, "", emptyMap(), EMPTY_PAGE, request.url())
        // The website is asked about the same video a second time, only for its exact date. That can wait for the page.
        if (path == WEB_PLAYER) mode.recording.player?.let { return it }
        return download(request).also {
            mode.recording.add(path, it)
            if (path.endsWith("/youtubei/v1/player")) mode.recording.player = it
        }
    }

    private companion object {
        const val WEB_PLAYER = "https://www.youtube.com/youtubei/v1/player"
        const val VISITOR_LIFETIME = 60L * 24 * 3600 * 1000
        val CLIENT_NAME = Regex("\"clientName\":\"\\w+\"")
    }

    private fun download(request: Request): Response {
        val own = request.headers().flatMap { (name, values) -> values.map { name to it } }
        val usual = listOf("User-Agent" to USER_AGENT, "Accept-Encoding" to "gzip").filter { (name, _) -> own.none { it.first.equals(name, ignoreCase = true) } }
        val started = System.nanoTime()
        val reply = client.send(WebRequest(request.url(), usual + own, request.dataToSend(), request.httpMethod(), timeoutSeconds = 20))
        if (TRACE) {
            val millis = (System.nanoTime() - started) / 1_000_000
            System.err.println("$millis ms ${request.httpMethod()} ${request.url().substringBefore('?')} ${reply.bytes.size / 1024} KB")
        }
        if (reply.status == 429) throw ReCaptchaException("YouTube is rate-limiting requests", request.url())
        return Response(reply.status, "", reply.headers, reply.text, reply.url)
    }
}

private class Mode(val recording: Recording, val replay: Boolean)

/** YouTube's answers for one video, handed back in the order they arrived for each address. */
internal class Recording {
    private val answers = mutableMapOf<String, ArrayDeque<Response>>()

    /** The answer with the video's links. */
    @Volatile var player: Response? = null

    /** The answer with everything around the video. */
    @Volatile var page: Response? = null

    @Synchronized
    fun add(path: String, response: Response) {
        answers.getOrPut(path, ::ArrayDeque).addLast(response)
    }

    @Synchronized
    fun take(path: String): Response? = answers[path]?.removeFirstOrNull()
}
