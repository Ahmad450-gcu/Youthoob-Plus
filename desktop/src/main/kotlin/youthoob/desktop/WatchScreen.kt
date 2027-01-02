package youthoob.desktop

import androidx.compose.material.icons.outlined.Bedtime
import youthoob.shared.SleepTimer
import youthoob.shared.titleOf
import youthoob.shared.fadesBelow
import youthoob.shared.skinEdge
import youthoob.shared.glassOverVideo
import youthoob.shared.skinPanel
import youthoob.shared.LocalSkin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import coil3.size.Precision
import kotlin.math.roundToInt
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Crop169
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import youthoob.core.ChannelMark
import youthoob.core.Chapter
import youthoob.core.PlayableStream
import youthoob.core.Rating
import youthoob.core.Subtitles
import youthoob.core.VideoPage
import youthoob.core.VideoSummary
import youthoob.core.ageOf
import youthoob.core.formatCount
import youthoob.core.formatDuration
import youthoob.core.formatPublished
import youthoob.core.formatSubscribers
import youthoob.core.formatViews
import youthoob.shared.MarkIcon

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WatchScreen(watch: Screen.Watch, state: AppState, player: PlayerController, fullscreen: Boolean) {
    val next = state.nextAfter(watch)
    val upNext: @Composable () -> Unit = {
        if (watch.official && !fullscreen) OfficialNotice(watch, state)
        SectionBar(watch, state, player)
        UpNext(watch, state, next)
    }
    // Our own style keeps the controls below the video, so that they never cover it.
    val controlsBelow = state.settings.current.layout == LayoutChoice.SIMPLE
    DisposableEffect(fullscreen) {
        player.fullscreen = fullscreen
        onDispose { player.fullscreen = false }
    }

    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val wheel = remember { SmoothWheel(scroll, scope, with(density) { 135.dp.toPx() }, beforeMoving = { up -> player.lift(whole = up) }) { state.scrolled() } }
    DisposableEffect(fullscreen) {
        player.onWheel = if (fullscreen) null else wheel::turn
        onDispose { player.onWheel = null }
    }

    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val twoColumns = maxWidth >= 1000.dp && !fullscreen
        // The distances of youtube.com. The right edge keeps room for the scrollbar.
        val margin = 16.dp
        val theater = state.wideVideo && !fullscreen
        // The strip of buttons, and the panels that they open, stay in place while the page scrolls.
        val strip = twoColumns && !theater && !controlsBelow
        val panel = strip && (watch.panel != null || watch.transcript != null)
        val stripSpace = SCROLLBAR + margin + 48.dp + 12.dp
        val leastSideWidth = if (strip) 337.dp else if (maxWidth < 1350.dp) 364.dp else 402.dp
        val edgeToEdge = theater || fullscreen
        val above = if (edgeToEdge || strip) 0.dp else 12.dp
        val columnWidth = if (strip) maxWidth - leastSideWidth - margin * 2 - stripSpace else if (twoColumns && !theater) maxWidth - leastSideWidth - margin * 3 else if (edgeToEdge) maxWidth else maxWidth - margin * 2
        val (videoColumn, videoHeight) = when {
            fullscreen -> maxWidth to maxHeight
            // The video is a window of its own, which would cover the scrollbar.
            theater -> ((maxWidth - SCROLLBAR).value.toInt() / 4 * 4).dp to (minOf(maxWidth * 9 / 16, maxHeight * 0.82f).value.toInt() / 4 * 4).dp
            // Leaves room for the title and the buttons below, as youtube.com does.
            // At 100%, 150% and 200%, half the step already gives whole pixels.
            else -> videoSize(columnWidth, (maxHeight - if (strip) 138.dp else 112.dp).coerceAtLeast(240.dp), step = if (density.density * 2 % 1f == 0f) 2 else 4)
        }
        // On wide, low windows the page is narrower than the window, and stays in the middle.
        val taken = videoColumn + if (strip) margin * 2 + stripSpace else margin * 3
        val sideWidth = (maxWidth - taken).coerceIn(leastSideWidth, if (strip) 460.dp else 440.dp)
        val spare = if (!twoColumns || edgeToEdge) 0.dp else ((maxWidth - taken - sideWidth) / 2).coerceAtLeast(0.dp)
        val left = if (edgeToEdge) 0.dp else margin + spare
        val pageHeight = maxHeight
        val windowHeight = with(density) { maxHeight.toPx() }
        // These change rarely. Reading the position or the time directly would redraw the whole page all the time.
        val atTop by remember { derivedStateOf { scroll.value == 0 } }
        val controlsLimit = with(density) { (videoHeight + above - 110.dp).toPx() }
        val controlsInReach by remember(controlsLimit) { derivedStateOf { scroll.value < controlsLimit } }
        // The whole page scrolls as one, as on YouTube. It must not be a lazy list, because that would close the player
        // as soon as the video scrolls out of view.
        Box(
            Modifier.fillMaxSize().verticalScroll(scroll, enabled = !fullscreen).onPointerEvent(PointerEventType.Scroll) { event ->
                // A list inside the page has used the wheel already.
                if (fullscreen || event.changes.any { it.isConsumed }) return@onPointerEvent
                wheel.turn(event.changes.first().scrollDelta.y)
                event.changes.forEach { it.consume() }
            },
        ) {
            // The glass shows the colors of the video, unless the user switched that off.
            val glass = LocalSkin.current?.floats == true
            if (glass && !fullscreen && state.settings.current.glassGlow) Glow(watch, pageHeight, 0.42f) else if (!glass && !edgeToEdge && state.settings.current.glow) Glow(watch, videoHeight + above * 6)
            Column(Modifier.padding(start = left, top = above).width(videoColumn)) {
                // The video lies over this place. See VideoArea.
                Box(Modifier.width(videoColumn).height(videoHeight).background(Color.Black, RoundedCornerShape(if (edgeToEdge) 0.dp else 12.dp)), Alignment.Center) {
                    val error = watch.error
                    if (error == null) Spacer(Modifier.fillMaxSize().clip(RoundedCornerShape(if (edgeToEdge) 0.dp else 12.dp)).drawsVideo(player))
                    if (error == null && atTop) SkipNotice(player)
                    if (error != null) {
                        MaterialTheme(MaterialTheme.colorScheme.copy(onSurface = Color.White)) {
                            ErrorMessage(error, { state.openOutside(watch) }, state.signInFor(watch)) { state.retry(watch) }
                        }
                    } else if (!fullscreen && !controlsBelow && !watch.official) {
                        // Their window would lie above the menu.
                        if (controlsInReach && !player.menuOver) {
                            val inView = { videoHeight - with(density) { (scroll.value.toDp() - above).coerceAtLeast(0.dp) } }
                            OverlayControls(watch, state, player, if (theater) null else videoColumn, inView, onWheel = wheel::turn, aside = { player.carried || scroll.isScrollInProgress }) { pointer, drawn ->
                                OverVideoControls(watch, state, player, next, pointer = pointer, drawn = drawn)
                            }
                        }
                    }
                }
                if (!fullscreen) {
                    if (controlsBelow) {
                        upNext()
                        if (!watch.official) Controls(watch, state, player, next)
                    } else {
                        Spacer(Modifier.height(3.dp))
                        upNext()
                    }
                    Row {
                        Column(Modifier.weight(1f).padding(horizontal = if (theater) 24.dp else 0.dp)) {
                            // In the other looks, what belongs together is on a pane.
                            val skin = LocalSkin.current != null
                            if (skin && !glass) Column(Modifier.padding(top = 9.dp).fillMaxWidth().skinPanel().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                                Details(watch, state, player, width = videoColumn - 32.dp, described = !strip)
                            } else Details(watch, state, player, width = videoColumn, described = !strip)
                            if (panel) {
                                SuggestionsBelow(watch, state)
                                return@Column
                            }
                            if (!twoColumns) SideList(watch, state, player, Modifier.fillMaxWidth(), videoHeight)
                            watch.comments?.let {
                                Box(if (skin) Modifier.padding(top = 16.dp).fillMaxWidth().skinPanel().padding(horizontal = 16.dp) else Modifier) {
                                    Comments(it, state, watch) { time -> player.seekTo(time.toDouble()) }
                                }
                            }
                            LoadCommentsWhenNear(watch, state, windowHeight)
                        }
                        if (theater && twoColumns) SideList(watch, state, player, Modifier.padding(end = margin).width(sideWidth), videoHeight)
                    }
                }
            }
            if (strip) {
                if (!panel) SideList(watch, state, player, Modifier.align(Alignment.TopEnd).padding(end = stripSpace + spare + 17.dp).width(sideWidth - 17.dp), videoHeight, thumbnail = ((sideWidth - 17.dp) * 0.625f))
            } else if (twoColumns && !theater) SideList(watch, state, player, Modifier.align(Alignment.TopEnd).padding(top = above, end = margin + spare).width(sideWidth), videoHeight)
        }
        if (strip) {
            PanelButtons(watch, state, Modifier.align(Alignment.TopEnd).padding(end = SCROLLBAR + margin + spare - 4.dp))
            if (panel) OpenPanel(watch, state, player, Modifier.align(Alignment.TopEnd).padding(end = stripSpace + spare).width(sideWidth).height(this@BoxWithConstraints.maxHeight - margin))
        }
        // The video is a native window that covers Compose content, so messages replace it.
        val place = if (watch.error != null) null else with(density) {
            VideoPlace(
                origin.x.toDp() + left, origin.y.toDp() + above, videoColumn, videoHeight, scroll, above, if (edgeToEdge) 0.dp else 12.dp,
            )
        }
        SideEffect { player.place = place }
        if (!fullscreen) {
            CarriedScrollbar(scroll, player, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        } else if (watch.error == null && !watch.official) {
            FullscreenControls(watch, state, player, next, maxHeight, upNext)
        }
    }
}

