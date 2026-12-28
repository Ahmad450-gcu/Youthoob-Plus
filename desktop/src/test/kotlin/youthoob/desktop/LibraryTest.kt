package youthoob.desktop

import youthoob.shared.PictureSize
import youthoob.shared.TextSize
import youthoob.shared.MovingLights
import youthoob.core.SkipKind
import youthoob.shared.Downloads
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import youthoob.core.ChannelSummary
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.PlayableStream
import youthoob.core.SearchPage
import youthoob.core.VideoDownloader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import youthoob.core.formatSize

/** Comments, the mini player, downloads, sponsors, and notifications. */
@OptIn(ExperimentalTestApi::class)
class LibraryTest {
    private val source = FakeSource()
    private val account = FakeAccount().apply { signedIn = true }
    private val actions = FakeActions()
    private val commenting = FakeCommenting()
    private val state = appState(source, account, actions = actions, commenting = commenting)

    @Test
    fun `comments and replies are posted, and stay when YouTube refuses`() = runComposeUiTest {
        val watch = open("a")
        runOnUiThread { state.loadComments(watch) }
        setContent {
            AppTheme(state.settings.current) { Column(Modifier.verticalScroll(rememberScrollState())) { watch.comments?.let { Comments(it, state, watch) {} } } }
        }
        waitUntilShown("Add a comment...")
        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("Nice")
        assertTrue(state.typing)
        commenting.refusing = true
        onNodeWithText("Comment").performClick()
        waitUntil { onAllNodesWithText("YouTube refused", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Nice").assertExists()
        commenting.refusing = false
        onNodeWithText("Comment").performClick()
        waitUntil { watch.comments!!.comments.first().text == "Nice" }
        assertEquals(1235, watch.comments!!.total)

        onAllNodesWithText("Reply").onLast().performClick()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("Thanks")
        onAllNodesWithText("Reply").onLast().performClick()
        waitUntilShown("Thanks")
        assertEquals(listOf("comment a - Nice", "comment a c1 Thanks"), commenting.sent)
        runOnUiThread { state.back() }
    }

    @Test
    fun `writing a comment leads to the setup until a key is connected`() = runComposeUiTest {
        runOnUiThread { state.disconnectComments() }
        val watch = open("a")
        runOnUiThread { state.loadComments(watch) }
        setContent {
            AppTheme(state.settings.current) {
                if (state.screen == Screen.CommentSetup) CommentSetupScreen(state)
                else Column(Modifier.verticalScroll(rememberScrollState())) { watch.comments?.let { Comments(it, state, watch) {} } }
            }
        }
        waitUntilShown("Add a comment...")
        onNode(hasSetTextAction()).performClick()
        onNodeWithText("Set up commenting").performClick()
        waitUntilShown("Create a project")
        val key = java.io.File(tempDir(), "key.json").apply { writeText("{}") }
        runOnUiThread { state.useCommentKey(key) }
        onNodeWithText("Connect with Google").performScrollTo().performClick()
        waitUntil { state.commentsReady }
        onNodeWithText("Ready. You comment as My channel.").assertExists()
        assertTrue(commenting.sent.isEmpty())
        runOnUiThread { state.closePlayer() }
    }

    @Test
    fun `a video goes on in the corner until it is closed`() = runComposeUiTest {
        val watch = open("a")
        runOnUiThread { state.minimize() }
        assertIs<Screen.FeedPage>(state.screen)
        assertTrue(state.isMini)
        val player = player()
        setContent { AppTheme(state.settings.current) { state.playing?.takeIf { state.isMini }?.let { MiniPlayer(it, state, player) } } }
        waitUntil { watch.stream != null }
        onNodeWithContentDescription("Open the video").performClick()
        assertEquals(watch, state.screen)
        assertFalse(state.isMini)
        runOnUiThread { state.back() }
        waitForIdle()
        onNodeWithContentDescription("Close the player").performClick()
        assertNull(state.playing)
    }

    @Test
    fun `the mini player goes where it is dragged and a drag is no click`() = runComposeUiTest {
        val watch = open("a")
        runOnUiThread { state.minimize() }
        val player = player()
        setContent { AppTheme(state.settings.current) { state.playing?.takeIf { state.isMini }?.let { MiniPlayer(it, state, player) } } }
        waitUntil { watch.stream != null }
        val start = assertNotNull(player.place)
        onNodeWithContentDescription("Open the video").performMouseInput {
            moveTo(center)
            press()
            moveBy(Offset(-60f, -40f))
            moveBy(Offset(-60f, -40f))
        }
        waitUntil { player.place!!.x < start.x && player.place!!.y < start.y }
        assertTrue(player.miniHeld)
        onNodeWithContentDescription("Open the video").performMouseInput {
            moveBy(Offset(-5_000f, -5_000f))
            release()
        }
        waitForIdle()
        assertTrue(state.isMini && !player.miniHeld)
        // It stays inside the window.
        assertEquals(MiniSpot(0f, 0f), state.miniSpot)
        assertEquals(16.dp, player.place!!.x)
        runOnUiThread { state.closePlayer() }
    }

    @Test
    fun `a saved video plays from its file and can be deleted`() = runComposeUiTest {
        val dir = tempDir()
        val file = File(dir, "a.mp4").apply { writeText("film") }
        val index = File(dir, "downloads.json")
        index.writeText("""{"downloads":[{"video":{"id":"a","title":"Saved film","channel":"C","seconds":60},"quality":720,"file":"${file.absolutePath.replace("\\", "\\\\")}"},
            {"video":{"id":"b","title":"Moved away"},"quality":720,"file":"C:/gone.mp4"}]}""")
        val downloads = Downloads(index, dir, VideoDownloader(source))
        val state = appState(source, account, downloads = downloads)
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        waitUntil { watch.page.description.isNotEmpty() }
        assertEquals(file.absolutePath, assertIs<PlayableStream.Direct>(watch.stream).videoUrl)
        assertEquals("Saved film", watch.stream!!.details.title)
        setContent { AppTheme(state.settings.current) { DownloadsScreen(state) } }
        assertEquals(1, onAllNodesWithText("Saved film").fetchSemanticsNodes().size)
        onNodeWithContentDescription("Delete").performClick()
        assertTrue(file.exists())
        onNodeWithText("Delete file").performClick()
        waitUntil { !file.exists() }
        assertTrue(Downloads(index, dir, VideoDownloader(source)).items.isEmpty())
    }

    @Test
    fun `saved videos can be put in playlists and play in order`() = runComposeUiTest {
        val dir = tempDir()
        val index = File(dir, "downloads.json")
        fun film(id: String) = File(dir, "$id.mp4").apply { writeText("film") }.absolutePath.replace("\\", "\\\\")
        index.writeText("""{"downloads":[${listOf("a", "b", "c").joinToString { """{"video":{"id":"$it","title":"Film $it","channel":"C","seconds":60},"quality":720,"file":"${film(it)}"}""" }}]}""")
        val downloads = Downloads(index, dir, VideoDownloader(source))
        val state = appState(source, account, downloads = downloads)
        runOnUiThread { state.openDownloads() }
        setContent { AppTheme(state.settings.current) { if (state.screen == Screen.DownloadsPage) DownloadsScreen(state) } }
        onAllNodesWithContentDescription("Add to playlist")[2].performClick()
        onNodeWithText("Name").performTextInput("Trip")
        onNodeWithText("Create").performClick()
        val trip = downloads.playlists.single()
        assertEquals("Trip", trip.name)
        runOnUiThread { downloads.setInPlaylist(trip, "a", true) }
        assertEquals(listOf("c", "a"), downloads.videosOf(trip).map { it.video.id })
        runOnUiThread { downloads.move(trip, "a", later = false) }

        // Everything is still there after a restart.
        val again = Downloads(index, dir, VideoDownloader(source))
        assertEquals(listOf("a", "c"), again.videosOf(again.playlists.single()).map { it.video.id })

        onNodeWithText("Trip").performClick()
        assertEquals(0, onAllNodesWithText("Film b").fetchSemanticsNodes().size)
        onNodeWithText("Play all").performClick()
        val watch = assertIs<Screen.Watch>(state.screen)
        assertEquals("a", watch.videoId)
        assertEquals("Trip", watch.queueTitle)
        assertEquals("c", state.nextAfter(watch)?.id)
        // Deleting a video takes it out of its playlists. Deleting a playlist keeps the videos.
        runOnUiThread { downloads.remove(downloads.of("a")!!); downloads.delete(trip) }
        assertEquals(listOf("b", "c"), downloads.items.map { it.video.id })
        assertTrue(File(dir, "c.mp4").exists())
    }

    @Test
    fun `a failed download explains why, and names are safe for Windows`() = runComposeUiTest {
        val watch = open("a")
        waitUntil { watch.stream != null }
        runOnUiThread { state.download(watch, 720) }
        waitUntil { state.downloads.of("a")?.error != null }
        assertNull(state.downloads.saved("a"))
        runOnUiThread { state.downloads.remove(state.downloads.of("a")!!) }
        assertNull(state.downloads.of("a"))
        assertEquals("What Part 1 2", Downloads.fileName("What?: Part 1/2..."))
        assertEquals(listOf("0.6 MB", "84 MB", "1.5 GB"), listOf(631_304L, 84_000_000, 1_500_000_000).map(::formatSize))
        assertEquals("Video", Downloads.fileName("???"))
    }

    @Test
    fun `only recent videos of followed channels are news`() {
        val file = File(tempDir(), "uploads.json")
        val uploads = Uploads(file)
        fun video(id: String, published: String) = summary(id).copy(published = published)
        assertTrue(uploads.add(listOf(video("1", "2 hours ago"), video("2", "3 days ago"))).isEmpty())
        assertEquals(listOf("1"), uploads.items.map { it.id })
        assertEquals(0, uploads.unread)
        val new = uploads.add(listOf(video("3", "5 minutes ago"), video("1", "3 hours ago"), video("4", "2 years ago"), video("5", "11 days ago")))
        assertEquals(listOf("3"), new.map { it.id })
        assertTrue(uploads.add(listOf(video("3", "6 minutes ago"))).isEmpty())
        val again = Uploads(file)
        assertEquals(1, again.unread)
        assertEquals(listOf("3", "1"), again.items.map { it.id })
        again.markRead()
        assertEquals(0, Uploads(file).unread)
    }

    @Test
    fun `followed channels are in the side menu and new videos under the bell`() = runComposeUiTest {
        var videos = listOf(summary("old").copy(published = "1 hour ago"))
        val feeds = object : FeedSource {
            override fun load(feed: Feed) = SearchPage(videos, next = null)
            override fun subscribedChannels() = listOf(ChannelSummary("UCx", "Cricket channel"))
        }
        val state = appState(source, account, feeds)
        setContent {
            AppTheme(state.settings.current) {
                Row {
                    SideMenu(state, wide = true)
                    NotificationBell(state)
                }
            }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                state.checkSubscriptions()
                videos = listOf(summary("new").copy(published = "2 minutes ago")) + videos
                state.checkSubscriptions()
            }
        }
        waitUntilShown("Cricket channel")
        waitUntil { state.uploads.unread == 1 }
        onNodeWithContentDescription("Notifications", useUnmergedTree = true).performClick()
        waitUntilShown("Title new")
        assertEquals(0, state.uploads.unread)
        onNodeWithText("Title new").performClick()
        assertEquals("new", assertIs<Screen.Watch>(state.screen).videoId)
        onNodeWithText("Cricket channel").performClick()
        assertEquals("UCx", assertIs<Screen.ChannelPage>(state.screen).channelId)
    }

    @Test
    fun `sponsor times are used only when switched on`() = runComposeUiTest {
        val watch = open("a")
        val player = player()
        setContent { AppTheme(state.settings.current) { PlaybackSession(watch, state, player) } }
        fun kinds() = player.skips.map { it.kind }.toSet()
        waitUntil { kinds() == setOf(SkipKind.SPONSOR, SkipKind.INTRO) }
        runOnUiThread { state.settings.update { it.copy(skipSponsors = false) } }
        waitUntil { kinds() == setOf(SkipKind.INTRO) }
        runOnUiThread { state.settings.update { it.copy(skipIntros = false) } }
        waitUntil { player.skips.isEmpty() }
    }

    @Test
    fun `every new setting is saved`() {
        val file = File(tempDir(), "settings.properties")
        val changed = Settings(miniPlayer = false, skipSponsors = false, notifyUploads = false, keepRunning = true, skipIntros = false, skipReminders = false, honestTitles = true,
            layout = LayoutChoice.PAPER, colors = mapOf(LayoutChoice.GLASS to 0x3EA6FF, LayoutChoice.AURORA to 0x0000FF), movingLights = MovingLights.STILL, textSize = TextSize.LARGER, pictureSize = PictureSize.SMALL)
        SettingsStore(file).update { changed }
        assertEquals(changed, SettingsStore(file).current)
    }

    private fun player() = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })

    private fun ComposeUiTest.open(id: String): Screen.Watch {
        runOnUiThread { state.openVideo(id, null) }
        return assertNotNull(state.screen as? Screen.Watch)
    }

    private fun ComposeUiTest.waitUntilShown(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
}
