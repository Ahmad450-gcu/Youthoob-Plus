package youthoob.windows

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/**
 * Hands livestream playlists to mpv. YouTube lists the last few hours of a stream, about 900 KB each time, and mpv asks
 * again every few seconds. This gets them compressed, and passes on only the last minutes. It answers only this
 * computer, and only for addresses it was given.
 */
class LiveRelay : AutoCloseable {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private val workers = Executors.newCachedThreadPool { Thread(it, "live-relay").apply { isDaemon = true } }
    private val sources = ConcurrentHashMap<String, Source>()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = workers
        createContext("/", ::answer)
        start()
    }

    private class Source(val url: String, @Volatile var first: CompletableFuture<String>?)

    private class Shortened(val original: String, val text: String, val names: List<String>, val madeAt: Long)

    private val recent = ArrayDeque<Shortened>()

    /**
     * Replaces the addresses in [playlist] with ones of this relay, and starts getting both lists at once.
     * Calling it early, when a livestream may be opened soon, saves that time later.
     */
    @Synchronized
    fun shorten(playlist: String): String {
        val now = System.nanoTime()
        recent.lastOrNull { it.original == playlist && now - it.madeAt < FRESH_NANOS }?.let { return it.text }
        val names = mutableListOf<String>()
        val text = LINK.replace(playlist) { match ->
            val name = "/${UUID.randomUUID()}.m3u8"
            sources[name] = Source(match.value, CompletableFuture.supplyAsync({ fetch(match.value) }, workers))
            names += name
            "http://127.0.0.1:${server.address.port}$name"
        }
        recent += Shortened(playlist, text, names, now)
        return text
    }

    /** Forgets every livestream except the one in [text], which is about to play. */
    @Synchronized
    fun keepOnly(text: String) {
        recent.filter { it.text != text }.forEach { old -> old.names.forEach(sources::remove) }
        recent.removeAll { it.text != text }
    }

    private fun answer(exchange: HttpExchange) = exchange.use {
        val source = sources[exchange.requestURI.path]
        val text = source?.let {
            val first = it.first
            it.first = null
            runCatching { first?.get() ?: fetch(it.url) }.getOrNull()
        }
        if (text == null) {
            exchange.sendResponseHeaders(if (source == null) 404 else 502, -1)
        } else {
            val bytes = text.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }

    private fun fetch(url: String): String {
        val request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("Accept-Encoding", "gzip").build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofByteArray())
        check(response.statusCode() == 200) { "Livestream list: HTTP ${response.statusCode()}" }
        val zipped = response.headers().firstValue("Content-Encoding").orElse("") == "gzip"
        return lastPart((if (zipped) GZIPInputStream(response.body().inputStream()).readBytes() else response.body()).decodeToString())
    }

    override fun close() {
        server.stop(0)
        workers.shutdownNow()
    }

    companion object {
        private val LINK = Regex("https://[^\"\\s]+")
        private const val KEPT_SEGMENTS = 40
        private const val FRESH_NANOS = 15_000_000_000

        /** Keeps the end of a livestream's playlist. Also drops the marks for ad breaks, which no player needs. */
        fun lastPart(playlist: String, keep: Int = KEPT_SEGMENTS): String {
            val lines = playlist.lines().filter { !it.startsWith("#EXT-X-DATERANGE") && !it.startsWith("#EXT-X-CUEPOINT") }
            val segments = lines.indices.filter { lines[it].startsWith("#EXTINF") }
            if (segments.size <= keep) return lines.joinToString("\n")
            val dropped = segments.size - keep
            val head = lines.take(segments.first()).filter { it.startsWith("#") && !it.startsWith("#EXT-X-PROGRAM-DATE-TIME") && it != "#EXT-X-DISCONTINUITY" }
            val gone = lines.subList(0, segments[dropped])
            return (head.map { line ->
                when {
                    line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> "#EXT-X-MEDIA-SEQUENCE:${line.substringAfter(':').trim().toLong() + dropped}"
                    line.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE:") ->
                        "#EXT-X-DISCONTINUITY-SEQUENCE:${line.substringAfter(':').trim().toLong() + gone.count { it == "#EXT-X-DISCONTINUITY" }}"
                    else -> line
                }
            } + lines.drop(segments[dropped])).joinToString("\n")
        }
    }
}
