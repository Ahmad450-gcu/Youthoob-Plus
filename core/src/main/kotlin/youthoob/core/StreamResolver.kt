package youthoob.core

import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

sealed interface PlayableStream {
    val details: VideoDetails
    val quality: Int
    /** Pictures a second, or 0 when not known. */
    val fps: Int

    data class Direct(
        override val details: VideoDetails,
        override val quality: Int,
        val videoUrl: String,
        /** Null when sound is part of the video stream. */
        val audioUrl: String?,
        override val fps: Int = 0,
    ) : PlayableStream

    /**
     * [playlist] lists only the chosen quality and its audio. YouTube's full playlist makes players probe every
     * quality first, and opening audio and video as two playlists breaks sync on livestreams.
     */
    data class Hls(
        override val details: VideoDetails,
        override val quality: Int,
        val playlist: String,
        override val fps: Int = 0,
    ) : PlayableStream
}

/** Loads a video and picks streams that YouTube will really serve. */
class StreamResolver(private val loader: VideoLoader) {
    private val http = Web.client(followRedirects = true)

    fun resolve(videoId: String, maxQuality: Int = 1080): PlayableStream = select(loader.load(videoId), maxQuality)

    /**
     * Like [resolve], but does not wait for YouTube to confirm the links. Playback can begin with them at once, because
     * refused links still serve the first part of the video. Call [confirm] meanwhile.
     */
    fun start(videoId: String, maxQuality: Int = 1080): PlayableStream = begin(loader.load(videoId), maxQuality)

    /** Like [start], for a video whose links are already known. */
    fun begin(details: VideoDetails, maxQuality: Int): PlayableStream {
        return unchecked(details, maxQuality)?.let(::settle) ?: hls(details, maxQuality)
    }

    /** Returns [stream] itself when YouTube really serves it, and otherwise one to switch to. */
    fun confirm(stream: PlayableStream, maxQuality: Int): PlayableStream =
        if (stream !is PlayableStream.Direct || isServed(stream.videoUrl)) stream else refused(stream.details, maxQuality)

    /** Picks streams from a loaded video, for example after the user changes quality. */
    fun select(details: VideoDetails, maxQuality: Int): PlayableStream {
        if (details.isLive) return hls(details, maxQuality)
        return direct(details, maxQuality) ?: refused(details, maxQuality)
    }

    /** Refusals go with the visitor, not the video, so a new visitor usually helps. HLS mostly works even then. */
    private fun refused(details: VideoDetails, maxQuality: Int): PlayableStream {
        loader.startAfresh()
        runCatching { direct(loader.load(details.id), maxQuality) }.getOrNull()?.let { return it }
        return hls(details, maxQuality)
    }

    /** Finds a visitor that YouTube serves, before the user opens anything. [videoId] must be a video that gets refusals. */
    fun warmUp(videoId: String): PlayableStream.Direct? {
        repeat(2) {
            val stream = start(videoId, 360) as? PlayableStream.Direct ?: return null
            if (isServed(stream.videoUrl)) return stream
            loader.startAfresh()
        }
        return null
    }

    /** Returns null when YouTube refuses the links. */
    private fun direct(details: VideoDetails, maxQuality: Int) =
        unchecked(details, maxQuality)?.let(::settle)?.takeIf { isServed(it.videoUrl) }

    /**
     * Less popular videos are not kept near the user, and YouTube sends each request for them on to a server far away.
     * Players ask for a video in many pieces, so finding that server once here saves the detour for every piece.
     */
    private fun settle(stream: PlayableStream.Direct): PlayableStream.Direct {
        val audio = stream.audioUrl?.let(::finalAddress)
        val video = finalAddress(stream.videoUrl)
        return stream.copy(videoUrl = video(), audioUrl = audio?.invoke())
    }

    /** Asks at once, and returns a function that waits for the answer, but never for long. */
    private fun finalAddress(url: String): () -> String {
        if (!url.startsWith("http")) return { url }
        val answer = http.sendLater(range(url, 0, 1))
        val deadline = System.nanoTime() + 3_000_000_000
        return {
            runCatching { answer.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS) }.getOrNull()?.takeIf { it.status == 206 }?.url ?: url
        }
    }

    private fun unchecked(details: VideoDetails, maxQuality: Int): PlayableStream.Direct? {
        if (details.isLive) return null
        val video = (details.video.firstOrNull { it.quality <= maxQuality } ?: details.video.lastOrNull()) ?: return null
        val audio = if (video.hasAudio) null else details.audio.firstOrNull { it.isOriginal } ?: return null
        return PlayableStream.Direct(details, video.quality, video.url, audio?.url, video.fps)
    }

    /** Refused links still serve the start of the file, so this asks for bytes from the middle. */
    private fun isServed(url: String): Boolean {
        val size = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLong() ?: return true
        return http.send(range(url, size / 2, size / 2 + 1)).status == 206
    }

    private fun hls(details: VideoDetails, maxQuality: Int): PlayableStream {
        val master = URI.create(details.hlsUrl ?: error("No HLS playlist"))
        val response = http.send(WebRequest(master.toString()))
        check(response.status == 200) { "HLS playlist: HTTP ${response.status}" }
        val lines = response.text.lines()
        val best = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") }.map { i ->
            val quality = Regex("RESOLUTION=(\\d+)x(\\d+)").find(lines[i])?.destructured
                ?.let { (w, h) -> qualityOf(w.toInt(), h.toInt()) } ?: 0
            Triple(quality, lines[i], lines.drop(i + 1).first { it.isNotBlank() && !it.startsWith("#") })
        }.let { all -> all.filter { it.first <= maxQuality }.maxByOrNull { it.first } ?: all.minByOrNull { it.first } }
            ?: error("No HLS qualities")
        val audioLines = attribute(best.second, "AUDIO")?.let { group ->
            lines.filter { it.startsWith("#EXT-X-MEDIA") && attribute(it, "GROUP-ID") == group }
                .map { line -> line.replace(Regex("URI=\"([^\"]*)\"")) { "URI=\"${master.resolve(it.groupValues[1])}\"" } }
        }.orEmpty()
        // Keep only the original language, so players do not open every dubbed track.
        val audio = audioLines.firstOrNull { "DEFAULT=YES" in it } ?: audioLines.firstOrNull()
        val playlist = listOfNotNull("#EXTM3U", audio, best.second, master.resolve(best.third).toString())
        return PlayableStream.Hls(details, best.first, playlist.joinToString("\n", postfix = "\n"), Regex("FRAME-RATE=([\\d.]+)").find(best.second)?.groupValues?.get(1)?.toDoubleOrNull()?.roundToInt() ?: 0)
    }

    /** Names a size the way YouTube does. Wide films are shorter: 2560x1078 is 1440p, not 1080p. */
    private fun qualityOf(width: Int, height: Int) = maxOf(minOf(width, height), maxOf(width, height) * 9 / 16)

    private fun attribute(line: String, name: String) =
        Regex("[:,]$name=\"([^\"]*)\"").find(line)?.groupValues?.get(1)

    private fun range(url: String, from: Long, to: Long) = WebRequest(url, listOf("Range" to "bytes=$from-$to"), keepBody = false)
}
