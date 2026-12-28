package youthoob.desktop

import youthoob.shared.titleOf
import youthoob.shared.LocalSkin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import youthoob.core.ChannelSummary
import youthoob.core.Entry
import youthoob.core.PlaylistSummary
import youthoob.core.Post
import youthoob.core.Shelf
import youthoob.core.Trailer
import youthoob.core.VideoSummary
import youthoob.core.formatSubscribers
import youthoob.core.statsLine
import youthoob.shared.MarkIcon

/** One thing in a list that YouTube mixes: a search, or the Home and Posts of a channel. */
@Composable
fun EntryRow(entry: Entry, list: Screen.VideoList, state: AppState, hideShorts: Boolean) {
    val inChannel = (list as? Screen.TabList)?.isSearch == true
    val thumbnail = if (inChannel) 246.dp else null
    val line = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
    Column {
        when (entry) {
            is VideoSummary -> if (!hideShorts || !entry.isShort) SearchResult(entry, state, thumbnail)
            is ChannelSummary -> ChannelRow(entry, state)
            is PlaylistSummary -> PlaylistResult(entry, state, thumbnail)
            is Post -> PostCard(entry, state, Modifier.padding(bottom = 16.dp).widthIn(max = 642.dp).fillMaxWidth())
            is Trailer -> TrailerRow(entry, state)
            is Shelf -> when {
                entry.entries.all { it is VideoSummary && it.isShort } -> if (!hideShorts) ShortsShelf(entry.entries.filterIsInstance<VideoSummary>(), state)
                list is Screen.Results -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.titleLarge)
                    entry.entries.forEach { EntryRow(it, list, state, hideShorts) }
                }
                else -> ShelfRow(entry, state)
            }
        }
        if (inChannel) HorizontalDivider(Modifier.padding(vertical = 16.dp), color = line)
        else if (entry is Shelf && list is Screen.Results) HorizontalDivider(Modifier.padding(top = 16.dp), color = line)
    }
}