/**
 * The largest 16:9 video that fits, so that no black bars show beside it and the title lines up with the picture.
 * Both sides are a multiple of [step]. With 4 that is a whole number of pixels at all usual display scales. That is rarely exactly
 * 16:9, so this takes the size nearby that comes closest.
 */
internal fun videoSize(maxWidth: Dp, maxHeight: Dp, step: Int = 4): Pair<Dp, Dp> {
    val tallest = (minOf(maxWidth.value * 9 / 16, maxHeight.value) / step).toInt()
    return (tallest downTo (tallest - 4).coerceAtLeast(1)).map { steps ->
        val height = steps * step
        val width = (height * 16 / 9f / step).roundToInt() * step
        width to height
    }.filter { it.first <= maxWidth.value }.minBy { (width, height) -> abs(width - height * 16 / 9f) }.let { (width, height) -> width.dp to height.dp }
}

/** Says why the page shows YouTube's own player, and offers ways out. */
@Composable
internal fun OfficialNotice(watch: Screen.Watch, state: AppState) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (watch.refused && state.websiteSignedIn == false) "YouTube wants a sign-in from this internet connection. Sign in once, and its own player can play. It may show ads."
            else if (watch.refused) "YouTube is refusing our ad-free player right now, so this is YouTube's own player. It may show ads."
            else "Our ad-free player could not open this video, so this is YouTube's own player. It may show ads.",
            Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium,
        )
        if (watch.refused && state.websiteSignedIn == false) TextButton(state::signInToWebsite) { Text("Sign in") }
        TextButton({ state.openOutside(watch) }) { Text("youtube.com") }
        TextButton({ state.retry(watch) }) { Text("Try without ads") }
    }
}

/** The soft light of the video's colors around the player. The tiny picture is stretched, which blurs it for free. */
@Composable
private fun Glow(watch: Screen.Watch, height: Dp, strength: Float = 0.22f) {
    val background = MaterialTheme.colorScheme.background
    if (background.luminance() > 0.5f) return
    val picture = watch.summary?.thumbnailUrl ?: "https://i.ytimg.com/vi/${watch.videoId}/mqdefault.jpg"
    val skin = LocalSkin.current != null
    Box(Modifier.fillMaxWidth().height(height).then(if (LocalSkin.current?.floats == true) Modifier.fadesBelow(0.6f, top = 0.14f) else if (skin) Modifier.fadesBelow(0.6f) else Modifier)) {
        AsyncImage(
            ImageRequest.Builder(LocalPlatformContext.current).data(picture).size(12, 7).precision(Precision.EXACT)
                // Otherwise the large picture of the lists would be used again.
                .memoryCacheKey("glow-${watch.videoId}").build(), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds, alpha = strength, filterQuality = FilterQuality.High,
        )
        if (!skin) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to background)))
    }
}

