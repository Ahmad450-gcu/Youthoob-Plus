package youthoob.windows

import youthoob.core.PlayableStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Saves a part of a video as an ordinary MP4 file that phones and WhatsApp can play. */
class ClipMaker(private val mpvPath: String, private val dataDir: File) {
    /** Takes about as long as the clip, or less. Saves only the sound when [stream] has no picture. */
    fun save(stream: PlayableStream, from: Double, to: Double, target: File) {
        dataDir.mkdirs()
        val log = File(dataDir, "clip.log")
        val playlist = (stream as? PlayableStream.Hls)?.let { File.createTempFile("clip", ".m3u8", dataDir).apply { writeText(it.playlist) } }
        // A half-written file must not look like a clip.
        val unfinished = File(target.parentFile, "${target.name}.part")
        try {
            target.parentFile.mkdirs()
            val process = ProcessBuilder(command(stream, playlist?.absolutePath, from, to, unfinished)).redirectErrorStream(true).redirectOutput(log).start()
            if (!process.waitFor(5, TimeUnit.MINUTES)) {
                process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
                throw IOException("Saving took too long.")
            }
            if (process.exitValue() != 0 || unfinished.length() < 1_000) throw IOException("mpv could not save the clip: ${log.readLines().lastOrNull().orEmpty().take(200)}")
            if (!unfinished.renameTo(target)) throw IOException("The clip could not be put in its folder.")
        } finally {
            unfinished.delete()
            playlist?.delete()
        }
    }

    private fun command(stream: PlayableStream, playlist: String?, from: Double, to: Double, target: File): List<String> {
        val sources = when (stream) {
            is PlayableStream.Direct -> listOfNotNull(stream.videoUrl, stream.audioUrl?.let { "--audio-files-append=$it" })
            is PlayableStream.Hls -> listOf(playlist!!)
        }
        val picture = if (stream.quality == 0) listOf("--vid=no") else listOf(
            // Every Windows has this encoder, and every phone plays its files. They get too big to send above 1080p.
            "--ovc=h264_mf", "--ovcopts=b=${if (stream.quality > 720) "8M" else if (stream.quality > 480) "5M" else "2500k"}",
            "--vf=" + (if (stream.quality > 1080) "lavfi=[scale=-2:1080]," else "") + "format=yuv420p",
        )
        return listOf(mpvPath, "--no-config", "--ytdl=no", "--hwdec=no", "--curl-max-request-size=4MiB", "--msg-level=all=error") + sources + picture + listOf(
            "--start=$from", "--end=$to", "--oac=aac", "--oacopts=b=192k", "--of=mp4", "--ofopts=movflags=+faststart", "--o=${target.absolutePath}",
        )
    }
}
