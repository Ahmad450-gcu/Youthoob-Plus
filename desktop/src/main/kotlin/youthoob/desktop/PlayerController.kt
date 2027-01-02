package youthoob.desktop

import kotlin.math.abs
import youthoob.windows.ChildWindow
import javax.swing.SwingUtilities
import javax.swing.JWindow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.NonCancellable
import youthoob.windows.WindowCamera
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Image
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.awt.Canvas
import java.awt.Color
import java.awt.Cursor
import java.awt.EventQueue
import java.awt.Panel
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.add
import youthoob.core.PlayableStream
import youthoob.core.Skip
import youthoob.core.Subtitles
import youthoob.windows.LiveRelay
import youthoob.windows.MpvPlayer
import youthoob.windows.OfficialPlayer
import youthoob.windows.WebAccount
import youthoob.shared.Section

data class Playback(
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val paused: Boolean = false,
    /** True until the picture is moving, and again whenever the player waits for data. */
    val waiting: Boolean = true,
    val ended: Boolean = false,
    val volume: Int = 80,
    val muted: Boolean = false,
    val speed: Double = 1.0,
    /** How far the video has been downloaded, in seconds. */
    val buffered: Double = 0.0,
    /** Seconds saved in this video by rushing through silence. */
    val saved: Double = 0.0,
)

/**
 * Where the video is in the window. [scroll] belongs to the page the video moves with, if any. The video starts [above]
 * below the top of that page.
 */
class VideoPlace(
    val x: Dp, val y: Dp, val width: Dp, val height: Dp, val scroll: ScrollState? = null, val above: Dp = 0.dp, val corner: Dp = 0.dp,
    /** False when something else joins the video below. */
    val roundBelow: Boolean = true,
)

/** Moves whatever holds the video. The distances count from where the mouse went down. */
interface VideoDrag {
    fun begin()
    fun moveBy(x: Dp, y: Dp)
    fun end()
}

/**
 * Runs mpv inside [canvas]. There is one for the whole app, which stays open between videos: starting mpv, the graphics
 * card's decoder, and the speakers took longer than everything else together.
 */