/** Scrolls the page when the mouse wheel turns, over the video as well as beside it. */
private class SmoothWheel(private val scroll: ScrollState, private val scope: CoroutineScope, private val step: Float, private val beforeMoving: suspend (up: Boolean) -> Unit, private val onTurn: () -> Unit) {
    private var target = 0f
    private var job: Job? = null

    fun turn(turns: Float) {
        onTurn()
        val from = if (job?.isActive == true) target else scroll.value.toFloat()
        target = (from + turns * step).coerceIn(0f, scroll.maxValue.toFloat())
        if (target == scroll.value.toFloat() && job?.isActive != true) return
        job?.cancel()
        job = scope.launch {
            beforeMoving(turns < 0)
            scroll.animateScrollTo(target.toInt(), tween(140, easing = LinearOutSlowInEasing))
        }
    }
}

/** Marks the end of the comments, and loads more of them when it comes close to the visible part of the page. */
@Composable
private fun LoadCommentsWhenNear(watch: Screen.Watch, state: AppState, windowHeight: Float) {
    var near by remember { mutableStateOf(false) }
    Spacer(Modifier.height(1.dp).onGloballyPositioned { near = it.positionInWindow().y < windowHeight * 1.8f })
    val list = watch.comments
    LaunchedEffect(near, watch.stream != null, list?.loading) {
        if (!near || watch.stream == null && !watch.official) return@LaunchedEffect
        if (list == null) state.loadComments(watch) else if (list.error == null) state.loadMore(list)
    }
}

/** Beside the video: the live chat, the queue, and YouTube's suggestions. */
@Composable
private fun SideList(watch: Screen.Watch, state: AppState, player: PlayerController, modifier: Modifier, videoHeight: Dp, thumbnail: Dp? = null) {
    val skin = LocalSkin.current?.floats == false
    Column(if (skin) modifier.padding(top = 6.dp) else modifier, Arrangement.spacedBy(if (skin) 20.dp else 8.dp)) {
        if (watch.stream?.details?.isLive == true) LiveChatPanel(watch, state, Modifier.fillMaxWidth().height(videoHeight).padding(bottom = 8.dp))
        watch.transcript?.let { key(it) { TranscriptPanel(it, watch, state, player, Modifier.fillMaxWidth().height(videoHeight).padding(bottom = 8.dp)) } }
        if (watch.queue.isNotEmpty()) QueuePanel(watch, state)
        val all = related(watch, state)
        var fromChannel by remember(watch) { mutableStateOf(false) }
        val channel = watch.stream?.details?.channel ?: watch.summary?.channel.orEmpty()
        if (thumbnail == null && channel.isNotEmpty() && all.any { it.channel == channel }) {
            Chips(listOf(false, true), fromChannel, { if (it) "From $channel" else "All" }, start = 0.dp) { fromChannel = it }
        }
        val shorts = all.filter { it.isShort }
        val videos = all.filter { !it.isShort && (!fromChannel || it.channel == channel) }
        videos.take(fewAtATime(videos.size, first = 8)).forEachIndexed { index, video ->
            if (index == 3 && shorts.isNotEmpty() && !fromChannel) ShortsShelf(shorts, state, 120.dp)
            key(video.id) { if (thumbnail == null) VideoRow(state.complete(video), state) else VideoRow(state.complete(video), state, thumbnail, suggested = true) }
        }
    }
}

/** The suggestions in two columns under the video, while a panel is open beside it. */
@Composable
private fun SuggestionsBelow(watch: Screen.Watch, state: AppState) {
    Spacer(Modifier.height(16.dp))
    if (watch.queue.isNotEmpty()) QueuePanel(watch, state)
    val videos = related(watch, state).filter { !it.isShort }
    // Room for the panes, which reach beyond the cards.
    val inset = if (LocalSkin.current != null) 8.dp else 0.dp
    videos.take(fewAtATime(videos.size, first = 4)).chunked(2).forEach { pair ->
        key(pair.first().id) {
            Row(Modifier.padding(start = inset, end = inset, bottom = 32.dp), Arrangement.spacedBy(cardGap())) {
                pair.forEach { key(it.id) { SuggestionCard(state.complete(it), state, Modifier.weight(1f)) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Grows to [size] by one with each frame, so that a long list does not hold up the page while it is being built. */
@Composable
internal fun fewAtATime(size: Int, first: Int): Int {
    var ready by remember { mutableIntStateOf(first) }
    LaunchedEffect(size) { while (ready < size) withFrameNanos { ready++ } }
    return minOf(ready, size)
}

@Composable
private fun QueuePanel(watch: Screen.Watch, state: AppState) {
    val place = watch.queue.indexOfFirst { it.id == watch.videoId }
    val scroll = rememberLazyListState(place.coerceAtLeast(0))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).skinPanel(12.dp, otherwise = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))).clip(RoundedCornerShape(12.dp))) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(16.dp)) {
            Text(watch.queueTitle ?: "Queue", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${place + 1} / ${watch.queue.size}", color = muted, style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), scroll, PaddingValues(vertical = 8.dp)) {
            items(watch.queue, key = { it.id }) { video ->
                val current = video.id == watch.videoId
                Row(
                    Modifier.fillMaxWidth().background(if (current) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(24.dp), Alignment.Center) { if (current) Icon(Icons.Default.PlayArrow, "Playing now", Modifier.size(16.dp), tint = muted) }
                    VideoRow(video, state, 100.dp, onRemove = if (current) null else ({ state.removeFromQueue(watch, video) }))
                }
            }
        }
    }
}

private fun related(watch: Screen.Watch, state: AppState) =
    watch.page.related
        .distinctBy { it.id }
        .filter { (!state.settings.current.hideShorts || !it.isShort) && !state.hiddenChannels.has(it) }

/** Counts down to the next video. */
@Composable
internal fun UpNext(watch: Screen.Watch, state: AppState, next: VideoSummary?) {
    val seconds = watch.countdown ?: return
    if (next == null) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Up next in $seconds: ${next.title}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton({ state.settings.update { it.copy(autoplay = false) } }) { Text("Turn off autoplay") }
        TextButton({ state.playNext(watch) }) { Text("Play now") }
    }
}

