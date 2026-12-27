package youthoob.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException

/** Saves videos as ordinary MP4 files, or only their sound as M4A. */
class VideoDownloader(private val loader: VideoLoader) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    /**
     * Writes the video to [target] and returns its quality, or 0 for sound only. [quality] 0 asks for sound only.
     * [onProgress] gets a number from 0 to 1, and stops the download by returning false.
     */
    fun download(videoId: String, quality: Int, target: File, onProgress: (Float) -> Boolean): Int {
        var links = links(videoId, quality)
        val parts = links.urls.indices.map { File(target.parentFile, "${target.name}.part$it") }
        try {
            val sizes = links.urls.map(::sizeOf)
            val total = sizes.sum().coerceAtLeast(1)
            var done = 0L
            var failures = 0
            for ((i, part) in parts.withIndex()) RandomAccessFile(part, "rw").use { file ->
                file.setLength(0)
                while (file.length() < sizes[i]) {
                    if (!onProgress(done.toFloat() / total)) throw CancellationException("The download was cancelled.")
                    val from = file.length()
                    try {
                        val bytes = piece(links.urls[i], from, minOf(from + PIECE, sizes[i]) - 1)
                        file.seek(from)
                        file.write(bytes)
                        done += bytes.size
                        failures = 0
                    } catch (e: IOException) {
                        if (++failures > 5) throw e
                        Thread.sleep(500L * failures)
                        // Links can expire or be refused. New ones lead to the same file.
                        loader.startAfresh()
                        val fresh = runCatching { links(videoId, quality) }.getOrNull()
                        if (fresh != null && fresh.quality == links.quality && runCatching { sizeOf(fresh.urls[i]) }.getOrNull() == sizes[i]) links = fresh
                    }
                }
            }
            if (parts.size == 2) Mp4Joiner.join(parts[0], parts[1], target) else {
                target.delete()
                if (!parts[0].renameTo(target)) throw IOException("The file could not be saved.")
            }
            onProgress(1f)
            return links.quality
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            parts.forEach { it.delete() }
        }
    }

    private class Links(val quality: Int, val urls: List<String>)

    private fun links(videoId: String, quality: Int): Links {
        val details = loader.load(videoId)
        if (details.isLive) throw IOException("Livestreams cannot be downloaded.")
        val sound = details.audio.filter { isMp4(it.url) }.let { all -> all.firstOrNull { it.isOriginal } ?: all.firstOrNull() }
            ?: throw IOException("This video cannot be downloaded.")
        if (quality == 0) return Links(0, listOf(sound.url))
        val pictures = details.video.filter { !it.hasAudio && isMp4(it.url) }.sortedWith(compareByDescending<VideoTrack> { it.quality }.thenBy { !it.codec.startsWith("avc") })
        val picture = pictures.firstOrNull { it.quality <= quality } ?: pictures.lastOrNull() ?: throw IOException("This video cannot be downloaded.")
        return Links(picture.quality, listOf(picture.url, sound.url))
    }

    private fun sizeOf(url: String): Long {
        Regex("[?&]clen=(\\d+)").find(url)?.let { return it.groupValues[1].toLong() }
        val response = http.send(request(url, 0, 1), HttpResponse.BodyHandlers.discarding())
        return response.headers().firstValue("Content-Range").orElse("").substringAfter('/', "").toLongOrNull()
            ?: throw IOException("YouTube refused the download (error ${response.statusCode()}).")
    }

    /** Asking for a few megabytes at a time matters: YouTube slows down anyone who asks for a whole file. */
    private fun piece(url: String, from: Long, to: Long): ByteArray {
        val response = http.send(request(url, from, to), HttpResponse.BodyHandlers.ofByteArray())
        val bytes = response.body()
        if (response.statusCode() != 206 || bytes.size.toLong() != to - from + 1) throw IOException("YouTube refused the download (error ${response.statusCode()}).")
        return bytes
    }

    private fun request(url: String, from: Long, to: Long) =
        HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).header("Range", "bytes=$from-$to").build()

    companion object {
        private const val PIECE = 4L * 1024 * 1024

        fun isMp4(url: String) = Regex("[?&]mime=(video|audio)(%2F|/)mp4").containsMatchIn(url)

        /** Qualities that can be saved, best first. */
        fun qualities(details: VideoDetails): List<Int> =
            details.video.filter { !it.hasAudio && isMp4(it.url) }.map { it.quality }.filter { it > 0 }.distinct().sortedDescending()
    }
}
