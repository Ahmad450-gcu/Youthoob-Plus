package youthoob.core.newpipe

import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

internal const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private val TRACE = System.getenv("YOUTHOOB_TRACE") != null

/** The extractor rejects answers shorter than 50 characters. */
private const val EMPTY_PAGE = """{"contents": {}, "note": "left out so that playback can start sooner"}"""

internal class HttpDownloader : Downloader() {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    /** Opens connections early so the first search or video does not wait for them. */
    fun warmUp() {
        for (host in listOf("www.youtube.com", "youtubei.googleapis.com")) {
            val request = HttpRequest.newBuilder(URI.create("https://$host/generate_204")).build()
            client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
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
    private val visitors = ConcurrentHashMap<String, Visitor>()

    /** Makes the next video ask YouTube for a new visitor number, in case the last one is no longer welcome. */
    fun forgetVisitor() = visitors.clear()

    /** The extractor asks for a new visitor number for every video. Browsers keep theirs, and so does this. */
    private fun visitor(request: Request): Response {
        val kind = CLIENT_NAME.find(request.dataToSend()?.decodeToString().orEmpty())?.value.orEmpty()
        visitors[kind]?.takeIf { System.nanoTime() - it.at < VISITOR_LIFETIME }?.let { return it.answer }
        return download(request).also { if (it.responseCode() == 200) visitors[kind] = Visitor(it, System.nanoTime()) }
    }

    override fun execute(request: Request): Response {
        val path = request.url().substringBefore('?')
        if (path.endsWith("/youtubei/v1/visitor_id")) return visitor(request)
        val mode = mode.get() ?: return download(request)
        if (mode.replay) return mode.recording.take(path) ?: download(request)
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
        const val VISITOR_LIFETIME = 6 * 3600 * 1_000_000_000L
        val CLIENT_NAME = Regex("\"clientName\":\"\\w+\"")
    }

    private fun download(request: Request): Response {
        val body = request.dataToSend()
            ?.let(HttpRequest.BodyPublishers::ofByteArray)
            ?: HttpRequest.BodyPublishers.noBody()
        val builder = HttpRequest.newBuilder(URI.create(request.url()))
            .timeout(Duration.ofSeconds(20))
            .method(request.httpMethod(), body)
            .setHeader("User-Agent", USER_AGENT)
            .setHeader("Accept-Encoding", "gzip")
        request.headers().forEach { (name, values) ->
            values.forEachIndexed { index, value ->
                if (index == 0) builder.setHeader(name, value) else builder.header(name, value)
            }
        }

        val started = System.nanoTime()
        val response = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray())
        val isGzip = response.headers().firstValue("Content-Encoding").orElse("") == "gzip"
        val text = (if (isGzip) GZIPInputStream(response.body().inputStream()).readBytes() else response.body()).decodeToString()
        if (TRACE) {
            val millis = (System.nanoTime() - started) / 1_000_000
            System.err.println("$millis ms ${request.httpMethod()} ${request.url().substringBefore('?')} ${response.body().size / 1024} KB")
        }
        if (response.statusCode() == 429) {
            throw ReCaptchaException("YouTube is rate-limiting requests", request.url())
        }
        return Response(
            response.statusCode(),
            "",
            response.headers().map(),
            text,
            response.uri().toString(),
        )
    }
}

private class Mode(val recording: Recording, val replay: Boolean)

/** YouTube's answers for one video, handed back in the order they arrived for each address. */
internal class Recording {
    private val answers = mutableMapOf<String, ArrayDeque<Response>>()

    /** The answer with the video's links. */
    @Volatile var player: Response? = null

    @Synchronized
    fun add(path: String, response: Response) {
        answers.getOrPut(path, ::ArrayDeque).addLast(response)
    }

    @Synchronized
    fun take(path: String): Response? = answers[path]?.removeFirstOrNull()
}
