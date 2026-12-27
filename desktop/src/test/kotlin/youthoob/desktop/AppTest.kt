package youthoob.desktop

import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import kotlinx.coroutines.runBlocking
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import java.awt.event.KeyEvent
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import youthoob.core.Feed
import youthoob.core.Rating
import youthoob.core.formatDuration
import youthoob.core.formatPublished
import youthoob.core.formatViews
import youthoob.core.friendlyError

@OptIn(ExperimentalTestApi::class)
class AppTest {
    private val source = FakeSource()
    private val account = FakeAccount()
    private val actions = FakeActions()
    private val state = appState(source, account, actions = actions)

    @Test
    fun `typing a search shows results and opens the clicked video`() = runComposeUiTest {
        setContent {
            AppTheme(state.settings.current) {
                TopBar(state, onMenu = {}, onTyping = {})
                (state.screen as? Screen.Results)?.let { VideoListScreen(it, state) }
            }
        }
        onNode(hasSetTextAction()).performTextInput("songs")
        waitUntilShown("songs two")
        onNodeWithText("songs two").performClick()
        assertEquals("songs two", assertIs<Screen.Results>(state.screen).query)
        waitUntilShown("Title a")
        onNodeWithText("Title a").performClick()
        assertEquals("a", assertIs<Screen.Watch>(state.screen).videoId)
    }

    @Test
    fun `a suggestion is highlighted under the mouse and chosen with a press`() = runComposeUiTest {
        setContent { YouthoobUi { TopBar(state, onMenu = {}, onTyping = {}) } }
        onNode(hasSetTextAction()).performTextInput("songs")
        waitUntilShown("songs two")
        val row = onNode(hasAnyDescendant(hasText("songs two")) and isSelectable(), useUnmergedTree = true)
        row.assertIsNotSelected()
        onNodeWithText("songs two", useUnmergedTree = true).performMouseInput { moveTo(center) }
        row.assertIsSelected()
        // The button only goes down. Nothing should need it to come up again.
        onNodeWithText("songs two", useUnmergedTree = true).performMouseInput { press() }
        waitUntil { (state.screen as? Screen.Results)?.query == "songs two" }
    }

    @Test
    fun `suggestions can be chosen with the arrow keys`() = runComposeUiTest {
        setContent { YouthoobUi { TopBar(state, onMenu = {}, onTyping = {}) } }
        val box = onNode(hasSetTextAction())
        box.performTextInput("songs")
        waitUntilShown("songs two")
        box.performKeyInput { pressKey(Key.DirectionUp); pressKey(Key.Enter) }
        waitUntil { state.screen is Screen.Results }
        assertEquals("songs two", assertIs<Screen.Results>(state.screen).query)
        onAllNodesWithText("songs one").assertCountEquals(0)
    }

    @Test
    fun `comments load in pages, without repeats, and replies open`() = runComposeUiTest {
        val watch = open("a")
        runOnUiThread { state.loadComments(watch) }
        val list = assertNotNull(watch.comments)
        var time = 0L
        setContent { YouthoobUi { Comments(list, state, watch) { time = it } } }
        waitUntilShown("1,234 Comments")
        onNodeWithText("1 reply").performClick()
        waitUntilShown("A reply")
        onNodeWithText("1 reply").performClick()
        onAllNodesWithText("A reply").assertCountEquals(0)
        runOnUiThread { state.loadMore(list) }
        waitUntilShown("Second page")
        assertEquals(listOf("c1", "c2"), list.comments.map { it.id })
        assertFalse(list.hasMore)
        onNodeWithText("See 1:05 for the best part").performFirstLinkClick()
        assertEquals(65, time)
    }