class PlayerController(
    private val mpvPath: String,
    private val dataDir: File,
    initialVolume: Int,
    private val onToggleFullscreen: () -> Unit,
    private val log: (String) -> Unit = {},
    /** Hears why a video stopped, and whether another way of playing it may work. */
    private val onError: (message: String, linksFailed: Boolean) -> Unit,
    private val webAccount: WebAccount = WebAccount(dataDir),
) {
    // mpv's pipe handles one request at a time, so all calls share one thread.
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "mpv").apply { isDaemon = true } }
    private val mpvThread = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + mpvThread)
    private var player: MpvPlayer? = null
    private val relay by lazy { LiveRelay() }
    private var pending: Pair<PlayableStream, Double>? = null
    private var window = 0L
    /** Goes up with each video, so that a late answer about the last one is not taken for the new one. */
    @Volatile private var wanted = 0
    @Volatile private var loaded = 0
    private var loadedAt = 0L
    @Volatile private var closing = false
    /** Goes up when the canvas loses its window. mpv then exits by itself, which is not an error. */
    @Volatile private var windowsLost = 0
    @Volatile private var startedFrom: Long? = null

    var playback by mutableStateOf(Playback(volume = initialVolume))
        private set

    var playingId by mutableStateOf<String?>(null)
        private set

    /**
     * Makes the player black and quiet while [videoId] is on its way, so the last video does not go on under a new
     * title. Stopping mpv would take half a second, because it then also closes the speakers.
     */
    fun coverFor(videoId: String) {
        if (playingId == null || playingId == videoId) return
        frame.covered = true
        send { command("set_property", "pause", "yes") }
    }

    /** Gets the lists of a livestream ready before it is opened. */
    fun prepareLive(stream: PlayableStream.Hls) {
        relay.shorten(stream.playlist)
    }

    /** True while YouTube's own player shows the video instead of mpv. It has its own buttons. */
    var isOfficial by mutableStateOf(false)
        private set
    private val officialCanvas = Canvas().apply { background = Color.BLACK }
    /** The window of YouTube's own player. */
    val officialFrame = VideoFrame(officialCanvas)
    /** Hears the title and channel of the video in YouTube's own player. */
    var onOfficialTitle: ((videoId: String, title: String, channel: String) -> Unit)? = null
    /** Set by the page of the video. */
    var fullscreen = false
    private var pageWasFullscreen = false
    /** Hears which video the user picked inside YouTube's own player. */
    var onPicked: ((videoId: String) -> Unit)? = null
    private val officialPlayer = lazy {
        OfficialPlayer(
            webAccount, { state -> onMain { hear(state) } }, { id, problem -> onMain { if (isOfficial && playingId == id) officialFailed(problem) } },
            { id -> onMain { if (isOfficial) onPicked?.invoke(id) } }, log,
        )
    }
    private val official: OfficialPlayer? get() = if (isOfficial) officialPlayer.value else null

    /** Plays the video in YouTube's own player, which may show ads. */
    fun playOfficial(videoId: String, startSeconds: Double) {
        restoreSound()
        val volume = playback.volume
        playingId = videoId
        startedFrom = null
        pageWasFullscreen = false
        playback = playback.copy(waiting = true, ended = false, paused = false, position = startSeconds, duration = 0.0, buffered = 0.0, speed = 1.0)
        wanted++
        scope.launch {
            pending = null
            loadedAt = 0
            runCatching { player?.command("stop") }
        }
        frame.covered = false
        isOfficial = true
        log("Opening YouTube's own player")
        officialPlayer.value.play(Native.getComponentID(officialCanvas), videoId, startSeconds, volume, muted || volume == 0)
    }

    private fun hear(state: OfficialPlayer.State) {
        if (!isOfficial || playingId != state.videoId) return
        playback = playback.copy(
            position = state.position, duration = state.duration, paused = state.paused, waiting = state.waiting, ended = state.ended,
            volume = state.volume, muted = state.muted, speed = state.speed, buffered = 0.0,
        )
        if (state.title.isNotEmpty()) onOfficialTitle?.invoke(state.videoId, state.title, state.channel)
        // The page fills only its own window, so ours has to follow.
        if (state.fullscreen != pageWasFullscreen) {
            pageWasFullscreen = state.fullscreen
            if (state.fullscreen != fullscreen) onToggleFullscreen()
        }
    }

    private fun officialFailed(problem: OfficialPlayer.Problem) {
        closeOfficial()
        report(
            when (problem) {
                OfficialPlayer.Problem.NOT_ALLOWED -> "The owner of this video only lets it play on youtube.com."
                OfficialPlayer.Problem.SIGNED_OUT -> "YouTube has ended your sign-in for its website. Sign in again in Settings."
                OfficialPlayer.Problem.GONE -> "This video is not available."
                OfficialPlayer.Problem.OTHER -> "YouTube's own player could not open this video either."
            },
        )
    }

    private fun closeOfficial() {
        if (!isOfficial) return
        officialPlayer.value.stop()
        isOfficial = false
        if (pageWasFullscreen && fullscreen) onToggleFullscreen()
        pageWasFullscreen = false
    }

    private fun onMain(action: () -> Unit) {
        CoroutineScope(Dispatchers.Main).launch { action() }
    }

    /** Null while there is no video to show. */
    var place by mutableStateOf<VideoPlace?>(null)

    /** Handles clicks on the video instead of pausing it. */
    var onClick: (() -> Unit)? = null

    /** Hears when the user drags the video. A click then counts once the button is released. */
    var onDrag: VideoDrag? = null

    private var previewing: PlayableStream? = null
    @Volatile private var previewSound = false

    /** What the user chose. Previews have their own switch. */
    @Volatile private var muted = false

    /** Plays [stream] until [endPreview], or until the same video is opened. */
    fun preview(stream: PlayableStream, sound: Boolean = false) {
        play(stream, 0.0, System.nanoTime())
        previewing = stream
        hearPreview(sound)
    }

    /** Turns the sound of the preview on or off, and leaves the sound of real videos alone. */
    fun hearPreview(sound: Boolean) {
        previewSound = sound
        if (previewing != null) send { command("set_property", "mute", if (sound) "no" else "yes") }
    }

    /** Stops the preview, unless the user has [opened] that video, which then goes on. */
    fun endPreview(opened: Boolean) {
        if (previewing != null && !opened) stop()
    }

    private fun restoreSound() {
        if (previewing == null) return
        previewing = null
        send { command("set_property", "mute", if (muted) "yes" else "no") }
    }

    /** Parts to jump over once each. Going back to one plays it. */
    var skips by mutableStateOf(emptyList<Skip>())
        private set
    @Volatile private var skipped = emptySet<Skip>()

    /** The jump to tell the user about, or null once that is over. */
    var lastSkip by mutableStateOf<Skip?>(null)

    /** Adds [parts] that were found later. */
    fun alsoSkip(parts: List<Skip>) {
        skips = (skips + parts).sortedBy { it.from }
    }

    fun skipOver(parts: List<Skip>) {
        skipped = emptySet()
        lastSkip = null
        skips = parts
    }

    val canvas = object : Canvas() {
        override fun addNotify() {
            super.addNotify()
            val window = Native.getComponentID(this)
            val lostBefore = windowsLost
            scope.launch { start(window, lostBefore) }
        }

        override fun removeNotify() {
            windowsLost++
            super.removeNotify()
        }
    }.apply {
        background = Color.BLACK
        val mouse = object : MouseAdapter() {
            private var last: Point? = null
            private var pressedAt: Point? = null
            private var dragging: VideoDrag? = null

            // Windows also reports a move when something appears under a still pointer. Only real moves count.
            override fun mouseMoved(e: MouseEvent) {
                if (last != null && last != e.locationOnScreen) showControls()
                last = e.locationOnScreen
            }

            override fun mousePressed(e: MouseEvent) {
                requestFocusInWindow()
                if (e.button != MouseEvent.BUTTON1) return
                if (onDrag != null) {
                    pressedAt = e.locationOnScreen
                    return
                }
                onClick?.let { return it() }
                // As on YouTube, the second click of a double click undoes the pause of the first.
                togglePause()
                if (e.clickCount == 2) onToggleFullscreen()
            }

            override fun mouseDragged(e: MouseEvent) {
                val from = pressedAt ?: return
                val x = e.xOnScreen - from.x
                val y = e.yOnScreen - from.y
                // A hand is never quite still during a click.
                if (dragging == null && maxOf(abs(x), abs(y)) >= 5) dragging = onDrag?.also { it.begin() }
                dragging?.moveBy(x.dp, y.dp)
            }

            override fun mouseReleased(e: MouseEvent) {
                if (e.button != MouseEvent.BUTTON1 || pressedAt == null) return
                pressedAt = null
                dragging?.let {
                    dragging = null
                    return it.end()
                }
                onClick?.invoke()
            }

            override fun mouseWheelMoved(e: MouseWheelEvent) {
                // Otherwise Windows hands the same turn on to the windows around the video, which act on it again.
                e.consume()
                val scroll = onWheel
                if (scroll != null) scroll(e.preciseWheelRotation.toFloat()) else changeVolume(-5 * e.wheelRotation)
            }
        }
        addMouseListener(mouse)
        addMouseMotionListener(mouse)
        addMouseWheelListener(mouse)
    }

    val frame = VideoFrame(canvas)

    /** What the video shows now, for the page to draw. Only while [carried], and just before. */
    var still by mutableStateOf<StillPicture?>(null)
        private set

    /**
     * True while the page draws the video and the real one waits outside the screen. Windows shows the page and the video as two
     * windows, which never moved in exactly the same moment: strips appeared between them while scrolling.
     */
    var carried by mutableStateOf(false)
        private set

    /** True while the user holds the scrollbar. The page may move again at any moment. */
    var scrollbarHeld by mutableStateOf(false)

    /** True while the user drags the mini player. */
    var miniHeld by mutableStateOf(false)

    /** True while the menu lies over the page. The real video would hide it. */
    var menuOver by mutableStateOf(false)
    private val camera = WindowCamera()
    private val changing = Mutex()

    /** Held while a picture is taken, which goes wrong when the video moves meanwhile. */
    private val taking = Mutex()
    private var landing = false
    private var asideSince = 0L

    suspend fun takeStill() = taking.withLock {
        if (landing || !canvas.isDisplayable || frame.covered) return@withLock
        // Right after a move, Windows does not have the whole picture yet.
        delay(55 - (System.nanoTime() - asideSince) / 1_000_000)
        val window = Native.getComponentID(canvas)
        val missing = frame.missing
        still = withContext(Dispatchers.IO) {
            val start = System.nanoTime()
            runCatching {
                camera.take(window)?.let {
                    val image = Image.makeRaster(ImageInfo(it.width, it.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), it.pixels, it.width * 4)
                    StillPicture(image.toComposeImageBitmap(), it.skipped, (it.height * missing).roundToInt())
                }
            }.getOrNull()
                .also { if (measures) log("Still: ${(System.nanoTime() - start) / 1_000_000} ms") }
        } ?: still
    }

    /**
     * Hands the video to the page, before it scrolls. Finishes even if the caller has given up, so that it is never
     * half done. With [whole], it also waits for the part of the video that was cut off, because scrolling up shows it.
     */
    suspend fun lift(whole: Boolean = false) {
        // A second turn of the wheel waits for the same picture as the first one.
        if (carried && (landing || !changing.isLocked) || isOfficial || fullscreen) return
        withContext(NonCancellable) {
            changing.withLock {
                if (carried || isOfficial) return@withLock
                val wasCut = frame.missing > 0 || !frame.isInView
                if (frame.isInView) {
                    takeStill()
                    if (still == null) return@withLock
                    // Until the page with the picture is on the screen.
                    repeat(2) { withFrameNanos { } }
                    delay(20)
                }
                frame.goAside()
                asideSince = System.nanoTime()
                carried = true
                if (whole && wasCut) takeStill()
            }
        }
    }

    /** Brings the real video back, where it belongs now. Can be cancelled when the page scrolls again. */
    suspend fun land() = changing.withLock {
        if (!carried) return@withLock
        landing = true
        try {
            taking.withLock { frame.settle() }
            // Nobody sees how it moves and is drawn anew there.
            delay(45)
            putDown()
        } finally {
            if (carried) {
                frame.spread()
                asideSince = System.nanoTime()
            }
            landing = false
        }
    }

    /** At once, for when the page with the video closes. */
    fun putDown() {
        if (!carried) return
        frame.comeBack()
        carried = false
        still = null
    }

    /** Goes up whenever the controls should appear over a full-screen video. */
    var controlsWanted by mutableIntStateOf(0)
        private set

    /** Scrolls the page around the video. Without it, the wheel changes the volume. */
    var onWheel: ((Float) -> Unit)? = null

    /** WebVTT text to show over the video, or null for none. */
    @Volatile var subtitles: String? = null
    private var shownSubtitles: String? = null

    /** True while a list such as the speeds is open. It then gets the keys. */
    var menuOpen by mutableStateOf(false)

    /** The part of the settings that is open over the video. Unlike other menus it has no window of its own. */
    var menu by mutableStateOf<PlayerSetting?>(null)

    fun showControls() {
        controlsWanted++
    }

    fun showPointer(visible: Boolean) {
        canvas.cursor = if (visible) Cursor.getDefaultCursor() else noPointer
    }

    internal val noPointer by lazy {
        Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(), "none")
    }

    /** [openedAt] is when the user opened the video, from [System.nanoTime]. */
    fun play(stream: PlayableStream, startSeconds: Double, openedAt: Long? = null) {
        val alreadyPlaying = previewing === stream && playingId == stream.details.id
        restoreSound()
        closeOfficial()
        if (alreadyPlaying) return
        if (stream.details.id != playingId) startedFrom = openedAt
        playingId = stream.details.id
        playback = playback.copy(waiting = true, ended = false, position = startSeconds, duration = stream.details.durationSeconds.toDouble())
        wanted++
        scope.launch {
            pending = stream to startSeconds
            if (player == null && window != 0L) start(window, windowsLost) else loadPending()
        }
    }

    /** Gets the decoder and the speakers ready with a silent, hidden moment of [stream]. Real videos go first. */
    fun warmUp(stream: PlayableStream.Direct) {
        scope.launch {
            val video = wanted
            if (closing || playingId != null || pending != null) return@launch
            val mpv = player ?: return@launch
            runCatching { mpv.rehearse(stream.videoUrl, stream.audioUrl) }
            delay(5_000)
            if (video == wanted && player === mpv) runCatching { mpv.command("stop") }
        }
    }

    /** Ends the video. mpv stays ready for the next one. */
    fun stop() {
        if (playingId == null) return
        restoreSound()
        closeOfficial()
        playingId = null
        frame.covered = false
        startedFrom = null
        skipOver(emptyList())
        loop(null)
        wanted++
        playback = playback.copy(position = 0.0, duration = 0.0, waiting = true, ended = false, paused = false)
        scope.launch {
            pending = null
            loadedAt = 0
            runCatching { player?.command("stop") }
        }
    }

    fun togglePause() = official?.togglePause() ?: send {
        if (playback.ended) command("seek", 0, "absolute")
        command("set_property", "pause", if (playback.ended) "no" else if (playback.paused) "no" else "yes")
    }

    fun seekTo(seconds: Double) {
        playback = playback.copy(position = seconds, ended = false)
        official?.let { return it.seekTo(seconds) }
        send { command("seek", seconds, "absolute") }
    }

    fun seekBy(seconds: Double) = official?.seekBy(seconds) ?: send { command("seek", seconds, "relative") }
    fun setVolume(volume: Int) {
        official?.setVolume(volume.coerceIn(0, 100))
        // mpv follows, so that the next video is as loud.
        send { command("set_property", "volume", volume.coerceIn(0, 100)) }
    }
    fun changeVolume(by: Int) = setVolume(playback.volume + by)
    fun toggleMute() {
        muted = !muted
        official?.setMuted(muted)
        send { command("set_property", "mute", if (muted) "yes" else "no") }
    }
    fun changeSpeed(by: Double) = setSpeed((playback.speed + by).coerceIn(0.25, 4.0))
    /** What the user chose. mpv's own speed also changes while it hurries through silence. */
    @Volatile private var chosenSpeed = 1.0
    fun setSpeed(speed: Double) {
        official?.let { return it.setSpeed(speed.coerceAtMost(2.0)) } // YouTube allows no more.
        chosenSpeed = speed
        send { setSpeed(speed) }
    }

    @Volatile private var sound = Sound()
    @Volatile private var soundIsLive = false

    fun tune(sound: Sound, live: Boolean) {
        if (this.sound == sound && soundIsLive == live) return
        this.sound = sound
        soundIsLive = live
        send { applySound() }
    }

    private fun MpvPlayer.applySound() =
        runCatching { setSound(sound.filters(soundIsLive), sound.skipSilence && !soundIsLive, chosenSpeed, dataDir) }.onFailure { log("Sound could not be changed: $it") }

    @Volatile private var section: Section? = null

    /** Repeats [section] until this gets null. */
    fun loop(section: Section?) {
        if (this.section == section) return
        this.section = section
        send { applyLoop() }
        if (section != null && playback.position !in section.from..section.to) seekTo(section.from)
    }

    private fun MpvPlayer.applyLoop() {
        command("set_property", "ab-loop-a", section?.from ?: "no")
        command("set_property", "ab-loop-b", section?.to ?: "no")
    }

    /** Saves the picture being shown, with its subtitles, in the video's own size. */
    fun saveScreenshot(file: File, onDone: (Boolean) -> Unit) {
        scope.launch {
            val saved = runCatching {
                file.parentFile.mkdirs()
                player!!.command("screenshot-to-file", file.absolutePath, "subtitles")
            }.onFailure { log("Screenshot failed: $it") }.isSuccess && file.isFile
            withContext(Dispatchers.Main) { onDone(saved) }
        }
    }

    fun toggleFullscreen() {
        // YouTube's own player has its own button for it, and only hears Escape when that was used.
        if (!isOfficial || fullscreen) onToggleFullscreen()
    }

    fun close() {
        closing = true
        if (officialPlayer.isInitialized()) officialPlayer.value.close()
        webAccount.close()
        scope.launch {
            player?.close()
            player = null
            scope.cancel()
            executor.shutdown()
        }
    }

    private fun start(window: Long, lostBefore: Int) {
        if (closing || windowsLost != lostBefore) return
        this.window = window
        // The canvas gets a new window when it returns after an error message, and the old player is tied to the old one.
        player?.close()
        player = null
        dataDir.mkdirs()
        try {
            player = MpvPlayer(
                mpvPath,
                File(dataDir, "player.log"),
                listOf(
                    "--wid=$window", "--keep-open=yes", "--volume=${playback.volume}", "--volume-max=100",
                    "--mute=${if (if (previewing != null) !previewSound else muted) "yes" else "no"}",
                    "--sub-auto=no",
                    "--gpu-shader-cache-dir=${File(dataDir, "shaders").absolutePath}",
                ),
            )
        } catch (e: Exception) {
            if (closing || windowsLost != lostBefore) return
            report("The video player could not start: ${e.message}")
            return
        }
        if (!sound.isPlain || chosenSpeed != 1.0) player?.applySound()
        if (section != null) runCatching { player?.applyLoop() }
        loadPending()
        scope.launch { watch(window, lostBefore) }
    }

    /** For development, like [FrameMeter]. */
    private val measures = System.getProperty("youthoob.frames") == "true"
    private val sync = SyncKeeper()

    private fun loadPending() {
        val mpv = player ?: return
        val (stream, startSeconds) = pending ?: return
        pending = null
        loaded = wanted
        val fast = sync.startsFast(chosenSpeed, sound.skipSilence && !soundIsLive)
        sync.started(fast)
        when (stream) {
            is PlayableStream.Direct -> mpv.load(stream.videoUrl, stream.audioUrl, startSeconds, quality = stream.quality, fast = fast)
            is PlayableStream.Hls -> {
                val playlist = File(dataDir, "current.m3u8").apply { writeText(if (stream.details.isLive) relay.shorten(stream.playlist).also(relay::keepOnly) else stream.playlist) }
                mpv.load(playlist.absolutePath, null, startSeconds, quickStart = true, quality = stream.quality, fast = fast)
            }
        }
        shownSubtitles = null // A new file starts without any.
        mpv.command("set_property", "pause", "no")
        loadedAt = System.currentTimeMillis()
    }

    private suspend fun watch(window: Long, lostBefore: Int) {
        val mpv = player ?: return
        while (scope.isActive && player === mpv) {
            var pause = 200L
            try {
                val video = loaded
                // Repeated because mpv can replace its window.
                mpv.passInputTo(window)
                val position = mpv.number("time-pos")
                val now = playback.copy(
                    position = position ?: playback.position,
                    duration = mpv.number("duration") ?: playback.duration,
                    paused = mpv.text("pause") == "true",
                    waiting = position == null || mpv.text("paused-for-cache") == "true" || mpv.text("seeking") == "true",
                    // Just after a change of video, mpv can still be answering about the end of the last one.
                    ended = position != null && System.currentTimeMillis() - loadedAt > 700 && mpv.text("eof-reached") == "true",
                    volume = mpv.number("volume")?.toInt() ?: playback.volume,
                    muted = mpv.text("mute") == "true",
                    speed = chosenSpeed,
                    saved = mpv.secondsSaved(),
                    buffered = mpv.number("demuxer-cache-time") ?: 0.0,
                )
                val current = withContext(Dispatchers.Main) {
                    (playingId != null && video == wanted).also {
                        if (it) playback = now
                        if (it && loadedAt > 0 && !now.waiting) frame.covered = false
                    }
                }
                if (!current) {
                    delay(if (playingId == null) 500L else 50L)
                    continue
                }
                if (now.waiting) pause = 60
                if (position != null) {
                    updateSubtitles(mpv)
                    skipSegments(mpv, position)
                    if (measures) log("Sync: ${((mpv.soundAhead() ?: 0.0) * 1000).toInt()} ms apart at ${now.speed}x")
                    if (!now.waiting && !now.paused && !now.ended) when (sync.check(mpv.picturesNeeded(), mpv.soundAhead())) {
                        SyncKeeper.Help.FASTER_DECODER -> {
                            log("Changing to the faster decoder")
                            mpv.decodeFaster()
                        }
                        SyncKeeper.Help.CATCH_UP -> {
                            log("The picture was behind the sound and catches up")
                            mpv.catchUp()
                        }
                        SyncKeeper.Help.NONE -> Unit
                    }
                }
                val opened = startedFrom
                if (opened != null && loadedAt > 0 && !now.waiting && now.position > 0) {
                    startedFrom = null
                    val millis = (System.nanoTime() - opened) / 1_000_000
                    log("Playing $millis ms after opening")
                }

                val sinceLoad = System.currentTimeMillis() - loadedAt
                if (loadedAt > 0 && sinceLoad > 1_500 && mpv.text("idle-active") == "true") {
                    loadedAt = 0
                    report("This video could not be played.", linksFailed = true)
                }
            } catch (e: Exception) {
                if (!closing && windowsLost == lostBefore) {
                    log("Player problem: $e")
                    if (player === mpv) player = null // Trying again starts a new one.
                    mpv.close()
                    if (playingId != null) report("The video player stopped unexpectedly.")
                }
                return
            }
            delay(pause)
        }
    }

    private suspend fun skipSegments(mpv: MpvPlayer, position: Double) {
        val skip = skips.firstOrNull { position >= it.from && position < it.to - 0.5 && it !in skipped } ?: return
        skipped = skipped + skip
        mpv.command("seek", skip.to, "absolute")
        withContext(Dispatchers.Main) { lastSkip = skip }
    }

    private fun updateSubtitles(mpv: MpvPlayer) {
        val wanted = subtitles
        if (wanted == shownSubtitles) return
        if (shownSubtitles != null) runCatching { mpv.command("sub-remove") }
        shownSubtitles = wanted
        if (wanted == null) return
        val file = File(dataDir, "current.vtt").apply { writeText(wanted) }
        runCatching { mpv.command("sub-add", file.absolutePath, "select") }.onFailure { log("Subtitles failed: $it") }
    }

    private fun report(message: String, linksFailed: Boolean = false) {
        log(message)
        onMain { onError(message, linksFailed) }
    }

    private fun send(action: MpvPlayer.() -> Unit) {
        scope.launch { runCatching { player?.action() } }
    }
}

