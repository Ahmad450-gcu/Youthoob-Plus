package youthoob.desktop

import youthoob.core.SkipKind
import youthoob.shared.PageBehind
import youthoob.shared.floatingPane
import youthoob.shared.LocalSkin
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop

/** Keeps the open video going, whichever screen is showing. */
@Composable
fun PlaybackSession(watch: Screen.Watch, state: AppState, player: PlayerController) {
    val stream = watch.stream
    LaunchedEffect(Unit) { player.coverFor(watch.videoId) }
    val official = watch.official
    LaunchedEffect(official) {
        // Goes on from where the ad-free player stopped, if it got that far.
        if (official) player.playOfficial(watch.videoId, watch.position)
    }
    DisposableEffect(Unit) {
        player.onOfficialTitle = { id, title, channel -> state.nameOfficial(watch, id, title, channel) }
        player.onPicked = { id -> state.openVideo(id, null) }
        onDispose {
            player.onOfficialTitle = null
            player.onPicked = null
        }
    }
    LaunchedEffect(stream) {
        if (stream != null) {
            // Keep the position when only the links or the quality changed.
            val sameVideo = player.playingId == watch.videoId
            val position = if (stream.details.isLive) 0.0 else if (sameVideo) player.playback.position else watch.position
            player.play(stream, position, watch.openedAt)
        }
    }
    LaunchedEffect(watch) { state.reportWatching(watch, player) }
    val skips = state.settings.current.skips
    val isLive = stream?.details?.isLive
    LaunchedEffect(watch, skips, isLive) {
        val marked = if (isLive == false) state.partsToSkip(watch.videoId, skips) else emptyList()
        player.skipOver(marked)
        if (SkipKind.SPONSOR !in skips || isLive != false || marked.any { it.kind == SkipKind.SPONSOR }) return@LaunchedEffect
        // Only once the video plays, so that this cannot slow down its start.
        snapshotFlow { player.playingId == watch.videoId && !player.playback.waiting }.first { it }
        player.alsoSkip(state.findSponsors(watch))
    }
    val sound = state.settings.current.sound
    LaunchedEffect(sound, isLive) { player.tune(sound, isLive == true) }
    LaunchedEffect(watch.section) { player.loop(watch.section?.takeIf { it.loops }) }
    val showDislikes = state.settings.current.showDislikes
    // Only once the video plays, so that this cannot slow down its start.
    val started = player.playingId == watch.videoId && !player.playback.waiting
    LaunchedEffect(showDislikes, started) { if (showDislikes && started) state.loadDislikes(watch) }
    LaunchedEffect(player.lastSkip) {
        delay(5_000)
        player.lastSkip = null
    }
    LaunchedEffect(watch.subtitleText) { player.subtitles = watch.subtitleText }

    if (watch.isShort) {
        // Shorts repeat until the user moves on.
        val over = player.playback.ended && player.playingId == watch.videoId
        LaunchedEffect(over) { if (over) player.togglePause() }
    }
    val next = state.nextAfter(watch)
    val ended = player.playback.ended && player.playingId == watch.videoId
    val autoplay = state.settings.current.autoplay
    LaunchedEffect(ended, autoplay, next?.id) {
        watch.countdown = null
        if (!ended || state.sleep.endsHere() || !autoplay || next == null) return@LaunchedEffect
        for (seconds in 5 downTo 1) {
            watch.countdown = seconds
            delay(1_000)
        }
        watch.countdown = null
        state.playNext(watch)
    }
    val mini = state.isMini
    LaunchedEffect(mini) {
        // There is nothing to go on with after a failure or the end.
        if (mini && (watch.isShort || !state.settings.current.miniPlayer || ended || watch.error != null)) state.closePlayer()
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }
}

/**
 * Keeps the video over the place that the page has for it. The video is above every screen and is never taken away,
 * because that would close mpv. It is moved while the page is being placed.
 * While the page scrolls, the page draws the video itself, see [PlayerController.carried].
 */
