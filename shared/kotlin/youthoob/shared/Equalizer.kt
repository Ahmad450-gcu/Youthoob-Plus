package youthoob.shared

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh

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

/** The bands as they are saved: anything unreadable is flat. */
fun bandsFrom(saved: String?): List<Int> =
    saved?.split(',')?.mapNotNull { it.toIntOrNull()?.coerceIn(-BAND_LIMIT, BAND_LIMIT) }?.takeIf { it.size == Bands.size } ?: SoundPreset.FLAT.bands

/** The name of a band as people know it, such as 3.6 kHz. */
fun bandName(hertz: Int) = if (hertz < 1000) "$hertz Hz" else "${hertz / 1000}${if (hertz % 1000 == 0) "" else ".${hertz % 1000 / 100}"} kHz"

/**
 * Changes how loud low and high sounds are, for a player that has no equalizer of its own.
 * Uses the same filters as mpv on Windows, so both apps sound alike. Not safe for several threads.
 */
class Equalizer(private val sampleRate: Int, private val channels: Int, bands: List<Int>) {
    private class Band(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double, channels: Int) {
        val first = DoubleArray(channels)
        val second = DoubleArray(channels)
    }

    /** A band above what the recording can hold is left out. */
    private val active = Bands.zip(bands).filter { (hertz, gain) -> gain != 0 && hertz < sampleRate * 0.45 }.map { (hertz, gain) ->
        val size = 10.0.pow(gain / 40.0)
        val angle = 2 * PI * hertz / sampleRate
        val width = sin(angle) * sinh(ln(2.0) / 2 * OCTAVES * angle / sin(angle))
        val whole = 1 + width / size
        Band((1 + width * size) / whole, -2 * cos(angle) / whole, (1 - width * size) / whole, -2 * cos(angle) / whole, (1 - width / size) / whole, channels)
    }.toTypedArray()

    private val calmDown = exp(-1.0 / (sampleRate * 0.3))
    private var loudest = 0.0
    private val frame = DoubleArray(channels)

    /** Changes one moment of sound: a sample for each channel, starting at [at]. */
    fun apply(samples: ShortArray, at: Int = 0) {
        var peak = 0.0
        for (channel in 0 until channels) {
            var value = samples[at + channel].toDouble()
            for (band in active) {
                val changed = band.b0 * value + band.first[channel]
                band.first[channel] = band.b1 * value - band.a1 * changed + band.second[channel]
                band.second[channel] = band.b2 * value - band.a2 * changed
                value = changed
            }
            frame[channel] = value
            peak = maxOf(peak, abs(value))
        }
        // Too loud for the speaker would crackle, so it is turned down for a moment, on all channels alike.
        loudest = maxOf(peak, loudest * calmDown)
        val turn = if (loudest > LIMIT) LIMIT / loudest else 1.0
        for (channel in 0 until channels) samples[at + channel] = (frame[channel] * turn).roundToInt().toShort()
    }

    private companion object {
        const val OCTAVES = 1.8
        const val LIMIT = 0.95 * Short.MAX_VALUE
    }
}