/** A picture of the video that starts at row [skipped]. Something else is above row [hidden]. */
class StillPicture(val image: ImageBitmap, val skipped: Int, val hidden: Int)

/**
 * The native window that shows the video. Compose cannot crop it, so it shrinks as the page scrolls, and the video never
 * covers the search bar. Sizes are in the units of the page, before any display scaling.
 */
class VideoFrame(private val canvas: Canvas) : Panel(null) {
    private class Spot(val bounds: Rectangle, val height: Int, val hidden: Int, val corner: Int, val roundBelow: Boolean = true) {
        fun isLike(other: Spot?) = other != null && bounds == other.bounds && height == other.height && hidden == other.hidden && corner == other.corner &&
            roundBelow == other.roundBelow
    }

    private var hiddenAbove = 0
    private var fullHeight = 0
    private var latest: Spot? = null
    private var behind = false

    val isInView get() = latest.let { it != null && it.bounds.width > 1 && it.bounds.height > 0 }

    private val cover = Canvas().apply {
        background = Color.BLACK
        isVisible = false
    }

    /** Puts black over the picture. */
    var covered: Boolean
        get() = cover.isVisible
        set(value) {
            if (cover.isVisible != value) cover.isVisible = value
        }

    init {
        background = Color.BLACK
        add(cover) // The first one is on top.
        add(canvas)
    }

