package youthoob.prototype

import youthoob.core.VideoDetails
import youthoob.core.VideoSource
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** Measures how often a loaded video's links are refused, and what still works when they are. */
class RefusalStudy(private val source: VideoSource) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    fun run(ids: List<String>) {
        val pool = Executors.newFixedThreadPool(3)
        val rows = pool.invokeAll(ids.map { Callable { runCatching { study(it) }.getOrElse { e -> "$it ERROR ${e.message}" } } })
            .map { it.get() }
        pool.shutdown()
        rows.forEach(::println)
        val refused = rows.filter { "REFUSED" in it }
        println("loads=${rows.size} refused=${refused.size} errors=${rows.count { "ERROR" in it }}")
        for (what in listOf("sameLinkFromStart=206", "otherQuality=206", "audio=206", "hls=200", "reload=206")) {
            println("  when refused, $what: ${refused.count { what in it }}/${refused.size}")
        }
    }

    private fun study(id: String): String {
        val details = source.load(id)
        val main = details.video.first { it.quality <= 1080 }.url
        status(main, 0.0)
        if (status(main, 0.5) == 206) return "$id ok"
        val other = details.video.first { it.quality <= 480 }.url
        return "$id REFUSED sameLinkFromStart=${status(main, 0.0)} otherQuality=${status(other, 0.5)} " +
            "audio=${status(details.audio.first { it.isOriginal }.url, 0.5)} hls=${hls(details)} " +
            "reload=${status(source.load(id).video.first { it.quality <= 1080 }.url, 0.5)}"
    }

    private fun status(url: String, position: Double): Int {
        val size = Regex("[?&]clen=(\\d+)").find(url)!!.groupValues[1].toLong()
        val start = (size * position).toLong()
        return get(url) { it.header("Range", "bytes=$start-${minOf(size, start + 262_144) - 1}") }.statusCode()
    }

    private fun hls(details: VideoDetails): Int {
        val variants = entries(details.hlsUrl ?: return 0)
        val segments = entries(variants[variants.size / 2])
        return get(segments[segments.size / 2]) { }.statusCode()
    }

    private fun entries(url: String) = get(url) { }.body().decodeToString().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { URI.create(url).resolve(it).toString() }

    private fun get(url: String, configure: (HttpRequest.Builder) -> Unit): HttpResponse<ByteArray> =
        http.send(
            HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).also(configure).build(),
            HttpResponse.BodyHandlers.ofByteArray(),
        )
}
