package youthoob.android.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import youthoob.android.Draft
import youthoob.android.SENDING
import kotlin.math.abs
import youthoob.shared.MAY_SLIDE
import coil3.size.Precision
import coil3.request.ImageRequest
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import youthoob.shared.titleOf
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import youthoob.shared.threadStart
import youthoob.shared.threadBranch
import youthoob.shared.glassCircle
import youthoob.shared.fadesBelow
import youthoob.shared.skinPanel
import youthoob.shared.pageBackground
import youthoob.shared.LocalSkin
import androidx.compose.material.icons.outlined.Download
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import youthoob.core.ageOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import youthoob.android.AppState
import youthoob.android.Loading
import youthoob.android.Panel
import youthoob.android.Watch
import youthoob.core.Comment
import youthoob.core.Rating
import youthoob.core.formatCount
import youthoob.core.formatPublished
import youthoob.core.formatViews
import youthoob.core.shortAge
import youthoob.shared.ClipPanel
import androidx.compose.material.icons.outlined.ContentCut

/** The open video, above every page. It fills the screen, or plays on in a small window that can be dragged anywhere. */
@Composable
fun WatchLayer(state: AppState) {
    val watch = state.watch ?: return
    val player = state.player
    val scope = rememberCoroutineScope()
    // 1 when the page is open, 0 when the video is small.
    val open = remember { Animatable(0f) }
    LaunchedEffect(state.expanded) { open.animateTo(if (state.expanded) 1f else 0f, tween(260)) }
    var place by remember { mutableStateOf<Offset?>(null) }
    val whole = state.fullscreen || state.inPictureInPicture
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wide = constraints.maxWidth
        val high = constraints.maxHeight
        val smallWide = with(density) { 200.dp.roundToPx() }
        val smallHigh = smallWide * 9 / 16
        val gap = with(density) { 10.dp.roundToPx() }
        val room = maxOf(NAVIGATION, roomBelow())
        val bar = with(density) { room.roundToPx() }
        // Upright videos get more room, as on YouTube, but leave space for the page.
        val largeHigh = (wide / player.shape.coerceIn(0.9f, 16f / 9)).toInt()
        val shown by remember { derivedStateOf { open.value > 0.01f } }
        val settled by remember { derivedStateOf { open.value > 0.99f } }
        fun corner() = place ?: Offset((wide - smallWide - gap).toFloat(), (high - bar - smallHigh - gap).toFloat())

        if (shown && !whole) Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = ((open.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
            translationY = (1 - open.value) * high * 0.6f
        }.pageBackground(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize().padding(top = with(density) { largeHigh.toDp() })) { WatchPage(watch, state) }
        }

        Box(
            Modifier.layout { measurable, _ ->
                val part = if (whole) 1f else open.value
                val w = if (whole) wide else lerp(smallWide, wide, part)
                val h = if (whole) high else lerp(smallHigh, largeHigh, part)
                val from = corner()
                val picture = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { if (whole) picture.place(0, 0) else picture.place((from.x * (1 - part)).toInt(), (from.y * (1 - part)).toInt()) }
            }.graphicsLayer {
                shape = RoundedCornerShape(12.dp * (1 - if (whole) 1f else open.value))
                // The dot of the timeline hangs below the open video.
                clip = whole || open.value < 1
            }.background(Color.Black).pointerInput(state.expanded, whole, high) {
                when {
                    state.inPictureInPicture -> Unit
                    state.fullscreen -> detectVerticalDragGestures { change, by -> if (by > 12) { change.consume(); state.fullscreen = false } }
                    state.expanded -> {
                        var way = 0f
                        // A tap may slide a little. Moving the video for that would take its buttons away in the middle of a double tap.
                        val least = MAY_SLIDE.toPx()
                        var moved = false
                        fun end() {
                            if (moved && way > high * 0.12f) state.makeSmall()
                            else if (moved) {
                                if (way < -high * 0.05f) state.fullscreen = true
                                scope.launch { open.animateTo(1f, tween(180)) }
                            }
                            way = 0f
                            moved = false
                        }
                        detectVerticalDragGestures(onDragEnd = ::end, onDragCancel = ::end) { change, by ->
                            change.consume()
                            way += by
                            if (!moved && abs(way) > least) {
                                moved = true
                                way = 0f
                            }
                            if (moved) scope.launch { open.snapTo((1 - way / (high * 0.8f)).coerceIn(0f, 1f)) }
                        }
                    }
                    else -> detectDragGestures { change, by ->
                        change.consume()
                        val to = corner() + by
                        place = Offset(to.x.coerceIn(0f, (wide - smallWide).toFloat()), to.y.coerceIn(0f, (high - smallHigh).toFloat()))
                    }
                }
            },
        ) {
            if (watch.official) {
                key(watch) { OfficialPicture(watch, state, Modifier.fillMaxSize()) }
                // While the video is small, a touch opens it instead of reaching YouTube's page.
                if (!shown && !whole) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { state.expanded = true } }) {
                    IconButton(state::closePlayer, Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))) { Icon(Icons.Default.Close, "Close", Modifier.size(18.dp), tint = Color.White) }
                }
                return@Box
            }
            VideoPicture(player, Modifier.fillMaxSize())
            if (!player.hasPicture && watch.error == null) Thumbnail(watch.video, Modifier.fillMaxSize(), large = true)
            if (state.inPictureInPicture) return@Box
            if (settled || whole) SlowHold { PlayerControls(watch, state) }
            else if (!shown) SmallControls(state)
            if (settled || whole) watch.lastSkip?.let { SkipNotice(state, watch, it, Modifier.align(Alignment.TopCenter)) }
        }
    }
}

