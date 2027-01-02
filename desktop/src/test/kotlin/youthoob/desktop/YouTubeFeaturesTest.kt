package youthoob.desktop

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import youthoob.shared.LocalTitles
import youthoob.shared.TitleBook
import youthoob.shared.SleepTimer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import youthoob.core.ChannelTab
import youthoob.core.Chapter
import youthoob.core.Feed
import youthoob.core.PlaylistSummary
import youthoob.core.VideoOrder
import kotlinx.coroutines.runBlocking
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import youthoob.core.ageOf
import youthoob.core.shortAge

/** The parts that make the app work like youtube.com. */
@OptIn(ExperimentalTestApi::class)
class YouTubeFeaturesTest {
    private val source = FakeSource()
    private val account = FakeAccount().apply { signedIn = true }
    private val actions = FakeActions()
    private val commenting = FakeCommenting()
    private val state = appState(source, account, actions = actions, commenting = commenting)

    private fun ComposeUiTest.waitUntilShown(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `the player is 16 to 9 at every window size, so no black bars show beside the video`() {
        for (width in 300..2400 step 37) for (height in 240..1400 step 41) {
            val (w, h) = videoSize(width.dp, height.dp)
            assertTrue(w.value <= width && h.value <= height, "$width x $height gave $w x $h")
            assertTrue(kotlin.math.abs(w.value - h.value * 16 / 9) <= 1.4f, "$width x $height gave $w x $h")
        }
    }

    @Test
    fun `Home has three videos in a row on a laptop, and fewer only in small windows`() {
        fun columns(window: Int, menu: Int) = columnsIn((window - menu - 48).dp, 300.dp, 16.dp)
        assertEquals(3, columns(window = 1280, menu = 72))
        assertEquals(3, columns(window = 1216, menu = 72))
        assertEquals(3, columns(window = 1313, menu = 240))
        assertEquals(5, columns(window = 1920, menu = 240))
        assertEquals(2, columns(window = 900, menu = 72))
    }

    @Test
    fun `Shorts play one after another and go on with more`() = runComposeUiTest {
        runOnUiThread { state.openShorts() }
        val page = assertIs<Screen.Shorts>(state.screen)
        waitUntil { page.watch?.stream != null }
        assertEquals("s1", state.playing?.videoId)
        assertFalse(state.isMini)
        // Close to the end, so more were loaded already.
        waitUntil { page.videos.size == 3 }
        runOnUiThread { state.moveShort(1) }
        assertEquals("s2", state.playing?.videoId)
        runOnUiThread { state.moveShort(1); state.moveShort(1) }
        assertEquals("s3", state.playing?.videoId)
        assertNull(state.nextAfter(state.playing!!))
        runOnUiThread { state.back() }
        assertTrue(state.isMini) // PlaybackSession closes it, because Shorts have no mini player.
    }

    @Test
    fun `a Short can be downloaded`() = runComposeUiTest {
        runOnUiThread { state.openShorts(summary("x", isShort = true), listOf(summary("x", isShort = true))) }
        val page = assertIs<Screen.Shorts>(state.screen)
        waitUntil { page.watch?.stream != null }
        runOnUiThread { state.downloadShort(page.watch!!) }
        assertTrue(state.downloads.of("x")!!.video.isShort)
    }

    @Test
    fun `a Short from a list opens first`() = runComposeUiTest {
        runOnUiThread { state.openShorts(summary("x", isShort = true), listOf(summary("w", isShort = true), summary("x", isShort = true), summary("y", isShort = true))) }
        val page = assertIs<Screen.Shorts>(state.screen)
        // More suggestions may follow right behind these.
        waitUntil { page.videos.size >= 4 }
        assertEquals(listOf("x", "y", "s1", "s2"), page.videos.take(4).map { it.id })
        assertEquals("x", state.playing?.videoId)
    }

    @Test
    fun `the queue plays in the order it was made`() = runComposeUiTest {
        runOnUiThread { state.addToQueue(summary("a")) }
        assertTrue(state.isMini)
        runOnUiThread { state.addToQueue(summary("b")); state.addToQueue(summary("c")); state.addToQueue(summary("b")) }
        val first = state.playing!!
        assertEquals(listOf("a", "c", "b"), first.queue.map { it.id })
        runOnUiThread { state.removeFromQueue(first, summary("c")) }
        assertEquals("b", state.nextAfter(first)?.id)
        runOnUiThread { state.playNext(first) }
        assertEquals("b", state.playing?.videoId)
        assertNull(state.nextAfter(state.playing!!.apply { page = youthoob.core.VideoPage() }))
        // Suggestions go on where the user's own queue ends, but not after a playlist.
        val last = state.playing!!
        last.page = youthoob.core.VideoPage(related = listOf(summary("z")))
        assertEquals("z", state.nextAfter(last)?.id)
        last.goesOn = false
        assertNull(state.nextAfter(last))
    }

    @Test
    fun `each look keeps the color that is picked for it`() = runComposeUiTest {
        runOnUiThread { state.settings.update { it.copy(layout = LayoutChoice.AURORA) } }
        setContent { AppTheme(state.settings.current) { SettingsScreen(state) } }
        onNodeWithContentDescription("Purple").performScrollTo().performClick()
        assertEquals(mapOf(LayoutChoice.AURORA to 0xA78BFA), state.settings.current.colors)
        onNodeWithContentDescription("Mix your own color").performClick()
        onNodeWithContentDescription("Color").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1 / 3f) }
        waitForIdle()
        val mixed = state.settings.current.colors.getValue(LayoutChoice.AURORA)
        assertTrue(mixed shr 8 and 0xFF > 0xC0 && mixed shr 16 == mixed and 0xFF, "Not green: ${mixed.toString(16)}")
        runOnUiThread { state.settings.update { it.copy(layout = LayoutChoice.PAPER) } }
        onNodeWithContentDescription("Blue").performScrollTo().performClick()
        assertEquals(setOf(LayoutChoice.AURORA, LayoutChoice.PAPER), state.settings.current.colors.keys)
        onNodeWithContentDescription("The color of this look").performClick()
        assertEquals(mapOf(LayoutChoice.AURORA to mixed), state.settings.current.colors)
        assertEquals(Settings().accent, state.settings.current.accent)
    }

    @Test
    fun `blue is a color of its own in Glass, apart from plain black`() = runComposeUiTest {
        runOnUiThread { state.settings.update { it.copy(layout = LayoutChoice.GLASS) } }
        setContent { AppTheme(state.settings.current) { SettingsScreen(state) } }
        onNodeWithContentDescription("No color").performScrollTo().assertIsSelected()
        onNodeWithContentDescription("Blue").assertIsNotSelected().performClick()
        assertEquals(mapOf(LayoutChoice.GLASS to 0x3EA6FF), state.settings.current.colors)
        onNodeWithContentDescription("Blue").assertIsSelected()
        onNodeWithContentDescription("No color").performClick()
        assertEquals(emptyMap(), state.settings.current.colors)
    }

    @Test
    fun `the menu of a video saves it and hides it`() = runComposeUiTest {
        val video = summary("a").copy(dismissKey = "KEY")
        val home = state.screen as Screen.FeedPage
        home.videos += video
        setContent { AppTheme(state.settings.current) { Box(Modifier.width(300.dp)) { VideoCard(video, state) } } }
        onNodeWithContentDescription("More actions").performClick()
        onNodeWithText("Save to Watch later").performClick()
        waitUntil { state.toast == "Saved to Watch later" }
        onNodeWithContentDescription("More actions").performClick()
        onNodeWithText("Report on YouTube").assertExists()
        onNodeWithText("Not interested").performClick()
        waitUntil { "dismiss KEY" in actions.sent }
        assertTrue(home.videos.isEmpty())
        assertTrue("save a true" in actions.sent)
    }

    @Test
    fun `the next one in the queue goes before those that wait`() = runComposeUiTest {
        runOnUiThread { state.addToQueue(summary("a")); state.addToQueue(summary("b")); state.addToQueue(summary("c")); state.addToQueue(summary("d"), next = true) }
        assertEquals(listOf("a", "d", "b", "c"), state.playing!!.queue.map { it.id })
        runOnUiThread { state.addToQueue(summary("c"), next = true); state.addToQueue(summary("a"), next = true) }
        assertEquals(listOf("a", "c", "d", "b"), state.playing!!.queue.map { it.id })
    }

    @Test
    fun `a channel that is not recommended leaves Home and can come back`() = runComposeUiTest {
        // With its picture known, nobody asks for the channel of a video, so its name stays as it is here.
        fun of(id: String, channel: String, channelId: String?) = summary(id).copy(channel = channel, channelId = channelId, channelAvatarUrl = "file:/no-picture")
        val video = of("a", "Loud", "UC1").copy(hideChannelKey = "CHANNEL")
        val home = state.screen as Screen.FeedPage
        home.videos += listOf(video, of("b", "Quiet", "UC2"), of("c", "Loud", null))
        setContent { AppTheme(state.settings.current) { Box(Modifier.width(300.dp)) { VideoCard(video, state) } } }
        onNodeWithContentDescription("More actions").performClick()
        onNodeWithText("Don't recommend channel").performClick()
        waitUntil { "dismiss CHANNEL" in actions.sent }
        assertEquals(listOf("b"), home.videos.map { it.id })
        assertEquals(listOf("UC1" to "Loud"), state.hiddenChannels.all)
        runOnUiThread { state.hiddenChannels.show("UC1") }
        assertFalse(state.hiddenChannels.has(video))
    }

    @Test
    fun `Shorts of a hidden channel are skipped, also those without a name`() = runComposeUiTest {
        source.realNames += mapOf("s1" to "Quiet", "s2" to "Loud", "s3" to "Quiet")
        runOnUiThread { state.hiddenChannels.hide(summary("z").copy(channel = "Loud", channelId = "UC-Loud")); state.openShorts() }
        val page = state.screen as Screen.Shorts
        waitUntil(timeoutMillis = 5_000) { page.videos.map { it.id } == listOf("s1", "s3") }
    }

    @Test
    fun `hiding the channel of a Short goes on with the next one of another channel`() = runComposeUiTest {
        source.realNames += mapOf("x" to "Loud", "w" to "Loud", "y" to "Quiet")
        fun short(id: String) = summary(id, isShort = true).copy(channel = source.realNames.getValue(id), channelId = "UC-" + source.realNames[id])
        runOnUiThread { state.openShorts(short("x"), listOf("x", "w", "y").map(::short)) }
        val page = state.screen as Screen.Shorts
        runOnUiThread { state.hideChannel(short("x")) }
        waitUntil(timeoutMillis = 5_000) { page.videos.getOrNull(page.index)?.id == "y" }
        assertFalse(page.videos.any { it.id == "w" })
    }

    @Test
    fun `cards with a short and a long title are equally high`() = runComposeUiTest {
        setContent {
            AppTheme(state.settings.current) {
                androidx.compose.foundation.layout.Row {
                    for ((id, title) in listOf("a" to "Short", "b" to "A very long title that needs more than one line in a card of this width, and then some"))
                        Box(Modifier.width(300.dp).testTag(id)) { VideoCard(summary(id).copy(title = title), state) }
                }
            }
        }
        assertEquals(onNodeWithTag("a").fetchSemanticsNode().size, onNodeWithTag("b").fetchSemanticsNode().size)
    }

    @Test
    fun `hidden channels wait in a closed list in Settings`() = runComposeUiTest {
        runOnUiThread { state.hiddenChannels.hide(summary("z").copy(channel = "Loud", channelId = "UC1")) }
        setContent { AppTheme(state.settings.current) { SettingsScreen(state) } }
        onAllNodesWithText("Loud").assertCountEquals(0)
        onNodeWithText("Hidden channels (1)").performScrollTo().performClick()
        onNodeWithText("Loud").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the sleep timer goes off once, and not hours later`() {
        val timer = SleepTimer()
        timer.set(10, now = 0)
        assertEquals("10 min left", timer.state(now = 1_000))
        assertFalse(timer.isOver(now = 599_000))
        assertTrue(timer.isOver(now = 600_000))
        assertFalse(timer.isOver(now = 601_000))
        timer.set(10, now = 0)
        assertFalse(timer.isOver(now = 9_000_000))
        assertNull(timer.choice)
        timer.set(SleepTimer.VIDEO_END)
        assertFalse(timer.isOver())
        assertTrue(timer.endsHere())
        assertFalse(timer.endsHere())
    }

    @Test
    fun `honest titles replace only those that have one`() = runComposeUiTest {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        val book = TitleBook(scope, {}) { id -> if (id == "a") "What really happens" else null }
        setContent {
            AppTheme(state.settings.current) {
                androidx.compose.runtime.CompositionLocalProvider(LocalTitles provides book) { androidx.compose.foundation.layout.Row { for (id in listOf("a", "b")) Box(Modifier.width(300.dp)) { VideoCard(summary(id), state) } } }
            }
        }
        waitUntilShown("What really happens")
        onNodeWithText(summary("b").title).assertExists()
    }

    @Test
    fun `playlists are filled and created in the dialog`() = runComposeUiTest {
        setContent { AppTheme(state.settings.current) { Dialogs(state) } }
        runOnUiThread { state.chooseSaving("a") }
        waitUntilShown("Cooking")
        onNodeWithText("Cooking").performClick()
        waitUntil { "playlist PLown a true" in actions.sent }
        assertTrue(state.saving!!.playlists!!.last().contains)
        actions.refusing = true
        onNodeWithText("Cooking").performClick()
        waitUntil { state.toast == "YouTube refused" }
        assertTrue(state.saving!!.playlists!!.last().contains)
        actions.refusing = false
        onNodeWithText("New playlist").performClick()
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("Trips")
        onNodeWithText("Create").performClick()
        waitUntil { "create Trips true a" in commenting.sent }
    }

    @Test
    fun `creating a playlist without the setup explains what to do`() = runComposeUiTest {
        commenting.ready = false
        val state = appState(source, account, actions = actions, commenting = commenting)
        setContent { AppTheme(state.settings.current) { NewPlaylistButton(state, null) } }
        onNodeWithText("New playlist").performClick()
        onNodeWithText("Create on youtube.com").assertIsDisplayed()
        onNodeWithText("Set up").performClick()
        assertEquals(Screen.CommentSetup, state.screen)
    }

    @Test
    fun `a playlist of the user can be shuffled and shortened`() = runComposeUiTest {
        val page = Screen.PlaylistPage(PlaylistSummary("PLx", "Mine"))
        page.videos += listOf(summary("a"), summary("b"))
        runOnUiThread { state.shuffle(page) }
        assertEquals(setOf("a", "b"), state.playing!!.queue.map { it.id }.toSet())
        runOnUiThread { state.removeFromPlaylist(page, page.videos.first()) }
        waitUntil { "playlist PLx a false" in actions.sent }
        assertEquals(listOf("b"), page.videos.map { it.id })
    }

    @Test
    fun `a word is found in the video and jumped to`() = runComposeUiTest {
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        waitUntil { watch.stream != null }
        runOnUiThread { state.openTranscript(watch) }
        val jumps = mutableListOf<Double>()
        setContent { AppTheme(state.settings.current) { watch.transcript?.let { TranscriptPanel(it, watch, state, { 5.5 }, { jumps += it }, Modifier.height(400.dp)) } } }
        waitUntilShown("Good morning")
        waitUntil { state.typing }
        // The automatic subtitles tell which language is spoken.
        assertEquals("ur", watch.transcript!!.track.language)
        onNode(hasSetTextAction()).performTextInput("NIGHT")
        waitUntilShown("1 match")
        onNodeWithText("Good morning").assertDoesNotExist()
        onNodeWithText("Good night").performClick()
        onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf(30.0, 30.0), jumps)
        onNodeWithContentDescription("Close transcript").performClick()
        waitForIdle()
        assertNull(watch.transcript)
        assertFalse(state.typing)
    }

    @Test
    fun `a transcript that fails can be tried again`() = runComposeUiTest {
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        waitUntil { watch.stream != null }
        source.subtitlesFail = true
        runOnUiThread { state.openTranscript(watch) }
        waitUntil { watch.transcript?.error != null }
        source.subtitlesFail = false
        runOnUiThread { state.openTranscript(watch) }
        waitUntil { watch.transcript?.transcript != null }
    }

    @Test
    fun `dislikes are asked for once, and hidden when switched off`() = runBlocking {
        var asked = 0
        val state = appState(source, account, dislikes = { asked++; 1_234 })
        val watch = Screen.Watch("a", null)
        state.loadDislikes(watch)
        state.loadDislikes(watch)
        assertEquals(1, asked)
        assertEquals(1_234, state.dislikesOf(watch))
        state.settings.update { it.copy(showDislikes = false) }
        assertNull(state.dislikesOf(watch))
    }

    @Test
    fun `comments can be sorted`() = runComposeUiTest {
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        runOnUiThread { state.loadComments(watch) }
        setContent { AppTheme(state.settings.current) { watch.comments?.let { Comments(it, state, watch) {} } } }
        waitUntilShown("Sort by")
        onNodeWithText("Sort by").performClick()
        onNodeWithText("Newest").performClick()
        waitUntilShown("Newest one")
        waitUntilShown("1,234 Comments")
        onAllNodesWithText("@one").assertCountEquals(0)
    }

    @Test
    fun `the live chat arrives and ends`() = runComposeUiTest {
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        setContent { AppTheme(state.settings.current) { LiveChatPanel(watch, state, Modifier.size(400.dp, 500.dp)) } }
        waitUntil(timeoutMillis = 5_000) { watch.chat.size == 2 }
        waitUntil { onAllNodesWithText("Hello 0", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `the timeline shows the chapter under the mouse and jumps there`() = runComposeUiTest {
        var jumped = 0.0
        val chapters = listOf(Chapter("Start", 0), Chapter("Middle", 50))
        setContent { AppTheme(state.settings.current) { Box(Modifier.size(400.dp, 200.dp)) { Timeline(0.0, 100.0, 20.0, chapters, emptyList(), null, {}, { jumped = it }) } } }
        val line = onNodeWithContentDescription("Timeline")
        line.performMouseInput { moveTo(Offset(width * 0.75f, height / 2f)) }
        waitUntilShown("Middle")
        waitUntilShown("1:15")
        line.performMouseInput { press(); moveTo(Offset(width * 0.25f, height / 2f)); release() }
        assertEquals(25.0, jumped, 1.0)
        assertEquals("Start", chapterAt(chapters, 49.9)?.title)
    }

    @Test
    fun `one turn of the wheel is one Short`() {
        var time = 1_000_000_000L
        val steps = mutableListOf<Int>()
        val wheel = WheelStep({ time }) { steps += it }
        wheel.turn(1f)
        time += 100_000_000; wheel.turn(1f) // The same swipe.
        time += 600_000_000; wheel.turn(-1f)
        repeat(4) { time += 500_000_000; wheel.turn(0.1f) } // Too little to count.
        assertEquals(listOf(1, -1), steps)
    }

    @Test
    fun `the You page needs a sign-in and shows the lists`() = runComposeUiTest {
        runOnUiThread { state.openYou() }
        setContent { AppTheme(state.settings.current) { YouScreen(state.screen as Screen.You, state) } }
        waitUntilShown("Title my-HISTORY")
        waitUntilShown("Watch later")
        val channel = Screen.ChannelPage("UCfake")
        state.changeOrder(channel, VideoOrder.POPULAR)
        assertEquals(VideoOrder.POPULAR, channel.orders[ChannelTab.VIDEOS])
        assertTrue(Feed.LIKED.isPlaylist)
    }

    @Test
    fun `ages are short, as on YouTube`() {
        assertEquals("2mo ago", shortAge("2 months ago"))
        assertEquals("3y ago", shortAge("3 yr ago"))
        assertEquals("Streamed 1d ago", shortAge("Streamed 1 day ago"))
        val now = OffsetDateTime.parse("2026-12-25T12:00:00Z")
        assertEquals("3h ago", ageOf("2026-12-25T09:00:00Z", now))
        assertEquals("2w ago", ageOf("2026-12-10T09:00:00Z", now))
        assertEquals("12y ago", ageOf("2014-06-10T09:00:00Z", now))
    }
}
