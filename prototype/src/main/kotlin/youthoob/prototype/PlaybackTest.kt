package youthoob.prototype

import youthoob.core.PlayableStream
import youthoob.core.StreamResolver
import youthoob.windows.MpvPlayer
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/** Plays each video in mpv and checks picture, sound, sync, and seeking. */
class PlaybackTest(private val resolver: StreamResolver, private val player: MpvPlayer, private val outDir: File) {

    fun runAll(videos: List<TestVideo>): Boolean {
        outDir.mkdirs()
        val passed = videos.map { video ->
            val result = runCatching { play(video) }
            println("${if (result.isSuccess) "PASS" else "FAIL"} | ${video.id} | ${video.reason} | " +
                result.getOrElse { it.message })
            result.isSuccess
        }
        writeContactSheet(videos)
        println("${passed.count { it }}/${passed.size} passed")
        return passed.all { it }
    }

    private fun play(video: TestVideo): String {
        val clicked = System.nanoTime()
        val stream = resolver.resolve(video.id)
        val resolveMs = millisSince(clicked)
        when (stream) {
            is PlayableStream.Direct -> player.load(stream.videoUrl, stream.audioUrl)
            is PlayableStream.Hls -> {
                val playlist = File(outDir, "current.m3u8").apply { writeText(stream.playlist) }
                player.load(playlist.absolutePath, null)
            }
        }
        waitUntilPlaying("start", from = null)
        val startMs = millisSince(clicked)

        val first = watch("after start")
        val seek = if (stream.details.isLive) "live" else {
            val target = stream.details.durationSeconds / 2.0
            val started = System.nanoTime()
            player.command("seek", target, "absolute")
            waitUntilPlaying("seek", from = target)
            val ms = millisSince(started)
            watch("after seek")
            "seek $ms ms"
        }
        val shot = shot(video)
        shot.delete()
        player.command("screenshot-to-file", shot.absolutePath, "video")

        val drops = (player.number("frame-drop-count") ?: 0.0) + (player.number("decoder-frame-drop-count") ?: 0.0)
        return "${player.text("video-params/w")}x${player.text("video-params/h")} ${player.text("video-format")} " +
            "decoder=${player.text("hwdec-current")} ${if (stream is PlayableStream.Hls) "HLS" else "direct"} | " +
            "links $resolveMs ms, playing $startMs ms, $seek | sound ${first.toInt()} dB, " +
            "sync ${"%.0f".format((player.number("avsync") ?: 0.0) * 1000)} ms, dropped ${drops.toInt()}"
    }

    /** Waits for the picture to be on screen and moving. */
    private fun waitUntilPlaying(step: String, from: Double?) {
        val started = System.nanoTime()
        var previous: Double? = null
        while (millisSince(started) < START_TIMEOUT_MS) {
            val position = player.number("time-pos")
            val ready = player.text("video-params/w") != null && player.text("seeking") == "false" &&
                (from == null || position != null && abs(position - from) < 15)
            if (ready && position != null) {
                if (previous != null && position > previous) return
                previous = position
            }
            Thread.sleep(40)
        }
        error("$step: not playing after ${START_TIMEOUT_MS / 1000}s")
    }

    /** Watches for a short time and returns the loudest sound level heard. */
    private fun watch(step: String): Double {
        val started = System.nanoTime()
        val from = player.number("time-pos") ?: error("$step: stopped")
        var loudest = Double.NEGATIVE_INFINITY
        var worstSync = 0.0
        while (millisSince(started) < WATCH_MS) {
            player.soundLevel()?.let { loudest = maxOf(loudest, it) }
            // mpv settles audio and video in the first moments after starting or seeking.
            if (millisSince(started) > WATCH_MS / 2) worstSync = maxOf(worstSync, abs(player.number("avsync") ?: 0.0))
            Thread.sleep(100)
        }
        val moved = (player.number("time-pos") ?: error("$step: stopped")) - from
        check(moved > WATCH_MS / 1000.0 * 0.8) { "$step: stalled, moved only ${"%.1f".format(moved)}s" }
        check(loudest > SILENCE_DB) { "$step: no sound" }
        check(worstSync < 0.1) { "$step: sound and picture ${(worstSync * 1000).toInt()} ms apart" }
        return loudest
    }

    private fun writeContactSheet(videos: List<TestVideo>) {
        val (w, h, columns) = Triple(320, 200, 5)
        val sheet = BufferedImage(w * columns, h * ((videos.size + columns - 1) / columns), BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        videos.forEachIndexed { i, video ->
            val (x, y) = i % columns * w to i / columns * h
            val image = shot(video).takeIf { it.exists() }?.let(ImageIO::read)
            if (image != null) {
                val scale = minOf(w.toDouble() / image.width, (h - 20.0) / image.height)
                g.drawImage(image, x, y, (image.width * scale).toInt(), (image.height * scale).toInt(), null)
            }
            g.color = Color.WHITE
            g.drawString(video.reason, x + 4, y + h - 6)
        }
        g.dispose()
        ImageIO.write(sheet, "png", File(outDir, "sheet.png"))
    }

    private fun shot(video: TestVideo) = File(outDir, "shot_${video.id}.png")
    private fun millisSince(nanos: Long) = (System.nanoTime() - nanos) / 1_000_000

    private companion object {
        const val START_TIMEOUT_MS = 15_000
        const val WATCH_MS = 2_000
        const val SILENCE_DB = -70.0
    }
}