    @Test
    fun `a channel page shows its tabs and opens a playlist that plays in order`() = runComposeUiTest {
        runOnUiThread { state.openChannel("UCfake") }
        setContent {
            YouthoobUi {
                when (val screen = state.screen) {
                    is Screen.ChannelPage -> ChannelScreen(screen, state)
                    is Screen.VideoList -> key(screen) { VideoListScreen(screen, state) }
                    else -> Unit
                }
            }
        }
        waitUntilShown("1.5K")
        waitUntilShown("Title v1")
        onNodeWithText("Playlists").performClick()
        waitUntilShown("First list")
        onNodeWithText("First list").performClick()
        waitUntilShown("Title p2")
        onNodeWithText("Play all").performClick()
        val first = assertIs<Screen.Watch>(state.screen)
        assertEquals("p1", first.videoId)
        runOnUiThread { state.playNext(first) }
        val second = assertIs<Screen.Watch>(state.screen)
        assertEquals("p2", second.videoId)
        assertEquals(null, state.nextAfter(second))
    }

    @Test
    fun `search results show channels and can be narrowed down`() = runComposeUiTest {
        runOnUiThread { state.submit("songs") }
        setContent { YouthoobUi { (state.screen as? Screen.Results)?.let { key(it) { VideoListScreen(it, state) } } } }
        waitUntilShown("Channel for songs")
        onNodeWithText("Playlists").performClick()
        waitUntilShown("List of songs")
        runOnUiThread { state.back() }
        assertIs<Screen.FeedPage>(state.screen)
    }

    @Test
    fun `account buttons ask for a sign-in, work, and take back what YouTube refuses`() = runComposeUiTest {
        val before = open("a")
        runOnUiThread { state.rate(before, Rating.LIKE) }
        assertEquals(Screen.SignIn, state.screen)
        runOnUiThread { state.back() }
        assertEquals(Rating.NONE, before.rating)

        account.signedIn = true
        val state = appState(source, account, actions = actions)
        runOnUiThread { state.openVideo("a", null) }
        val watch = state.screen as Screen.Watch
        setContent { YouthoobUi { SubscribeButton("UCfake", state) } }
        onNodeWithText("Subscribe").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithContentDescription("Subscribed").fetchSemanticsNodes().isNotEmpty() }
        runOnUiThread { state.rate(watch, Rating.LIKE); state.toggleSaved(watch) }
        waitUntil { actions.sent.size == 3 }
        assertEquals(setOf("subscribe UCfake true", "rate a LIKE", "save a true"), actions.sent.toSet())