/** A row that goes on to the right. */
@Composable
private fun ShelfRow(shelf: Shelf, state: AppState) {
    val page = state.screen as? Screen.ChannelPage
    val open: (() -> Unit)? = when {
        shelf.playlist != null -> ({ state.openPlaylist(shelf.playlist!!) })
        shelf.tab != null && page != null && shelf.tab in page.lists -> ({ state.openTab(page, shelf.tab!!) })
        else -> null
    }
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(bottom = 45.dp)) {
        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(if (open == null) Modifier else Modifier.pointerHoverIcon(PointerIcon.Hand).clickableRow(onClick = open), verticalAlignment = Alignment.CenterVertically) {
                shelf.pictureUrl?.let { ChannelPicture(it, shelf.title, 32.dp); Spacer(Modifier.width(8.dp)) }
                Text(shelf.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val videos = shelf.entries.filterIsInstance<VideoSummary>()
            if (shelf.canPlayAll && videos.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                PillButton("Play all", { state.playAll(videos, shelf.title) }, Color.Transparent, height = 32.dp) { Icon(Icons.Default.PlayArrow, null) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box {
            val skin = LocalSkin.current != null
            LazyRow(Modifier.fillMaxWidth().then(if (skin) Modifier.reaching(8.dp) else Modifier), row, horizontalArrangement = Arrangement.spacedBy(if (skin) 24.dp else 8.dp), contentPadding = if (skin) PaddingValues(8.dp, 0.dp, 16.dp, 8.dp) else PaddingValues(end = 8.dp)) {
                items(shelf.entries, key = { it.key }, contentType = { it::class }) { entry ->
                    when (entry) {
                        is VideoSummary -> if (entry.isShort) ShortCard(entry, state, shelf.entries.filterIsInstance<VideoSummary>(), Modifier.width(210.dp)) else SmallCard(entry, state, Modifier.width(210.dp).padding(top = 1.dp))
                        is PlaylistSummary -> PlaylistCard(entry, state, small = true, modifier = Modifier.width(210.dp))
                        is ChannelSummary -> ChannelCard(entry, state)
                        is Post -> PostCard(entry, state, Modifier.width(318.dp), short = true)
                        else -> Unit
                    }
                }
            }
            val by: (Int) -> Unit = { direction -> scope.launch { row.animateScrollBy(direction * row.layoutInfo.viewportSize.width * 0.8f) } }
            // Level with the middle of the pictures.
            val height = if (shelf.entries.first() is Post) 200.dp else 118.dp
            if (row.canScrollBackward) ArrowButton(Icons.Default.ChevronLeft, "Previous", Modifier.align(Alignment.TopStart).offset(x = (-20).dp, y = height / 2 - 20.dp)) { by(-1) }
            if (row.canScrollForward) ArrowButton(Icons.Default.ChevronRight, "Next", Modifier.align(Alignment.TopEnd).offset(x = 20.dp, y = height / 2 - 20.dp)) { by(1) }
        }
    }
}

@Composable
private fun ArrowButton(icon: ImageVector, name: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f), CircleShape).clickableRow(onClick = onClick), Alignment.Center) { Icon(icon, name) }

/** A channel in a row of channels. */
@Composable
private fun ChannelCard(channel: ChannelSummary, state: AppState) = Column(Modifier.width(210.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.channelLink(channel.id, state), horizontalAlignment = Alignment.CenterHorizontally) {
        ChannelPicture(channel.avatarUrl, channel.name, 103.dp)
        Row(Modifier.padding(top = 12.dp, start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(channel.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MarkIcon(channel.mark, Modifier.padding(start = 4.dp))
        }
        Text(channel.subscribers?.let { "${formatSubscribers(it)} subscribers" }.orEmpty(), Modifier.padding(top = 2.dp, bottom = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    SubscribeButton(channel.id, state)
}

/** The video a channel shows first. A click plays it on its own page. */
@Composable
private fun TrailerRow(trailer: Trailer, state: AppState) {
    val video = trailer.video
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 32.dp)) {
        PlainPicture(video, state, Modifier.width(424.dp))
        Column(Modifier.padding(start = 24.dp).weight(1f)) {
            Text(titleOf(video.id, video.title), Modifier.pointerHoverIcon(PointerIcon.Hand).clickableRow { state.openVideo(video.id, video) }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(video.viewCount?.let { "%,d views".format(it) }, video.published).joinToString(" • "), Modifier.padding(vertical = 8.dp), muted, style = MaterialTheme.typography.bodySmall)
            Text(linkedText(trailer.description, state::openLink) {}, style = MaterialTheme.typography.bodyMedium, maxLines = 7, overflow = TextOverflow.Ellipsis)
            Text("Read more", Modifier.padding(top = 8.dp).clickableRow { state.openVideo(video.id, video) }, muted, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun PostCard(post: Post, state: AppState, modifier: Modifier, short: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography
    val outside = { state.openLink("https://www.youtube.com/post/${post.id}") }
    val corner = RoundedCornerShape(12.dp)
    Row(modifier.border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f), corner).padding(16.dp)) {
        Box(Modifier.channelLink(post.author.id.ifEmpty { null }, state)) { ChannelPicture(post.author.avatarUrl, post.author.name, if (short) 24.dp else 40.dp) }
        Column(Modifier.padding(start = if (short) 8.dp else 16.dp).weight(1f)) {
            Row(Modifier.padding(bottom = 3.dp)) {
                Text(post.author.name, Modifier.channelLink(post.author.id.ifEmpty { null }, state), style = small.labelMedium, maxLines = 1)
                Text(post.published.orEmpty(), Modifier.padding(start = 8.dp), muted, style = small.bodySmall, maxLines = 1)
            }
            var open by remember { mutableStateOf(false) }
            var long by remember { mutableStateOf(false) }
            if (post.text.isNotBlank()) {
                val lines = if (short) 3 else if (open) Int.MAX_VALUE else 5
                SelectionContainer { Text(linkedText(post.text, state::openLink) {}, style = if (short) small.bodyMedium else small.bodyLarge.copy(lineHeight = small.titleMedium.lineHeight), maxLines = lines, minLines = if (short) 3 else 1, overflow = TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow) long = true }) }
                if (long && !short) Text(if (open) "Show less" else "Read more", Modifier.padding(top = 4.dp).clickableRow { open = !open }, muted, style = small.titleSmall)
            }
            Pictures(post.pictures, if (short) 210.dp else 512.dp, square = short, outside)
            post.video?.let { video ->
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().border(1.dp, muted.copy(alpha = 0.3f), corner).clip(corner)) {
                    PlainPicture(video, state, Modifier.width(if (short) 110.dp else 246.dp), 0.dp)
                    Column(Modifier.padding(12.dp).weight(1f)) {
                        Text(titleOf(video.id, video.title), style = small.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(video.channel, Modifier.padding(top = 4.dp), muted, style = small.bodySmall, maxLines = 1)
                        Text(video.statsLine(), color = muted, style = small.bodySmall, maxLines = 1)
                    }
                }
            }
            // Voting needs the website, so an answer opens the post there.
            post.choices.take(if (short) 3 else 10).forEach {
                Text(it, Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).border(1.dp, muted.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).clickableRow(onClick = outside).padding(12.dp), style = small.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(top = 8.dp).offset(x = (-8).dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                @Composable
                fun button(icon: ImageVector, name: String, text: String? = null) = Row(Modifier.clip(CircleShape).clickableRow(name, onClick = outside).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, name, Modifier.size(16.dp))
                    if (text != null) Text(text, Modifier.padding(start = 8.dp), muted, style = small.bodySmall)
                }
                button(Icons.Outlined.ThumbUp, "Like on youtube.com", post.likes)
                button(Icons.Outlined.ThumbDown, "Dislike on youtube.com")
                button(Icons.AutoMirrored.Outlined.Comment, "Comments on youtube.com", post.comments)
            }
        }
    }
}

/** The pictures of a post, one at a time. */
@Composable
private fun Pictures(pictures: List<String>, width: Dp, square: Boolean, onClick: () -> Unit) {
    if (pictures.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    Box(Modifier.padding(top = 8.dp).width(width).then(if (square || pictures.size > 1) Modifier.aspectRatio(1f) else Modifier.widthIn(max = width)).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickableRow(onClick = onClick)) {
        AsyncImage(pictures[index], null, if (square || pictures.size > 1) Modifier.fillMaxSize() else Modifier.fillMaxWidth(), contentScale = if (square || pictures.size > 1) ContentScale.Crop else ContentScale.FillWidth)
        if (pictures.size > 1) {
            Text("${index + 1}/${pictures.size}", Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp), Color.White, style = MaterialTheme.typography.labelMedium)
            if (index > 0) ArrowButton(Icons.Default.ChevronLeft, "Previous picture", Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) { index-- }
            if (index < pictures.lastIndex) ArrowButton(Icons.Default.ChevronRight, "Next picture", Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) { index++ }
        }
    }
}
