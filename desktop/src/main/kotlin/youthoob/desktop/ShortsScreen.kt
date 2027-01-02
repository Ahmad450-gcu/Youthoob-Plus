package youthoob.desktop

import youthoob.shared.LocalSkin
import youthoob.shared.skinEdge
import youthoob.shared.skinPanel
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlinx.coroutines.delay
import youthoob.core.Comment
import youthoob.core.Rating
import youthoob.core.formatCount

/** Vertical videos, one at a time. The wheel, the arrow keys, and the round buttons go to the next one. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ShortsScreen(page: Screen.Shorts, state: AppState, player: PlayerController) {
    LaunchedEffect(page) { if (page.videos.isEmpty()) state.loadMore(page) }
    val turned = remember { WheelStep { state.moveShort(it) } }
    DisposableEffect(Unit) {
        player.onWheel = turned::turn
        onDispose {
            player.onWheel = null
            player.place = null
        }
    }
    val watch = page.watch
    val error = page.error
    if (watch == null) return Centered { if (error != null) ErrorMessage(error) { state.loadMore(page) } else CircularProgressIndicator() }

    // The pictures slide, and the video appears once it stands still and has something to show.
    val slide = remember { Animatable(page.index.toFloat()) }
    LaunchedEffect(page.index) { slide.animateTo(page.index.toFloat(), tween(260, easing = FastOutSlowInEasing)) }
    var started by remember(watch) { mutableStateOf(false) }
    val showsPicture = player.playingId == watch.videoId && !player.playback.waiting
    LaunchedEffect(watch, showsPicture) { if (showsPicture) started = true }

    BoxWithConstraints(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Scroll) { turned.turn(it.changes.first().scrollDelta.y) }) {
        val density = LocalDensity.current
        var origin by remember { mutableStateOf(Offset.Zero) }
        val height = (maxHeight - 40.dp).value.toInt().div(4).times(4).dp
        val width = (height * 9 / 16).value.toInt().div(4).times(4).dp
        val step = height + 16.dp
        val panel = if (page.showsComments) 400.dp else 0.dp
        val x = (maxWidth - width - panel) / 2
        val y = 8.dp
        // YouTube writes the channel and title beside the video. In a narrow window they go over it.
        val beside = (x - 40.dp).takeIf { it >= 220.dp }
        Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { origin = it.positionInRoot() }) {
            for (index in (page.index - 1)..(page.index + 1)) {
                val video = page.videos.getOrNull(index) ?: continue
                key(video.id) {
                    ShortPicture(
                        video.id,
                        Modifier.offset { IntOffset(x.roundToPx(), (y + step * (index - slide.value)).roundToPx()) }.size(width, height)
                            .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }
            val problem = watch.error
            if (problem != null) {
                Box(Modifier.offset(x, y).size(width, height).background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(12.dp)), Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) { ErrorMessage(problem, { state.openOutside(watch) }, state.signInFor(watch)) { state.retry(watch) } }
                }
            }
            val still = !slide.isRunning
            val place = if (problem != null || !started || !still) null else with(density) {
                VideoPlace(origin.x.toDp() + x, origin.y.toDp() + y, width, height, corner = 12.dp)
            }
            SideEffect { player.place = place }
            if (still && problem == null && !watch.official) {
                Box(Modifier.offset(x, y).size(width, height)) { ShortOverlay(watch, player, width) { if (beside == null) ShortText(watch, state) } }
            }
            if (beside != null) Box(Modifier.offset(16.dp, y).size(minOf(beside, 360.dp), height), Alignment.BottomStart) { ShortText(watch, state) }
            Actions(page, watch, state, Modifier.offset(x + width + 16.dp, y).height(height))
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp), Arrangement.spacedBy(16.dp)) {
                RoundButton(Icons.Default.ArrowUpward, "Previous Short", enabled = page.index > 0) { state.moveShort(-1) }
                RoundButton(Icons.Default.ArrowDownward, "Next Short", enabled = page.index < page.videos.lastIndex) { state.moveShort(1) }
            }
        }
        if (page.showsComments) CommentPanel(page, watch, state, Modifier.offset(x + width + 96.dp, y).size(minOf(panel, maxWidth - x - width - 190.dp).coerceAtLeast(240.dp), height))
    }
}

/** How far the Short is, with [text] above that, and the buttons at its top while the mouse moves. */
@Composable
private fun ShortOverlay(watch: Screen.Watch, player: PlayerController, width: Dp, text: @Composable () -> Unit) {
    var controls by remember { mutableStateOf(false) }
    LaunchedEffect(player.controlsWanted, player.playback.paused) {
        controls = player.controlsWanted > 0 || player.playback.paused
        if (!player.playback.paused) {
            delay(2_500)
            controls = false
        }
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        if (controls) Popup(Alignment.TopStart, properties = PopupProperties(focusable = false)) {
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
                val dark = Color.Black.copy(alpha = 0.45f)
                RoundButton(if (player.playback.paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (player.playback.paused) "Play" else "Pause", 44.dp, dark, onClick = player::togglePause)
                RoundButton(if (player.playback.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, if (player.playback.muted) "Unmute" else "Mute", 44.dp, dark, onClick = player::toggleMute)
            }
        }
        Popup(Alignment.BottomStart, properties = PopupProperties(focusable = false)) {
            Column(Modifier.width(width).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))), RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))) {
                text()
                val done = if (player.playback.duration > 0) (player.playback.position / player.playback.duration).toFloat().coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth(done).height(3.dp).background(LocalSkin.current?.accentOverVideo ?: MaterialTheme.colorScheme.primary))
            }
        }
    }
}

