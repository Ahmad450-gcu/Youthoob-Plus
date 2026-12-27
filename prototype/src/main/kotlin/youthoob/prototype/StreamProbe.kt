package youthoob.prototype

import youthoob.core.VideoDetails
import youthoob.core.VideoSource
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.system.measureNanoTime

data class TestVideo(val id: String, val reason: String)

data class ProbeResult(
    val video: TestVideo,
    val ok: Boolean,
    val quality: String,
    val loadMillis: Long,
    val detail: String,
)

/** Checks that streams deliver real media data. It does not decode or display it. */
class StreamProbe(private val source: VideoSource) {
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    fun runAll(videos: List<TestVideo>, onResult: (ProbeResult) -> Unit): List<ProbeResult> {
        val pool = Executors.newFixedThreadPool(PARALLEL)
        try {
            return pool.invokeAll(videos.map { Callable { probe(it).also(onResult) } }).map { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    private fun probe(video: TestVideo): ProbeResult {
        val started = System.nanoTime()
        var loadMillis = 0L
        return try {
            val details = source.load(video.id)
            loadMillis = (System.nanoTime() - started) / 1_000_000
            val (quality, detail) = if (details.isLive) {
                checkHls(details, listOf(1.0))
            } else {
                // About one load in five returns links that YouTube refuses past the start. HLS still works then.
                try {
                    checkRecorded(details)
                } catch (refused: LinksRefused) {
                    try {
                        checkHls(details, listOf(0.0, 0.5, 1.0))
                    } catch (hlsError: Exception) {
                        // Very long videos can have playlists too slow to use, so get fresh links instead.
                        val (quality, detail) = checkRecorded(source.load(video.id))
                        quality to "$detail, after reload (${hlsError.message})"
                    }
                }
            }
            val notes = listOfNotNull(
                detail,
                "via yt-dlp".takeIf { details.usedBackup },
            )
            ProbeResult(video, true, quality, loadMillis, notes.joinToString(", "))
        } catch (e: Exception) {
            ProbeResult(video, false, "-", loadMillis, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun checkRecorded(details: VideoDetails): Pair<String, String> {
        val video = details.video.firstOrNull { it.quality <= 1080 } ?: error("No video stream")
        val audio = details.audio.firstOrNull { it.isOriginal }
        check(audio != null || video.hasAudio) { "No audio stream" }
        val videoSpeed = checkFile("video", video.url, details.durationSeconds)
        val audioSpeed = audio?.let { checkFile("audio", it.url, details.durationSeconds) }
        val speeds = "video ${videoSpeed}x" + (audioSpeed?.let { ", audio ${it}x" } ?: "")
        return "${video.quality}p" to "$speeds, ${details.audio.count { !it.isOriginal }} extra audio tracks"
    }

    /** Returns download speed as a multiple of the speed needed for normal playback. */
    private fun checkFile(name: String, url: String, durationSeconds: Long): Int {
        val first = range(url, 0, CHUNK)
        val total = first.headers().firstValue("Content-Range")
            .map { it.substringAfterLast('/').toLong() }
            .orElseThrow { IllegalStateException("$name: HTTP ${first.statusCode()} at start") }
        var bytes = 0L
        val nanos = measureNanoTime {
            for ((place, offset) in listOf("middle" to total / 2, "end" to maxOf(0, total - CHUNK))) {
                val response = range(url, offset, CHUNK)
                check(response.statusCode() == 206) { "$name: HTTP ${response.statusCode()} at $place" }
                val expected = minOf(CHUNK, total - offset)
                check(response.body().size.toLong() == expected) { "$name: incomplete data at $place" }
                bytes += response.body().size
            }
        }
        val bytesPerSecondNeeded = total.toDouble() / durationSeconds.coerceAtLeast(1)
        val speed = (bytes / (nanos / 1e9) / bytesPerSecondNeeded).toInt()
        check(speed >= 1) { "$name: too slow for real-time playback" }
        return speed
    }

    /** Checks segments at each position, where 0.0 is the first segment and 1.0 is the newest. */
    private fun checkHls(details: VideoDetails, positions: List<Double>): Pair<String, String> {
        val master = URI.create(details.hlsUrl ?: error("No HLS playlist"))
        val lines = text(master).lines()
        val best = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.map { i ->
            val quality = Regex("RESOLUTION=(\\d+)x(\\d+)").find(lines[i])?.destructured
                ?.let { (w, h) -> minOf(w.toInt(), h.toInt()) } ?: 0
            Variant(quality, lines[i], lines.drop(i + 1).first { it.isNotBlank() && !it.startsWith("#") })
        }.filter { it.quality <= 1080 }.maxByOrNull { it.quality } ?: error("No HLS qualities")

        val videoSpeed = checkSegments("video", master.resolve(best.uri), positions)
        val audioGroup = attribute(best.info, "AUDIO")
        val audioSpeed = audioGroup?.let { group ->
            val tracks = lines.filter { it.startsWith("#EXT-X-MEDIA") && attribute(it, "GROUP-ID") == group }
            val track = tracks.firstOrNull { "DEFAULT=YES" in it } ?: tracks.first()
            attribute(track, "URI")?.let { checkSegments("audio", master.resolve(it), positions) }
        }
        val audio = audioSpeed?.let { ", audio ${it}x" } ?: ", audio in video"
        return "${best.quality}p" to "HLS video ${videoSpeed}x$audio"
    }

    /** Returns download speed as a multiple of the speed needed for normal playback. */
    private fun checkSegments(name: String, playlist: URI, positions: List<Double>): Int {
        val lines = text(playlist).lines()
        val segments = lines.indices.filter { lines[it].startsWith("#EXTINF") }.map { i ->
            lines[i].substringAfter(':').substringBefore(',').toDouble() to
                lines.drop(i + 1).first { it.isNotBlank() && !it.startsWith("#") }
        }
        check(segments.isNotEmpty()) { "HLS $name: empty playlist" }
        var seconds = 0.0
        val nanos = measureNanoTime {
            for (position in positions) {
                val (length, uri) = segments[(segments.lastIndex * position).toInt()]
                val response = get(playlist.resolve(uri)) { }
                check(response.statusCode() == 200 && response.body().isNotEmpty()) {
                    "HLS $name: HTTP ${response.statusCode()} at $position"
                }
                seconds += length
            }
        }
        val speed = (seconds / (nanos / 1e9)).toInt()
        check(speed >= 1) { "HLS $name: too slow for real-time playback" }
        return speed
    }

    private fun attribute(line: String, name: String) =
        Regex("[:,]$name=\"([^\"]*)\"").find(line)?.groupValues?.get(1)

    private fun text(uri: URI): String {
        val response = get(uri) { }
        check(response.statusCode() == 200) { "Live playlist: HTTP ${response.statusCode()}" }
        return response.body().decodeToString()
    }

    private fun range(url: String, offset: Long, length: Long): HttpResponse<ByteArray> {
        val response = get(URI.create(url)) { it.header("Range", "bytes=$offset-${offset + length - 1}") }
        if (response.statusCode() == 403) throw LinksRefused()
        return response
    }

    private fun get(uri: URI, configure: (HttpRequest.Builder) -> Unit): HttpResponse<ByteArray> {
        val builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(DOWNLOAD_SECONDS))
        configure(builder)
        // HttpRequest.timeout does not cover the body, so a throttled download needs its own deadline.
        val started = System.nanoTime()
        val pending = http.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofByteArray())
        try {
            return pending.get(DOWNLOAD_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            pending.cancel(true)
            error("${uri.host} did not finish within ${(System.nanoTime() - started) / 1_000_000_000}s")
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }

    private class Variant(val quality: Int, val info: String, val uri: String)

    private class LinksRefused : Exception("HTTP 403")

    private companion object {
        /** One at a time, as in real use. Parallel videos compete for bandwidth and give false failures. */
        const val PARALLEL = 1
        const val CHUNK = 524_288L
        const val DOWNLOAD_SECONDS = 10L
    }
}
