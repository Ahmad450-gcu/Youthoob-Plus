package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import youthoob.core.PlaylistSummary
import youthoob.core.VideoSummary

/** A playlist as YouTube shows it: what it is on the left, its videos on the right. */
@Composable
fun PlaylistScreen(list: Screen.VideoList, playlist: PlaylistSummary, state: AppState) {
    // Liked videos are liked ones, so they leave the list by taking the like back.
    fun remove(video: VideoSummary): (() -> Unit)? = if (list is Screen.PlaylistPage && playlist.isOwn && playlist.id != "LL") ({ state.removeFromPlaylist(list, video) }) else null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 900.dp
        Row(Modifier.fillMaxSize().padding(start = 24.dp)) {
            if (wide) About(list, playlist, state, Modifier.padding(top = 24.dp, bottom = 24.dp).width(360.dp).fillMaxHeight(), picture = true)
            VideoGrid(list, state, asRows = true, header = { if (!wide) About(list, playlist, state, Modifier.fillMaxWidth(), picture = false) else Spacer(Modifier.height(8.dp)) }, rowGap = 8.dp, row = { _, video ->
                VideoRow(video, state, 215.dp, remove(video))
            })
        }
    }
}

@Composable
private fun About(list: Screen.VideoList, playlist: PlaylistSummary, state: AppState, modifier: Modifier, picture: Boolean) {
    val first = list.videos.firstOrNull()
    val image = first?.thumbnailUrl?.let { sharpPicture(it) ?: it } ?: playlist.thumbnailUrl
    val color = playlist.color?.let { Color(0xFF000000 or it.toLong()) }
    val type = MaterialTheme.typography
    val muted = Color.White.copy(alpha = 0.7f)
    val background = MaterialTheme.colorScheme.background
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(color ?: Color(0xFF3A3A3A))) {
        // Without a color from YouTube, the picture itself gives it.
        if (color == null && picture && image != null) AsyncImage(image, null, Modifier.fillMaxSize().blur(60.dp), contentScale = ContentScale.Crop, alpha = 0.6f)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.33f to background.copy(alpha = 0.3f), 1f to background)))
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.padding(24.dp)) {
                if (picture) {
                    AsyncImage(image, null, Modifier.padding(bottom = 16.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f)).clickableRow("Play all") { if (first != null) state.playAll(list.videos, playlist.title) }, contentScale = ContentScale.Crop)
                }
                Text(playlist.title, style = type.headlineMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (playlist.channel.isNotEmpty()) Row(Modifier.padding(top = 6.dp).channelLink(playlist.channelId, state), verticalAlignment = Alignment.CenterVertically) {
                    playlist.channelAvatarUrl?.let { ChannelPicture(it, playlist.channel, 24.dp); Spacer(Modifier.width(8.dp)) }
                    Text("by ${playlist.channel}", style = type.labelMedium, maxLines = 1)
                }
                val count = playlist.videoCount ?: list.videos.size.toLong().takeIf { list.next == null && list.started }
                val facts = listOfNotNull("Playlist".takeIf { !playlist.isAlbum } ?: "Album", count?.let { if (it == 1L) "1 video" else "$it videos" }, playlist.views?.let { "%,d views".format(it) })
                Text(facts.joinToString(" • "), Modifier.padding(top = 8.dp), muted, style = type.bodySmall)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).height(40.dp).clip(CircleShape).background(Color.White).clickableRow { if (first != null) state.playAll(list.videos, playlist.title) },
                        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.PlayArrow, null, tint = Color.Black)
                        Text("Play all", color = Color.Black, style = type.labelLarge)
                    }
                    val round = Color.White.copy(alpha = 0.1f)
                    RoundButton(Icons.Default.Shuffle, "Shuffle", 40.dp, round) { state.shuffle(list) }
                    if (playlist.id !in listOf("WL", "LL")) RoundButton(Icons.AutoMirrored.Outlined.Reply, "Share", 40.dp, round) { state.copyPlaylistLink(playlist.id) }
                }
                if (playlist.description.isNotBlank()) {
                    var open by remember { mutableStateOf(false) }
                    Text(playlist.description, Modifier.padding(top = 16.dp).clickableRow { open = !open }, muted, style = type.bodySmall, maxLines = if (open) 20 else 2, overflow = TextOverflow.Ellipsis)
                }
                if (playlist.isOwn && playlist.id !in listOf("WL", "LL")) Box(Modifier.padding(top = 12.dp)) { DeletePlaylistButton(playlist, state) }
            }
        }
    }
}