@Composable
private fun SkipNotice(state: AppState, watch: Watch, skip: youthoob.core.Skip, modifier: Modifier) {
    Row(modifier.padding(top = 8.dp).clip(CircleShape).background(Color(0xEE202020)).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(skip.kind.notice, color = Color.White, style = MaterialTheme.typography.bodyMedium)
        TextButton({
            state.player.seekTo((skip.from * 1000).toLong())
            watch.lastSkip = null
        }) { Text("Watch it") }
    }
}

@Composable
private fun SmallControls(state: AppState) {
    val player = state.player
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { state.expanded = true } }) {
        IconButton(state::closePlayer, Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))) { Icon(Icons.Default.Close, "Close", Modifier.size(18.dp), tint = Color.White) }
        IconButton(player::toggle, Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))) { Icon(if (player.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (player.playing) "Pause" else "Play", tint = Color.White) }
        val seen = if (player.duration > 0) player.position.toFloat() / player.duration else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(seen.coerceIn(0f, 1f)).height(3.dp).background(LocalSkin.current?.takeIf { it.floats }?.accentOverVideo ?: MaterialTheme.colorScheme.primary))
    }
}

/** Everything under the video. */
@Composable
private fun WatchPage(watch: Watch, state: AppState) {
    val scroll = remember(watch) { androidx.compose.foundation.lazy.LazyListState() }
    Box(Modifier.fillMaxSize()) {
        // The glass shows the colors of the video. The picture is so small that stretching it blurs it.
        if (LocalSkin.current?.floats == true && state.settings.current.glassGlow && MaterialTheme.colorScheme.background.luminance() < 0.5f) {
            val context = LocalContext.current
            val glow = remember(watch.id) { ImageRequest.Builder(context).data("https://i.ytimg.com/vi/${watch.id}/mqdefault.jpg").size(8, 5).precision(Precision.EXACT).build() }
            AsyncImage(glow, null, Modifier.fillMaxWidth().fillMaxHeight(0.75f).fadesBelow(0.2f), alpha = 0.45f, contentScale = ContentScale.FillBounds)
        }
        Column {
        watch.section?.let { part ->
            val player = state.player
            ClipPanel(part, player.duration / 1000.0, { player.position / 1000.0 }, state.clipProgress, state.clipQuality(watch), state.clipFps(watch), state.chosenFps(watch), { state.chooseFps(watch, it) }, { watch.section = it }, { state.saveClip(watch) }, { watch.section = null }, Modifier.padding(12.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (watch.title.isNotEmpty() || watch.error == null) item("about") { About(watch, state) }
            val related = watch.page?.related.orEmpty().filterNot(state.hiddenChannels::has)
            val upNext = watch.queue.dropWhile { it.id != watch.id }.drop(1).take(20)
            if (upNext.isNotEmpty()) {
                item("queue") { Text("Up next in this playlist", Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium) }
                items(upNext, key = { "queue ${it.id}" }) { VideoRow(it, state) { state.openVideo(it, watch.queue) } }
                item("divider") { HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant) }
            }
            val shorts = related.filter { it.isShort }
            if (shorts.isNotEmpty() && !state.settings.current.hideShorts) item("shorts") { ShortsShelf(shorts, state) }
            items(related.filter { !it.isShort }.distinctBy { it.id }, key = { it.id }) { VideoCard(it, state) }
            if (watch.page == null && watch.error == null) item("loading") { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { Spinner() } }
        }
        }
        AnimatedVisibility(watch.panel != null, enter = slideInVertically(tween(240)) { it }, exit = slideOutVertically(tween(200)) { it }) {
            // Keeps what it shows while it slides away.
            val panel = remember { watch.panel }
            Column(Modifier.fillMaxSize().pageBackground(MaterialTheme.colorScheme.background).clickable(enabled = false) {}.imePadding()) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(40.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
                Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (panel == Panel.COMMENTS) "Comments" else "Description", style = MaterialTheme.typography.titleLarge)
                    if (panel == Panel.COMMENTS) watch.commentCount?.let { Text(formatCount(it), Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ watch.panel = null }) { Icon(Icons.Default.Close, "Close") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (panel == Panel.COMMENTS) {
                    val answering = isAnswering(watch, state)
                    if (!answering) {
                        CommentBox(watch, state)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (watch.commentsState != Loading.OFF && !answering) Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
                        Chip("Top", !watch.newestComments) { state.sortComments(watch, newestFirst = false) }
                        Chip("Newest", watch.newestComments) { state.sortComments(watch, newestFirst = true) }
                    }
                    Comments(watch, state)
                } else Description(watch, state)
            }
        }
    }
}

@Composable
private fun About(watch: Watch, state: AppState) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val page = watch.page
    var menu by remember { mutableStateOf(false) }
    val glass = LocalSkin.current?.floats == true
    Column(if (LocalSkin.current == null || glass) Modifier else Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp).skinPanel().clip(LocalSkin.current!!.shape())) {
        Column(Modifier.fillMaxWidth().clickable { watch.panel = Panel.DESCRIPTION }.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            // YouTube lets a long title fade at the right edge.
            var cut by remember { mutableStateOf(false) }
            Text(titleOf(watch.id, watch.title), if (cut) Modifier.fadeAtEnd() else Modifier, style = type.titleLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, onTextLayout = { cut = it.hasVisualOverflow })
            Row(Modifier.padding(top = 3.dp)) {
                val facts = listOfNotNull(
                    page?.likes?.let { "${formatCount(it)} likes" }, watch.dislikes?.let { "${formatCount(it)} dislikes" }, (page?.viewCount ?: watch.video.viewCount)?.let(::formatViews),
                    (page?.published?.let(::ageOf) ?: watch.video.published)?.let(::shortAge),
                )
                var factsCut by remember { mutableStateOf(false) }
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(colors.onBackground, fontWeight = FontWeight.Medium)) { append(watch.channel) }
                    for (fact in facts) append("   $fact")
                }, Modifier.weight(1f, fill = false).then(if (factsCut) Modifier.fadeAtEnd() else Modifier), color = colors.onSurfaceVariant, style = type.bodySmall, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, onTextLayout = { factsCut = it.hasVisualOverflow })
                Text(" ...more", style = type.labelMedium, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelPicture(page?.channelAvatarUrl ?: state.book[watch.channel]?.avatarUrl ?: watch.video.channelAvatarUrl, watch.channel, 32.dp, Modifier.clip(CircleShape).clickable { state.openChannel(watch.channelId, watch.channel) })
            SubscribeButton(watch.subscribed, { state.subscribe(watch, it) }, Modifier.padding(start = 8.dp))
            Spacer(Modifier.weight(1f))
            Act(if (watch.rating == Rating.LIKE) LikedIcon else LikeIcon, "Like") { state.rate(watch, Rating.LIKE) }
            Act(if (watch.rating == Rating.DISLIKE) DislikedIcon else DislikeIcon, "Dislike") { state.rate(watch, Rating.DISLIKE) }
            Act(ShareIcon, "Share") { state.share(context, watch.id) }
            Act(Icons.Default.MoreHoriz, "More") { menu = true }
            Spacer(Modifier.width(3.dp))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 13.dp).fillMaxWidth().then(if (glass) Modifier.skinPanel(16.dp).clip(RoundedCornerShape(16.dp)) else Modifier.clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant)).clickable { watch.panel = Panel.COMMENTS }.padding(12.dp)) {
            Row {
                Text("Comments", style = type.titleSmall)
                watch.commentCount?.let { Text(formatCount(it), Modifier.padding(start = 4.dp), color = colors.onSurfaceVariant, style = type.bodyMedium) }
            }
            val first = watch.comments.firstOrNull()
            if (first != null) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(first.avatarUrl, first.author, 24.dp)
                Text(first.text, Modifier.padding(start = 12.dp), style = type.bodyMedium, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            } else Text(if (watch.commentsState == Loading.OFF) "Comments are turned off." else if (watch.commentsState == Loading.FAILED || watch.error != null && watch.commentsState == Loading.NOT_YET) "The comments could not be loaded." else if (watch.commentsState == Loading.DONE) "No comments yet." else "Loading…", Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, style = type.bodyMedium, minLines = 2)
        }
    }
    if (menu) Sheet({ menu = false }) {
        SheetRow(Icons.Outlined.WatchLater, "Save to Watch later") {
            menu = false
            state.saveForLater(watch.video)
        }
        if (watch.stream?.details?.isLive != true) SheetRow(Icons.Outlined.Download, "Download") {
            menu = false
            state.choosingDownload = watch.video
        }
        if (watch.stream?.details?.isLive == false) SheetRow(Icons.Outlined.ContentCut, "Repeat a part or save a clip") {
            menu = false
            state.chooseSection(watch)
        }
        SheetRow(Icons.Outlined.Description, "Description") {
            menu = false
            watch.panel = Panel.DESCRIPTION
        }
        SheetRow(Icons.Outlined.AccountCircle, "Go to channel") {
            menu = false
            state.openChannel(watch.channelId, watch.channel)
        }
    }
}