@Composable
fun PlayerLayer(player: PlayerController) {
    val place = player.place
    val scroll = place?.scroll
    val density = LocalDensity.current
    LaunchedEffect(player, scroll) {
        // A new page starts with the real video.
        player.putDown()
        // For everything else that moves the page. The wheel and the scrollbar do this before it moves, see SmoothWheel
        // and CarriedScrollbar.
        if (scroll != null) snapshotFlow { scroll.isScrollInProgress to scroll.value }.drop(1).collect { player.lift() }
    }
    val carried = player.carried
    LaunchedEffect(player, scroll, carried) {
        if (!carried) return@LaunchedEffect
        launch {
            while (true) {
                // Nobody sees it below the page. mpv goes on, because of the sound.
                val inView = scroll == null || scroll.value < with(density) { (place.above + place.height).toPx() }
                if (inView) player.takeStill()
                delay(if (!inView) 30 else if (player.playback.paused) 100 else 1)
            }
        }
        // The position counts too: some ways to move the page are over before they show as scrolling.
        snapshotFlow { Triple(scroll?.isScrollInProgress == true, player.scrollbarHeld || player.menuOver || player.miniHeld, scroll?.value) }.collectLatest { (moving, held, _) ->
            if (moving || held) return@collectLatest
            delay(140)
            player.land()
        }
    }
    Spacer(
        Modifier.layout { measurable, _ ->
            val nothing = measurable.measure(Constraints.fixed(0, 0))
            layout(0, 0) {
                val (frame, other) = if (player.isOfficial) player.officialFrame to player.frame else player.frame to player.officialFrame
                other.hideAway()
                if (place == null) {
                    frame.hideAway()
                } else {
                    // Reading the scroll position here repeats only this step while scrolling.
                    val scrolled = place.scroll?.value?.toDp() ?: 0.dp
                    val hidden = (scrolled - place.above).coerceAtLeast(0.dp)
                    frame.show(
                        place.x.value.roundToInt(), (place.y - (scrolled - hidden)).value.roundToInt(), place.width.value.roundToInt(),
                        ceil(place.height.value).toInt(), hidden.value.roundToInt(), place.corner.value.roundToInt(),
                        place.roundBelow,
                    )
                }
                nothing.place(0, 0)
            }
        },
    )
}

/** Draws the video while [PlayerController.carried]. */
fun Modifier.drawsVideo(player: PlayerController) = drawBehind {
    player.still?.let {
        val first = maxOf(it.hidden, it.skipped)
        val rows = it.image.height - first
        val scale = size.height / it.image.height
        if (rows > 0) drawImage(
            it.image, srcOffset = IntOffset(0, first - it.skipped), srcSize = IntSize(it.image.width, rows),
            dstOffset = IntOffset(0, (first * scale).roundToInt()), dstSize = IntSize(size.width.roundToInt(), (rows * scale).roundToInt()),
        )
    }
}

private val MiniWidth = 400.dp
private val MiniVideoHeight = 224.dp
private val MiniBarHeight = 60.dp
private val MiniMargin = 16.dp
private val MiniCorner = 12.dp

/** Where the mini player is, as parts of the way from left to right and from top to bottom, so that it fits any window. */
data class MiniSpot(val x: Float = 1f, val y: Float = 1f)

/** The page draws the video while it is dragged, as it does while it scrolls. */
private class MiniDrag(private val state: AppState, private val player: PlayerController, private val scope: CoroutineScope) : VideoDrag {
    /** How far the mini player can go in this window. */
    var roomX = 1.dp
    var roomY = 1.dp
    private var from = MiniSpot()
    private var x = 0.dp
    private var y = 0.dp
    private var lifted = false

    override fun begin() {
        from = state.miniSpot
        x = 0.dp
        y = 0.dp
        lifted = false
        player.miniHeld = true
        scope.launch {
            player.lift(whole = true)
            lifted = true
            move()
        }
    }

    override fun moveBy(x: Dp, y: Dp) {
        this.x = x
        this.y = y
        if (lifted) move()
    }