    /**
     * Shows the video at this place, without its top [hiddenAbove]. The page calls this while it is being laid out, but
     * appears on the screen only later. Moving the video at once tore it away from the page.
     */
    fun show(x: Int, y: Int, width: Int, height: Int, hiddenAbove: Int, corner: Int = 0, roundBelow: Boolean = true) {
        val hidden = hiddenAbove.coerceIn(0, height)
        val spot = Spot(Rectangle(x, y, width, height - hidden), height, hidden, corner, roundBelow)
        if (spot.isLike(latest)) return
        latest = spot
        if (behind) return
        // Runs once this layout has been drawn, so that the page and the video reach the screen together.
        EventQueue.invokeLater { if (latest === spot && !behind) move(spot) }
    }

    private fun move(spot: Spot) {
        hiddenAbove = spot.hidden
        fullHeight = spot.height
        // The picture and its frame move together. Moving them one by one made the video jump.
        // Whatever the picture does not cover is white for a moment, so the frame must never be the larger one.
        val shrinks = spot.bounds.width < width
        if (shrinks) bounds = spot.bounds
        canvas.setBounds(0, -spot.hidden, spot.bounds.width, spot.height)
        cover.setBounds(0, -spot.hidden, spot.bounds.width, spot.height)
        if (!shrinks) bounds = spot.bounds
        round(spot)
    }

