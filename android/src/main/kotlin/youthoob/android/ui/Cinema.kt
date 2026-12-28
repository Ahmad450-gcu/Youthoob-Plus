package youthoob.android.ui

import youthoob.shared.titleOf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import youthoob.android.AppState
import youthoob.core.VideoSummary
import youthoob.core.formatViews

/** The first video of Home, as large as the poster of a film. */
@Composable
fun Poster(video: VideoSummary, state: AppState) = Column {
    BoxWithConstraints(Modifier.fillMaxWidth().clickable { state.openVideo(video) }) {
        // The whole picture, which fades into the page where the words begin.
        val tall = maxWidth * 9 / 16
        AsyncImage("https://i.ytimg.com/vi/${video.id}/hq720.jpg", null, Modifier.fillMaxWidth().height(tall), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxWidth().height(tall).background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black)))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = tall - 14.dp), Arrangement.spacedBy(8.dp)) {
            Text(titleOf(video.id, video.title), color = Color.White, style = MaterialTheme.typography.headlineMedium, fontSize = 29.sp, lineHeight = 32.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(video.channel.ifBlank { null }, video.viewCount?.let(::formatViews), video.published).joinToString(" · "),
                color = Color(0xFFD6D6D6), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
                PillButton("Play", { state.openVideo(video) }, Modifier.weight(1f), strong = true, height = 46.dp) { Icon(Icons.Default.PlayArrow, null, Modifier.size(22.dp)) }
                if (state.signedIn) PillButton("Watch later", { state.saveForLater(video) }, Modifier.weight(1f), height = 46.dp) { Icon(Icons.Outlined.BookmarkBorder, null, Modifier.size(20.dp)) }
            }
        }
    }
    Text("For you", Modifier.padding(start = 16.dp, top = 22.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
}
