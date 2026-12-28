package youthoob.desktop

import youthoob.shared.Skin
import youthoob.shared.LocalSkin
import youthoob.shared.DriftingLights
import androidx.compose.ui.test.onRoot
import kotlin.math.abs
import kotlin.test.assertEquals
import youthoob.shared.TextSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.runSkikoComposeUiTest
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue
import youthoob.core.Channel
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.SearchPage
import youthoob.core.Shelf
import youthoob.core.VideoPage
import youthoob.core.VideoSummary
import youthoob.shared.pageBackground

/** Opens every page in every look. The pictures end up in build/looks, so that a change can be compared with how it was. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class LooksTest {
    private val folder = File("build/looks").apply { mkdirs() }
    private val pictures = File(folder, "samples").apply { mkdirs() }

    private val videos = listOf(
        "I walked across the Karakoram alone for 30 days" to 0xE07A4A, "Why Saturn is slowly losing its rings" to 0x28397A,
        "Nihari the way my grandmother made it" to 0xC9502D, "How Karachi works at 3 in the morning" to 0x7A2F6B,
        "Riding the biggest wave of the winter" to 0x1F7FB0, "Building a whole game in one weekend" to 0xC03A78,
        "Three hours of quiet evening oud" to 0xF1E3C8, "The empty road through Balochistan" to 0xD9653B, "A year beside one mountain river" to 0x3F8F6A,
    ).mapIndexed { index, (title, color) ->
        VideoSummary(
            "video$index", title, "Channel $index", 700L + index * 60, isLive = false, isShort = false, thumbnailUrl = sample(index, color).toURI().toString(),
            viewCount = 12_000L * (index + 1), published = "3 weeks ago", channelId = "UCfake", channelAvatarUrl = "file:/none", verified = index % 2 == 0, watchedPercent = if (index == 1) 40 else 0,
        )
    }

    private fun sample(index: Int, color: Int): File = File(pictures, "$index.png").also { file ->
        val image = BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color(color), 1280f, 720f, Color(color).darker().darker())
            fillRect(0, 0, 1280, 720)
            paint = Color(color xor 0x606060)
            fillOval(200 + index * 70, 180, 420, 420)
            dispose()
        }
        ImageIO.write(image, "png", file)
    }

    private val account = FakeAccount().apply { signedIn = true }
    private val source = FakeSource().apply {
        mixedResults = SearchPage(emptyList(), next = null, entries = videos.take(4))
        channelPage = Channel(
            ChannelSummary("UCfake", "High Trails", subscribers = 34_250, description = "Hello there", handle = "@trails", mark = ChannelMark.VERIFIED), bannerUrl = null, verified = true,
            tabs = mapOf(
                ChannelTab.HOME to { SearchPage(emptyList(), next = null, entries = listOf(Shelf("Together", videos.take(5), canPlayAll = true))) },
                ChannelTab.VIDEOS to { SearchPage(videos, next = null) },
            ),
            videoCount = 331,
        )
    }
    private val feeds = object : FeedSource by FakeFeeds(account) {
        override fun load(feed: Feed) = SearchPage(videos, next = null)
    }

    /** Looks with a color that the user mixed. Home and Settings show all there is to it. */
    @Test
    fun `every look in a color of its own`() {
        val colors = mapOf("purple" to 0xA78BFA, "orange" to 0xFF9F43, "blue" to 0x0000FF, "red" to 0xFF0033)
        for (layout in listOf(LayoutChoice.GLASS, LayoutChoice.AURORA, LayoutChoice.PAPER, LayoutChoice.CINEMA)) for ((name, color) in colors) for (page in if (name == "purple" || name == "red") listOf("home", "settings", "watch") else listOf("home")) {
            runSkikoComposeUiTest(Size(1280f, 800f)) { photograph("$page-color-${layout.name.lowercase()}-$name", Settings(layout, colors = mapOf(layout to color)), pages.getValue(page)) }
        }
        runSkikoComposeUiTest(Size(1280f, 800f)) { photograph("home-color-light-blue", Settings(LayoutChoice.GLASS, ThemeChoice.LIGHT, colors = mapOf(LayoutChoice.GLASS to 0xFF9F43)), pages.getValue("home")) }
    }

    /** Within a few seconds, so that nobody has to wonder whether they move. */
    @Test
    fun `the lights of Aurora move so that it can be seen, unless they are still or resting`() {
        fun change(moves: Boolean, resting: Boolean): Int {
            var most = 0
            runSkikoComposeUiTest(Size(400f, 800f)) {
                mainClock.autoAdvance = false
                val skin = Skin(Skin.Kind.AURORA, Skin.Shade.DARK, null, moves = moves)
                setContent { CompositionLocalProvider(LocalSkin provides skin) { DriftingLights(resting); Box(Modifier.fillMaxSize().pageBackground(androidx.compose.ui.graphics.Color.Black)) } }
                mainClock.advanceTimeBy(100)
                val before = onRoot().captureToImage().toPixelMap()
                mainClock.advanceTimeBy(3000)
                val after = onRoot().captureToImage().toPixelMap()
                for (x in 0 until 400 step 20) for (y in 0 until 800 step 20) most = maxOf(most, (abs(before[x, y].green - after[x, y].green) * 255).toInt())
            }
            return most
        }
        val seen = change(moves = true, resting = false)
        assertTrue(seen > 25, "Only $seen of 255")
        assertEquals(0, change(moves = false, resting = false))
        assertEquals(0, change(moves = true, resting = true))
    }

    private val pages: Map<String, (AppState) -> Unit> = mapOf(
        "home" to { it.openFeed(Feed.HOME) },
        "history" to { it.openFeed(Feed.HISTORY) },
        "later" to { it.openFeed(Feed.WATCH_LATER) },
        "results" to { it.submit("mountains") },
        "channel" to { it.openChannel("UCfake") },
        "you" to { it.openYou() },
        "settings" to { it.openSettings() },
        "downloads" to { it.openDownloads() },
        "watch" to { it.openVideo("video0", videos[0]) },
        "comments" to { state ->
            state.openVideo("video0", videos[0])
            state.showPanel(state.screen as Screen.Watch, SidePanel.COMMENTS)
        },
    )

    private fun SkikoComposeUiTest.photograph(name: String, look: Settings, open: (AppState) -> Unit) {
        val state = appState(source, account, feeds)
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })
        runOnUiThread {
            state.settings.update { look }
            open(state)
        }
        setContent {
            AppTheme(state.settings.current) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    Column(Modifier.fillMaxSize().pageBackground(MaterialTheme.colorScheme.background)) {
                        val watching = state.screen is Screen.Watch
                        TopBar(state, onMenu = {}.takeIf { look.layout != LayoutChoice.SIMPLE }, onTyping = {})
                        Row(Modifier.fillMaxSize()) {
                            if (look.layout != LayoutChoice.SIMPLE && look.layout != LayoutChoice.CINEMA && !watching) SideMenu(state, wide = name.startsWith("settings"))
                            Box(Modifier.weight(1f)) {
                                when (val screen = state.screen) {
                                    Screen.SettingsPage -> SettingsScreen(state)
                                    Screen.DownloadsPage -> DownloadsScreen(state)
                                    is Screen.ChannelPage -> key(screen) { ChannelScreen(screen, state) }
                                    is Screen.You -> YouScreen(screen, state)
                                    is Screen.VideoList -> key(screen) { VideoListScreen(screen, state) }
                                    is Screen.Watch -> key(screen) { WatchScreen(screen, state, player, fullscreen = false) }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
        val watch = state.screen as? Screen.Watch
        if (watch != null) {
            waitUntil(timeoutMillis = 5_000) { watch.stream != null && watch.page != VideoPage() }
            runOnUiThread { watch.page = VideoPage(description = "Thirty days on foot.\nOne very bad tent.\n#walking", related = videos.drop(1), likes = 144_000, viewCount = 2_100_000, subscribers = 1_200_000) }
        }
        // The pictures are read from the disk in the background.
        repeat(8) {
            Thread.sleep(100)
            mainClock.advanceTimeBy(100)
            waitForIdle()
        }
        val image = onAllNodes(isRoot()).onFirst().captureToImage()
        ImageIO.write(image.toAwtImage(), "png", File(folder, "$name.png"))
        val pixels = image.toPixelMap()
        assertTrue((0 until 40).flatMapTo(HashSet()) { x -> (0 until 25).map { y -> pixels[x * image.width / 40, y * image.height / 25] } }.size > 5, "$name shows nothing")
        if (state.playing != null) runOnUiThread { state.closePlayer() }
    }

    private fun all(look: String, settings: Settings) = pages.forEach { (page, open) ->
        runSkikoComposeUiTest(Size(1280f, 800f)) { photograph("$page-$look", settings, open) }
    }

    @Test
    fun `the dark YouTube style`() = all("dark", Settings())

    @Test
    fun `the light YouTube style`() = all("light", Settings(theme = ThemeChoice.LIGHT))

    @Test
    fun `the black YouTube style`() = all("black", Settings(theme = ThemeChoice.BLACK))

    @Test
    fun `our own style`() = all("simple", Settings(LayoutChoice.SIMPLE))

    @Test
    fun `dark glass`() = all("glass", Settings(LayoutChoice.GLASS))

    @Test
    fun `light glass`() = all("glasslight", Settings(LayoutChoice.GLASS, ThemeChoice.LIGHT))

    @Test
    fun `black glass`() = all("glassblack", Settings(LayoutChoice.GLASS, ThemeChoice.BLACK))

    @Test
    fun aurora() = all("aurora", Settings(LayoutChoice.AURORA))

    @Test
    fun paper() = all("paper", Settings(LayoutChoice.PAPER))

    @Test
    fun `paper with the largest words`() = all("paperlarger", Settings(LayoutChoice.PAPER, textSize = TextSize.LARGER))

    @Test
    fun cinema() = all("cinema", Settings(LayoutChoice.CINEMA))
}
