package youthoob.android.ui

import androidx.compose.runtime.compositionLocalOf
import youthoob.shared.glassCircle
import youthoob.shared.titleOf
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.ui.graphics.RectangleShape
import youthoob.shared.skinPanel
import youthoob.shared.skinEdge
import youthoob.shared.Skin
import youthoob.shared.LocalSkin
import youthoob.android.PreviewChoice
import youthoob.android.Preview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PlayArrow
import coil3.size.Precision
import coil3.request.ImageRequest
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.NotInterested
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import youthoob.core.formatViews
import youthoob.shared.MarkIcon
import youthoob.shared.NoteIcon
import youthoob.shared.ShortsMark
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import youthoob.android.AppState
import youthoob.android.Listing
import youthoob.android.Page
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.Entry
import youthoob.core.PlaylistSummary
import youthoob.core.Post
import youthoob.core.Shelf
import youthoob.core.Trailer
import youthoob.core.VideoSummary
import youthoob.core.formatCount
import youthoob.core.formatDuration
import youthoob.core.formatSubscribers

@Composable
fun ChannelPicture(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        Text(name.trimStart('@').take(1).uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun BoxScope.LengthLabel(video: VideoSummary, large: Boolean) {
    val label = if (video.isLive) "LIVE" else if (video.durationSeconds > 0) formatDuration(video.durationSeconds) else null
    if (label != null) Row(
        Modifier.align(Alignment.BottomEnd).padding(if (large) 8.dp else 4.dp).height(20.dp).clip(RoundedCornerShape(4.dp))
            .background(if (video.isLive) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.6f)).padding(horizontal = 4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        if (video.isMusic) Icon(NoteIcon, null, Modifier.size(12.dp), tint = Color.White)
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

/** The picture of a video, with its length and how much of it was seen. */
@Composable
fun Thumbnail(video: VideoSummary, modifier: Modifier = Modifier, large: Boolean = false) {
    Box(modifier.aspectRatio(16f / 9).background(MaterialTheme.colorScheme.surfaceVariant)) {
        // YouTube has this size for every video, and it is exactly as wide as most phones.
        val url = "https://i.ytimg.com/vi/${video.id}/${if (large) "hq720" else "mqdefault"}.jpg"
        var failed by remember(video.id) { mutableStateOf(false) }
        AsyncImage(if (failed) video.thumbnailUrl ?: "https://i.ytimg.com/vi/${video.id}/hqdefault.jpg" else url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
        LengthLabel(video, large)
        if (video.watchedPercent > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.4f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(video.watchedPercent / 100f).background(Color(0xFFFF0033)))
        }
    }
}

private fun VideoSummary.facts() = listOfNotNull(viewCount?.let { if (isLive) formatViews(it).replace(Regex(" views?$"), " watching") else formatViews(it) }, published).joinToString(" • ")

@Composable
private fun Facts(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)

private fun VideoSummary.mark() = if (isArtist) ChannelMark.ARTIST else if (verified) ChannelMark.VERIFIED else ChannelMark.NONE

/** The shade behind a video, which sets it apart from the next one. */
@Composable
private fun cardShade(): Color {
    val background = MaterialTheme.colorScheme.background
    return if (background == Color.Black) Color(0xFF181818) else if (background.luminance() < 0.5f) Color(0xFF212121) else Color(0xFFF2F2F2)
}

/** A video as wide as the screen, as on Home. */
@Composable
fun VideoCard(listed: VideoSummary, state: AppState, onOpen: () -> Unit = { state.openVideo(listed) }) {
    val video = state.book.complete(listed)
    LaunchedEffect(listed.id) { state.book.want(listed) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val skin = LocalSkin.current
    val shade = if (skin == null) cardShade() else Color.Transparent
    val pane = skin?.shape() ?: RoundedCornerShape(20.dp)
    // Glass has no panes around videos. Only the picture is round.
    val glass = skin?.floats == true
    val inset = skin?.cards == true || glass
    val side = if (glass) 6.dp else 16.dp
    Column((if (skin != null) Modifier.padding(start = if (inset) 10.dp else 0.dp, end = if (inset) 10.dp else 0.dp, bottom = if (glass) 6.dp else 14.dp).fillMaxWidth().then(if (skin.cards) Modifier.skinPanel() else Modifier).clip(if (inset) pane else RectangleShape) else Modifier.padding(bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)).background(shade)).clickable(onClick = onOpen)) {
        val preview = state.preview?.takeIf { it.video.id == video.id }
        Box(Modifier.zIndex(1f)) { if (preview == null) Thumbnail(video, if (glass) Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)) else Modifier.fillMaxWidth(), large = true) else PreviewPicture(preview, state) }
        Box {
            // The colors of the picture shine through at the bottom. It is loaded so small that stretching it makes it soft.
            val context = LocalContext.current
            val glow = remember(video.id) { ImageRequest.Builder(context).data("https://i.ytimg.com/vi/${video.id}/mqdefault.jpg").size(8, 5).precision(Precision.EXACT).build() }
            val strength = skin?.shinesThrough ?: 0.11f
            if (strength > 0) AsyncImage(glow, null, Modifier.matchParentSize(), alpha = strength, contentScale = ContentScale.FillBounds)
            if (skin == null) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.3f to shade, 1f to Color.Transparent)))
            Column(Modifier.padding(top = 11.dp, bottom = 14.dp)) {
                Text(titleOf(video.id, video.title), Modifier.padding(horizontal = side), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (video.labels.isNotEmpty()) Row(Modifier.padding(start = side, top = 4.dp), Arrangement.spacedBy(4.dp)) {
                    for (label in video.labels) Text(label, Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)).padding(horizontal = 4.dp), color = muted, style = MaterialTheme.typography.labelSmall)
                }
                Row(Modifier.padding(start = side, end = if (glass) 0.dp else 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelPicture(video.channelAvatarUrl, video.channel, 36.dp, Modifier.clip(CircleShape).clickable { state.openChannel(video.channelId, video.channel) })
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        if (video.channel.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(video.channel, Modifier.weight(1f, fill = false), color = muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MarkIcon(video.mark(), Modifier.padding(start = 4.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            video.viewCount?.let {
                                Icon(Icons.Outlined.PlayArrow, "Views", Modifier.size(14.dp), tint = muted)
                                Text(formatCount(it) + if (video.isLive) " watching" else "", Modifier.padding(start = 2.dp, end = 8.dp), color = muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            video.published?.let { Text(it.replace(Regex(" hours?"), " hr").replace(Regex(" minutes?"), " min"), color = muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    val liked = state.liked[video.id] == true
                    CardButton(if (liked) LikedIcon else LikeIcon, if (liked) "Remove the like" else "Like") { state.like(video) }
                    CardButton(CommentsIcon, "Comments") { state.openComments(video) }
                    CardButton(Icons.Outlined.BookmarkBorder, "Save to Watch later") { state.saveForLater(video) }
                    VideoMenu(video, state, across = true)
                }
            }
        }
    }
}

@Composable
private fun CardButton(icon: ImageVector, name: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(40.dp)) { Icon(icon, name, Modifier.size(20.dp)) }

/** The video playing in its card, with buttons for sound and subtitles, and a line to jump with. */
@Composable
private fun PreviewPicture(preview: Preview, state: AppState) {
    val player = state.previewer
    val details = preview.stream?.details
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9)) {
        val round = if (LocalSkin.current?.floats == true) Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)) else Modifier.fillMaxSize()
        PreviewPicture(player, round.clipToBounds())
        if (!player.hasPicture) return@Box Thumbnail(preview.video, round, large = true)
        LengthLabel(preview.video, large = true)
        preview.transcript?.takeIf { state.previewCaptions }?.let { SubtitleLine(it, player.position / 1000.0, 32) }
        Column(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            PreviewButton(if (state.previewSound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, if (state.previewSound) "Turn the sound off" else "Turn the sound on", state::switchPreviewSound)
            if (details?.subtitles?.isNotEmpty() == true) {
                PreviewButton(if (state.previewCaptions) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaption, if (state.previewCaptions) "Turn subtitles off" else "Turn subtitles on", state::switchPreviewCaptions)
            }
        }
        if (details?.isLive == false) Timeline(player, Modifier.align(Alignment.BottomCenter).padding(horizontal = if (LocalSkin.current?.floats == true) 12.dp else 0.dp).fillMaxWidth()) {}
    }
}

@Composable
private fun PreviewButton(icon: ImageVector, name: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp)) {
    // The dark copy behind it keeps the button readable on a bright video.
    Icon(icon, null, Modifier.offset(1.dp, 1.dp).size(24.dp), Color.Black.copy(alpha = 0.5f))
    Icon(icon, name, Modifier.size(24.dp), Color.White)
}

/** False on a page that waits behind another one, where it must neither play nor load anything. */
val LocalPageShown = compositionLocalOf { true }

/** Lets the first video that is whole on the screen play once the list rests. It stops when most of it has left. */
@Composable
private fun Previews(list: Listing, state: AppState) {
    DisposableEffect(list) { onDispose { state.endPreview() } }
    val seen by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val free = LocalPageShown.current && seen.isAtLeast(Lifecycle.State.RESUMED) && state.watch == null && !state.searching && state.choosingDownload == null && state.saving == null && state.settings.current.previews != PreviewChoice.OFF
    LaunchedEffect(list, free) {
        if (!free) return@LaunchedEffect state.endPreview()
        /** The videos of which at least [part] of the picture is on the screen. */
        fun showing(part: Float): List<String> {
            val view = list.scroll.layoutInfo
            val high = view.viewportSize.width * 9 / 16
            val hidden = high * (1 - part)
            return view.visibleItemsInfo.filter { it.offset >= -hidden && it.offset + high <= view.viewportEndOffset + hidden }.mapNotNull { it.key as? String }
        }
        snapshotFlow { Triple(showing(1f), showing(0.5f), list.scroll.isScrollInProgress) to state.preview }.collectLatest { (now, playing) ->
            val (whole, half, moving) = now
            if (playing != null) {
                if (playing.video.id !in half) state.endPreview()
                return@collectLatest
            }
            if (moving) return@collectLatest
            delay(1_000)
            val videos = list.entries.filterIsInstance<VideoSummary>().associateBy { it.id }
            val next = whole.firstNotNullOfOrNull { id -> videos[id]?.takeIf(state::canPreview) } ?: return@collectLatest
            if (state.previewsNow()) state.startPreview(next)
        }
    }
}

/** One line of a list, which is on a pane of its own in most looks. */
@Composable
private fun Modifier.onPane(): Modifier {
    val skin = LocalSkin.current
    return if (skin?.cards != true) fillMaxWidth() else padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth().skinPanel(16.dp).clip(skin.shape(16.dp))
}

/** A video with a small picture at the left, as in the history and in playlists. */
@Composable
fun VideoRow(listed: VideoSummary, state: AppState, onOpen: () -> Unit = { state.openVideo(listed) }) {
    val video = state.book.complete(listed)
    LaunchedEffect(listed.id) { state.book.want(listed) }
    val skin = LocalSkin.current?.cards == true
    Box(Modifier.onPane().clickable(onClick = onOpen)) {
        Row(if (skin) Modifier.padding(8.dp) else Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Thumbnail(video, Modifier.width(160.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(titleOf(video.id, video.title), Modifier.padding(end = 34.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(video.channel, Modifier.weight(1f, fill = false), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MarkIcon(video.mark(), Modifier.padding(start = 4.dp))
                }
                Facts(video.facts())
            }
        }
        Box(Modifier.align(Alignment.TopEnd)) { VideoMenu(video, state, (-4).dp) }
    }
}

@Composable
private fun VideoMenu(video: VideoSummary, state: AppState, up: Dp = 0.dp, across: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    IconButton({ open = true }, Modifier.offset(y = up).size(if (across) 40.dp else 48.dp)) { Icon(if (across) Icons.Default.MoreHoriz else Icons.Default.MoreVert, "More", Modifier.size(20.dp)) }
    if (open) Sheet({ open = false }) {
        @Composable
        fun item(icon: ImageVector, name: String, action: () -> Unit) = SheetRow(icon, name) {
            open = false
            action()
        }
        if (!video.isShort && !video.isLive) {
            item(Icons.AutoMirrored.Outlined.PlaylistPlay, "Play next in queue") { state.addToQueue(video, next = true) }
            item(Icons.AutoMirrored.Outlined.PlaylistAdd, "Play last in queue") { state.addToQueue(video, next = false) }
        }
        item(Icons.Outlined.WatchLater, "Save to Watch later") { state.saveForLater(video) }
        item(Icons.Outlined.BookmarkBorder, "Save to playlist") { state.chooseSaving(video.id) }
        if (!video.isLive) item(Icons.Outlined.Download, "Download") { state.choosingDownload = video }
        item(ShareIcon, "Share") { state.share(context, video.id) }
        if (video.channel.isNotBlank()) item(Icons.Outlined.AccountCircle, "Go to channel") { state.openChannel(video.channelId, video.channel) }
        if (video.dismissKey != null) item(Icons.Outlined.NotInterested, "Not interested") { state.notInterested(video) }
        if (video.channel.isNotBlank()) item(Icons.Outlined.RemoveCircleOutline, "Don't recommend channel") { state.hideChannel(video) }
        item(Icons.Outlined.Flag, "Report on YouTube") { state.openInBrowser(context, "https://www.youtube.com/watch?v=${video.id}") }
    }
}

/** The upright picture of a Short. Some have none, and then the wide one is shown. */
@Composable
fun ShortPicture(video: VideoSummary, scale: ContentScale) {
    var failed by remember(video.id) { mutableStateOf(false) }
    val upright = video.thumbnailUrl ?: "https://i.ytimg.com/vi/${video.id}/oardefault.jpg"
    AsyncImage(if (failed) "https://i.ytimg.com/vi/${video.id}/hqdefault.jpg" else upright, null, Modifier.fillMaxSize(), contentScale = scale, onError = { failed = true })
}

@Composable
fun ShortCard(video: VideoSummary, onOpen: () -> Unit, modifier: Modifier = Modifier, titled: Boolean = true) {
    Box(modifier.clip(RoundedCornerShape(if (titled) 8.dp else 0.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onOpen)) {
        ShortPicture(video, ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(90.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            if (titled) Text(titleOf(video.id, video.title), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            video.viewCount?.let { Text("${formatCount(it)} views", color = Color.White, style = if (titled) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
fun ShortsShelf(videos: List<VideoSummary>, state: AppState, title: String = "Shorts") {
    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ShortsMark, null, Modifier.size(24.dp), tint = Color(0xFFFF0033))
            Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(videos, key = { it.id }) { ShortCard(it, { state.openShort(it, videos) }, Modifier.width(160.dp).aspectRatio(9f / 16)) }
        }
    }
}

@Composable
fun ChannelName(name: String, mark: ChannelMark, style: androidx.compose.ui.text.TextStyle, large: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MarkIcon(mark, Modifier.padding(start = if (large) 8.dp else 4.dp), if (large) 18.dp else 14.dp, large, if (large) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ChannelRow(channel: ChannelSummary, state: AppState) {
    Row(Modifier.onPane().clickable { state.openChannel(channel.id, channel.name) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ChannelPicture(channel.avatarUrl, channel.name, 72.dp, Modifier.padding(horizontal = 0.dp))
        Column(Modifier.weight(1f).padding(start = 20.dp)) {
            ChannelName(channel.name, channel.mark, MaterialTheme.typography.titleMedium)
            val about = listOfNotNull(channel.handle, channel.subscribers?.let { "${formatSubscribers(it)} subscribers" }).joinToString(" • ")
            Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun PlaylistRow(playlist: PlaylistSummary, state: AppState) {
    Row(Modifier.onPane().clickable { state.openPlaylist(playlist) }.padding(horizontal = if (LocalSkin.current?.cards == true) 8.dp else 16.dp, vertical = 8.dp)) {
        PlaylistPicture(playlist, Modifier.width(160.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(playlist.channel, "Playlist").filter { it.isNotBlank() }.joinToString(" • "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaylistPicture(playlist: PlaylistSummary, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        AsyncImage(playlist.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Row(
            Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 4.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(14.dp), tint = Color.White)
            Text(playlist.videoCount?.toString() ?: "Playlist", Modifier.padding(start = 2.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PostRow(post: Post) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelPicture(post.author.avatarUrl, post.author.name, 32.dp)
            Text(listOfNotNull(post.author.name, post.published).joinToString(" • "), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall)
        }
        Text(post.text, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium)
        post.pictures.firstOrNull()?.let { AsyncImage(it, null, Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth) }
    }
}

/** One thing in a list that YouTube mixes. */
@Composable
fun EntryRow(entry: Entry, state: AppState, small: Boolean, siblings: () -> List<VideoSummary>, onOpen: ((VideoSummary) -> Unit)?) {
    when (entry) {
        is VideoSummary -> {
            val open = { if (onOpen != null) onOpen(entry) else if (entry.isShort) state.openShort(entry, siblings()) else state.openVideo(entry) }
            if (small) VideoRow(entry, state, open) else VideoCard(entry, state, open)
        }
        is ChannelSummary -> ChannelRow(entry, state)
        is PlaylistSummary -> PlaylistRow(entry, state)
        is Post -> PostRow(entry)
        is Trailer -> Column(Modifier.fillMaxWidth().clickable { state.openVideo(entry.video) }) {
            Thumbnail(entry.video, Modifier.fillMaxWidth(), large = true)
            Text(entry.video.title, Modifier.padding(horizontal = 12.dp, vertical = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            HorizontalDivider(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        is Shelf -> {
            val videos = entry.entries.filterIsInstance<VideoSummary>()
            if (videos.isNotEmpty() && videos.all { it.isShort }) {
                if (!state.settings.current.hideShorts) ShortsShelf(videos, state, entry.title)
            } else Column {
                Text(entry.title, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.titleLarge)
                entry.entries.forEach { EntryRow(it, state, small = true, siblings = { videos }, onOpen = null) }
            }
        }
    }
}

/** Puts up to [across] videos in each row. Shorts have a shelf of their own there. */
internal fun tilesOf(entries: List<Entry>, across: Int): List<List<Entry>> {
    val rows = mutableListOf<MutableList<Entry>>()
    for (entry in entries) {
        if (entry is VideoSummary && entry.isShort) continue
        val last = rows.lastOrNull()
        if (entry is VideoSummary && last != null && last.first() is VideoSummary && last.size < across) last += entry else rows += mutableListOf(entry)
    }
    return rows
}

/** A small picture with the title below it. */
@Composable
private fun VideoTile(video: VideoSummary, state: AppState, modifier: Modifier, lines: Int) = Column(modifier.clickable { state.openVideo(video) }) {
    Thumbnail(video, Modifier.fillMaxWidth().clip(LocalSkin.current?.shape(8.dp) ?: RoundedCornerShape(8.dp)))
    Row(Modifier.padding(top = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(titleOf(video.id, video.title), style = MaterialTheme.typography.labelLarge, maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(video.channel, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (lines > 1) Box(Modifier.size(28.dp)) { VideoMenu(video, state, (-8).dp) }
    }
}

/** A list that loads more by itself and can be pulled down to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndlessList(
    list: Listing, state: AppState, modifier: Modifier = Modifier, small: Boolean = false, onOpen: ((VideoSummary) -> Unit)? = null,
    insertAt: Int = -1, insert: (@Composable () -> Unit)? = null, across: Int = 1, without: String? = null, header: LazyListScope.() -> Unit = {},
) {
    LaunchedEffect(list) { state.start(list) }
    if (!small && across == 1) Previews(list, state)
    val nearEnd by remember(list) { derivedStateOf { list.scroll.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 6 } } }
    val open = LocalPageShown.current
    LaunchedEffect(open, nearEnd, list.loading, list.entries.size) { if (open && nearEnd && list.entries.isNotEmpty()) state.loadMore(list) }
    val hideShorts = state.settings.current.hideShorts
    PullToRefreshBox(list.refreshing, { state.refresh(list) }, modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list.scroll, contentPadding = PaddingValues(bottom = 24.dp + roomBelow())) {
            header()
            val shown = list.entries.filter { (!hideShorts || it !is VideoSummary || !it.isShort) && it.key != without }
            val before = if (insert == null) shown else shown.take(insertAt)
            val grid = small && shown.isNotEmpty() && shown.all { it is VideoSummary && it.isShort }
            if (grid) items(shown.chunked(2), key = { it.first().key }) { pair ->
                Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(2.dp)) {
                    for (one in pair) ShortCard(one as VideoSummary, { state.openShort(one, state.videosIn(list.entries)) }, Modifier.weight(1f).aspectRatio(2f / 3), titled = false)
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            } else if (across > 1) {
                // Smaller pictures next to each other. Whatever is not a video keeps the whole width.
                val rows = tilesOf(shown, across)
                fun rows(some: List<List<Entry>>) = items(some, key = { it.first().key }) { row ->
                    if (row.first() !is VideoSummary) EntryRow(row.first(), state, small, { state.videosIn(list.entries) }, onOpen)
                    else Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                        for (one in row) VideoTile(one as VideoSummary, state, Modifier.weight(1f), lines = if (across > 2) 1 else 2)
                        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                rows(rows.take(2))
                if (insert != null && list.entries.isNotEmpty()) item("inserted") { insert() }
                rows(rows.drop(2))
            } else items(before, key = { it.key }, contentType = { it::class }) { EntryRow(it, state, small, { state.videosIn(list.entries) }, onOpen) }
            if (insert != null && list.entries.isNotEmpty() && across == 1) {
                item("inserted") { insert() }
                items(shown.drop(insertAt), key = { it.key }, contentType = { it::class }) { EntryRow(it, state, small, { state.videosIn(list.entries) }, onOpen) }
            }
            item("end") {
                when {
                    list.needsAccount -> SignInPrompt(state)
                    list.error != null -> Problem(list.error!!) { state.retry(list) }
                    list.loading && !list.refreshing -> Box(Modifier.fillMaxWidth().height(if (list.entries.isEmpty()) 320.dp else 72.dp), Alignment.Center) { Spinner() }
                    list.entries.isEmpty() && list.started -> Message(list.notice ?: "There is nothing here yet.")
                }
            }
        }
    }
}

@Composable
fun Message(text: String) = Text(text, Modifier.fillMaxWidth().padding(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

@Composable
fun Problem(text: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(text, textAlign = TextAlign.Center)
        PillButton("Try again", retry)
    }
}

@Composable
fun SignInPrompt(state: AppState) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.AccountCircle, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("You're not signed in", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodyLarge, fontSize = 22.sp)
        Text("Sign in to see your feed, subscriptions, history, and playlists", Modifier.padding(top = 10.dp, bottom = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Box(Modifier.height(40.dp).clip(CircleShape).background(Color(0xFF3EA6FF)).clickable { state.go(Page.SignIn) }.padding(horizontal = 16.dp), Alignment.Center) {
            Text("Sign in", color = Color(0xFF0F0F0F), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false, height: Dp = 36.dp, icon: (@Composable RowScope.() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick, modifier.height(height).defaultMinSize(1.dp, 1.dp), shape = LocalSkin.current?.buttonShape ?: CircleShape, contentPadding = PaddingValues(horizontal = if (height < 34.dp) 12.dp else 16.dp),
        colors = if (strong) ButtonDefaults.buttonColors(LocalSkin.current?.strong ?: colors.onBackground, LocalSkin.current?.onStrong ?: colors.background) else ButtonDefaults.buttonColors(colors.surfaceVariant, colors.onSurface),
        border = if (strong) null else LocalSkin.current?.menuEdge,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = if (height < 34.dp) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun SubscribeButton(subscribed: Boolean?, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, height: Dp = 32.dp) =
    PillButton(if (subscribed == true) "Subscribed" else "Subscribe", { onChange(subscribed != true) }, modifier, strong = subscribed != true, height = height)

/** The height of the buttons at the bottom of the app. */
val NAVIGATION = 57.dp

/** The same with the space around them, where they float. */
val FLOATING_NAVIGATION = 74.dp

/** The bar above every page but the first ones. */
@Composable
fun BackBar(title: String, state: AppState, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ state.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.glassCircle()) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}
