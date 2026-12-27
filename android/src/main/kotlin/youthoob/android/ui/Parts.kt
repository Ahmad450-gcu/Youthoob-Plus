package youthoob.android.ui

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import youthoob.core.statsLine

@Composable
fun ChannelPicture(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        Text(name.trimStart('@').take(1).uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
        val label = if (video.isLive) "LIVE" else if (video.durationSeconds > 0) formatDuration(video.durationSeconds) else null
        if (label != null) Text(
            label, Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(4.dp))
                .background(if (video.isLive) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.7f)).padding(horizontal = 4.dp, vertical = 1.dp),
            color = Color.White, style = MaterialTheme.typography.labelMedium,
        )
        if (video.watchedPercent > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.4f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(video.watchedPercent / 100f).background(Color(0xFFFF0033)))
        }
    }
}

/** A video as wide as the screen, as on Home. */
@Composable
fun VideoCard(video: VideoSummary, state: AppState, onOpen: () -> Unit = { state.openVideo(video) }) {
    val known = state.book[video.channel]
    LaunchedEffect(video.id) { if (video.channelAvatarUrl == null) state.book.want(video) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(bottom = 12.dp)) {
        Thumbnail(video, Modifier.fillMaxWidth(), large = true)
        Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
            ChannelPicture(video.channelAvatarUrl ?: known?.avatarUrl, video.channel, 40.dp, Modifier.clip(CircleShape).clickable { state.openChannel(video.channelId, video.channel) })
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(video.channel, video.statsLine()).filter { it.isNotBlank() }.joinToString(" • "), Modifier.padding(top = 3.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            VideoMenu(video, state)
        }
    }
}

/** A video with a small picture at the left, as in the history and in playlists. */
@Composable
fun VideoRow(video: VideoSummary, state: AppState, onOpen: () -> Unit = { state.openVideo(video) }) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
        Thumbnail(video, Modifier.width(160.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(video.channel, Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(video.statsLine(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        VideoMenu(video, state)
    }
}

@Composable
private fun VideoMenu(video: VideoSummary, state: AppState) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        IconButton({ open = true }, Modifier.size(40.dp)) { Icon(Icons.Default.MoreVert, "More", Modifier.size(18.dp)) }
        DropdownMenu(open, { open = false }) {
            @Composable
            fun item(name: String, action: () -> Unit) = DropdownMenuItem({ Text(name) }, {
                open = false
                action()
            })
            item("Save to Watch later") { state.saveForLater(video) }
            item("Share") { state.share(context, video.id) }
            if (video.channel.isNotBlank()) item("Go to channel") { state.openChannel(video.channelId, video.channel) }
            if (video.dismissKey != null) item("Not interested") { state.notInterested(video) }
        }
    }
}

@Composable
fun ShortCard(video: VideoSummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(9f / 16).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onOpen)) {
        AsyncImage(video.thumbnailUrl ?: "https://i.ytimg.com/vi/${video.id}/oardefault.jpg", null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(90.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(video.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            video.viewCount?.let { Text("${formatCount(it)} views", color = Color.White, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun ShortsShelf(videos: List<VideoSummary>, state: AppState, title: String = "Shorts") {
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(title, Modifier.padding(start = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(videos, key = { it.id }) { ShortCard(it, { state.openShort(it, videos) }, Modifier.width(158.dp)) }
        }
    }
}

@Composable
fun ChannelName(name: String, mark: ChannelMark, style: androidx.compose.ui.text.TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (mark != ChannelMark.NONE) Icon(Icons.Default.CheckCircle, "Verified", Modifier.padding(start = 4.dp).size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ChannelRow(channel: ChannelSummary, state: AppState) {
    Row(Modifier.fillMaxWidth().clickable { state.openChannel(channel.id, channel.name) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Row(Modifier.fillMaxWidth().clickable { state.openPlaylist(playlist) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
        PlaylistPicture(playlist, Modifier.width(160.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(playlist.channel, "Playlist").filter { it.isNotBlank() }.joinToString(" • "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
        is Trailer -> VideoCard(entry.video, state)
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

/** A list that loads more by itself and can be pulled down to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndlessList(
    list: Listing, state: AppState, modifier: Modifier = Modifier, small: Boolean = false, onOpen: ((VideoSummary) -> Unit)? = null,
    insertAt: Int = -1, insert: (@Composable () -> Unit)? = null, header: LazyListScope.() -> Unit = {},
) {
    LaunchedEffect(list) { state.start(list) }
    val nearEnd by remember(list) { derivedStateOf { list.scroll.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 6 } } }
    LaunchedEffect(nearEnd, list.loading, list.entries.size) { if (nearEnd && list.entries.isNotEmpty()) state.loadMore(list) }
    val hideShorts = state.settings.current.hideShorts
    PullToRefreshBox(list.refreshing, { state.refresh(list) }, modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list.scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
            header()
            val shown = list.entries.filter { !hideShorts || it !is VideoSummary || !it.isShort }
            val before = if (insert == null) shown else shown.take(insertAt)
            items(before, key = { it.key }, contentType = { it::class }) { EntryRow(it, state, small, { state.videosIn(list.entries) }, onOpen) }
            if (insert != null && list.entries.isNotEmpty()) {
                item("inserted") { insert() }
                items(shown.drop(insertAt), key = { it.key }, contentType = { it::class }) { EntryRow(it, state, small, { state.videosIn(list.entries) }, onOpen) }
            }
            item("end") {
                when {
                    list.needsAccount -> SignInPrompt(state)
                    list.error != null -> Problem(list.error!!) { state.retry(list) }
                    list.loading && !list.refreshing -> Box(Modifier.fillMaxWidth().height(if (list.entries.isEmpty()) 320.dp else 72.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) }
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.AccountCircle, null, Modifier.size(80.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Sign in to see your own videos", style = MaterialTheme.typography.titleLarge)
        Text("Your feed, subscriptions, history, and playlists appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        PillButton("Sign in", { state.go(Page.SignIn) }, strong = true)
    }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false, height: Dp = 36.dp, icon: (@Composable RowScope.() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick, modifier.height(height), shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp),
        colors = if (strong) ButtonDefaults.buttonColors(colors.onBackground, colors.background) else ButtonDefaults.buttonColors(colors.surfaceVariant, colors.onSurface),
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun SubscribeButton(subscribed: Boolean?, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    PillButton(if (subscribed == true) "Subscribed" else "Subscribe", { onChange(subscribed != true) }, modifier, strong = subscribed != true)

/** The height of the buttons at the bottom of the app. */
val NAVIGATION = 52.dp

/** The bar above every page but the first ones. */
@Composable
fun BackBar(title: String, state: AppState, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ state.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}
