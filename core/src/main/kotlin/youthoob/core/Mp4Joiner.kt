package youthoob.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * Puts YouTube's separate picture and sound files into one MP4 file, without changing the picture or sound.
 *
 * Both files are a description ("moov") followed by many short pieces ("moof" + "mdat"). The result has one description
 * with both tracks, then the pieces of both in order of time. Positions inside a piece count from its own start, so
 * pieces can be moved freely.
 */
object Mp4Joiner {
    private class Box(val type: String, val start: Long, val size: Long)
    private class Piece(val seconds: Double, val track: Int, val boxes: List<Box>)

    fun join(video: File, audio: File, target: File) {
        RandomAccessFile(video, "r").use { v ->
            RandomAccessFile(audio, "r").use { a ->
                val (videoMoov, videoPieces) = read(v, track = 1)
                val (audioMoov, audioPieces) = read(a, track = 2)
                target.delete()
                RandomAccessFile(target, "rw").use { out ->
                    out.write(box("ftyp", "isom".toByteArray() + ByteArray(2) + byteArrayOf(2, 0) + "isomiso6mp41".toByteArray()))
                    out.write(description(videoMoov, audioMoov))
                    var number = 0
                    for (piece in (videoPieces + audioPieces).sortedWith(compareBy({ it.seconds }, { it.track }))) {
                        val from = if (piece.track == 1) v else a
                        for (part in piece.boxes) {
                            if (part.type == "moof") out.write(renumber(from.bytes(part), piece.track, ++number)) else copy(from, part, out)
                        }
                    }
                }
            }
        }
    }

    private fun read(file: RandomAccessFile, track: Int): Pair<ByteArray, List<Piece>> {
        val boxes = mutableListOf<Box>()
        var at = 0L
        while (at + 8 <= file.length()) {
            file.seek(at)
            val short = file.readInt().toLong() and 0xFFFFFFFFL
            val type = ByteArray(4).also(file::readFully).decodeToString()
            val size = when (short) {
                0L -> file.length() - at
                1L -> file.readLong()
                else -> short
            }
            if (size < 8 || at + size > file.length()) throw IOException("The downloaded file is damaged.")
            boxes += Box(type, at, size)
            at += size
        }
        val moov = file.bytes(boxes.firstOrNull { it.type == "moov" } ?: throw IOException("The downloaded file is not a video."))
        val scale = timescale(find(moov, "trak", "mdia", "mdhd")).toDouble()
        val pieces = mutableListOf<Piece>()
        for ((i, box) in boxes.withIndex()) {
            if (box.type != "moof") continue
            val time = find(file.bytes(box), "traf", "tfdt")
            val start = if (time[8].toInt() == 1) ByteBuffer.wrap(time).getLong(12) else int(time, 12)
            pieces += Piece(start / scale, track, listOf(box) + boxes.drop(i + 1).takeWhile { it.type != "moof" }.filter { it.type == "mdat" })
        }
        if (pieces.isEmpty()) throw IOException("The downloaded file has no content.")
        return moov to pieces
    }

    private fun description(video: ByteArray, audio: ByteArray): ByteArray {
        val header = find(video, "mvhd").copyOf()
        val scale = timescale(header)
        val sound = find(audio, "trak").copyOf()
        // Lengths of a track are counted in the units of the whole film, which differ between the two files.
        val oldScale = timescale(find(audio, "mvhd"))
        change(sound, "tkhd") { at ->
            val long = sound[at + 8].toInt() == 1
            putInt(sound, at + if (long) 28 else 20, 2)
            scaleTime(sound, at + if (long) 36 else 28, long, scale, oldScale)
        }
        change(sound, "edts", "elst") { at ->
            val long = sound[at + 8].toInt() == 1
            for (entry in 0 until int(sound, at + 12).toInt()) scaleTime(sound, at + 16 + entry * (if (long) 20 else 12), long, scale, oldScale)
        }
        val soundDefaults = find(audio, "mvex", "trex").copyOf().also { putInt(it, 12, 2) }
        putInt(header, header.size - 4, 3) // The number for the next track, if anyone adds one.
        return box("moov", header + find(video, "trak") + sound + box("mvex", find(video, "mvex", "trex") + soundDefaults))
    }

    private fun renumber(moof: ByteArray, track: Int, number: Int): ByteArray {
        change(moof, "mfhd") { putInt(moof, it + 12, number) }
        change(moof, "traf", "tfhd") {
            // Without this flag, positions would count from the start of the old file.
            if (int(moof, it + 8) and 0x020000L == 0L) throw IOException("YouTube sent a kind of file that cannot be joined.")
            putInt(moof, it + 12, track)
        }
        return moof
    }

    private fun timescale(header: ByteArray) = int(header, if (header[8].toInt() == 1) 28 else 20)

    private fun scaleTime(bytes: ByteArray, at: Int, long: Boolean, scale: Long, oldScale: Long) {
        if (long) ByteBuffer.wrap(bytes).putLong(at, ByteBuffer.wrap(bytes).getLong(at) * scale / oldScale)
        else putInt(bytes, at, (int(bytes, at) * scale / oldScale).toInt())
    }

    private fun find(bytes: ByteArray, vararg path: String): ByteArray {
        val (at, size) = locate(bytes, path) ?: throw IOException("The downloaded file has no ${path.last()}.")
        return bytes.copyOfRange(at, at + size)
    }

    private fun change(bytes: ByteArray, vararg path: String, action: (Int) -> Unit) {
        locate(bytes, path)?.let { action(it.first) }
    }

    /** Finds a box inside the box [bytes]. */
    private fun locate(bytes: ByteArray, path: Array<out String>): Pair<Int, Int>? {
        var from = 8
        var end = bytes.size
        for ((depth, name) in path.withIndex()) {
            var at = from
            while (true) {
                if (at + 8 > end) return null
                val size = int(bytes, at).toInt()
                if (size < 8 || at + size > end) return null
                if (bytes.decodeToString(at + 4, at + 8) == name) {
                    if (depth == path.lastIndex) return at to size
                    from = at + 8
                    end = at + size
                    break
                }
                at += size
            }
        }
        return null
    }

    private fun box(type: String, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 8)
        out.write(ByteBuffer.allocate(4).putInt(content.size + 8).array())
        out.write(type.toByteArray())
        out.write(content)
        return out.toByteArray()
    }

    private fun int(bytes: ByteArray, at: Int) = ByteBuffer.wrap(bytes).getInt(at).toLong() and 0xFFFFFFFFL
    private fun putInt(bytes: ByteArray, at: Int, value: Int) { ByteBuffer.wrap(bytes).putInt(at, value) }

    private fun RandomAccessFile.bytes(box: Box): ByteArray {
        if (box.size > 64_000_000) throw IOException("The downloaded file is damaged.")
        seek(box.start)
        return ByteArray(box.size.toInt()).also(::readFully)
    }

    private fun copy(from: RandomAccessFile, box: Box, to: RandomAccessFile) {
        var done = 0L
        while (done < box.size) done += from.channel.transferTo(box.start + done, box.size - done, to.channel)
    }
}