@Composable
private fun FullscreenControls(watch: Screen.Watch, state: AppState, player: PlayerController, next: VideoSummary?, height: Dp, upNext: @Composable () -> Unit) {
    OverlayControls(watch, state, player, null, { height }, hidePointer = true, onWheel = { player.changeVolume((-5 * it).toInt()) }) { pointer, drawn ->
        upNext()
        OverVideoControls(watch, state, player, next, fullscreen = true, pointer = pointer, drawn = drawn)
    }
}

/** Says that a sponsor was skipped, and offers to go back. */
@Composable
private fun SkipNotice(player: PlayerController) {
    val skip = player.lastSkip ?: return
    Popup(Alignment.TopEnd, properties = PopupProperties(focusable = false)) {
        Row(
            Modifier.padding(16.dp).background(Color(0xEE202020), RoundedCornerShape(8.dp)).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(skip.kind.notice, color = Color.White)
            TextButton({
                player.seekTo(skip.from)
                player.lastSkip = null
            }) { Text("Watch it") }
        }
    }
}

/**
 * Shows [content] over the bottom of the video when the mouse moves, and takes it away after a while. Null [width] fills the window.
 * It covers all of the video that is [inView], so that the settings can open in it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun OverlayControls(
    watch: Screen.Watch, state: AppState, player: PlayerController, width: Dp?, inView: () -> Dp, hidePointer: Boolean = false, onWheel: (Float) -> Unit, aside: () -> Boolean = { false },
    content: @Composable (pointer: MutableInteractionSource, drawn: () -> Boolean) -> Unit,
) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    var shown by remember { mutableStateOf(true) }
    val still by remember { derivedStateOf { player.playback.paused || player.playback.ended } }
    val stay = hovered || player.menuOpen || player.menu != null || still
    LaunchedEffect(player.controlsWanted, stay) {
        shown = true
        if (!stay) {
            delay(3_000)
            shown = false
        }
    }
    if (hidePointer) {
        LaunchedEffect(shown) { player.showPointer(shown) }
        DisposableEffect(Unit) { onDispose { player.showPointer(true) } }
    }
    // A popup does not follow a change of the window's size, so it is opened again afterwards.
    val size = LocalWindowInfo.current.containerSize
    var settled by remember { mutableStateOf(size) }
    LaunchedEffect(size) {
        delay(200)
        settled = size
    }
    if (settled != size) return
    // A popup gets a window of its own, so it can sit on top of the video. Opening one takes so long that the controls
    // came late and scrolling stuttered, so it stays open and is only not drawn while the controls are away.
    // It gets the mouse all the time, and does the same with it as the video itself.
    val away by remember { derivedStateOf(aside) }
    val lastPlace = remember { arrayOfNulls<IntOffset>(1) }
    // Only a new object makes the popup look for its place again.
    val places = remember(away) { OverBottom(away, lastPlace) }
    // Its window arrives a moment after the page has stopped. Until then the controls would show in their old place.
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(away) {
        if (away) player.menu = null
        arrived = false
        if (!away) {
            repeat(3) { withFrameNanos { } }
            arrived = true
        }
    }
    DisposableEffect(watch) { onDispose { player.menu = null } }
    val drawn = { shown && arrived && !away }
    // Like the place, the height changes only when the page has stopped.
    val view = rememberUpdatedState(inView)
    val lastHeight = remember { arrayOfNulls<Dp>(1) }
    val height = Snapshot.withoutReadObservation { lastHeight[0].takeIf { away } ?: view.value() }.also { lastHeight[0] = it }
    var lastMouse by remember { mutableStateOf(Offset.Unspecified) }
    Popup(places, properties = PopupProperties(focusable = false)) {
        // The settings are dark in every theme, as on YouTube.
        MaterialTheme(
            MaterialTheme.colorScheme.copy(
                onSurface = Color.White, onSurfaceVariant = Color(0xFFDDDDDD), outlineVariant = Color.White.copy(alpha = 0.3f), surfaceContainer = PanelColor,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Box(
                    (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).height(height).clipToBounds()
                        .drawWithContent { if (drawn()) drawContent() }
                        .then(if (hidePointer && !shown) Modifier.pointerHoverIcon(PointerIcon(player.noPointer), overrideDescendants = true) else Modifier)
                        // Nobody means to press a button that is not there.
                        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                            state.leaveSearch()
                            if (!drawn() && event.buttons.isPrimaryPressed) {
                                event.changes.forEach { it.consume() }
                                player.togglePause()
                                if (event.awtEventOrNull?.clickCount == 2) player.toggleFullscreen()
                            }
                        }
                        .onPointerEvent(PointerEventType.Press) { event ->
                            // The buttons have used their clicks already.
                            if (!event.buttons.isPrimaryPressed || event.changes.any { it.isConsumed }) return@onPointerEvent
                            if (player.menu != null) {
                                player.menu = null
                                return@onPointerEvent
                            }
                            // As on YouTube, the second click of a double click undoes the pause of the first.
                            player.togglePause()
                            if (event.awtEventOrNull?.clickCount == 2) player.toggleFullscreen()
                        }
                        .onPointerEvent(PointerEventType.Move) { event ->
                            // Compose also reports a move when something changes under a still pointer.
                            val now = event.changes.first().position
                            if (now != lastMouse) player.showControls()
                            lastMouse = now
                        }
                        .onPointerEvent(PointerEventType.Scroll) { event -> if (event.changes.none { it.isConsumed }) onWheel(event.changes.first().scrollDelta.y) },
                    Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true)
                            .background(
                                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)),
                                if (width != null) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp) else RectangleShape,
                            )
                            .padding(horizontal = 12.dp),
                    ) { content(pointer, drawn) }
                    SettingsPanel(watch, state, player, (height - BarHeight - 12.dp).coerceAtLeast(120.dp), Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = BarHeight))
                }
            }
        }
    }
}

private val PanelColor = Color(0xFF212121)

/** The row of buttons with the space around it, and the line above them. */
private val BarHeight = 72.dp

