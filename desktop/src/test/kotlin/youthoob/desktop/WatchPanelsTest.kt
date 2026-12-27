package youthoob.desktop

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import youthoob.core.VideoPage
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WatchPanelsTest {
    private val source = FakeSource()
    private val state = appState(source, FakeAccount().apply { signedIn = true })

    private fun ComposeUiTest.waitUntilShown(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.open(): Screen.Watch {
        runOnUiThread { state.openVideo("a", summary("a")) }
        val watch = state.screen as Screen.Watch
        waitUntil(timeoutMillis = 5_000) { watch.stream != null }
        return watch
    }

    @Test
    fun `the buttons beside a video open one panel at a time, and close it again`() = runComposeUiTest {
        val watch = open()
        setContent { AppTheme(state.settings.current) { Row { PanelButtons(watch, state, Modifier) } } }
        onNodeWithText("Description").performClick()
        assertEquals(SidePanel.DESCRIPTION, watch.panel)
        onNodeWithText("Comments").performClick()
        assertEquals(SidePanel.COMMENTS, watch.panel)
        onNodeWithText("Comments").performClick()
        assertNull(watch.panel)
        onNodeWithText("Description").performClick()
        onNodeWithText("More videos").performClick()
        assertNull(watch.panel)
        runOnUiThread { state.closePlayer() }
    }

    @Test
    fun `the comments load in their panel, down to the last page`() = runComposeUiTest {
        val watch = open()
        runOnUiThread { state.showPanel(watch, SidePanel.COMMENTS) }
        setContent { AppTheme(state.settings.current) { CommentsPanel(watch, state, Modifier.width(337.dp).height(500.dp)) {} } }
        waitUntilShown("Second page")
        waitUntilShown("1.2K")
        waitUntilShown("Add a comment...")
        onNodeWithContentDescription("Close").performClick()
        assertNull(watch.panel)
        runOnUiThread { state.closePlayer() }
    }

    @Test
    fun `the description has a panel with its numbers, and long ones open`() = runComposeUiTest {
        val watch = open()
        waitUntil(timeoutMillis = 5_000) { watch.page != VideoPage() }
        val long = (1..40).joinToString("\n") { "Line $it" }
        runOnUiThread { watch.page = VideoPage(description = long, viewCount = 4_480_719, likes = 96_184, published = "2024-12-25T12:00:00Z") }
        setContent { AppTheme(state.settings.current) { DescriptionPanel(watch, state, Modifier.width(337.dp).height(500.dp)) {} } }
        for (text in listOf("96K", "4.4M", "2024", "Dec 25")) waitUntilShown(text)
        waitUntilShown("...more")
        onNodeWithText("...more").performScrollTo().performClick()
        waitUntilShown("Show less")
        runOnUiThread { state.closePlayer() }
    }

    @Test
    fun `videos of the last week are new`() {
        val now = OffsetDateTime.now()
        for (new in listOf("22 hours ago", "1 hour ago", "6 days ago", now.minusMinutes(5).toString())) assertTrue(isNew(new), new)
        for (old in listOf("1 week ago", "9 days ago", "2 months ago", now.minusDays(20).toString(), null)) assertFalse(isNew(old), old)
    }

    @Test
    fun `the player is as large as on youtube`() {
        // Measured there in a window of 1280 x 680, and in one of 1920 x 950.
        assertEquals(818.dp to 460.dp, videoSize(820.dp, 486.dp, step = 2))
        assertEquals(1344.dp to 756.dp, videoSize(1460.dp, 756.dp, step = 2))
    }

    @Test
    fun `the You page shows the owner, and the library in parts`() = runComposeUiTest {
        runOnUiThread { state.openYou() }
        val page = state.screen as Screen.You
        setContent {
            AppTheme(state.settings.current) {
                androidx.compose.runtime.LaunchedEffect(Unit) { state.loadOwner() }
                if (state.screen === page) YouScreen(page, state)
            }
        }
        waitUntilShown("Some name")
        waitUntilShown("Own list")
        onNodeWithText("Liked videos").assertExists()
        // The heading of the side menu is not on this page, so this is the button.
        onNodeWithText("Playlists").performScrollTo().performClick()
        waitUntil { onAllNodesWithText("Liked videos").fetchSemanticsNodes().isEmpty() }
        onNodeWithText("Own list").assertExists()
        onNodeWithText("Downloaded").performClick()
        waitUntilShown("Videos you download will show up here.")
        onNodeWithText("View channel").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { (state.screen as? Screen.ChannelPage)?.channelId == "UCfake" }
    }
}
