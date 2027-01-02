package youthoob.desktop

import youthoob.shared.LocalTitles
import youthoob.shared.DriftingLights
import youthoob.shared.MovingLights
import youthoob.shared.rememberPageBehind
import youthoob.shared.pageBackground
import youthoob.shared.keptFor
import org.jetbrains.skiko.GraphicsApi
import youthoob.shared.Splash
import androidx.compose.runtime.rememberCoroutineScope
import youthoob.shared.Downloads
import youthoob.windows.SteadyTitleBar
import coil3.ImageLoader
import coil3.SingletonImageLoader
import javax.swing.SwingUtilities
import youthoob.windows.BackupUpdater
import youthoob.windows.ClipMaker
import youthoob.core.ReturnYouTubeDislike
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import javax.swing.JLayeredPane
import youthoob.windows.BorderlessWindow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.sun.jna.Native
import java.awt.AWTEvent
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.serialization.json.add
import youthoob.core.FallbackVideoSource
import youthoob.core.KidsLoader
import youthoob.core.PlayableStream
import youthoob.core.Rest
import youthoob.core.SponsorBlock
import youthoob.core.StreamResolver
import youthoob.core.VideoDownloader
import youthoob.core.VideoLoader
import youthoob.core.newpipe.NewPipeVideoSource
import youthoob.core.tv.CommentAccount
import youthoob.core.tv.GoogleAccount
import youthoob.core.tv.TvAccountActions
import youthoob.core.tv.TvClient
import youthoob.core.tv.TvFeeds
import youthoob.core.tv.TvWatchReporter
import youthoob.core.web.AccountFeeds
import youthoob.core.web.WebsiteAccount
import youthoob.core.web.WebsiteActions
import youthoob.core.web.WebsiteCommenting
import youthoob.windows.LocalReturn
import youthoob.shared.AppUpdates
import youthoob.windows.ProtectedFile
import youthoob.windows.WebAccount
import youthoob.windows.YtDlpLoader
import youthoob.windows.keepUnseen

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    // The video is a native window, so menus need windows of their own to appear above it.
    System.setProperty("compose.layers.type", "WINDOW")
    // Fewer finished pages wait for the screen, so that the video, which does not wait, stays with the page.
    System.setProperty("skiko.buffering", "DOUBLE")
    PopupMouse.install()
    SingletonImageLoader.setSafe {
        // A few at a time, so that a page full of new pictures leaves the processor free to scroll.
        ImageLoader.Builder(it).components { add(SharpDecoder.Factory()) }.decoderCoroutineContext(Dispatchers.IO.limitedParallelism(3)).build()
    }
    startProfiler()

    val dataDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Youthoob")
    val settings = SettingsStore(File(dataDir, "settings.properties"))
    val log = AppLog(File(dataDir, "app.log"))
    val primary = NewPipeVideoSource(File(dataDir, "visitor.json"))
    // The programs that come with the app. See "packTools" in build.gradle.kts.
    val tools = File(System.getProperty("compose.application.resources.dir"))
    // Set by the installed program. The other one is for trying the update.
    val version = System.getProperty("youthoob.version") ?: System.getProperty("jpackage.app-version")
    val updates = AppUpdates(version, ".exe", File(dataDir, "updates"), log::add)
    val updater = BackupUpdater(File(tools, "yt-dlp"), File(dataDir, "yt-dlp"), File(dataDir, "backup-check.txt"), log = log::add)
    val ytDlp = YtDlpLoader { listOf(updater.program().absolutePath, "--js-runtimes", "deno:" + File(tools, "deno.exe").absolutePath) }
    val backups = listOf(KidsLoader(), ytDlp)
    // Lets a test see what the app does while YouTube refuses everything, without asking YouTube at all.
    val rests = List(2) { Rest().apply { if (System.getenv("YOUTHOOB_TEST_REFUSAL") != null) refused() } }
    val source = FallbackVideoSource(primary, backups, rests[0], rests[1], log::add)
    val tv = TvClient(File(dataDir, "player-version.txt"))
    val account = GoogleAccount(tv, ProtectedFile(File(dataDir, "account.bin")))
    val downloads = Downloads(
        File(dataDir, "downloads.json"), File(System.getProperty("user.home"), "Videos/Youthoob+"), VideoDownloader(source), log::add,
    )
    val mpvPath = File(tools, "mpv/mpv.exe").absolutePath
    val clips = ClipMaker(mpvPath, dataDir)
    val webAccount = WebAccount(dataDir, log::add)
    val onWebsite = WebsiteAccount(webAccount)
    val state = AppState(
        source, StreamResolver(source), settings, AccountFeeds(TvFeeds(tv, account, log::add), onWebsite, log::add), account, TvWatchReporter(tv, account),
        WebsiteActions(TvAccountActions(tv, account), onWebsite), SponsorBlock(), ReturnYouTubeDislike(), downloads, Uploads(File(dataDir, "uploads.json")),
        WebsiteCommenting(CommentAccount(ProtectedFile(File(dataDir, "comments.bin")), LocalReturn()), onWebsite),
        { stream, section, file -> clips.save(stream, section.from, section.to, file) }, File(dataDir, "channels.json"), log::add,
    )
    state.hasOfficialPlayer = true
    state.useWebsite(object : Website {
        override val signedIn get() = webAccount.signedIn
        override fun signIn(next: String?, code: String?, onEnd: (Boolean) -> Unit) = webAccount.signIn(next, code, onEnd)
        override fun closeWindow() = webAccount.closeWindow()
        override fun signOut() = webAccount.signOut()
    })
    // Supports opening the app with a YouTube link or a search.
    state.submit(args.joinToString(" "))
    // Prepares the first video while the user is still choosing one.
    val rehearsal = CompletableDeferred<PlayableStream.Direct?>()
    Thread {
        rehearsal.complete(runCatching { StreamResolver(WarmUpLoader(primary, source)).warmUp(VISITOR_TEST_VIDEO) }.onFailure { log.add("Warm-up failed: $it") }.getOrNull())
    }.apply { isDaemon = true }.start()
    val trainingRun = System.getProperty("compose.aot.training-run") == "true"

    application {
        val windowState = rememberWindowState(
            // Out of sight while it only records what it loads.
            position = if (trainingRun) WindowPosition((-20_000).dp, (-20_000).dp) else WindowPosition(Alignment.Center), size = startingSize(),
        )
        var fullscreen by remember { mutableStateOf(false) }
        var wideMenu by remember { mutableStateOf(true) }
        // On the video page and in small windows the menu opens over the page, as on YouTube.
        var menuOver by remember(state.screen) { mutableStateOf(false) }
        var visible by remember { mutableStateOf(true) }
        // Someone who opens a link wants the video.
        var splash by remember { mutableStateOf(args.all { it.isBlank() }) }
        val tray = rememberTrayState()
        var fullscreenToggle by remember { mutableStateOf({}) }
        val player = remember {
            PlayerController(
                mpvPath, dataDir, settings.current.volume, onToggleFullscreen = { fullscreenToggle() }, log = log::add,
                onError = state::playbackFailed, webAccount = webAccount,
            )
        }

        LaunchedEffect(player) { state.onLiveReady = player::prepareLive }
        LaunchedEffect(player) { rehearsal.await()?.let(player::warmUp) }
        LaunchedEffect(Unit) {
            // Later than the first video, which may need the backup itself.
            delay(60_000)
            if (!trainingRun && settings.current.updateBackup) withContext(Dispatchers.IO) { updater.updateIfDue() }
        }
        val updateScope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            // The first page and the first video go before.
            delay(10_000)
            while (!trainingRun) {
                updates.check()
                delay(AppUpdates.HALF_A_DAY_MS + 1000)
            }
        }
        LaunchedEffect(Unit) {
            val program = System.getProperty("jpackage.app-path")?.let(::File)
            if (trainingRun || program == null || version == null) return@LaunchedEffect
            // Once the first page and the first video are there.
            delay(30_000)
            withContext(Dispatchers.IO) { QuickStart(program, version, File(dataDir, "start"), log::add).makeIfMissing() }
        }
        if (trainingRun) {
            // Runs once to record what the app loads. Show a search, then close.
            LaunchedEffect(Unit) {
                state.submit("nature")
                delay(12_000)
                exitApplication()
            }
        }

        fun quit() {
            player.close()
            exitApplication()
        }
        val icon = remember(settings.current.accent) { AppIcon(accentColor(settings.current.accent)) }
        fun show() {
            visible = true
            windowState.isMinimized = false
        }
        val notifying = state.signedIn && settings.current.notifyUploads
        if (!trainingRun && (notifying || settings.current.keepRunning)) {
            Tray(icon, tray, "Youthoob+", onAction = ::show) {
                Item("Open Youthoob+", onClick = ::show)
                Item("Quit", onClick = ::quit)
            }
        }
        LaunchedEffect(state.signedIn) {
            while (state.signedIn && !trainingRun) {
                val new = state.checkSubscriptions()
                if (settings.current.notifyUploads) {
                    if (new.size > 3) tray.sendNotification(Notification("New videos", "${new.size} new videos from your channels"))
                    else new.forEach { tray.sendNotification(Notification(it.channel.ifEmpty { "New video" }, it.title)) }
                }
                delay(CHECK_EVERY_MS)
            }
        }

        Window(
            onCloseRequest = {
                if (settings.current.keepRunning) {
                    state.closePlayer()
                    visible = false
                } else {
                    quit()
                }
            },
            state = windowState,
            visible = visible,
            title = "Youthoob+",
            icon = icon,
            focusable = !trainingRun,
        ) {
            if (trainingRun) remember { keepUnseen(Native.getWindowID(window)) }
            // Compose has a full-screen mode, but it ends by itself when the controls open their own window.
            val borderless = remember { BorderlessWindow(Native.getWindowID(window)) }
            val titleBar = remember { SteadyTitleBar(Native.getWindowID(window)) }
            LaunchedEffect(Unit) { titleBar.install() }
            fun toggleFullscreen() {
                fullscreen = !fullscreen
                if (fullscreen) borderless.enter() else borderless.leave()
            }

            // Added by hand, because Compose's own way of holding it moves it a step later than the page.
            DisposableEffect(Unit) {
                window.layeredPane.add(player.frame, JLayeredPane.PALETTE_LAYER, 0)
                window.layeredPane.add(player.officialFrame, JLayeredPane.PALETTE_LAYER, 1)
                onDispose { }
            }

            fullscreenToggle = { if (state.screen is Screen.Watch || fullscreen) toggleFullscreen() }

            // Listens to the whole app rather than one button, because full screen removes the button that had the focus.
            DisposableEffect(Unit) {
                val listener = KeyEventDispatcher { event ->
                    val closeMenu = state.closeMenu
                    if (closeMenu != null && event.id == KeyEvent.KEY_PRESSED && event.keyCode == KeyEvent.VK_ESCAPE) {
                        closeMenu()
                        return@KeyEventDispatcher true
                    }
                    if (player.menu != null && event.id == KeyEvent.KEY_PRESSED && event.keyCode == KeyEvent.VK_ESCAPE) {
                        player.menu = null
                        return@KeyEventDispatcher true
                    }
                    !state.typing && !player.menuOpen && handleKey(event, state, player.takeIf { state.playing != null }, fullscreen)
                }
                val keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager()
                keyboard.addKeyEventDispatcher(listener)
                // The back button of the mouse, as in a browser.
                val mouse = AWTEventListener {
                    if (it is MouseEvent && it.id == MouseEvent.MOUSE_PRESSED) {
                        if (it.button == 4 && !fullscreen) state.back()
                        // The controls over the video are in a window of their own, so this is a click beside them.
                        if (SwingUtilities.getWindowAncestor(it.component) == window) player.menu = null
                        // The video is a native part of the window, so the page does not see clicks on it.
                        if (SwingUtilities.isDescendingFrom(it.component, player.frame)) state.leaveSearch()
                    }
                }
                Toolkit.getDefaultToolkit().addAWTEventListener(mouse, AWTEvent.MOUSE_EVENT_MASK)
                onDispose {
                    keyboard.removeKeyEventDispatcher(listener)
                    Toolkit.getDefaultToolkit().removeAWTEventListener(mouse)
                }
            }
            // Known once the window has drawn. Without a graphics card, everything is drawn by the processor.
            val canBlur = remember { window.renderApi !in setOf(GraphicsApi.SOFTWARE_COMPAT, GraphicsApi.SOFTWARE_FAST) }
            CompositionLocalProvider(LocalCanBlur provides canBlur) { AppTheme(settings.current) {
                MatchWindowTo(MaterialTheme.colorScheme.background)
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalTitles provides state.titles.takeIf { settings.current.honestTitles }) {
                    state.playing?.let { key(it) { PlaybackSession(it, state, player) } }
                    val preview = state.preview
                    if (state.playing == null && preview != null) key(preview) { PreviewSession(preview, state, player) }
                    if (state.playing == null && preview == null) SideEffect { player.place = null }
                    LaunchedEffect(state.screen) { state.endPreview() }
                    val watching = state.screen is Screen.Watch
                    val hasMenu = settings.current.layout != LayoutChoice.SIMPLE
                    val behind = rememberPageBehind()
                    // Not while a video plays, which needs the graphics card more, nor while nobody looks. Who wants them to move always only gets a rest on the page of a video.
                    val busy = if (settings.current.movingLights == MovingLights.MOVING) watching else state.playing != null || preview != null
                    DriftingLights(resting = busy || !LocalWindowInfo.current.isWindowFocused)
                    val menuFits = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= RoomForWideMenu
                    // Cinema has the names of the pages at the top instead.
                    val cinema = settings.current.layout == LayoutChoice.CINEMA
                    val menuOpensOver = cinema || watching || !menuFits || state.screen is Screen.Shorts
                    Column(
                        Modifier.fillMaxSize().keptFor(behind).pageBackground(MaterialTheme.colorScheme.background)
                            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { state.scrolled() }
                            // Only looks at the click, which still reaches whatever is there.
                            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { if (!state.searchArea.contains(it.changes.first().position)) state.leaveSearch() },
                    ) {
                        fun toggleMenu() {
                            if (menuOpensOver) menuOver = !menuOver else wideMenu = !wideMenu
                        }
                        if (!fullscreen) TopBar(state, onMenu = ::toggleMenu.takeIf { hasMenu }, onTyping = { state.typing = it })
                        if (!fullscreen && !watching && state.screen !is Screen.Shorts) UpdateNotice(updates, updateScope) {
                            startInstaller(it)
                            quit()
                        }
                        Row(Modifier.fillMaxSize()) {
                            if (hasMenu && !cinema && !fullscreen && !watching) SideMenu(state, wide = wideMenu && !menuOpensOver, onMore = ::toggleMenu)
                            Box(Modifier.weight(1f)) {
                                when (val screen = state.screen) {
                                    Screen.SettingsPage -> SettingsScreen(state, updates)
                                    Screen.SignIn -> SignInScreen(state)
                                    Screen.CommentSetup -> CommentSetupScreen(state)
                                    Screen.DownloadsPage -> DownloadsScreen(state)
                                    is Screen.ChannelPage -> key(screen) { ChannelScreen(screen, state) }
                                    is Screen.Shorts -> key(screen) { ShortsScreen(screen, state, player) }
                                    is Screen.You -> YouScreen(screen, state)
                                    is Screen.VideoList -> key(screen) { VideoListScreen(screen, state) }
                                    is Screen.Watch -> key(screen) { WatchScreen(screen, state, player, fullscreen) }
                                }
                            }
                        }
                    }
                    state.playing?.takeIf { state.isMini && !it.isShort }?.let { MiniPlayer(it, state, player, behind) }
                    PlayerLayer(player)
                    if (menuOpensOver && hasMenu && menuOver && !fullscreen) MenuDrawer(state, player, behind) { menuOver = false }
                    Dialogs(state)
                    if (splash) Splash { splash = false }
                    FrameMeter(log::add)
                }
            } }
        }
    }
}

