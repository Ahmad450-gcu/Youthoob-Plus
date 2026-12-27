package youthoob.desktop

import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.HomeTopic
import youthoob.core.SearchPage

@OptIn(ExperimentalTestApi::class)
class HomeTest {
    @Test
    fun `thumbnails load in full size`() {
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", sharpPicture("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg?sqp=x&rs=y"))
        assertNull(sharpPicture("file:/C:/a.jpg"))
    }

    @Test
    fun `shrinking a picture blends its pixels instead of dropping some`() {
        // Thin black and white stripes must become grey.
        val stripes = Bitmap().apply {
            allocN32Pixels(1280, 720)
            for (x in 0 until 1280) erase(if (x % 2 == 0) -1 else 0xFF000000.toInt(), IRect.makeXYWH(x, 0, 1, 720))
        }
        val small = scaled(Image.makeFromBitmap(stripes), 566, 318)
        assertEquals(566 to 318, small.width to small.height)
        assertTrue((10 until 550).all { (small.getColor(it, 100) and 0xFF) in 118..138 })
    }

    @Test
    fun `cards show the tick that the feed left out`() = runComposeUiTest {
        val state = appState(FakeSource())
        setContent { AppTheme(Settings()) { VideoCard(summary("a"), state) } }
        waitUntil(timeoutMillis = 10_000) { state.complete(summary("a")).verified }
        onNodeWithContentDescription("Verified").assertIsDisplayed()
    }

    @Test
    fun `the user's own topics are buttons above Home`() = runComposeUiTest {
        val account = FakeAccount().apply { signedIn = true }
        val feeds = object : FeedSource {
            override fun load(feed: Feed) = SearchPage(listOf(summary("home")), next = null)
            override fun homeTopics() = listOf(HomeTopic("Sitcoms") { SearchPage(listOf(summary("sitcom")), next = null) }, HomeTopic("Music") { SearchPage(emptyList(), next = null) })
        }
        val state = appState(FakeSource(), account, feeds)
        setContent { AppTheme(Settings()) { Column { VideoListScreen(state.screen as Screen.VideoList, state) } } }
        waitUntil { state.topics.size == 2 }
        onNodeWithText("Sitcoms").performClick()
        assertEquals("Sitcoms", assertIs<Screen.TopicPage>(state.screen).topic.title)
        waitUntil { (state.screen as Screen.VideoList).videos.singleOrNull()?.id == "sitcom" }
        onNodeWithText("All").performClick()
        assertEquals(Feed.HOME, assertIs<Screen.FeedPage>(state.screen).feed)
    }

    @Test
    fun `leaving the search closes it`() = runComposeUiTest {
        val state = appState(FakeSource())
        setContent { AppTheme(Settings()) { TopBar(state, onMenu = null, onTyping = { state.typing = it }) } }
        runOnUiThread { state.leaveSearch() }
        assertEquals(0, state.searchLeft)
        onNodeWithText("Search").performClick()
        waitUntil { state.searching }
        runOnUiThread { state.leaveSearch() }
        waitUntil { !state.searching }
    }

    @Test
    fun `the search box shows what the open results are for`() = runComposeUiTest {
        val state = appState(FakeSource())
        setContent { AppTheme(Settings()) { TopBar(state, onMenu = null, onTyping = { state.typing = it }) } }
        runOnUiThread { state.openLink("#music") }
        waitUntil { onAllNodesWithText("#music").fetchSemanticsNodes().isNotEmpty() }
        runOnUiThread { state.back() }
        waitUntil { onAllNodesWithText("#music").fetchSemanticsNodes().isEmpty() }
    }
}