        actions.refusing = true
        // A new change is ignored until the last one is through, so this may take more than one try.
        waitUntil(timeoutMillis = 5_000) {
            if (state.actionError == null) state.toggleSubscription("UCfake")
            state.actionError != null
        }
        assertEquals(true, state.subscriptions["UCfake"])
    }

    @Test
    fun `subtitles are remembered for the next video, and a refusal is explained`() = runComposeUiTest {
        val watch = open("a")
        waitUntil { watch.stream != null }
        runOnUiThread { state.toggleSubtitles(watch) }
        waitUntil { watch.subtitleText?.startsWith("WEBVTT en") == true }
        val later = open("b")
        waitUntil { later.subtitleText?.startsWith("WEBVTT en") == true }
        source.subtitlesFail = true
        runOnUiThread { state.pickSubtitles(later, later.stream!!.details.subtitles.last()) }
        waitUntil { state.actionError != null }
        assertEquals(null, later.subtitles)
    }

    @Test
    fun `the next video is one that was not just watched`() = runComposeUiTest {
        open("r") // The only suggestion of every video.
        val watch = open("a")
        waitUntil { watch.page.related.isNotEmpty() }
        assertEquals(null, state.nextAfter(watch))
    }

    @Test
    fun `more results load without repeats`() = runComposeUiTest {
        runOnUiThread { state.submit("songs") }
        val results = assertIs<Screen.Results>(state.screen)
        waitUntil { results.videos.size == 2 && !results.loading }
        runOnUiThread { state.loadMore(results) }
        waitUntil { !results.loading }
        assertEquals(listOf("a", "b", "c"), results.videos.map { it.id })
    }

    @Test
    fun `hiding Shorts removes them from results`() = runComposeUiTest {
        state.settings.update { it.copy(hideShorts = true) }
        runOnUiThread { state.submit("songs") }
        setContent { VideoListScreen(state.screen as Screen.Results, state) }
        waitUntilShown("Title a")
        // "b" first appears as a Short. It stays hidden when a later page repeats it.
        onAllNodesWithText("Title b").assertCountEquals(0)
    }

    @Test
    fun `a pasted link opens the video and then its page`() = runComposeUiTest {
        runOnUiThread { state.submit(" https://youtube.com/watch?v=xyz ") }
        val watch = assertIs<Screen.Watch>(state.screen)
        waitUntil { watch.page.related.isNotEmpty() }
        assertEquals("xyz", watch.videoId)
        assertEquals("About xyz", watch.page.description)
        runOnUiThread { state.back() }
        assertEquals(Feed.HOME, assertIs<Screen.FeedPage>(state.screen).feed)
    }

    @Test
    fun `a video prepared on hover is not loaded again when clicked`() = runComposeUiTest {
        runOnUiThread { runBlocking { state.prepareAhead("a") } }
        waitUntil { source.loads.size == 1 }
        val watch = open("a")
        waitUntil { watch.stream != null }
        assertEquals(listOf("a"), source.loads)
    }

    @Test
    fun `a failed video can be tried again`() = runComposeUiTest {
        source.failing = true
        val watch = open("a")
        waitUntil { watch.error != null }
        source.failing = false
        setContent { ErrorMessage(watch.error.orEmpty()) { state.loadVideo(watch) } }
        onNodeWithText("This video is not available").assertIsDisplayed()
        onNodeWithText("Try again").performClick()
        waitUntil { watch.stream != null }
    }

    @Test
    fun `picking a quality changes the stream and is remembered`() = runComposeUiTest {
        val watch = open("a")
        waitUntil { watch.stream != null }
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })
        setContent { AppTheme(state.settings.current) { Controls(watch, state, player) } }
        assertEquals(1080, assertNotNull(watch.stream).quality)
        onNodeWithText("1080p").performClick()
        onNodeWithText("720p").performClick()
        waitUntil { watch.stream?.quality == 720 }
        assertEquals(720, state.settings.current.quality)
        waitUntilShown("720p")
    }

    @Test
    fun `settings are saved and read back`() = runComposeUiTest {
        setContent { YouthoobUi { SettingsScreen(state) } }
        onNodeWithText("Light").performClick()
        onNodeWithText("Youthoob+ style").performClick()
        assertEquals(ThemeChoice.LIGHT, state.settings.current.theme)
        assertEquals(LayoutChoice.SIMPLE, state.settings.current.layout)

        val file = File(tempDir(), "settings.properties")
        SettingsStore(file).update { it.copy(layout = LayoutChoice.SIMPLE, theme = ThemeChoice.BLACK, quality = 480) }
        assertEquals(Settings(LayoutChoice.SIMPLE, ThemeChoice.BLACK, quality = 480), SettingsStore(file).current)
    }

    @Test
    fun `the settings end with who made the app, and the address starts an email`() = runComposeUiTest {
        var opened = ""
        val links = object : UriHandler { override fun openUri(uri: String) { opened = uri } }
        setContent { YouthoobUi { CompositionLocalProvider(LocalUriHandler provides links) { SettingsScreen(state) } } }
        onNodeWithText("Developed by Muhammad Ahmad - GCU Student").performScrollTo().assertIsDisplayed()
        onNodeWithText("Any Suggestions? Email at: ahmadmaqbool4500@gmail.com").performScrollTo().performClick()
        runOnIdle { assertEquals("mailto:ahmadmaqbool4500@gmail.com", opened) }
    }

    @Test
    fun `the side menu and topic chips open feeds`() = runComposeUiTest {
        setContent {
            YouthoobUi {
                Row {
                    SideMenu(state, wide = true)
                    (state.screen as? Screen.VideoList)?.let { key(it) { VideoListScreen(it, state) } }
                }
            }
        }
        waitUntilShown("Title public-HOME")
        onAllNodesWithText("Podcasts").assertCountEquals(2) // In the menu and in the chips.
        runOnUiThread { state.openFeed(Feed.MUSIC) }
        waitUntilShown("Title public-MUSIC")
        onNodeWithText("Subscriptions").performClick()
        waitUntilShown("Sign in with Google to see this.")
        onNodeWithText("Sign in").performClick()
        assertEquals(Screen.SignIn, state.screen)
    }

    @Test
    fun `signing in shows the account's own feed, and signing out removes it`() = runComposeUiTest {
        runOnUiThread { state.openSignIn() }
        setContent {
            YouthoobUi {
                when (val screen = state.screen) {
                    is Screen.VideoList -> key(screen) { VideoListScreen(screen, state) }
                    Screen.SignIn -> SignInScreen(state)
                    else -> Unit
                }
            }
        }
        waitUntilShown("Title my-HOME")
        assertTrue(state.signedIn)
        runOnUiThread { state.signOut() }
        waitUntilShown("Title public-HOME")
        assertFalse(state.signedIn)
    }

    @Test
    fun `a refused sign-in explains why and can be tried again`() = runComposeUiTest {
        account.problem = "The sign-in was declined on Google's page."
        runOnUiThread { state.openSignIn() }
        setContent { YouthoobUi { if (state.screen == Screen.SignIn) SignInScreen(state) } }
        waitUntilShown("The sign-in was declined on Google's page.")
        account.problem = null
        onNodeWithText("Try again").performClick()
        waitUntil { state.signedIn }
    }

    @Test
    fun `Escape leaves full screen first and the video second`() = runComposeUiTest {
        open("a")
        var toggled = 0
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = { toggled++ }, onError = { _, _ -> })
        val key = { code: Int -> KeyEvent(player.canvas, KeyEvent.KEY_PRESSED, 0, 0, code, KeyEvent.CHAR_UNDEFINED) }
        runOnUiThread { assertTrue(handleKey(key(KeyEvent.VK_ESCAPE), state, player, fullscreen = true)) }
        assertEquals(1, toggled)
        assertIs<Screen.Watch>(state.screen)
        val before = player.controlsWanted
        runOnUiThread { assertTrue(handleKey(key(KeyEvent.VK_RIGHT), state, player, fullscreen = true)) }
        assertEquals(before + 1, player.controlsWanted)
        runOnUiThread { handleKey(key(KeyEvent.VK_ESCAPE), state, player, fullscreen = false) }
        assertIs<Screen.FeedPage>(state.screen)
    }

    @Test
    fun `watch reporting can be switched off, and stays off`() = runComposeUiTest {
        runOnUiThread { state.openSignIn() }
        setContent { YouthoobUi { if (state.screen == Screen.SignIn) SignInScreen(state) else SettingsScreen(state) } }
        waitUntilShown("Tell YouTube what I watch")
        assertTrue(state.settings.current.reportWatching)
        onNodeWithText("Tell YouTube what I watch").performClick()
        assertFalse(state.settings.current.reportWatching)

        val file = File(tempDir(), "settings.properties")
        SettingsStore(file).update { it.copy(reportWatching = false) }
        assertFalse(SettingsStore(file).current.reportWatching)
    }

    @Test
    fun `damaged settings fall back to defaults`() {
        val file = File(tempDir(), "settings.properties").apply { writeText("theme=PLAID\nvolume=9000\nquality=x\n") }
        assertEquals(Settings(volume = 100), SettingsStore(file).current)
    }

    @Test
    fun `numbers and dates read naturally`() {
        assertEquals("1:02:03", formatDuration(3723))
        assertEquals("0:09", formatDuration(9))
        assertEquals("1.5M views", formatViews(1_500_000))
        assertEquals("1 view", formatViews(1))
        assertEquals("13 Nov 2026", formatPublished("2026-11-13T04:00:01-08:00"))
        assertTrue(formatPublished("3 days ago") == "3 days ago")
    }

    @Test
    fun `errors show YouTube's own words`() {
        assertEquals("This video is unavailable", friendlyError(Exception("Got error ERROR: \"This video is unavailable\"")))
        assertEquals("Something went wrong.", friendlyError(Exception()))
    }

    @Composable
    private fun YouthoobUi(content: @Composable () -> Unit) = AppTheme(state.settings.current, content)

    private fun ComposeUiTest.open(id: String): Screen.Watch {
        runOnUiThread { state.openVideo(id, null) }
        return state.screen as Screen.Watch
    }

    private fun ComposeUiTest.waitUntilShown(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
}