/** Loads without the backups, but remembers a refusal for the videos that follow. */
private class WarmUpLoader(private val primary: VideoLoader, private val source: FallbackVideoSource) : VideoLoader {
    override fun load(videoId: String) = source.loadFromPrimary(videoId)
    override fun startAfresh() = primary.startAfresh()
}

/** YouTube shows its wide menu beside the page only from this width on. Below it, the videos need the room. */
private val RoomForWideMenu = 1313.dp

private const val CHECK_EVERY_MS = 15 * 60_000L

/** A popular public video, used only to check that YouTube serves its links and to get the player ready. */
private const val VISITOR_TEST_VIDEO = "kJQP7kiw5Fk"

/** The preferred size, or less on small or highly scaled screens. */
private fun startingSize(): DpSize {
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    return DpSize(minOf(1280, screen.width * 95 / 100).dp, minOf(800, screen.height * 95 / 100).dp)
}

private val CORNER_KEYS = setOf(KeyEvent.VK_SPACE, KeyEvent.VK_K, KeyEvent.VK_M, KeyEvent.VK_I, KeyEvent.VK_ESCAPE)

internal fun handleKey(event: KeyEvent, state: AppState, player: PlayerController?, fullscreen: Boolean): Boolean {
    if (event.id == KeyEvent.KEY_PRESSED && event.isControlDown && event.keyCode == KeyEvent.VK_F && !fullscreen) {
        val watch = state.screen as? Screen.Watch ?: return false
        state.openTranscript(watch)
        return true
    }
    if (event.id != KeyEvent.KEY_PRESSED || event.isControlDown || event.isAltDown) return false
    if (event.keyCode == KeyEvent.VK_SLASH) {
        if (event.isShiftDown) state.showsShortcuts = true else if (fullscreen) return false else state.searchWanted++
        return true
    }
    if (state.screen is Screen.Shorts && event.keyCode in listOf(KeyEvent.VK_UP, KeyEvent.VK_DOWN)) {
        state.moveShort(if (event.keyCode == KeyEvent.VK_DOWN) 1 else -1)
        return true
    }
    if (player == null) return if (event.keyCode == KeyEvent.VK_ESCAPE) { state.back(); true } else false
    val watch = state.playing
    // With the video in the corner, the arrow keys and digits belong to the page.
    if (state.isMini && event.keyCode !in CORNER_KEYS) return false
    when (event.keyCode) {
        KeyEvent.VK_SPACE, KeyEvent.VK_K -> player.togglePause()
        KeyEvent.VK_F -> player.toggleFullscreen()
        KeyEvent.VK_ESCAPE -> if (fullscreen) player.toggleFullscreen() else state.back()
        KeyEvent.VK_LEFT -> player.seekBy(-5.0)
        KeyEvent.VK_RIGHT -> player.seekBy(5.0)
        KeyEvent.VK_J -> player.seekBy(-10.0)
        KeyEvent.VK_L -> player.seekBy(10.0)
        KeyEvent.VK_UP -> player.changeVolume(5)
        KeyEvent.VK_DOWN -> player.changeVolume(-5)
        KeyEvent.VK_M -> player.toggleMute()
        KeyEvent.VK_C -> watch?.let(state::toggleSubtitles)
        KeyEvent.VK_I -> if (state.isMini) state.expand() else if (!fullscreen) state.minimize()
        KeyEvent.VK_R -> watch?.let { state.toggleSection(it, player.playback.position, player.playback.duration) }
        KeyEvent.VK_OPEN_BRACKET, KeyEvent.VK_CLOSE_BRACKET -> {
            val section = watch?.section ?: return false
            val (now, length) = player.playback.position to player.playback.duration
            watch.section = if (event.keyCode == KeyEvent.VK_OPEN_BRACKET) section.startingAt(now, length) else section.endingAt(now, length)
        }
        KeyEvent.VK_S -> watch?.let { state.saveScreenshot(it, player) }
        KeyEvent.VK_T -> if (!fullscreen) state.theater = !state.theater
        KeyEvent.VK_N -> if (event.isShiftDown) watch?.let(state::playNext) else return false
        // As on youtube.com, where the same keys open the panels.
        in KeyEvent.VK_1..KeyEvent.VK_4 if event.isShiftDown && watch != null && !state.isMini -> when (event.keyCode) {
            KeyEvent.VK_1 -> state.showPanel(watch, null)
            KeyEvent.VK_2 -> state.showPanel(watch, SidePanel.DESCRIPTION)
            KeyEvent.VK_3 -> state.showPanel(watch, SidePanel.COMMENTS)
            else -> state.toggleTranscript(watch)
        }
        in KeyEvent.VK_0..KeyEvent.VK_9 -> player.seekTo(player.playback.duration * (event.keyCode - KeyEvent.VK_0) / 10)
        KeyEvent.VK_PERIOD -> if (event.isShiftDown) player.changeSpeed(0.25) else return false
        KeyEvent.VK_COMMA -> if (event.isShiftDown) player.changeSpeed(-0.25) else return false
        else -> return false
    }
    player.showControls()
    return true
}
