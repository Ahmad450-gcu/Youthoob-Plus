package youthoob.android.ui

import youthoob.shared.glassPanel
import youthoob.shared.pageBackground
import youthoob.shared.LocalGlass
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
                        fun end() {
                            if (way > high * 0.12f) state.makeSmall()
                            else {
                                if (way < -high * 0.05f) state.fullscreen = true
                                scope.launch { open.animateTo(1f, tween(180)) }
                            }
                            way = 0f
                        }
                        detectVerticalDragGestures(onDragEnd = ::end, onDragCancel = ::end) { change, by ->
                            change.consume()
                            way += by
                            scope.launch { open.snapTo((1 - way / (high * 0.8f)).coerceIn(0f, 1f)) }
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
        Text("Sponsor skipped", color = Color.White, style = MaterialTheme.typography.bodyMedium)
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
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(seen.coerceIn(0f, 1f)).height(3.dp).background(MaterialTheme.colorScheme.primary))
    }
}

/** Everything under the video. */
@Composable
private fun WatchPage(watch: Watch, state: AppState) {
    val scroll = remember(watch) { androidx.compose.foundation.lazy.LazyListState() }
    Box(Modifier.fillMaxSize()) { Column {
        watch.section?.let { part ->
            val player = state.player
            ClipPanel(part, player.duration / 1000.0, { player.position / 1000.0 }, state.clipProgress, state.clipQuality(watch), state.clipFps(watch), state.chosenFps(watch), { state.chooseFps(watch, it) }, { watch.section = it }, { state.saveClip(watch) }, { watch.section = null }, Modifier.padding(12.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (watch.title.isNotEmpty() || watch.error == null) item("about") { About(watch, state) }
            val related = watch.page?.related.orEmpty()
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
            Column(Modifier.fillMaxSize().pageBackground(MaterialTheme.colorScheme.background).clickable(enabled = false) {}) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(40.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
                Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (panel == Panel.COMMENTS) "Comments" else "Description", style = MaterialTheme.typography.titleLarge)
                    if (panel == Panel.COMMENTS) watch.commentCount?.let { Text(formatCount(it), Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ watch.panel = null }) { Icon(Icons.Default.Close, "Close") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (panel == Panel.COMMENTS) {
                    val context = LocalContext.current
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChannelPicture(state.owner?.pictureUrl, state.owner?.name ?: "", 40.dp)
                        // Writing needs a key that the phone does not have yet, so YouTube's own page opens.
                        Box(Modifier.padding(start = 12.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clickable { state.openInBrowser(context, "https://m.youtube.com/watch?v=${watch.id}") }.padding(horizontal = 12.dp), Alignment.CenterStart) {
                            Text("Add a comment...", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    Column(if (LocalGlass.current == null) Modifier else Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 14.dp).glassPanel().clip(RoundedCornerShape(20.dp))) {
        Column(Modifier.fillMaxWidth().clickable { watch.panel = Panel.DESCRIPTION }.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            // YouTube lets a long title fade at the right edge.
            var cut by remember { mutableStateOf(false) }
            Text(watch.title, if (cut) Modifier.fadeAtEnd() else Modifier, style = type.titleLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, onTextLayout = { cut = it.hasVisualOverflow })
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
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 13.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant).clickable { watch.panel = Panel.COMMENTS }.padding(12.dp)) {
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
private fun Act(icon: ImageVector, name: String, onClick: () -> Unit) = Box(Modifier.size(41.dp, 48.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) { Icon(icon, name, Modifier.size(24.dp)) }

@Composable
private fun Description(watch: Watch, state: AppState) {
    val page = watch.page
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Text(watch.title, style = MaterialTheme.typography.titleLarge)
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

@Composable
fun Comments(watch: Watch, state: AppState) {
    val scroll = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { scroll.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 5 } } }
    LaunchedEffect(nearEnd, watch.commentsState) { if (nearEnd && watch.commentsState == Loading.DONE) state.loadComments(watch, more = true) }
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(vertical = 8.dp)) {
        items(watch.comments, key = { it.id }) { OneComment(it, state) }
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

@Composable
private fun OneComment(comment: Comment, state: AppState, isReply: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var long by remember { mutableStateOf(false) }
    val replies = remember { mutableStateListOf<Comment>() }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(start = if (isReply) 0.dp else 16.dp, end = if (isReply) 0.dp else 16.dp, top = 10.dp, bottom = 6.dp)) {
        ChannelPicture(comment.avatarUrl, comment.author, if (isReply) 24.dp else 32.dp, Modifier.clip(CircleShape).clickable { comment.authorId?.let { state.openChannel(it, comment.author) } })
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            if (comment.pinned) Text("Pinned", color = muted, style = MaterialTheme.typography.labelSmall)
            Text(listOfNotNull(comment.author, comment.published?.let(::shortAge)).joinToString(" • "), color = muted, style = MaterialTheme.typography.bodySmall)
            Text(linked(comment.text, state), Modifier.padding(top = 3.dp).clickable { long = !long }, style = MaterialTheme.typography.bodyMedium, maxLines = if (long) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(LikeIcon, "Likes", Modifier.size(15.dp), tint = muted)
                if (comment.likes > 0) Text(formatCount(comment.likes), Modifier.padding(start = 6.dp), color = muted, style = MaterialTheme.typography.bodySmall)
            }
            val load = comment.replies
            if (load != null && replies.isEmpty()) Text(
                if (loading) "Loading…" else if (comment.replyCount == 1) "1 reply" else if (comment.replyCount > 1) "${comment.replyCount} replies" else "Replies",
                Modifier.clickable(enabled = !loading) {
                    loading = true
                    scope.launch {
                        val found = state.repliesOf(load)
                        val known = HashSet<String>()
                        replies += found.filter { known.add(it.id) }
                        loading = false
                    }
                }.padding(vertical = 8.dp),
                color = Color(0xFF3EA6FF), style = MaterialTheme.typography.labelLarge,
            )
            replies.forEach { OneComment(it, state, isReply = true) }
        }
    }
}
