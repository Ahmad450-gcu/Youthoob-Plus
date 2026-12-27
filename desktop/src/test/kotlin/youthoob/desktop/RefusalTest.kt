package youthoob.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** What happens when YouTube does not give the ad-free player its videos. */
@OptIn(ExperimentalTestApi::class)
class RefusalTest {
    private val source = FakeSource()
    private val state = appState(source).apply { hasOfficialPlayer = true }

    private fun open(id: String): Screen.Watch {
        state.openVideo(id, summary(id))
        return assertIs<Screen.Watch>(state.screen)
    }

    @Test
    fun `YouTube's own player takes over and the user can go back`() = runComposeUiTest {
        source.failing = true
        source.isRefused = true
        val watch = runOnUiThread { open("a") }
        waitUntil { watch.official }
        assertTrue(watch.refused)
        assertNull(watch.error)
        waitUntil { watch.page.related.isNotEmpty() }
        setContent { AppTheme(state.settings.current) { OfficialNotice(watch, state) } }
        onNodeWithText("It may show ads.", substring = true).assertExists()
        source.failing = false
        onNodeWithText("Try without ads").performClick()
        waitUntil { watch.stream != null }
        assertFalse(watch.official)
        assertFalse(source.isRefused)
    }

    @Test
    fun `links that stop working are renewed once before YouTube's own player is used`() = runComposeUiTest {
        val watch = runOnUiThread { open("a") }
        waitUntil { watch.stream != null }
        runOnUiThread { state.playbackFailed("stopped", linksFailed = true) }
        waitUntil { source.loads.size == 2 && watch.stream != null }
        assertFalse(watch.official)
        runOnUiThread { state.playbackFailed("stopped", linksFailed = true) }
        assertTrue(watch.official)
        // When that fails too, the reason shows.
        runOnUiThread { state.playbackFailed("Only on youtube.com", linksFailed = false) }
        assertFalse(watch.official)
        assertEquals("Only on youtube.com", watch.error)
    }

    @Test
    fun `the title comes from YouTube's own player when only a link was given`() = runComposeUiTest {
        source.failing = true
        runOnUiThread { state.submit("https://youtube.com/watch?v=xyz") }
        val watch = assertIs<Screen.Watch>(state.screen)
        waitUntil { watch.official }
        runOnUiThread { state.nameOfficial(watch, "xyz", "The title", "The channel") }
        assertEquals("The title", watch.summary?.title)
        waitUntil { watch.page.related.isNotEmpty() }
    }

    @Test
    fun `pointing at many videos does not load them all`() = runComposeUiTest {
        runOnUiThread { runBlocking { for (i in 1..25) launch { state.prepareAhead("v$i") } } }
        waitUntil { synchronized(source.loads) { source.loads.size } == 20 }
        source.isRefused = true
        runOnUiThread { runBlocking { state.prepareAhead("other") } }
        assertFalse("other" in source.loads)
    }

    @Test
    fun `another quality uses the links that are already there`() = runComposeUiTest {
        val watch = runOnUiThread { open("a") }
        waitUntil { watch.stream != null }
        runOnUiThread { state.changeQuality(watch, 720) }
        waitUntil { watch.stream?.quality == 720 }
        val again = runOnUiThread { state.back(); open("a") }
        waitUntil { again.stream != null }
        assertEquals(720, again.stream?.quality)
        assertEquals(listOf("a"), source.loads)
    }
}
