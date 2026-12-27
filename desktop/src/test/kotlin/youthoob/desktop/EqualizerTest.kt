package youthoob.desktop

import youthoob.shared.clipSpeeds
import youthoob.shared.clipSize
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import youthoob.shared.Bands
import youthoob.shared.ClipPanel
import youthoob.shared.Equalizer
import youthoob.shared.EqualizerPanel
import youthoob.shared.Section
import youthoob.shared.SoundPreset
import youthoob.shared.bandsFrom

@OptIn(ExperimentalTestApi::class)
class EqualizerTest {
    private fun tone(hertz: Int, size: Double, rate: Int = 48_000) = ShortArray(rate) { (size * sin(2 * PI * hertz * it / rate)).toInt().toShort() }
    private fun ShortArray.through(bands: List<Int>, rate: Int = 48_000) = copyOf().also { samples -> Equalizer(rate, 1, bands).let { for (at in samples.indices) it.apply(samples, at) } }
    /** How loud the second half is. The filters need a moment to settle. */
    private fun ShortArray.loudness() = drop(size / 2).let { half -> sqrt(half.sumOf { it.toDouble() * it } / half.size) }
    private fun change(hertz: Int, bands: List<Int>, rate: Int = 48_000) = tone(hertz, 3000.0, rate).let { 20 * log10(it.through(bands, rate).loudness() / it.loudness()) }

    @Test
    fun `each band changes its own sounds by the chosen amount, and hardly touches those far away`() {
        for ((index, hertz) in Bands.withIndex()) for (gain in listOf(12, -12, 5)) {
            val bands = List(Bands.size) { if (it == index) gain else 0 }
            assertEquals(gain.toDouble(), change(hertz, bands), 0.1, "$hertz Hz by $gain")
            assertEquals(gain.toDouble(), change(hertz, bands, 44_100), 0.1, "$hertz Hz by $gain at 44.1 kHz")
        }
        assertEquals(0.0, change(3_600, listOf(12, 0, 0, 0, 0)), 0.2)
        assertEquals(0.0, change(230, listOf(0, 0, 0, 0, 12)), 0.2)
    }

    @Test
    fun `flat leaves every sample as it was`() = tone(440, 30_000.0).let { assertContentEquals(it, it.through(SoundPreset.FLAT.bands)) }

    @Test
    fun `loud sound never goes over the edge, and stays a clean tone`() {
        val out = tone(60, 32_000.0).through(listOf(12, 0, 0, 0, 0))
        assertTrue(out.all { it in -31_130..31_130 })
        // What is left after taking away the tone itself is what one would hear as distortion.
        val half = out.drop(24_000)
        val angle = 2 * PI * 60 / 48_000
        val a = half.withIndex().sumOf { (at, value) -> value * sin(angle * at) } * 2 / half.size
        val b = half.withIndex().sumOf { (at, value) -> value * cos(angle * at) } * 2 / half.size
        val rest = sqrt(half.withIndex().sumOf { (at, value) -> (value - a * sin(angle * at) - b * cos(angle * at)).let { it * it } } / half.size)
        println("Distortion ${100 * rest / out.loudness()} %")
        assertTrue(rest / out.loudness() < 0.02)
        assertTrue(out.loudness() > 20_000)
    }

