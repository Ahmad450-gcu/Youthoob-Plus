package youthoob.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import youthoob.core.Channel
import youthoob.core.ChannelAbout
import youthoob.core.ChannelLink
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Filter
import youthoob.core.FilterGroup
import youthoob.core.PlaylistSummary
import youthoob.core.Post
import youthoob.core.SearchPage
import youthoob.core.Shelf
import youthoob.core.Trailer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import youthoob.core.formatSubscribers

/** The pages that mix videos with other things, as on youtube.com. */
@OptIn(ExperimentalTestApi::class)
class LikeYouTubeTest {
    private val source = FakeSource()
    private val state = appState(source, FakeAccount())

    private fun ComposeUiTest.waitUntilShown(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.show() = setContent {
        AppTheme(state.settings.current) {
            Box(Modifier.requiredSize(1000.dp, 700.dp)) {
                when (val screen = state.screen) {
                    is Screen.ChannelPage -> ChannelScreen(screen, state)
                    is Screen.VideoList -> key(screen) { VideoListScreen(screen, state) }
                    else -> Unit
                }
            }
        }
    }

    private val searches = mutableListOf<String>()
    private val channel = Channel(
        ChannelSummary("UCfake", "Singer", subscribers = 34_250, description = "Hello there", handle = "@singer", mark = ChannelMark.ARTIST), bannerUrl = null, verified = true,
        tabs = mapOf(
            ChannelTab.HOME to {
                SearchPage(emptyList(), next = null, entries = listOf(
                    Trailer(summary("trailer"), "Watch this first"),
                    Shelf("Together", listOf(summary("t1"), summary("t2")), canPlayAll = true),
                    Shelf("Albums", listOf(PlaylistSummary("OLAK1", "First album", "Singer  Album", 9, isAlbum = true)), tab = ChannelTab.RELEASES),
                ))
            },
            ChannelTab.VIDEOS to { SearchPage((1..30).map { summary("v$it") }, next = null) },
            ChannelTab.RELEASES to { SearchPage(emptyList(), next = null, playlists = listOf(PlaylistSummary("OLAK2", "Second album", isAlbum = true, videoCount = 1))) },
            ChannelTab.POSTS to { SearchPage(emptyList(), next = null, entries = listOf(Post("p1", ChannelSummary("UCfake", "Singer"), "2 days ago", "New song on Friday", choices = listOf("Yes", "No"), likes = "63K"))) },
        ),
        videoCount = 331, link = ChannelLink("", "ffm.bio/x", "https://ffm.bio/x"), moreLinks = "and 6 more links",
        about = { ChannelAbout("All about it", listOf(ChannelLink("Mine", "x.com/me", "https://x.com/me")), null, "Lebanon", "Joined May 14, 2024", null, null, null) },
        search = { searches += it; SearchPage(emptyList(), next = null, entries = listOf(summary("found"))) },
    )

    @Test
    fun `a channel opens on its Home, and the titles of rows open their tabs`() = runComposeUiTest {
        source.channelPage = channel
        runOnUiThread { state.openChannel("UCfake") }
        show()
        waitUntilShown("Title t1")
        listOf("34.2K", "331", "@singer", "ffm.bio/x", "Title trailer").forEach { waitUntilShown(it) }
        runOnUiThread { (state.screen as Screen.ChannelPage).list!!.scroll.requestScrollToItem(4) }
        waitUntilShown("Albums")
        onNodeWithText("Albums").performClick()
        waitUntilShown("Second album")
        waitUntilShown("1 song")
        onNodeWithText("Posts").performClick()
        waitUntilShown("63K")
        waitUntilShown("Yes")
    }

    @Test
    fun `Play all plays a row in order`() = runComposeUiTest {
        source.channelPage = channel
        runOnUiThread { state.openChannel("UCfake") }
        show()
        waitUntilShown("Play all")
        onNodeWithText("Play all").performClick()
        val watch = assertIs<Screen.Watch>(state.screen)
        assertEquals(listOf("t1", "t2"), watch.queue.map { it.id })
        assertEquals("Together", watch.queueTitle)
    }

    @Test
    fun `the tabs stay in sight, and another tab starts right below them`() = runComposeUiTest {
        source.channelPage = channel
        runOnUiThread { state.openChannel("UCfake") }
        show()
        waitUntilShown("Videos")
        onNodeWithText("Videos").performClick()
        waitUntilShown("Title v1")
        val page = state.screen as Screen.ChannelPage
        runOnUiThread { page.list!!.scroll.requestScrollToItem(12) }
        waitForIdle()
        onNodeWithText("Releases").performClick()
        waitUntilShown("Second album")
        waitForIdle()
        assertEquals(ChannelTab.RELEASES, page.tab)
    }

    @Test
    fun `searches in a channel, and a tab leaves the search`() = runComposeUiTest {
        source.channelPage = channel
        runOnUiThread { state.openChannel("UCfake") }
        show()
        waitUntilShown("Title t1")
        onNodeWithContentDescription("Search in this channel").performClick()
        onNode(hasSetTextAction()).performTextInput("medusa")
        onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }
        waitUntilShown("Title found")
        assertEquals(listOf("medusa"), searches)
        onNodeWithText("Videos").performClick()
        waitUntilShown("Title v1")
        onAllNodesWithText("Title found").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun `more about a channel`() = runComposeUiTest {
        source.channelPage = channel
        runOnUiThread { state.openChannel("UCfake") }
        show()
        waitUntilShown(" and 6 more links")
        onNodeWithText(" and 6 more links").performClick()
        listOf("All about it", "x.com/me", "Lebanon", "Joined May 14, 2024").forEach { waitUntilShown(it) }
    }

    @Test
    fun `search results keep YouTube's order and take its filters`() = runComposeUiTest {
        source.mixedResults = SearchPage(
            emptyList(), next = null, entries = listOf(summary("first"), ChannelSummary("UCc", "Someone", subscribers = 17_900_000, handle = "@some"), summary("second")),
            filters = listOf(FilterGroup("Duration", listOf(Filter("Under 3 minutes", "F1", false), Filter("Over 20 minutes", null, false)))),
        )
        runOnUiThread { state.submit("x") }
        show()
        waitUntilShown("@some • 17.9M subscribers")
        val tops = listOf("Title first", "Someone", "Title second").map { onAllNodesWithText(it).onFirst().fetchSemanticsNode().positionInRoot.y }
        assertEquals(tops.sorted(), tops)
        onNodeWithText("Filters").performClick()
        waitUntilShown("DURATION")
        onNodeWithText("Under 3 minutes").performClick()
        waitUntilShown("Title filtered")
        assertEquals(listOf("F1"), source.filtersUsed)
    }

    @Test
    fun `links to playlists and hashtags open in the app`() = runComposeUiTest {
        runOnUiThread { state.submit("https://www.youtube.com/playlist?list=PLabc") }
        assertEquals("PLabc", assertIs<Screen.PlaylistPage>(state.screen).opened.id)
        runOnUiThread { state.openLink("#music") }
        assertEquals("#music", assertIs<Screen.Results>(state.screen).query)
    }

    @Test
    fun `subscribers have three digits`() =
        assertEquals(listOf("999", "1.5K", "34.2K", "4.57M", "17.9M", "533M"), listOf(999L, 1_500, 34_250, 4_570_000, 17_900_000, 533_000_000).map(::formatSubscribers))
}
