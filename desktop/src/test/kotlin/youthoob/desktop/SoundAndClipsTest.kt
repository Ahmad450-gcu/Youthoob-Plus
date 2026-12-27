package youthoob.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import java.awt.event.KeyEvent
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import youthoob.shared.Section
import youthoob.shared.SoundPreset

@OptIn(ExperimentalTestApi::class)
class SoundAndClipsTest {
    @Test
    fun `plain sound has no filters, and changes are limited so that they do not crackle`() {
        assertEquals("", Sound().filters(live = false))
        assertEquals("lavfi=[volume=6.0dB,alimiter=limit=0.95:level=false]", Sound(boost = 200).filters(live = false))
        val all = Sound(boost = 150, bands = listOf(5, 0, 0, 0, -3), skipSilence = true)
        assertEquals(
            "@silence:lavfi=[silencedetect=n=-32dB:d=0.4],lavfi=[equalizer=f=60:t=o:w=1.8:g=5,equalizer=f=14000:t=o:w=1.8:g=-3,volume=3.5dB,alimiter=limit=0.95:level=false]",
            all.filters(live = false),
        )
        assertFalse("silence" in all.filters(live = true))
    }

    @Test
    fun `sound and glow are remembered, and the glow is off at first`() {
        val file = File(tempDir(), "s.properties")
        val store = SettingsStore(file)
        assertFalse(store.current.glow)
        val sound = Sound(300, listOf(1, -2, 3, -4, 5), skipSilence = true)
        store.update { it.copy(sound = sound, glow = true) }
        assertEquals(sound, SettingsStore(file).current.sound)
        assertTrue(SettingsStore(file).current.glow)
        file.writeText("boost=9000\nequalizer=1,2\n")
        assertEquals(Sound(boost = 300), SettingsStore(file).current.sound)
    }

    @Test
    fun `a part keeps a sensible length whichever end moves`() {
        assertEquals(Section(10.0, 25.0), Section.around(10.0, 100.0))
        assertEquals(Section(99.0, 100.0), Section.around(100.0, 100.0))
        assertEquals(Section(20.0, 25.0), Section(10.0, 25.0).startingAt(20.0, 100.0))
        assertEquals(Section(40.0, 55.0), Section(10.0, 25.0).startingAt(40.0, 100.0))
        assertEquals(Section(0.0, 5.0), Section(10.0, 25.0).endingAt(5.0, 100.0))
        assertEquals(Section(10.0, 100.0), Section(10.0, 25.0).endingAt(500.0, 100.0))
    }

    @Test
    fun `the audio tools change the sound`() = runComposeUiTest {
        val store = SettingsStore(File(tempDir(), "s.properties"))
        setContent { AppTheme(store.current) { SoundTools(store, live = false, saved = 65.0) } }
        onNodeWithText("200%").performClick()
        onNodeWithText("Bass").performClick()
        onNodeWithText("Skip silence").performClick()
        waitForIdle()
        assertEquals(Sound(200, SoundPreset.BASS.bands, skipSilence = true), store.current.sound)
        onNodeWithText("Saved 1:05 in this video").assertExists()
    }

    private fun ComposeUiTest.open(state: AppState): Screen.Watch {
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        waitUntil(timeoutMillis = 5_000) { watch.stream != null }
        return watch
    }

    @Test
    fun `a part is chosen and saved as a clip`() = runComposeUiTest {
        var failing = false
        val saved = mutableListOf<Pair<Section, File>>()
        val state = appState(FakeSource(), saveClip = { _, section, file -> if (failing) throw IOException("no") else saved += section to file })
        val watch = open(state)
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })
        runOnUiThread { state.toggleSection(watch, 5.0, 60.0) }
        assertEquals(Section(5.0, 20.0), watch.section)
        setContent { AppTheme(state.settings.current) { SectionBar(watch, state, player) } }
        onNodeWithText("Repeat").performClick()
        onNodeWithText("Save clip").performClick()
        waitUntil(timeoutMillis = 5_000) { state.message?.file != null }
        assertEquals(Section(5.0, 20.0, loops = false), saved.single().first)
        assertEquals("Title a 0-05.mp4", saved.single().second.name)
        failing = true
        waitUntil(timeoutMillis = 5_000) { !watch.savingClip }
        runOnUiThread { state.saveClip(watch) }
        waitUntil(timeoutMillis = 5_000) { state.toast == "The clip could not be saved" }
        runOnUiThread {
            watch.section = Section(0.0, 400.0)
            state.saveClip(watch)
        }
        assertFalse(watch.savingClip)
        onNodeWithContentDescription("Stop repeating").performClick()
        waitForIdle()
        assertNull(watch.section)
    }

    @Test
    fun `R starts and ends a part`() = runComposeUiTest {
        val state = appState(FakeSource())
        val watch = open(state)
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })
        val key = { code: Int -> KeyEvent(player.canvas, KeyEvent.KEY_PRESSED, 0, 0, code, KeyEvent.CHAR_UNDEFINED) }
        runOnUiThread {
            player.play(watch.stream!!, 0.0)
            handleKey(key(KeyEvent.VK_R), state, player, fullscreen = false)
        }
        assertNotNull(watch.section)
        runOnUiThread { handleKey(key(KeyEvent.VK_R), state, player, fullscreen = false) }
        assertNull(watch.section)
    }

    @Test
    fun `the ends of a part can be dragged on the timeline`() = runComposeUiTest {
        var section by mutableStateOf(Section(20.0, 60.0))
        val jumps = mutableListOf<Double>()
        setContent {
            AppTheme(Settings()) { Box(Modifier.width(500.dp)) { Timeline(0.0, 100.0, 0.0, emptyList(), emptyList(), null, {}, { jumps += it }, section) { section = it } } }
        }
        onNodeWithContentDescription("Timeline").performMouseInput {
            moveTo(androidx.compose.ui.geometry.Offset(width * 0.6f, height / 2f)); press()
            moveTo(androidx.compose.ui.geometry.Offset(width * 0.8f, height / 2f)); release()
        }
        waitForIdle()
        assertEquals(80.0, section.to, 0.5)
        assertEquals(20.0, section.from)
        assertTrue(jumps.isEmpty())
        onNodeWithContentDescription("Timeline").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * 0.4f, height / 2f)); press(); release() }
        assertEquals(40.0, jumps.single(), 0.5)
    }
}