    @Test
    fun `both ears keep their own sound`() {
        val left = tone(60, 3000.0)
        val both = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else 0 }
        val equalizer = Equalizer(48_000, 2, SoundPreset.BASS.bands)
        for (at in both.indices step 2) equalizer.apply(both, at)
        assertTrue(both.filterIndexed { index, _ -> index % 2 == 1 }.all { it == 0.toShort() })
        assertContentEquals(left.through(SoundPreset.BASS.bands), ShortArray(left.size) { both[it * 2] })
    }

    @Test
    fun `a recording that cannot hold high sounds still works`() = assertEquals(0.0, change(1000, listOf(0, 0, 0, 0, 12), 22_050), 0.1)

    @Test
    fun `it is fast enough for a slow phone`() {
        val minute = ShortArray(48_000 * 2 * 60) { (it * 31 % 20_000 - 10_000).toShort() }
        val equalizer = Equalizer(48_000, 2, listOf(12, -5, 3, 7, 1))
        val start = System.nanoTime()
        for (at in minute.indices step 2) equalizer.apply(minute, at)
        val seconds = (System.nanoTime() - start) / 1e9
        println("One minute of sound took $seconds s")
        assertTrue(seconds < 6)
    }

    @Test
    fun `saved bands are read back, and nonsense is flat`() {
        assertEquals(listOf(1, -2, 3, -12, 12), bandsFrom("1,-2,3,-40,99"))
        for (nonsense in listOf(null, "", "1,2", "a,b,c,d,e")) assertEquals(SoundPreset.FLAT.bands, bandsFrom(nonsense))
    }

    @Test
    fun `a part repeats when it runs out, but not when the user jumps away`() {
        val part = Section(10.0, 20.0)
        assertTrue(part.isOver(19.9, 20.1, 100.0))
        assertFalse(part.isOver(15.0, 15.25, 100.0))
        assertFalse(part.isOver(15.0, 60.0, 100.0))
        assertFalse(part.isOver(60.0, 60.25, 100.0))
        assertFalse(part.copy(loops = false).isOver(19.9, 20.1, 100.0))
        // At the end of the video there is nothing after the part.
        assertTrue(part.isOver(19.5, 19.7, 20.0))
    }

    @Test
    fun `the phone's equalizer offers sounds and sliders`() = runComposeUiTest {
        var bands by mutableStateOf(SoundPreset.FLAT.bands)
        setContent { AppTheme(Settings()) { EqualizerPanel(bands, { bands = it }) } }
        onNodeWithText("Voice").performClick()
        waitForIdle()
        assertEquals(SoundPreset.VOICE.bands, bands)
        onNodeWithContentDescription("60 Hz").assertDoesNotExist()
        onNodeWithText("Custom").performClick()
        onNodeWithContentDescription("60 Hz").performTouchInput { down(center); moveTo(centerRight); up() }
        waitForIdle()
        assertEquals(listOf(12) + SoundPreset.VOICE.bands.drop(1), bands)
        onNodeWithText("+12 dB").assertExists()
        onNodeWithText("Flat").performClick()
        waitForIdle()
        assertEquals(SoundPreset.FLAT.bands, bands)
    }

    @Test
    fun `a clip has a choice only when the video has more pictures than usual, and its size is known`() {
        assertEquals(listOf(listOf(60, 30), listOf(50, 25), listOf(30), listOf(24), listOf(0)), listOf(60, 50, 30, 24, 0).map(::clipSpeeds))
        // A real clip of 15 seconds in 720p with 60 pictures took 19.4 MB.
        assertEquals(19.4, clipSize(720, 60, 15.0) / 1e6, 1.0)
        assertTrue(clipSize(0, 0, 60.0) < 1_100_000)
    }

    @Test
    fun `the phone's clip panel moves both ends, saves once and closes`() = runComposeUiTest {
        var section by mutableStateOf(Section(5.0, 20.0))
        var progress by mutableStateOf<Float?>(null)
        var saves = 0
        var closed = false
        var fps by mutableStateOf(60)
        setContent { AppTheme(Settings()) { ClipPanel(section, 60.0, { 30.0 }, progress, 720, 60, fps, { fps = it }, { section = it }, { saves++; progress = 0.42f }, { closed = true }) } }
        onNodeWithText("0:15 long").assertExists()
        onNodeWithContentDescription("End half a second later").performClick()
        onNodeWithContentDescription("Start half a second earlier").performClick()
        waitForIdle()
        assertEquals(Section(4.5, 20.5), section)
        onNodeWithText("60 fps, about 20 MB").assertIsSelected()
        onNodeWithText("30 fps, about 10 MB").performClick().assertIsSelected()
        assertEquals(30, fps)
        onNodeWithText("Repeat").performClick()
        waitForIdle()
        assertFalse(section.loops)
        onNodeWithText("Save clip").performClick()
        onNodeWithText("Saving 42%").assertIsNotEnabled().performClick()
        assertEquals(1, saves)
        onNodeWithContentDescription("Close clip").performClick()
        assertTrue(closed)
    }
}
