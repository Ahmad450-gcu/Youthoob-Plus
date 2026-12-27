package youthoob.desktop

import java.util.Locale
import kotlin.math.log10
import youthoob.windows.SILENCE_FILTER

/** The middle of each band of the equalizer, in hertz. */
val Bands = listOf(60, 230, 910, 3_600, 14_000)

/** How far a band goes up or down, in decibels. */
const val BAND_LIMIT = 12

enum class SoundPreset(val label: String, val bands: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    BASS("Bass", listOf(7, 4, 0, 0, 1)),
    VOICE("Voice", listOf(-6, -1, 3, 5, 1)),
    MUSIC("Music", listOf(4, 2, -1, 2, 4)),
    TREBLE("Treble", listOf(-1, 0, 0, 4, 7)),
}

/** Everything done to the sound of a video. [boost] is in percent. */
data class Sound(val boost: Int = 100, val bands: List<Int> = SoundPreset.FLAT.bands, val skipSilence: Boolean = false) {
    val isPlain get() = this == Sound()

    /** The filters in mpv's words. Empty when nothing changes, so that ordinary playback stays as light as it was. */
    fun filters(live: Boolean): String {
        val changes = Bands.zip(bands).filter { (_, gain) -> gain != 0 }.map { (hertz, gain) -> "equalizer=f=$hertz:t=o:w=1.8:g=$gain" } +
            listOfNotNull(if (boost > 100) "volume=%.1fdB".format(Locale.US, 20 * log10(boost / 100.0)) else null)
        return listOfNotNull(
            // First, so that a boost does not make quiet parts count as speech. A livestream has nothing to skip to.
            SILENCE_FILTER.takeIf { skipSilence && !live },
            // The limiter keeps louder sound from crackling.
            changes.takeIf { it.isNotEmpty() }?.joinToString(",", "lavfi=[", ",alimiter=limit=0.95:level=false]"),
        ).joinToString(",")
    }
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

    companion object {
        const val SHORTEST = 1.0
        const val USUAL = 15.0
        /** Longer clips are better downloaded as a whole. */
        const val LONGEST_CLIP = 300.0

        fun around(position: Double, duration: Double) = Section(0.0, 0.0).startingAt(position, duration)
    }
}
