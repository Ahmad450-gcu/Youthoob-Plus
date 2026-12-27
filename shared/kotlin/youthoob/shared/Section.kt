package youthoob.shared

import java.io.File
import youthoob.core.formatDuration

/** A name with the video's title and the time in it, that no file in [folder] has yet. */
fun clipFile(folder: File, title: String, seconds: Double, type: String): File {
    val name = Downloads.fileName(title) + " " + formatDuration(seconds.toLong()).replace(':', '-')
    return generateSequence(1) { it + 1 }.map { File(folder, if (it == 1) "$name.$type" else "$name ($it).$type") }.first { !it.exists() }
}

/** A part of a video, in seconds, to repeat or to save. */
data class Section(val from: Double, val to: Double, val loops: Boolean = true) {
    /** Moves the start, and the end with it when it would come too close. */
    fun startingAt(seconds: Double, duration: Double): Section {
        val start = seconds.coerceIn(0.0, (duration - SHORTEST).coerceAtLeast(0.0))
        return copy(from = start, to = if (to - start < SHORTEST) minOf(start + USUAL, duration) else to)
    }

    fun endingAt(seconds: Double, duration: Double): Section {
        val end = seconds.coerceIn(minOf(SHORTEST, duration), duration)
        return copy(from = if (end - from < SHORTEST) maxOf(end - USUAL, 0.0) else from, to = end)
    }

    /** Whether playback just ran out of this part, and has to go back to its start. Not when the user jumped away. */
    fun isOver(before: Double, now: Double, duration: Double): Boolean {
        // At the very end the next video would start instead.
        val end = minOf(to, duration - 0.4)
        return loops && before >= from - 0.5 && before < end && now >= end && now - before < 1.6
    }

    companion object {
        const val SHORTEST = 1.0
        const val USUAL = 15.0
        /** Longer clips are better downloaded as a whole. */
        const val LONGEST_CLIP = 300.0

        fun around(position: Double, duration: Double) = Section(0.0, 0.0).startingAt(position, duration)
    }
}
