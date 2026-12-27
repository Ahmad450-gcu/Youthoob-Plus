package youthoob.desktop

import java.util.Locale
import kotlin.math.log10
import youthoob.shared.Bands
import youthoob.shared.SoundPreset
import youthoob.windows.SILENCE_FILTER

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
