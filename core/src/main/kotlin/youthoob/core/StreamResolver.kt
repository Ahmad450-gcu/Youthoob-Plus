package youthoob.core

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

sealed interface PlayableStream {
    val details: VideoDetails
    val quality: Int

    data class Direct(
        override val details: VideoDetails,
        override val quality: Int,
        val videoUrl: String,
        /** Null when sound is part of the video stream. */
        val audioUrl: String?,
    ) : PlayableStream

    /**
     * [playlist] lists only the chosen quality and its audio. YouTube's full playlist makes players probe every
     * quality first, and opening audio and video as two playlists breaks sync on livestreams.
     */
    data class Hls(
        override val details: VideoDetails,
        override val quality: Int,
        val playlist: String,
    ) : PlayableStream
}

/** Loads a video and picks streams that YouTube will really serve. */
class StreamResolver(private val loader: VideoLoader) {
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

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
        return stream.copy(videoUrl = video.join(), audioUrl = audio?.join())
    }

    private fun finalAddress(url: String): CompletableFuture<String> {
        if (!url.startsWith("http")) return CompletableFuture.completedFuture(url)
        return http.sendAsync(request(url).header("Range", "bytes=0-1").build(), HttpResponse.BodyHandlers.discarding())
            .thenApply { if (it.statusCode() == 206) it.uri().toString() else url }
            .exceptionally { url }
            .completeOnTimeout(url, 3, TimeUnit.SECONDS)
    }

    private fun unchecked(details: VideoDetails, maxQuality: Int): PlayableStream.Direct? {
        if (details.isLive) return null
        val video = (details.video.firstOrNull { it.quality <= maxQuality } ?: details.video.lastOrNull()) ?: return null
        val audio = if (video.hasAudio) null else details.audio.firstOrNull { it.isOriginal } ?: return null
        return PlayableStream.Direct(details, video.quality, video.url, audio?.url)
    }

    /** Refused links still serve the start of the file, so this asks for bytes from the middle. */
    private fun isServed(url: String): Boolean {
        val size = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLong() ?: return true
        val request = request(url).header("Range", "bytes=${size / 2}-${size / 2 + 1}").build()
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 206
    }

    private fun hls(details: VideoDetails, maxQuality: Int): PlayableStream {
        val master = URI.create(details.hlsUrl ?: error("No HLS playlist"))
        val response = http.send(request(master.toString()).build(), HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "HLS playlist: HTTP ${response.statusCode()}" }
        val lines = response.body().lines()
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
        return PlayableStream.Hls(details, best.first, playlist.joinToString("\n", postfix = "\n"))
    }

    /** Names a size the way YouTube does. Wide films are shorter: 2560x1078 is 1440p, not 1080p. */
    private fun qualityOf(width: Int, height: Int) = maxOf(minOf(width, height), maxOf(width, height) * 9 / 16)

    private fun attribute(line: String, name: String) =
        Regex("[:,]$name=\"([^\"]*)\"").find(line)?.groupValues?.get(1)

    private fun request(url: String) = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
}