/** The settings of the player, above its buttons. Opening a menu in a window of its own took a quarter of a second. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SettingsPanel(watch: Screen.Watch, state: AppState, player: PlayerController, maxHeight: Dp, modifier: Modifier) {
    val part = player.menu
    // What it shows while it fades out.
    val last = remember { arrayOf(PlayerSetting.ALL) }
    if (part != null) last[0] = part
    AnimatedVisibility(part != null, modifier, enter = fadeIn(tween(90)), exit = fadeOut(tween(70))) {
        Column(
            Modifier.clip(RoundedCornerShape(12.dp)).background(LocalSkin.current?.overVideo ?: PanelColor).skinEdge(RoundedCornerShape(12.dp))
                .onPointerEvent(PointerEventType.Press) { event -> event.changes.forEach { it.consume() } }
                .onPointerEvent(PointerEventType.Scroll) { event -> event.changes.forEach { it.consume() } }
                .animateContentSize(tween(140)).heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(vertical = 8.dp).width(IntrinsicSize.Max),
        ) { PlayerSettingsList(part ?: last[0], { player.menu = it }, watch, state, player) }
    }
}

/** In the middle of the bottom edge. It stays where it is while [aside], because moving a window makes scrolling stutter. */
internal class OverBottom(private val aside: Boolean, private val last: Array<IntOffset?>) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        last[0]?.let { if (aside) return it }
        return IntOffset(anchorBounds.center.x - popupContentSize.width / 2, anchorBounds.bottom - popupContentSize.height).also { last[0] = it }
    }
}

private val Dark = Color.Black.copy(alpha = 0.45f)

/** YouTube's controls: the timeline, round buttons on the left, and one group on the right. Our speed and quality are part of it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun OverVideoControls(watch: Screen.Watch, state: AppState, player: PlayerController, next: VideoSummary?, fullscreen: Boolean = false, pointer: MutableInteractionSource, drawn: () -> Boolean) {
    // The time changes many times a second. Only what shows it is drawn again then, and nothing while the controls are away.
    val seen = remember { arrayOf(player.playback) }
    val now = remember { derivedStateOf { if (drawn()) player.playback.also { seen[0] = it } else seen[0] } }
    val paused by remember { derivedStateOf { now.value.paused } }
    val ended by remember { derivedStateOf { now.value.ended } }
    val stream = watch.stream
    val isLive = stream?.details?.isLive == true
    val chapters = watch.page.chapters
    if (isLive) {
        Spacer(Modifier.height(24.dp))
    } else {
        WithTime(now) { Timeline(it.position, it.duration, it.buffered, chapters, player.skips, stream?.details?.storyboard, player::showControls, player::seekTo, watch.section, replayed = watch.page.replayed) { part -> watch.section = part } }
    }
    Row(Modifier.fillMaxWidth().hovers(pointer).padding(top = 2.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        ControlButton(
            if (ended) Icons.Default.Replay else if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
            if (ended) "Play again" else if (paused) "Play" else "Pause", Modifier.background(Dark, CircleShape).glassOverVideo(), onClick = player::togglePause,
        )
        if (next != null) ControlButton(Icons.Default.SkipNext, "Next", Modifier.background(Dark, CircleShape).glassOverVideo()) { state.playNext(watch) }
        VolumeControl(state, player)
        Row(Modifier.height(40.dp).clip(CircleShape).background(Dark).glassOverVideo().padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (isLive) Box(Modifier.size(8.dp).background(Color(0xFFFF0033), CircleShape))
            val time by remember { derivedStateOf { "${formatDuration(now.value.position.toLong())} / ${formatDuration(now.value.duration.toLong())}" } }
            Text(
                if (isLive) "Live" else time,
                style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
            )
        }
        val chapter by remember(chapters) { derivedStateOf { chapterAt(chapters, now.value.position)?.title } }
        Box(Modifier.weight(1f)) {
            chapter?.let { Text(it, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Row(Modifier.height(40.dp).clip(CircleShape).background(Dark).glassOverVideo().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(
                state.settings.current.autoplay, { on -> state.settings.update { it.copy(autoplay = on) } },
                Modifier.scale(0.6f).semantics { contentDescription = "Autoplay" },
            )
            val tracks = stream?.details?.subtitles.orEmpty()
            if (tracks.isNotEmpty()) {
                ControlButton(if (watch.subtitles != null) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaption, if (watch.subtitles != null) "Subtitles on" else "Subtitles off") { state.toggleSubtitles(watch) }
            }
            fun toggle(part: PlayerSetting) {
                player.menu = if (player.menu == part) null else part
            }
            val speed by remember { derivedStateOf { now.value.speed } }
            if (!isLive) WordButton(speedLabel(speed)) { toggle(PlayerSetting.SPEED) }
            if (stream != null) {
                WordButton(if (stream.quality == 0) "Audio" else "${stream.quality}p") { toggle(PlayerSetting.QUALITY) }
                ControlButton(Icons.Default.Settings, "Player settings") { player.menu = if (player.menu == null) PlayerSetting.ALL else null }
            }
            if (!fullscreen) {
                ControlButton(Icons.Outlined.PictureInPictureAlt, "Mini player", onClick = state::minimize)
                ControlButton(Icons.Outlined.Crop169, if (state.wideVideo) "Default view" else "Theater mode") { state.theater = !state.theater }
            }
            ControlButton(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, if (fullscreen) "Exit full screen" else "Full screen", onClick = player::toggleFullscreen)
        }
    }
}

/** Draws only [content] again when the time changes. */
@Composable
private fun WithTime(now: State<Playback>, content: @Composable (Playback) -> Unit) = content(now.value)

@Composable
private fun WordButton(text: String, onClick: () -> Unit) =
    TextButton(onClick, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(text, color = MaterialTheme.colorScheme.onSurface) }

@Composable
private fun ControlButton(icon: ImageVector, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(40.dp).clip(CircleShape).clickableRow(onClick = onClick), Alignment.Center) { Icon(icon, name) }
}