private fun Modifier.fadeAtEnd() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.horizontalGradient(0.88f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** One of the plain signs next to Subscribe. They stand 41 apart. */
@Composable
private fun Act(icon: ImageVector, name: String, onClick: () -> Unit) = Box(Modifier.size(41.dp, 48.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) { Icon(icon, name, if (LocalSkin.current?.floats == true) Modifier.size(22.dp).glassCircle(7.5.dp) else Modifier.size(24.dp)) }

@Composable
private fun Description(watch: Watch, state: AppState) {
    val page = watch.page
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Text(titleOf(watch.id, watch.title), style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            for ((value, name) in listOfNotNull(page?.likes?.let { formatCount(it) to "Likes" }, page?.viewCount?.let { formatCount(it) to "Views" }, page?.published?.let { formatPublished(it) to "Published" })) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = MaterialTheme.typography.titleMedium)
                Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(linked(page?.description.orEmpty().ifEmpty { "No description." }, state), Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private val Links = Regex("https?://[^\\s)]+|\\b(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})\\b")

/** Makes addresses and times in a text work. */
@Composable
private fun linked(text: String, state: AppState): AnnotatedString {
    val context = LocalContext.current
    val style = TextLinkStyles(SpanStyle(Color(0xFF3EA6FF)))
    return remember(text) {
        buildAnnotatedString {
            var done = 0
            for (match in Links.findAll(text)) {
                append(text.substring(done, match.range.first))
                withLink(LinkAnnotation.Clickable(match.value, style) {
                    if (match.value.startsWith("http")) {
                        if (Regex("https?://(www\\.|m\\.)?(youtube\\.com|youtu\\.be)/").containsMatchIn(match.value)) state.openLink(match.value) else state.openOutside(context, match.value)
                    } else {
                        val (hours, minutes, seconds) = match.destructured
                        state.player.seekTo(((hours.toLongOrNull() ?: 0) * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000)
                    }
                }) { append(match.value) }
                done = match.range.last + 1
            }
            append(text.substring(done))
        }
    }
}

/** Looks like a field until it is touched. Then it is one, in the same place. */
@Composable
fun CommentBox(watch: Watch, state: AppState) = Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp)) {
    ChannelPicture(state.owner?.pictureUrl, state.owner?.name ?: "", 40.dp, Modifier.padding(top = 4.dp))
    val draft = state.draftFor(watch)
    if (draft != null) return@Row WriteBox(draft, state, Modifier.padding(start = 12.dp).weight(1f)) { state.send(draft, watch, watch.comments) }
    Box(Modifier.padding(start = 12.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clickable { state.write(watch) }.padding(horizontal = 12.dp), Alignment.CenterStart) {
        Text("Add a comment...", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** With the keyboard open, a small phone has no room for more than the reply that is written. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun isAnswering(watch: Watch, state: AppState) = WindowInsets.isImeVisible && state.draft?.let { it.videoId == watch.id && it.replyTo != null } == true

/** Where a comment or a reply is written, with what can be done with it below. */
@Composable
private fun WriteBox(draft: Draft, state: AppState, modifier: Modifier, onSend: () -> Unit) {
    // A list only keeps the line that is written above the keyboard, not the buttons below it.
    val whole = remember { BringIntoViewRequester() }
    var writing by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(keyboard, writing, draft.text.count { it == '\n' }) {
        if (!writing || keyboard == 0) return@LaunchedEffect
        delay(120)
        whole.bringIntoView()
    }
    WriteField(draft, state, modifier.bringIntoViewRequester(whole).onFocusChanged { writing = it.hasFocus }, onSend)
}

@Composable
private fun WriteField(draft: Draft, state: AppState, modifier: Modifier, onSend: () -> Unit) = Column(modifier) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    var words by remember(draft) { mutableStateOf(TextFieldValue(draft.text, TextRange(draft.text.length))) }
    LaunchedEffect(draft) {
        if (!draft.greeted) focus.requestFocus()
        draft.greeted = true
    }
    BasicTextField(
        words,
        {
            if (it.text.length <= LONGEST_COMMENT) {
                words = it
                draft.text = it.text
            }
        },
        Modifier.fillMaxWidth().focusRequester(focus), maxLines = 6, cursorBrush = SolidColor(colors.onBackground),
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    ) { line ->
        Box(Modifier.heightIn(min = 48.dp).border(1.dp, colors.onBackground, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 13.dp), Alignment.CenterStart) {
            if (words.text.isEmpty()) Text(if (draft.replyTo == null) "Add a comment..." else "Add a reply...", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            line()
        }
    }
    draft.error?.let { Text(it, Modifier.padding(top = 6.dp), color = colors.error, style = MaterialTheme.typography.bodySmall) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.End, Alignment.CenterVertically) {
        if (draft.needsChannel) TextButton(state::createChannel) { Text("Create a channel") }
        TextButton({ state.draft = null }) { Text("Cancel", color = colors.onBackground) }
        TextButton(onSend, enabled = words.text.isNotBlank()) { Text(if (draft.replyTo == null) "Comment" else "Reply", fontWeight = FontWeight.Bold) }
    }
}

private const val LONGEST_COMMENT = 10_000

@Composable
fun Comments(watch: Watch, state: AppState) {
    val scroll = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { scroll.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 5 } } }
    LaunchedEffect(nearEnd, watch.commentsState) { if (nearEnd && watch.commentsState == Loading.DONE) state.loadComments(watch, more = true) }
    // The list stays at the comment it showed, so the user's own new one would be hidden above it.
    val newest = watch.comments.firstOrNull()?.id
    LaunchedEffect(newest) { if (newest?.startsWith(SENDING) == true) scroll.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(vertical = 8.dp)) {
        items(watch.comments, key = { it.id }) { OneComment(it, watch, state) }
        // Another name for the first wait. Otherwise the list would stay with it, below the comments that come in above.
        item(if (watch.comments.isEmpty()) "start" else "end") {
            when (watch.commentsState) {
                Loading.NOW, Loading.NOT_YET -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner() }
                Loading.FAILED -> Problem("The comments could not be loaded.") { state.loadComments(watch, more = watch.comments.isNotEmpty()) }
                Loading.OFF -> Message("Comments are turned off.")
                Loading.DONE -> if (watch.comments.isEmpty()) Message("No comments yet.")
            }
        }
    }
}

/** Colors and sizes are those of YouTube's own app. [back] is how far to the left the line of the comment above runs, for a reply. */
@Composable
private fun OneComment(comment: Comment, watch: Watch, state: AppState, back: Dp? = null, last: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    val line = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
    val context = LocalContext.current
    var long by remember { mutableStateOf(false) }
    var isLong by remember { mutableStateOf(false) }
    val replies = remember { mutableStateListOf<Comment>() }
    var open by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(comment.replies) }
    var repliesAt by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    fun load() {
        val next = more ?: return
        if (loading) return
        loading = true
        scope.launch {
            val found = state.repliesOf(next)
            failed = found == null
            if (found != null) {
                val known = replies.mapTo(HashSet()) { it.id }
                replies += found.comments.filter { known.add(it.id) }
                more = found.next
            }
            loading = false
        }
    }
    val picture = if (back == null) 32.dp else 24.dp
    val author = Modifier.clip(CircleShape).clickable { comment.authorId?.let { state.openChannel(it, comment.author) } }
    // Liking a comment happens on YouTube's own page.
    val onYouTube = { state.openInBrowser(context, "https://m.youtube.com/watch?v=${watch.id}&lc=${comment.id}") }
    Row(
        (if (back == null) Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp) else Modifier.threadBranch(line, back, 12.dp + picture / 2, last).padding(top = 12.dp))
            .fillMaxWidth().then(if (comment.replies != null) Modifier.threadStart(line, picture, button = 40.dp) { if (open) repliesAt else null } else Modifier),
    ) {
        ChannelPicture(comment.avatarUrl, comment.author.removePrefix("@"), picture, author)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            if (comment.pinned) Row(Modifier.padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PushPin, null, Modifier.size(13.dp), tint = muted)
                Text(" Pinned", color = muted, style = small)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    comment.author, Modifier.weight(1f, fill = false).then(if (comment.byCreator) Modifier.background(MaterialTheme.colorScheme.outlineVariant, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp) else Modifier),
                    color = if (comment.byCreator) MaterialTheme.colorScheme.onBackground else muted, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                comment.published?.let { Text(" · ${shortAge(it)}", color = muted, style = small, maxLines = 1) }
            }
            Text(
                linked(comment.text, state), Modifier.padding(top = 3.dp).clickable(enabled = isLong) { long = !long }, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (long) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow) isLong = true },
            )
            if (isLong) Text(if (long) "Show less" else "Read more", Modifier.clickable { long = !long }.padding(vertical = 3.dp), color = muted, style = MaterialTheme.typography.bodyMedium)
            // Nothing can be done with it before YouTube has it.
            if (comment.id.startsWith(SENDING)) return@Column
            Row(Modifier.offset(x = (-10).dp).height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                @Composable
                fun action(icon: ImageVector, name: String, text: String = "", onClick: () -> Unit = onYouTube) = Row(Modifier.fillMaxHeight().clip(CircleShape).clickable(onClickLabel = name, onClick = onClick).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, name, Modifier.size(16.dp))
                    if (text.isNotEmpty()) Text(text, Modifier.padding(start = 6.dp), color = muted, style = small)
                }
                action(LikeIcon, "Like on YouTube", if (comment.likes > 0) formatCount(comment.likes) else "")
                action(DislikeIcon, "Dislike on YouTube")
                action(Icons.AutoMirrored.Outlined.Comment, "Reply") {
                    state.write(watch, comment)
                }
                if (comment.hearted) Icon(Icons.Default.Favorite, "Liked by the creator", Modifier.padding(start = 8.dp).size(14.dp), tint = Color(0xFFFF0033))
            }
            state.draftFor(watch, comment)?.let { draft ->
                WriteBox(draft, state, Modifier.padding(top = 4.dp)) {
                    open = true
                    state.send(draft, watch, replies)
                }
            }
            if (comment.replies == null) {
                for (own in replies) OneComment(own, watch, state)
                return@Column
            }
            val count = if (comment.replyCount == 1) "1 reply" else if (comment.replyCount > 1) "${formatCount(comment.replyCount.toLong())} replies" else "Replies"
            Row(Modifier.offset(x = (-2).dp).height(40.dp).clip(CircleShape).clickable {
                open = !open
                if (open && replies.isEmpty()) load()
            }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(count, style = MaterialTheme.typography.labelLarge)
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.padding(start = 4.dp).size(18.dp))
            }
            if (!open) return@Column
            val gap = picture / 2 + 12.dp
            Column(Modifier.fillMaxWidth().onPlaced { repliesAt = it.positionInParent().y }) {
                val end = more == null && !loading
                replies.forEachIndexed { place, reply -> key(reply.id) { OneComment(reply, watch, state, gap, last = end && place == replies.lastIndex) } }
                if (loading) Spinner(Modifier.padding(vertical = 12.dp), 22.dp)
                else if (more != null) Text(
                    if (failed) "The replies could not be loaded. Tap to try again." else "Show more replies",
                    Modifier.threadBranch(line, gap, 20.dp, last = true).clickable(onClick = ::load).padding(vertical = 10.dp, horizontal = 4.dp), color = Color(0xFF3EA6FF), style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
