package youthoob.android.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import youthoob.shared.glassOverVideo
import youthoob.shared.LocalSkin
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import youthoob.shared.titleOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.IconButton
import youthoob.shared.SearchIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import youthoob.android.AppState
import youthoob.android.Page
import youthoob.android.Loading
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
        LaunchedEffect(page.turnTo) {
            val to = page.turnTo
            if (to in page.videos.indices) pager.animateScrollToPage(to)
            page.turnTo = -1
        }
        SlowHold { VerticalPager(pager, Modifier.fillMaxSize(), key = { page.videos[it].id }) { index ->
            val video = page.videos[index]
            val watch = state.short?.takeIf { it.id == video.id }
            var fast by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().pointerInput(watch) {
                val player = state.player
                if (watch != null) detectTapGestures(
                    onTap = { player.toggle() },
                    onLongPress = {
                        fast = true
                        player.changeSpeed(2f)
                    },
                    onPress = {
                        val before = player.speed
                        // Also when the Short is left while the finger is still down.
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (fast) player.changeSpeed(before)
                            fast = false
                        }
                    },
                )
            }) {
                if (watch != null) VideoPicture(state.player, Modifier.fillMaxSize())
                if (watch == null || !state.player.hasPicture) ShortPicture(video, ContentScale.Fit)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(220.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
                if (watch != null) Overlay(watch, state)
                if (fast) DoubleSpeed(Modifier.align(Alignment.TopCenter))
            }
        } }
        IconButton({ state.searching = true }, Modifier.align(Alignment.TopEnd)) { Icon(SearchIcon, "Search", Modifier.size(24.dp), tint = Color.White) }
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
        if (watch.error == null && (watch.stream == null || watch.offline || player.waiting)) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        else if (watch.error == null && !player.playing) Icon(Icons.Default.PlayArrow, "Play", Modifier.align(Alignment.Center).size(72.dp), tint = Color.White.copy(alpha = 0.85f))
        Column(Modifier.align(Alignment.BottomEnd).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Action(if (watch.rating == Rating.LIKE) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Like", watch.page?.likes?.let(::formatCount) ?: "Like", watch.rating == Rating.LIKE) { state.rate(watch, Rating.LIKE) }
            Action(if (watch.rating == Rating.DISLIKE) DislikedIcon else DislikeIcon, "Dislike", watch.dislikes?.let(::formatCount) ?: "Dislike") { state.rate(watch, Rating.DISLIKE) }
            Action(CommentsIcon, "Comments", watch.commentCount?.let(::formatCount) ?: if (watch.commentsState == Loading.DONE) "0" else " ") { comments = true }
            val saved = state.downloads.of(watch.id)
            Action(if (saved?.done == true) Icons.Outlined.DownloadDone else Icons.Outlined.Download, "Download", if (saved == null || saved.error != null) "Download" else if (saved.done) "Saved" else "${(saved.progress * 100).toInt()}%") { state.choosingDownload = watch.video }
            Action(ShareIcon, "Share", "Share") { state.share(context, watch.id) }
            var menu by remember { mutableStateOf(false) }
            Action(Icons.Default.MoreVert, "More actions", "") { menu = true }
            if (menu) Sheet({ menu = false }) {
                SheetRow(Icons.Outlined.BookmarkBorder, "Save to playlist") { menu = false; state.chooseSaving(watch.id) }
                if (watch.channel.isNotBlank()) SheetRow(Icons.Outlined.RemoveCircleOutline, "Don't recommend this channel") { menu = false; state.hideShortChannel(watch) }
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.82f).padding(start = 16.dp, end = 4.dp, bottom = 18.dp), Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(watch.page?.channelAvatarUrl, watch.channel, 32.dp)
                Text(watch.channel, Modifier.weight(1f, fill = false).clickable { state.openChannel(watch.channelId, watch.channel) }.padding(horizontal = 8.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SubscribeButton(watch.subscribed, { state.subscribe(watch, it) }, height = 40.dp)
            }
            Text(titleOf(watch.id, watch.title), color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (player.duration > 0) Timeline(player, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), inside = true) {}
    }
    if (comments) ModalBottomSheet({ comments = false }) { Column(Modifier.fillMaxHeight(if (state.draft?.videoId == watch.id) 0.95f else 0.7f).imePadding()) {
        if (!isAnswering(watch, state)) CommentBox(watch, state)
        Comments(watch, state)
    } }
}

@Composable
private fun Action(icon: ImageVector, name: String, count: String, on: Boolean = false, onClick: () -> Unit) = Column(Modifier.width(64.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
    val round = if (LocalSkin.current?.floats == true) Modifier.padding(bottom = 3.dp).size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).glassOverVideo().padding(9.dp) else Modifier.padding(4.dp).size(24.dp)
    Icon(icon, name, round, tint = if (on) Color(0xFFFF0033) else Color.White)
    // On a bright picture, white words need a shadow.
    val words = MaterialTheme.typography.labelMedium
    Text(count, color = Color.White, style = if (LocalSkin.current?.floats == true) words.copy(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1f), 5f)) else words, maxLines = 1)
}