/** The slider comes out while the mouse is on it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun VolumeControl(state: AppState, player: PlayerController) {
    val level by remember { derivedStateOf { player.playback.volume } }
    val silent by remember { derivedStateOf { player.playback.muted || player.playback.volume == 0 } }
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    var volume by remember { mutableStateOf<Float?>(null) }
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(Dark).glassOverVideo().hovers(pointer).animateContentSize(tween(120))
            .onPointerEvent(PointerEventType.Scroll) { event ->
                event.changes.forEach { it.consume() }
                player.changeVolume((-5 * event.changes.first().scrollDelta.y).toInt())
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(if (silent) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, if (silent) "Unmute" else "Mute", onClick = player::toggleMute)
        if (hovered || volume != null) {
            ThinSlider(
                value = volume ?: level.toFloat(),
                onValueChange = {
                    volume = it
                    player.setVolume(it.toInt())
                },
                onValueChangeFinished = {
                    volume?.let { v -> state.settings.update { it.copy(volume = v.toInt()) } }
                    volume = null
                },
                valueRange = 0f..100f, modifier = Modifier.padding(end = 14.dp).width(76.dp).height(28.dp), white = true,
            )
        }
    }
}

enum class PlayerSetting { ALL, SUBTITLES, SPEED, SLEEP, QUALITY, SOUND, LANGUAGE }

/** The gear, where people who know YouTube look for speed, quality, and subtitles. */
@Composable
private fun PlayerSettings(watch: Screen.Watch, state: AppState, player: PlayerController) {
    var part by remember { mutableStateOf<PlayerSetting?>(null) }
    if (watch.stream == null) return
    DisposableEffect(part != null) {
        player.menuOpen = part != null
        onDispose { player.menuOpen = false }
    }
    Box {
        ControlButton(Icons.Default.Settings, "Player settings") { part = PlayerSetting.ALL }
        DropdownMenu(part != null, { part = null }, shape = RoundedCornerShape(12.dp)) { part?.let { PlayerSettingsList(it, { next -> part = next }, watch, state, player) } }
    }
}

