package youthoob.android.ui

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import youthoob.core.formatSubscribers
import youthoob.core.formatViews
import youthoob.core.shortAge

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
        val bar = with(density) { NAVIGATION.roundToPx() }
        // Upright videos get more room, as on YouTube, but leave space for the page.
        val largeHigh = (wide / player.shape.coerceIn(0.9f, 16f / 9)).toInt()
        val shown by remember { derivedStateOf { open.value > 0.01f } }
        val settled by remember { derivedStateOf { open.value > 0.99f } }
        fun corner() = place ?: Offset((wide - smallWide - gap).toFloat(), (high - bar - smallHigh - gap).toFloat())

        if (shown && !whole) Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = ((open.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
            translationY = (1 - open.value) * high * 0.6f
        }.background(MaterialTheme.colorScheme.background)) {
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
                clip = true
            }.background(Color.Black).pointerInput(state.expanded, whole, high) {
                when {
                    state.inPictureInPicture -> Unit
                    state.fullscreen -> detectVerticalDragGestures { change, by -> if (by > 12) { change.consume(); state.fullscreen = false } }
                    state.expanded -> {
                        var way = 0f
                        fun end() {
                            if (way > high * 0.12f) state.expanded = false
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
            if (!player.hasPicture) Thumbnail(watch.video, Modifier.fillMaxSize(), large = true)
            if (state.inPictureInPicture) return@Box
            if (settled || whole) PlayerControls(watch, state)
            else if (!shown) SmallControls(state)
        }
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
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
            item("about") { About(watch, state) }
            val related = watch.page?.related.orEmpty()
            if (watch.queue.isNotEmpty()) {
                item("queue") { Text("Up next in this playlist", Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium) }
                items(watch.queue.dropWhile { it.id != watch.id }.drop(1).take(20), key = { "queue ${it.id}" }) { VideoRow(it, state) { state.openVideo(it, watch.queue) } }
                item("divider") { HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant) }
            }
            val shorts = related.filter { it.isShort }
            if (shorts.isNotEmpty() && !state.settings.current.hideShorts) item("shorts") { ShortsShelf(shorts, state) }
            items(related.filter { !it.isShort }.distinctBy { it.id }, key = { it.id }) { VideoCard(it, state) }
            if (watch.page == null && watch.error == null) item("loading") { Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) } }
        }
        AnimatedVisibility(watch.panel != null, enter = slideInVertically(tween(240)) { it }, exit = slideOutVertically(tween(200)) { it }) {
            // Keeps what it shows while it slides away.
            val panel = remember { watch.panel }
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(enabled = false) {}) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (panel == Panel.COMMENTS) "Comments" else "Description", style = MaterialTheme.typography.titleLarge)
                    if (panel == Panel.COMMENTS) watch.commentCount?.let { Text(formatCount(it), Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ watch.panel = null }) { Icon(Icons.Default.Close, "Close") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (panel == Panel.COMMENTS) Comments(watch, state) else Description(watch, state)
            }
        }
    }
}

@Composable
private fun About(watch: Watch, state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current
    val page = watch.page
    Column {
        Column(Modifier.fillMaxWidth().clickable { watch.panel = Panel.DESCRIPTION }.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(watch.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val facts = listOfNotNull((page?.viewCount ?: watch.video.viewCount)?.let(::formatViews), (watch.video.published ?: page?.published)?.let { shortAge(formatPublished(it)) })
            Text((facts + "...more").joinToString("  "), Modifier.padding(top = 5.dp), color = muted, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().clickable { state.openChannel(watch.channelId, watch.channel) }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelPicture(page?.channelAvatarUrl ?: state.book[watch.channel]?.avatarUrl ?: watch.video.channelAvatarUrl, watch.channel, 36.dp)
            Text(watch.channel, Modifier.weight(1f, fill = false).padding(start = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            page?.subscribers?.let { Text(formatSubscribers(it), Modifier.padding(start = 8.dp), color = muted, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.weight(0.01f).width(8.dp))
            SubscribeButton(watch.subscribed, { state.subscribe(watch, it) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Row(Modifier.height(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), verticalAlignment = Alignment.CenterVertically) {
                Rate(if (watch.rating == Rating.LIKE) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp, "Like", page?.likes?.let(::formatCount)) { state.rate(watch, Rating.LIKE) }
                Box(Modifier.width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)))
                Rate(if (watch.rating == Rating.DISLIKE) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, "Dislike", watch.dislikes?.let(::formatCount)) { state.rate(watch, Rating.DISLIKE) }
            }
            PillButton("Share", { state.share(context, watch.id) }, height = 34.dp) { Icon(Icons.AutoMirrored.Outlined.Reply, null, Modifier.size(18.dp).graphicsLayer { scaleX = -1f }) }
            PillButton("Save", { state.saveForLater(watch.video) }, height = 34.dp) { Icon(Icons.Outlined.BookmarkBorder, null, Modifier.size(18.dp)) }
        }
        Column(Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { watch.panel = Panel.COMMENTS }.padding(12.dp)) {
            Row {
                Text("Comments", style = MaterialTheme.typography.titleSmall)
                watch.commentCount?.let { Text(formatCount(it), Modifier.padding(start = 6.dp), color = muted, style = MaterialTheme.typography.bodyMedium) }
            }
            val first = watch.comments.firstOrNull()
            if (first != null) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(first.avatarUrl, first.author, 24.dp)
                Text(first.text, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else Text(if (watch.commentsState == Loading.OFF) "Comments are turned off." else if (watch.commentsState == Loading.FAILED) "The comments could not be loaded." else if (watch.commentsState == Loading.DONE) "No comments yet." else "Loading…", Modifier.padding(top = 10.dp), color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Rate(icon: ImageVector, name: String, count: String?, onClick: () -> Unit) = Row(Modifier.clickable(onClick = onClick).height(34.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, name, Modifier.size(18.dp))
    if (count != null) Text(count, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
}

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
        item("end") {
            when (watch.commentsState) {
                Loading.NOW, Loading.NOT_YET -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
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
                Icon(Icons.Outlined.ThumbUp, "Likes", Modifier.size(15.dp), tint = muted)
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
