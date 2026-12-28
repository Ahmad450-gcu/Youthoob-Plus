package youthoob.desktop

import youthoob.shared.titleOf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import youthoob.core.Feed
import youthoob.core.VideoSummary
import youthoob.core.formatDuration
import youthoob.core.formatViews
import youthoob.shared.LocalSkin
import youthoob.shared.PictureSize
import youthoob.shared.Skin

@Composable
fun inCinema() = LocalSkin.current?.kind == Skin.Kind.CINEMA

/** How wide a video on Home is at least, which decides how many are next to each other. */
fun PictureSize.cardWidth() = when (this) {
    PictureSize.LARGE -> 300.dp
    PictureSize.MEDIUM -> 230.dp
    PictureSize.SMALL -> 175.dp
}

/** The first video of Home, as large as the poster of a film. */
@Composable
fun Poster(listed: VideoSummary, state: AppState) {
    LaunchedEffect(listed.id) { state.wantDetails(listed) }
    val video = state.complete(listed)
    BoxWithConstraints(Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand).clickableRow { state.openVideo(video.id, video) }) {
        // The whole picture at the right, which fades into the page where the words are.
        val tall = (maxWidth * 0.3f).coerceIn(420.dp, 540.dp)
        Spacer(Modifier.height(tall))
        val picture = Modifier.align(Alignment.TopEnd).size(minOf(maxWidth, tall * 16 / 9), tall)
        AsyncImage("https://i.ytimg.com/vi/${video.id}/hq720.jpg", null, picture, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        Box(picture.background(Brush.horizontalGradient(0f to Color.Black, 0.55f to Color.Transparent)))
        Box(picture.background(Brush.verticalGradient(0.72f to Color.Transparent, 1f to Color.Black)))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 36.dp, end = 36.dp, bottom = 34.dp).widthIn(max = 620.dp), Arrangement.spacedBy(12.dp)) {
            Text(titleOf(video.id, video.title), color = Color.White, style = MaterialTheme.typography.headlineLarge, fontSize = 42.sp, lineHeight = 46.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(video.channel.ifEmpty { null }, video.viewCount?.let(::formatViews), video.published, video.durationSeconds.takeIf { it > 0 }?.let(::formatDuration)).joinToString(" · "),
                color = Color(0xFFD6D6D6), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Play", { state.openVideo(video.id, video) }, Color.White, Color.Black, height = 46.dp) { Icon(Icons.Default.PlayArrow, null) }
                if (state.signedIn) PillButton("Watch later", { state.saveForLater(video) }, Color.White.copy(alpha = 0.26f), Color.White, height = 46.dp) { Icon(Icons.Outlined.BookmarkBorder, null) }
            }
        }
    }
}

/** The names of the most used pages, next to the logo. The rest is behind the menu button. */
@Composable
fun PageNames(state: AppState) = Row(Modifier.padding(start = 12.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
    val open = (state.screen as? Screen.FeedPage)?.feed
    @Composable
    fun name(text: String, here: Boolean, onClick: () -> Unit) = Box(Modifier.height(40.dp).clip(LocalSkin.current!!.buttonShape).clickableRow(onClick = onClick).padding(horizontal = 10.dp), Alignment.Center) {
        Text(text, color = if (here) Color.White else Color(0xFFC4C4C4), style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
    name("Home", open == Feed.HOME) { state.openFeed(Feed.HOME) }
    if (!state.settings.current.hideShorts) name("Shorts", state.screen is Screen.Shorts) { state.openShorts() }
    name("Subscriptions", open == Feed.SUBSCRIPTIONS) { state.openFeed(Feed.SUBSCRIPTIONS) }
    name("History", open == Feed.HISTORY) { state.openFeed(Feed.HISTORY) }
    name("Downloads", state.screen == Screen.DownloadsPage, state::openDownloads)
}