/** One [part] of the settings. [onPart] opens another, or closes them with null. */
@Composable
private fun PlayerSettingsList(part: PlayerSetting, onPart: (PlayerSetting?) -> Unit, watch: Screen.Watch, state: AppState, player: PlayerController) {
    val stream = watch.stream ?: return
    val live = stream.details.isLive
    val speed by remember { derivedStateOf { player.playback.speed } }
    @Composable
    fun row(name: String, value: String, icon: ImageVector, target: PlayerSetting) = DropdownMenuItem(
        { Text(name, Modifier.widthIn(min = 130.dp), style = MaterialTheme.typography.bodyMedium) }, { onPart(target) }, leadingIcon = { Icon(icon, null) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, style = MaterialTheme.typography.bodySmall)
                Icon(Icons.Default.ChevronRight, null)
            }
        },
    )
    @Composable
    fun <T> choices(title: String, options: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit) {
        DropdownMenuItem({ Text(title, style = MaterialTheme.typography.titleSmall) }, { onPart(PlayerSetting.ALL) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        options.forEach { option ->
            DropdownMenuItem({ Text(label(option), style = MaterialTheme.typography.bodyMedium) }, {
                onPart(null)
                onPick(option)
            }, leadingIcon = { if (option == current) Icon(Icons.Default.Check, "Chosen") })
        }
    }
    val tracks = stream.details.subtitles
    when (part) {
        PlayerSetting.ALL -> {
            if (tracks.isNotEmpty()) row("Subtitles/CC", watch.subtitles?.name ?: "Off", Icons.Outlined.ClosedCaption, PlayerSetting.SUBTITLES)
            if (!live) row("Playback speed", if (speed == 1.0) "Normal" else speedLabel(speed), Icons.Outlined.Speed, PlayerSetting.SPEED)
            if (stream.details.languages.isNotEmpty()) row("Audio track", stream.details.language.orEmpty(), Icons.Outlined.Language, PlayerSetting.LANGUAGE)
            row("Audio tools", if (state.settings.current.sound.isPlain) "Off" else "On", Icons.Outlined.GraphicEq, PlayerSetting.SOUND)
            row("Sleep timer", state.sleep.state(), Icons.Outlined.Bedtime, PlayerSetting.SLEEP)
            row("Quality", if (stream.quality == 0) "Audio" else qualityLabel(stream.quality), Icons.Outlined.Tune, PlayerSetting.QUALITY)
            @Composable
            fun action(name: String, icon: ImageVector, act: () -> Unit) = DropdownMenuItem({ Text(name, style = MaterialTheme.typography.bodyMedium) }, {
                onPart(null)
                act()
            }, leadingIcon = { Icon(icon, null) })
            if (!live) action("Repeat or save a part", Icons.Outlined.ContentCut) { state.toggleSection(watch, player.playback.position, player.playback.duration) }
            if (stream.quality > 0) action("Save a screenshot", Icons.Outlined.PhotoCamera) { state.saveScreenshot(watch, player) }
        }
        PlayerSetting.SOUND -> {
            DropdownMenuItem({ Text("Audio tools", style = MaterialTheme.typography.titleSmall) }, { onPart(PlayerSetting.ALL) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") })
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SoundTools(state.settings, live, player.playback.saved)
        }
        PlayerSetting.LANGUAGE -> choices("Audio track", stream.details.languages.mapNotNull { it.title }, stream.details.language, { it.orEmpty() }) { state.changeLanguage(watch, it!!) }
        PlayerSetting.SUBTITLES -> choices<Subtitles?>(
            "Subtitles/CC", listOf(null) + tracks, watch.subtitles, { track -> track?.let { it.name + if (it.automatic) " (automatic)" else "" } ?: "Off" },
        ) { state.pickSubtitles(watch, it) }
        PlayerSetting.SLEEP -> choices("Sleep timer", SleepTimer.Choices, state.sleep.choice, SleepTimer::nameOf) { state.sleep.set(it) }
        PlayerSetting.SPEED -> {
            DropdownMenuItem({ Text("Playback speed", style = MaterialTheme.typography.titleSmall) }, { onPart(PlayerSetting.ALL) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") })
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SpeedPanel(speed, player::setSpeed, fastest = if (player.isOfficial) 2.0 else 4.0)
        }
        PlayerSetting.QUALITY -> choices("Quality", qualitiesOf(stream), stream.quality, ::qualityLabel) { state.changeQuality(watch, it) }
    }
}

/** The controls of our own style, below the video. */
@Composable
internal fun Controls(watch: Screen.Watch, state: AppState, player: PlayerController, next: VideoSummary? = null, fullscreen: Boolean = false) {
    val playback = player.playback
    val stream = watch.stream
    val isLive = stream?.details?.isLive == true
    var dragged by remember { mutableStateOf<Float?>(null) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(2.dp))
        if (!isLive) {
            val length = playback.duration.toFloat().coerceAtLeast(1f)
            ThinSlider(
                value = (dragged ?: playback.position.toFloat()).coerceIn(0f, length),
                onValueChange = { dragged = it },
                onValueChangeFinished = {
                    dragged?.let { player.seekTo(it.toDouble()) }
                    dragged = null
                },
                valueRange = 0f..length,
                enabled = playback.duration > 0,
                modifier = Modifier.fillMaxWidth().height(28.dp),
                marks = player.skips.map { (it.from / length).toFloat() to (it.to / length).toFloat() },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(player::togglePause) {
                when {
                    playback.ended -> Icon(Icons.Default.Replay, "Play again")
                    playback.paused -> Icon(Icons.Default.PlayArrow, "Play")
                    else -> Icon(Icons.Default.Pause, "Pause")
                }
            }
            if (next != null) IconButton({ state.playNext(watch) }) { Icon(Icons.Default.SkipNext, "Next") }
            IconButton(player::toggleMute) {
                if (playback.muted || playback.volume == 0) {
                    Icon(Icons.AutoMirrored.Filled.VolumeOff, "Unmute")
                } else {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, "Mute")
                }
            }
            var volume by remember { mutableStateOf<Float?>(null) }
            ThinSlider(
                value = volume ?: playback.volume.toFloat(),
                onValueChange = {
                    volume = it
                    player.setVolume(it.toInt())
                },
                onValueChangeFinished = {
                    volume?.let { v -> state.settings.update { it.copy(volume = v.toInt()) } }
                    volume = null
                },
                valueRange = 0f..100f,
                modifier = Modifier.width(110.dp).height(28.dp),
            )
            Text(
                if (isLive) {
                    "LIVE"
                } else {
                    val position = dragged?.toLong() ?: playback.position.toLong()
                    "${formatDuration(position)} / ${formatDuration(playback.duration.toLong())}"
                },
                Modifier.padding(horizontal = 12.dp).weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            val tracks = stream?.details?.subtitles.orEmpty()
            if (tracks.isNotEmpty()) {
                Picker<Subtitles?>(
                    player, if (watch.subtitles == null) "CC" else "CC on", listOf(null) + tracks, { it == watch.subtitles },
                    { track -> track?.let { it.name + if (it.automatic) " (automatic)" else "" } ?: "Subtitles off" },
                ) { state.pickSubtitles(watch, it) }
            }
            if (!isLive) {
                SpeedPicker(player)
            }
            if (stream != null) {
                Picker(
                    player, if (stream.quality == 0) "Audio" else "${stream.quality}p", qualitiesOf(stream), { it == stream.quality }, ::qualityLabel,
                ) { state.changeQuality(watch, it) }
            }
            if (!fullscreen) {
                IconButton(state::minimize) { Icon(Icons.Outlined.PictureInPictureAlt, "Mini player") }
                IconButton({ state.theater = !state.theater }) {
                    Icon(Icons.Outlined.Crop169, if (state.wideVideo) "Default view" else "Theater mode")
                }
            }
            PlayerSettings(watch, state, player)
            IconButton(player::toggleFullscreen) {
                if (fullscreen) Icon(Icons.Default.FullscreenExit, "Exit full screen") else Icon(Icons.Default.Fullscreen, "Full screen")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier,
    enabled: Boolean = true,
    white: Boolean = false,
    /** Parts to show in green, from 0 to 1. */
    marks: List<Pair<Float, Float>> = emptyList(),
) {
    val colors = MaterialTheme.colorScheme
    val filledColor = if (white) Color.White else colors.primary
    val state = remember(valueRange.endInclusive) { SliderState(value, 0, valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        thumb = { Box(Modifier.size(if (white) 12.dp else 14.dp).background(filledColor, CircleShape)) },
        track = {
            val filled = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).background(colors.outlineVariant, CircleShape)) {
                Box(Modifier.fillMaxWidth(filled).fillMaxHeight().background(filledColor, CircleShape))
                if (marks.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                    for ((from, to) in marks) drawRect(Color(0xFF00D400), Offset(size.width * from, 0f), Size(size.width * (to - from), size.height))
                }
            }
        },
    )
}

/** YouTube's list for normal videos. Livestreams do not list qualities, so offer the usual ones. */
private fun qualitiesOf(stream: PlayableStream): List<Int> =
    stream.details.video.map { it.quality }.filter { it > 0 }.distinct().ifEmpty { Qualities.filter { it <= 1080 } }

@Composable
private fun SpeedPicker(player: PlayerController) {
    var open by remember { mutableStateOf(false) }
    DisposableEffect(open) {
        player.menuOpen = open
        onDispose { player.menuOpen = false }
    }
    Box {
        TextButton({ open = true }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(speedLabel(player.playback.speed), color = MaterialTheme.colorScheme.onSurface) }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(12.dp)) {
            SpeedPanel(player.playback.speed, player::setSpeed, fastest = if (player.isOfficial) 2.0 else 4.0)
        }
    }
}

@Composable
private fun <T> Picker(player: PlayerController, current: String, options: List<T>, isCurrent: (T) -> Boolean, label: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DisposableEffect(open) {
        player.menuOpen = open
        onDispose { player.menuOpen = false }
    }
    Box {
        TextButton({ open = true }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(current, color = MaterialTheme.colorScheme.onSurface) }
        DropdownMenu(open, { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label(option),
                            color = if (isCurrent(option)) MaterialTheme.colorScheme.primary else Color.Unspecified,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(option)
                    },
                )
            }
        }
    }
}

/** The title, the channel, and the buttons. Leaves out names of buttons when there is little [width], so that all fit in one row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(watch: Screen.Watch, state: AppState, player: PlayerController, width: Dp, described: Boolean) {
    val compact = width < 900.dp
    val details = watch.stream?.details
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val page = watch.page
    Row(Modifier.fillMaxWidth().padding(top = 9.dp)) {
        Text(
            titleOf(watch.videoId, details?.title ?: watch.summary?.title.orEmpty()), Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        val numbers = listOfNotNull(page.viewCount?.let(::formatViews), page.published?.let(::ageOf)).joinToString("  ")
        if (numbers.isNotEmpty()) {
            Text(numbers, Modifier.padding(start = 16.dp, top = 4.dp), color = muted, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
    ChannelAndButtons(oneRow = compact && width >= 700.dp) { channelWidth ->
        val channel = details?.channel ?: watch.summary?.channel.orEmpty()
        val channelId = details?.channelId ?: watch.summary?.channelId
        Row(channelWidth.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f, fill = false).channelLink(channelId, state), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(page.channelAvatarUrl ?: watch.summary?.channelAvatarUrl, channel, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.widthIn(max = 200.dp)) {
                    val listed = watch.summary?.let(state::complete)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(channel, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (listed?.verified == true) MarkIcon(if (listed.isArtist) ChannelMark.ARTIST else ChannelMark.VERIFIED, Modifier.padding(start = 4.dp))
                    }
                    page.subscribers?.let { Text("${formatSubscribers(it)} subscribers", color = muted, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Spacer(Modifier.width(28.dp))
            if (channelId != null) SubscribeButton(channelId, state)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.height(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).skinEdge(CircleShape), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.fillMaxHeight().clickableRow { state.rate(watch, Rating.LIKE) }.padding(start = 16.dp, end = 12.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Icon(if (watch.rating == Rating.LIKE) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, if (watch.rating == Rating.LIKE) "Liked" else "Like", Modifier.size(20.dp))
                    Text(page.likes?.let(::formatCount) ?: "Like", style = MaterialTheme.typography.labelLarge)
                }
                VerticalDivider(Modifier.height(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                Row(
                    Modifier.fillMaxHeight().clickableRow { state.rate(watch, Rating.DISLIKE) }.padding(start = 12.dp, end = 16.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Icon(if (watch.rating == Rating.DISLIKE) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, if (watch.rating == Rating.DISLIKE) "Disliked" else "Dislike", Modifier.size(20.dp))
                    state.dislikesOf(watch)?.let { Text(formatCount(it), style = MaterialTheme.typography.labelLarge) }
                }
            }
            RoundButton(Icons.AutoMirrored.Outlined.Reply, "Share", 40.dp) { state.copyLink(watch.videoId) }
            DownloadButton(watch, state, player, compact = true)
            MoreButton(watch, state, player)
        }
    }
    state.actionError?.let { Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error) }
    if (described && page != VideoPage()) key(watch) { Description(watch, page, state) { player.seekTo(it.toDouble()) } }
}

/** The three dots at the end of the buttons. */
@Composable
private fun MoreButton(watch: Screen.Watch, state: AppState, player: PlayerController) {
    var open by remember { mutableStateOf(false) }
    DisposableEffect(open) {
        player.menuOpen = open
        onDispose { player.menuOpen = false }
    }
    Box {
        RoundButton(Icons.Default.MoreHoriz, "More actions", 40.dp) { open = true }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(12.dp)) {
            MenuEntry("Save to playlist", Icons.Outlined.BookmarkBorder) { open = false; state.chooseSaving(watch.videoId) }
            if (watch.canSearchInside) MenuEntry("Search in the video", Icons.AutoMirrored.Outlined.ManageSearch) { open = false; state.openTranscript(watch) }
        }
    }
}

/** Puts the channel and the buttons side by side. In [oneRow] a long channel name gets shorter, otherwise the buttons go below it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelAndButtons(oneRow: Boolean, content: @Composable (channelWidth: Modifier) -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 1.dp)
    if (oneRow) Row(modifier, verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)) }
    else FlowRow(modifier, Arrangement.SpaceBetween, Arrangement.spacedBy(10.dp)) { content(Modifier) }
}

/** The grey box under the video. A click anywhere opens it. */
@Composable
private fun Description(watch: Screen.Watch, page: VideoPage, state: AppState, onTime: (Long) -> Unit) {
    var open by remember(page) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(top = 11.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (open) Modifier else Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { open = true }).padding(12.dp),
    ) {
        // While closed, the short form of this is beside the title.
        if (open || page.description.isBlank()) {
            Text(
                listOfNotNull(page.viewCount?.let { "%,d views".format(it) }, page.published?.let(::formatPublished)).joinToString("  "),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        // The website puts the first three beside the numbers, which this page shows next to the title.
        val tags = remember(page) { Regex("(?<![\\w#&/])#[\\p{L}\\p{M}\\p{N}_]+").findAll(page.description).map { it.value }.distinct().take(3).joinToString(" ") }
        if (!open && tags.isNotEmpty()) Text(tags, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        if (page.description.isNotBlank()) {
            val text = @Composable {
                Text(
                    linkedText(page.description, state::openLink, onTime), style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                )
            }
            // Text that can be selected keeps the clicks for itself.
            if (open) SelectionContainer { text() } else text()
        }
        if (!open) {
            Text("...more", style = MaterialTheme.typography.titleSmall)
            return@Column
        }
        if (page.chapters.isNotEmpty()) Chapters(page.chapters, onTime)
        if (watch.stream?.details?.let { !it.isLive && it.subtitles.isNotEmpty() } == true) {
            Text("Transcript", Modifier.padding(top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
            PillButton("Show transcript", { state.openTranscript(watch) }, linkColor().copy(alpha = 0.15f), linkColor())
        }
        Text("Show less", Modifier.padding(top = 16.dp).clickable { open = false }, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun Chapters(chapters: List<Chapter>, onTime: (Long) -> Unit) {
    Text("Chapters", Modifier.padding(top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(chapters) { chapter ->
            Column(Modifier.width(144.dp).clip(RoundedCornerShape(8.dp)).clickable { onTime(chapter.startSeconds) }) {
                AsyncImage(
                    chapter.pictureUrl, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.Black),
                    contentScale = ContentScale.Crop,
                )
                Text(chapter.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    formatDuration(chapter.startSeconds), Modifier.padding(vertical = 4.dp).background(linkColor().copy(alpha = 0.15f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                    color = linkColor(), style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