    private fun move() {
        state.miniSpot = MiniSpot((from.x + x / roomX).coerceIn(0f, 1f), (from.y + y / roomY).coerceIn(0f, 1f))
    }

    override fun end() {
        player.miniHeld = false
    }
}

/** The video in the corner, with its title and the main buttons below. It can be dragged to any place in the window. */
@Composable
fun MiniPlayer(watch: Screen.Watch, state: AppState, player: PlayerController, behind: PageBehind? = null) {
    val playback = player.playback
    val scope = rememberCoroutineScope()
    val drag = remember(player) { MiniDrag(state, player, scope) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        drag.roomX = (maxWidth - MiniWidth - MiniMargin * 2).coerceAtLeast(1.dp)
        drag.roomY = (maxHeight - MiniVideoHeight - MiniBarHeight - MiniMargin * 2).coerceAtLeast(1.dp)
        // Whole units, because the window of the video has no others.
        val x = (MiniMargin + drag.roomX * state.miniSpot.x).value.roundToInt().dp
        val y = (MiniMargin + drag.roomY * state.miniSpot.y).value.roundToInt().dp
        SideEffect {
            player.place = if (watch.error == null) VideoPlace(x, y, MiniWidth, MiniVideoHeight, corner = MiniCorner, roundBelow = false) else null
        }
        DisposableEffect(Unit) {
            player.onClick = state::expand
            player.onDrag = drag
            onDispose {
                player.onClick = null
                player.onDrag = null
                player.miniHeld = false
            }
        }
        // It moves under the mouse, so the way is measured in the window.
        val self = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val shape = RoundedCornerShape(MiniCorner)
        val skin = LocalSkin.current
        Column(
            Modifier.offset(x, y).width(MiniWidth).onGloballyPositioned { self[0] = it }.pointerInput(drag) {
                fun inWindow(place: Offset) = self[0]?.takeIf { it.isAttached }?.localToRoot(place) ?: place
                var start = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        start = inWindow(it)
                        drag.begin()
                    },
                    onDragEnd = drag::end, onDragCancel = drag::end,
                ) { change, _ ->
                    change.consume()
                    val way = inWindow(change.position) - start
                    drag.moveBy(way.x.toDp(), way.y.toDp())
                }
            }.clip(shape).then(if (skin != null) Modifier.floatingPane(skin, behind, shape) else Modifier.background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)),
        ) {
            Box(Modifier.fillMaxWidth().height(MiniVideoHeight).background(Color.Black).drawsVideo(player), Alignment.Center) {
                watch.error?.let { Text(it, Modifier.padding(16.dp), Color.White) }
            }
            val done = if (playback.duration > 0) (playback.position / playback.duration).toFloat().coerceIn(0f, 1f) else 0f
            LinearProgressIndicator({ done }, Modifier.fillMaxWidth().height(3.dp), drawStopIndicator = {}, gapSize = 0.dp)
            Row(Modifier.fillMaxWidth().height(MiniBarHeight - 3.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClickLabel = "Open the video") { state.expand() }) {
                    Text(
                        watch.countdown?.let { "Next video in $it" } ?: watch.stream?.details?.title ?: watch.summary?.title.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        watch.stream?.details?.channel ?: watch.summary?.channel.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(player::togglePause) {
                    when {
                        playback.ended -> Icon(Icons.Default.Replay, "Play again")
                        playback.paused -> Icon(Icons.Default.PlayArrow, "Play")
                        else -> Icon(Icons.Default.Pause, "Pause")
                    }
                }
                if (state.nextAfter(watch) != null) IconButton({ state.playNext(watch) }) { Icon(Icons.Default.SkipNext, "Next") }
                IconButton(state::expand) { Icon(Icons.Default.OpenInFull, "Open the video", Modifier.size(18.dp)) }
                IconButton(state::closePlayer) { Icon(Icons.Default.Close, "Close the player") }
            }
        }
    }
}