    /** How much of the video is cut off at its top, from 0 to 1. */
    val missing get() = if (fullHeight > 0) hiddenAbove / fullHeight.toFloat() else 0f

    /**
     * Goes to a window outside the screen, while the page draws the video itself. Behind the page would be simpler, but
     * Windows then takes pictures of the page instead of the video.
     */
    fun goAside() {
        val window = SwingUtilities.getWindowAncestor(this) ?: return
        if (!isDisplayable) return
        val stage = stage ?: JWindow().apply {
            focusableWindowState = false
            background = Color.BLACK
        }.also { stage = it }
        // As large as the real window, so that the video keeps its place and nothing has to move.
        stage.setBounds(-7_000, 0, window.width, window.height)
        if (!stage.isVisible) stage.isVisible = true
        behind = true
        val scale = graphicsConfiguration.defaultTransform.scaleX
        val child = ChildWindow(Native.getComponentID(this))
        val now = child.place
        // The page counts from another corner than Windows does.
        val left = now.x - (bounds.x * scale).roundToInt()
        val top = now.y - (bounds.y * scale).roundToInt()
        comeHome = { child.returnTo(ChildWindow.Place((bounds.x * scale).roundToInt() + left, (bounds.y * scale).roundToInt() + top)) }
        child.visit(Native.getWindowID(stage))
        spread()
    }