/** Whose Short it is, and its title. */
@Composable
private fun ShortText(watch: Screen.Watch, state: AppState) {
    val details = watch.stream?.details
    val channel = details?.channel ?: watch.summary?.channel.orEmpty()
    val channelId = details?.channelId ?: watch.summary?.channelId
    val content = LocalContentColor.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f, fill = false).channelLink(channelId, state), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(watch.page.channelAvatarUrl, channel, 36.dp)
                Text(channel, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (channelId != null) {
                val subscribed = state.subscriptions[channelId] == true
                val other = if (content.luminance() > 0.5f) Color.Black else Color.White
                PillButton(
                    if (subscribed) "Subscribed" else "Subscribe", { state.toggleSubscription(channelId) },
                    if (subscribed) content.copy(alpha = 0.2f) else content, if (subscribed) content else other, height = 32.dp,
                )
            }
        }
        Text(linkedText(details?.title ?: watch.summary?.title.orEmpty(), state::openLink) {}, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Actions(page: Screen.Shorts, watch: Screen.Watch, state: AppState, modifier: Modifier) {
    @Composable
    fun action(icon: ImageVector, name: String, text: String, onClick: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(icon, name, 48.dp, onClick = onClick)
        Text(text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    }
    Column(modifier.width(64.dp).padding(bottom = 8.dp), Arrangement.spacedBy(14.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
        action(if (watch.rating == Rating.LIKE) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Like", watch.page.likes?.let(::formatCount) ?: "Like") { state.rate(watch, Rating.LIKE) }
        action(if (watch.rating == Rating.DISLIKE) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Dislike", state.dislikesOf(watch)?.let(::formatCount) ?: "Dislike") { state.rate(watch, Rating.DISLIKE) }
        action(Icons.AutoMirrored.Outlined.Comment, "Comments", watch.comments?.total?.let(::formatCount) ?: "Comments") {
            page.showsComments = !page.showsComments
            if (page.showsComments) state.loadComments(watch)
        }
        action(Icons.Outlined.BookmarkBorder, "Save", "Save") { state.chooseSaving(watch.videoId) }
        val saved = state.downloads.of(watch.videoId)
        action(if (saved?.done == true) Icons.Outlined.DownloadDone else Icons.Outlined.Download, "Download", when {
            saved == null || saved.error != null -> "Download"
            saved.done -> "Saved"
            else -> "${(saved.progress * 100).toInt()}%"
        }) { if (saved == null || saved.error != null) state.downloadShort(watch) else state.openDownloads() }
        action(Icons.AutoMirrored.Outlined.Reply, "Share", "Share") { state.copyLink(watch.videoId) }
        val details = watch.stream?.details
        val video = watch.summary?.let(state::complete)?.let { it.copy(channel = details?.channel ?: it.channel, channelId = details?.channelId ?: it.channelId) }
        if (video != null) VideoMenu(video, state)
    }
}

@Composable
private fun CommentPanel(page: Screen.Shorts, watch: Screen.Watch, state: AppState, modifier: Modifier) {
    val scroll = remember(watch) { ScrollState(0) }
    val list = watch.comments
    val nearEnd by remember(scroll) { derivedStateOf { scroll.value > scroll.maxValue - 800 } }
    LaunchedEffect(nearEnd, list?.loading) { if (list != null && list.started && nearEnd && list.error == null) state.loadMore(list) }
    // Turning the wheel here scrolls the comments, not the Shorts.
    Box(modifier.skinPanel(12.dp, otherwise = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))).clip(RoundedCornerShape(12.dp)).keepsWheel()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp)) {
            if (list != null) Comments(list, state, watch) {}
        }
        EdgeScrollbar(scroll)
        IconButton({ page.showsComments = false }, Modifier.align(Alignment.TopEnd).padding(4.dp)) { Icon(Icons.Default.Close, "Close comments") }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.keepsWheel() = onPointerEvent(PointerEventType.Scroll) { event -> event.changes.forEach { it.consume() } }

@Composable
internal fun RoundButton(icon: ImageVector, name: String, size: Dp = 56.dp, background: Color = MaterialTheme.colorScheme.surfaceVariant, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(background.copy(alpha = if (enabled) background.alpha else minOf(background.alpha, 0.3f))).skinEdge(CircleShape).clickable(enabled, onClick = onClick), Alignment.Center) {
        Icon(icon, name, tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.3f))
    }
}

/** Makes one turn of the wheel one step, even on touchpads that report a turn in many small parts. */
internal class WheelStep(private val now: () -> Long = System::nanoTime, private val onStep: (Int) -> Unit) {
    private var total = 0f
    private var last = 0L
    private var steppedAt: Long? = null

    fun turn(by: Float) {
        val time = now()
        if (time - last > 200_000_000L || by * total < 0) total = 0f
        last = time
        if (steppedAt.let { it != null && time - it < 450_000_000L }) return
        total += by
        if (abs(total) < 1f) return
        steppedAt = time
        onStep(if (total > 0) 1 else -1)
        total = 0f
    }
}
