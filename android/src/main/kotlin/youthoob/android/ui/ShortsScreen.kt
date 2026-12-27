package youthoob.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import youthoob.android.AppState
import youthoob.android.Page
import youthoob.android.Watch
import youthoob.core.Rating
import youthoob.core.formatCount

/** Upright videos, one after another. */
@Composable
fun ShortsScreen(page: Page.Shorts, state: AppState) {
    LaunchedEffect(page) { state.startShorts(page) }
    DisposableEffect(page) { onDispose { state.leaveShorts() } }
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        if (page.videos.isEmpty()) {
            page.error?.let { Problem(it) { state.startShorts(page) } } ?: CircularProgressIndicator(color = Color.White)
            return@Box
        }
        val pager = rememberPagerState(page.index) { page.videos.size }
        LaunchedEffect(pager.settledPage) { state.showShort(page, pager.settledPage) }
        VerticalPager(pager, Modifier.fillMaxSize(), key = { page.videos[it].id }) { index ->
            val video = page.videos[index]
            val watch = state.short?.takeIf { it.id == video.id }
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { if (watch != null) state.player.toggle() }) {
                if (watch != null) VideoPicture(state.player, Modifier.fillMaxSize())
                if (watch == null || !state.player.hasPicture) AsyncImage("https://i.ytimg.com/vi/${video.id}/oardefault.jpg", null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(220.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
                if (watch != null) Overlay(watch, state)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Overlay(watch: Watch, state: AppState) {
    val player = state.player
    val context = LocalContext.current
    var comments by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        watch.error?.let { Box(Modifier.align(Alignment.Center)) { Problem(it) { state.showShort(state.page as? Page.Shorts ?: return@Problem, (state.page as Page.Shorts).index) } } }
        if (watch.error == null && (watch.stream == null || player.waiting)) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        else if (watch.error == null && !player.playing) Icon(Icons.Default.PlayArrow, "Play", Modifier.align(Alignment.Center).size(72.dp), tint = Color.White.copy(alpha = 0.85f))
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            Action(Icons.Default.ThumbUp, watch.page?.likes?.let(::formatCount) ?: "Like", watch.rating == Rating.LIKE) { state.rate(watch, Rating.LIKE) }
            Action(Icons.Default.ThumbDown, watch.dislikes?.let(::formatCount) ?: "Dislike", watch.rating == Rating.DISLIKE) { state.rate(watch, Rating.DISLIKE) }
            Action(Icons.AutoMirrored.Filled.Comment, watch.commentCount?.let(::formatCount) ?: "Comments") { comments = true }
            Action(Icons.AutoMirrored.Filled.Reply, "Share", mirrored = true) { state.share(context, watch.id) }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.8f).padding(start = 12.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(watch.page?.channelAvatarUrl, watch.channel, 32.dp)
                Text(watch.channel, Modifier.weight(1f, fill = false).clickable { state.openChannel(watch.channelId, watch.channel) }.padding(horizontal = 10.dp), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SubscribeButton(watch.subscribed, { state.subscribe(watch, it) })
            }
            Text(watch.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val seen = if (player.duration > 0) player.position.toFloat() / player.duration else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(seen.coerceIn(0f, 1f)).height(2.dp).background(MaterialTheme.colorScheme.primary))
    }
    if (comments) ModalBottomSheet({ comments = false }) { Box(Modifier.fillMaxHeight(0.7f)) { Comments(watch, state) } }
}

@Composable
private fun Action(icon: ImageVector, name: String, on: Boolean = false, mirrored: Boolean = false, onClick: () -> Unit) = Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, name, Modifier.size(30.dp).graphicsLayer { if (mirrored) scaleX = -1f }, tint = if (on) MaterialTheme.colorScheme.primary else Color.White)
    Text(name, Modifier.padding(top = 4.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
}
