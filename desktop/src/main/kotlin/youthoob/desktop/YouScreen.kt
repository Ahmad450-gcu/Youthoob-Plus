package youthoob.desktop

import androidx.compose.foundation.layout.PaddingValues
import youthoob.shared.LocalGlass
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import youthoob.core.Feed
import youthoob.core.PlaylistSummary

private enum class LibraryPart(val title: String) { RECENTS("Recents"), DOWNLOADED("Downloaded"), PLAYLISTS("Playlists") }

/** The user's name, history and lists, like YouTube's "You" page. */
@Composable
fun YouScreen(page: Screen.You, state: AppState) {
    if (!state.signedIn) return SignInPrompt("You", state)
    for (list in listOf(page.history, page.playlists, page.watchLater, page.liked)) {
        LaunchedEffect(list) { if (list.isEmpty && list.error == null) state.loadMore(list) }
    }
    // The page is tinted in the color of the user's picture.
    var hue by remember { mutableStateOf<Float?>(null) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).glow(hue.takeIf { dark }).padding(start = 64.dp, end = 79.dp, top = 48.dp, bottom = 24.dp)) {
        Owner(state, hue) { hue = it }
        HistoryRow(page.history, state)
        Library(page, state)
    }
}

private fun Modifier.glow(hue: Float?): Modifier = if (hue == null) this else drawBehind {
    val from = Offset((-22).dp.toPx(), (-110).dp.toPx())
    val to = Offset(774.dp.toPx(), 686.dp.toPx())
    val strong = Color.hsl(hue, 0.81f, 0.125f)
    drawRect(Brush.linearGradient(0f to strong, 0.1f to strong, 0.5f to Color.hsl(hue, 0.93f, 0.06f), 0.9f to Color.Transparent, start = from, end = to))
}

@Composable
private fun Owner(state: AppState, hue: Float?, onHue: (Float?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val owner = state.owner
    val color = remember { PictureColor() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp), Alignment.Center) {
            Icon(Icons.Default.AccountCircle, null, Modifier.fillMaxSize(), tint = colors.onSurfaceVariant)
            // The number in the address is the size. The one that YouTube names is small.
            owner?.pictureUrl?.let { url ->
                AsyncImage(url.replace(Regex("=s\\d+"), "=s216"), null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop, onSuccess = {
                    color.picture = it.result.image
                    onHue(color.find().hue)
                })
            }
        }
        Column(Modifier.padding(start = 16.dp)) {
            Text(owner?.name?.ifEmpty { null } ?: state.commentName ?: "You", style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            owner?.handle?.let { Text(it, color = if (hue != null && dark) Color.hsl(hue, 0.64f, 0.77f) else colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    owner?.handle?.let { handle ->
        Spacer(Modifier.height(16.dp))
        if (hue != null && dark) PillButton("View channel", { state.openHandle(handle) }, Color.hsl(hue, 0.76f, 0.87f), Color(0xFF04000F))
        else PillButton("View channel", { state.openHandle(handle) })
    }
    Spacer(Modifier.height(32.dp))
}

@Composable
private fun HistoryRow(history: Screen.VideoList, state: AppState) {
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun move(by: Int) = scope.launch { row.animateScrollBy(by * row.layoutInfo.viewportSize.width.toFloat()) }
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("History", Modifier.pointerHoverIcon(PointerIcon.Hand).clickableRow { state.openFeed(Feed.HISTORY) }, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.weight(1f))
        PillButton("View all", { state.openFeed(Feed.HISTORY) }, Color.Transparent, outlined = true)
        Arrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier in the row", row.canScrollBackward) { move(-1) }
        Arrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Further in the row", row.canScrollForward) { move(1) }
    }
    Spacer(Modifier.height(16.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = cardWidth(maxWidth)
        if (history.videos.isEmpty()) return@BoxWithConstraints Status(history, "Videos you watch will show up here.")
        val glass = LocalGlass.current != null
        LazyRow(if (glass) Modifier.reaching(8.dp) else Modifier, row, if (glass) PaddingValues(8.dp) else PaddingValues(), horizontalArrangement = Arrangement.spacedBy(cardGap())) {
            items(history.videos, key = { it.id }) { Box(Modifier.width(width)) { VideoCard(it, state) } }
        }
    }
    Spacer(Modifier.height(10.dp))
}

/** As many cards as fit, at the width they have on youtube.com. */
@Composable
private fun cardWidth(space: Dp): Dp {
    val gap = cardGap()
    return columnsIn(space, 320.dp, gap).let { (space - gap * (it - 1)) / it }
}

@Composable
private fun Arrow(icon: ImageVector, name: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.padding(start = 8.dp).size(40.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f), CircleShape)
        .clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center,
) { Icon(icon, name) }

@Composable
private fun Status(list: Screen.VideoList, empty: String) =
    Text(list.error ?: if (list.loading || !list.started) "Loading..." else empty, Modifier.padding(bottom = 36.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Library(page: Screen.You, state: AppState) {
    var part by remember { mutableStateOf(LibraryPart.RECENTS) }
    Text("Library", style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(6.dp))
    Chips(LibraryPart.entries, part, { it.title }, start = 0.dp) { part = it }
    Spacer(Modifier.height(12.dp))
    if (part == LibraryPart.DOWNLOADED) {
        val saved = state.downloads.items.filter { it.done }.map { it.video }
        if (saved.isEmpty()) Text("Videos you download will show up here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return Grid(saved) { VideoCard(it, state) }
    }
    val own = page.playlists.playlists.filter { it.id !in setOf("LL", "WL") }
    // YouTube keeps these two apart from the playlists the user has made.
    fun fixed(id: String, feed: Feed, list: Screen.VideoList) =
        PlaylistSummary(id, feed.title, thumbnailUrl = list.videos.firstOrNull()?.id?.let { "https://i.ytimg.com/vi/$it/hq720.jpg" }, isOwn = true)
    val lists = if (part == LibraryPart.PLAYLISTS) own else listOf(fixed("LL", Feed.LIKED, page.liked)) + own.take(1) + fixed("WL", Feed.WATCH_LATER, page.watchLater) + own.drop(1)
    if (own.isEmpty() && (part == LibraryPart.PLAYLISTS || page.playlists.error != null)) Status(page.playlists, "Playlists you make will show up here.")
    Grid(lists) { LibraryCard(it) { when (it.id) { "LL" -> state.openFeed(Feed.LIKED); "WL" -> state.openFeed(Feed.WATCH_LATER); else -> state.openPlaylist(it) } } }
}

@Composable
private fun <T> Grid(all: List<T>, card: @Composable (T) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val width = cardWidth(maxWidth)
    val columns = columnsIn(maxWidth, 320.dp, cardGap())
    Column {
        all.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(cardGap())) { row.forEach { key(it) { Box(Modifier.width(width)) { card(it) } } } }
        }
    }
}

@Composable
private fun LibraryCard(playlist: PlaylistSummary, onOpen: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Column(Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onOpen)) {
        PlaylistPicture(playlist, 12.dp)
        Text(playlist.title, Modifier.padding(top = 8.dp), style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Playlist", color = muted, style = type.bodySmall)
        Text("View full playlist", Modifier.padding(top = 2.dp, bottom = 2.dp), color = muted, style = type.labelMedium)
    }
}