    /** Shows the whole video, because Windows takes no picture of the parts that are cut off. */
    fun spread() {
        latest?.let { move(Spot(Rectangle(it.bounds.x, it.bounds.y, it.bounds.width, it.height), it.height, 0, 0)) }
    }

    /** Takes the place and the size that the page has for it now. */
    fun settle() {
        latest?.let(::move)
    }

    fun comeBack() {
        settle()
        comeHome?.invoke()
        comeHome = null
        behind = false
    }

    private var stage: JWindow? = null
    private var comeHome: (() -> Unit)? = null

    private var rounded: List<Int>? = null

    /** Cuts the corners off. Windows does this for a whole window, so it needs a new shape whenever the size changes. */
    private fun round(spot: Spot) {
        val scale = graphicsConfiguration?.defaultTransform?.scaleX ?: return
        fun pixels(size: Int) = (size * scale).roundToInt()
        val shape = listOf(pixels(width), pixels(height), pixels(spot.hidden), pixels(spot.corner), if (spot.roundBelow) 0 else pixels(spot.corner))
        if (shape == rounded || !isDisplayable) return
        rounded = shape
        runCatching {
            val (width, height, above, radius, below) = shape
            val region = if (radius == 0) null else {
                Function.getFunction("gdi32", "CreateRoundRectRgn").invokePointer(arrayOf(0, -above, width + 1, height + 1 + below, radius * 2, radius * 2))
            }
            // Windows owns the shape from here on.
            Function.getFunction("user32", "SetWindowRgn").invokeInt(arrayOf(Pointer(Native.getComponentID(this)), region, 1))
        }
    }

    /** Waits just outside the window. It keeps its size, because mpv needs one. */
    fun hideAway() = show(-4, 0, 1, 1, 0)

    override fun doLayout() {
        canvas.setBounds(0, -hiddenAbove, width, fullHeight)
        cover.setBounds(0, -hiddenAbove, width, fullHeight)
    }
}
