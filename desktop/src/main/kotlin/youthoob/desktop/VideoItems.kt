package youthoob.desktop

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import youthoob.core.ChannelSummary
import youthoob.core.PlaylistSummary
import youthoob.core.VideoSummary

@Composable
fun VideoCard(listed: VideoSummary, state: AppState, onRemove: (() -> Unit)? = null) {
    LaunchedEffect(listed.id) {
        // Not for cards that only rush past.
        delay(120)
        state.wantDetails(listed)
    }
    val video = state.complete(listed)
    val simple = state.settings.current.layout == LayoutChoice.SIMPLE
    val color = remember(video.id) { PictureColor() }
    Column(Modifier.padding(bottom = if (simple) 24.dp else 36.dp).videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.fillMaxWidth(), color = color)
        Spacer(Modifier.height(if (simple) 8.dp else 12.dp))
        Row {
            if (!simple && video.channel.isNotEmpty()) {
                Box(Modifier.channelLink(video.channelId, state)) { ChannelPicture(video.channelAvatarUrl, video.channel, 36.dp, loading = video.channelAvatarUrl == null && state.awaitsPicture(video)) }
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                if (simple) VideoText(video, state, color) else CardText(video, state, color)
            }
            Box(Modifier.offset(x = 10.dp, y = (-6).dp).width(30.dp).height(34.dp)) { VideoMenu(video, state, onRemove) }
        }
    }
}

/** The title, and one line with the channel, views and age, as under the videos on YouTube's Home. */
@Composable
private fun CardText(video: VideoSummary, state: AppState, color: PictureColor) {
    val style = MaterialTheme.typography.bodyMedium
    Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (video.channel.isNotEmpty()) {
            TintedText(video.channel, color, style, Modifier.weight(1f, fill = false).channelLink(video.channelId, state))
            if (video.verified) TintedIcon(Icons.Filled.CheckCircle, "Verified", color, Modifier.padding(start = 4.dp).size(14.dp))
            Spacer(Modifier.width(8.dp))
        }
        video.viewCount?.let {
            TintedIcon(Icons.Outlined.PlayArrow, "Views", color, Modifier.size(14.dp))
            TintedText(formatCount(it) + if (video.isLive) " watching" else "", color, style, Modifier.padding(start = 2.dp, end = 8.dp))
        }
        video.published?.let { TintedText(shortAge(it), color, style) }
    }
}

/** A line that takes the color of the video's picture under the mouse. Only drawn again for that, not laid out. */
@Composable
private fun TintedText(text: String, color: PictureColor, style: TextStyle, modifier: Modifier = Modifier) {
    val producer = tintOf(color)
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = 1, color = producer)
}

@Composable
private fun TintedIcon(icon: ImageVector, description: String, color: PictureColor, modifier: Modifier) {
    val producer = tintOf(color)
    Icon(rememberVectorPainter(icon), producer, description, modifier)
}

@Composable
private fun tintOf(color: PictureColor): ColorProducer {
    val usual = MaterialTheme.colorScheme.onSurfaceVariant
    val onLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    return remember(color, usual, onLight) { ColorProducer { color.text(usual, onLight) } }
}

/** A Short in a row or grid, tall like the video itself. */
@Composable
fun ShortCard(video: VideoSummary, state: AppState, others: List<VideoSummary>, modifier: Modifier = Modifier) {
    val color = remember(video.id) { PictureColor() }
    val pointer = remember { MutableInteractionSource() }
    Column(modifier.highlight(pointer, color).pointerHoverIcon(PointerIcon.Hand).clickable(pointer, indication = null) { state.openShorts(video, others) }) {
        ShortPicture(
            video.id,
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), color,
        )
        Row(Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(video.title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val about = video.viewCount?.let(::formatViews) ?: video.channel
                Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            VideoMenu(video, state)
        }
    }
}

/** The tall picture of a Short, or its usual one when YouTube has no tall one. */
@Composable
fun ShortPicture(videoId: String, modifier: Modifier, color: PictureColor? = null) {
    var tall by remember(videoId) { mutableStateOf(true) }
    AsyncImage("https://i.ytimg.com/vi/$videoId/${if (tall) "oardefault" else "hqdefault"}.jpg", null, modifier, onSuccess = { color?.picture = it.result.image }, onError = { tall = false }, contentScale = ContentScale.Crop)
}

/** One row of Shorts, with as many as fit. */
@Composable
fun ShortsShelf(shorts: List<VideoSummary>, state: AppState, cardWidth: Dp = 200.dp, menu: Boolean = false) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fitting = (maxWidth / cardWidth).toInt().coerceIn(1, 8)
        Column(Modifier.padding(bottom = 54.dp)) {
            Row(Modifier.padding(start = 8.dp, bottom = 18.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ShortsMark, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Shorts", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (menu) Box {
                    var open by remember { mutableStateOf(false) }
                    IconButton({ open = true }, Modifier.size(40.dp)) { Icon(Icons.Default.MoreVert, "About Shorts") }
                    DropdownMenu(open, { open = false }, shape = RoundedCornerShape(12.dp)) {
                        MenuEntry("Hide Shorts", Icons.Outlined.VisibilityOff) {
                            open = false
                            state.settings.update { it.copy(hideShorts = true) }
                            state.message = Message("Shorts are hidden. Settings can bring them back.")
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(if (cardWidth < 150.dp) 8.dp else 16.dp)) {
                shorts.take(fitting).forEach { key(it.id) { ShortCard(it, state, shorts, Modifier.weight(1f)) } }
                repeat(fitting - shorts.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Grey shapes where videos are about to appear. */
@Composable
fun LoadingCard() {
    val grey = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.padding(bottom = 36.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(grey, RoundedCornerShape(12.dp)))
        Row(Modifier.padding(top = 12.dp)) {
            Box(Modifier.size(36.dp).background(grey, CircleShape))
            Column(Modifier.padding(start = 8.dp), Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.9f).height(18.dp).background(grey, RoundedCornerShape(4.dp)))
                Box(Modifier.fillMaxWidth(0.6f).height(18.dp).background(grey, RoundedCornerShape(4.dp)))
            }
        }
    }
}

/** A part of the width there is, up to [max]. */
private fun Modifier.share(part: Float, max: Dp) = layout { measurable, constraints ->
    val width = minOf((constraints.maxWidth * part).toInt(), max.roundToPx())
    val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

/** A wide search result, with the channel and the start of the description. */
@Composable
fun SearchResult(listed: VideoSummary, state: AppState) {
    LaunchedEffect(listed.id) { state.wantDetails(listed) }
    val video = state.complete(listed)
    val small = MaterialTheme.typography.bodySmall
    val color = remember(video.id) { PictureColor() }
    Row(Modifier.fillMaxWidth().videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.share(0.46f, 500.dp), color = color)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, lineHeight = 26.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            TintedText(video.statsLine(), color, small)
            Row(Modifier.padding(vertical = 12.dp).channelLink(video.channelId, state), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(video.channelAvatarUrl, video.channel, 24.dp)
                Spacer(Modifier.width(8.dp))
                TintedText(video.channel, color, small)
            }
            video.snippet?.let { TintedText(it, color, small) }
        }
        VideoMenu(video, state)
    }
}

/** Opens the channel on a click. Does nothing when YouTube did not say which channel it is. */
fun Modifier.channelLink(channelId: String?, state: AppState): Modifier =
    if (channelId == null) this else pointerHoverIcon(PointerIcon.Hand).clickable { state.openChannel(channelId) }

@Composable
fun ChannelRow(channel: ChannelSummary, state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).channelLink(channel.id, state).padding(horizontal = 6.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.share(0.46f, 500.dp), Alignment.Center) { ChannelPicture(channel.avatarUrl, channel.name, 136.dp) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            channel.subscribers?.let { Text("${formatCount(it)} subscribers", color = muted, style = MaterialTheme.typography.bodySmall) }
            Text(channel.description, Modifier.padding(top = 6.dp), muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(16.dp))
        SubscribeButton(channel.id, state)
    }
}

@Composable
fun PlaylistCard(playlist: PlaylistSummary, state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.clip(RoundedCornerShape(12.dp)).pointerHoverIcon(PointerIcon.Hand).clickable { state.openPlaylist(playlist) }.padding(bottom = 20.dp)) {
        // The edge of a second card behind the first, YouTube's sign for a playlist.
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(4.dp).background(muted.copy(alpha = 0.45f), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(playlist.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text(
                playlist.videoCount?.let { "$it videos" } ?: "Playlist",
                Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White, style = MaterialTheme.typography.labelMedium,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(playlist.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (playlist.channel.isNotEmpty()) Text(playlist.channel, color = muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        Text("View full playlist", color = muted, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

/** The large picture of a video, 1280 x 720. Feeds name a small one. Null when [url] is not a picture of a video. */
internal fun sharpPicture(url: String): String? =
    Regex("^https://i\\d?\\.ytimg\\.com/(?:vi|vi_webp|an_webp)/([\\w-]{11})/").find(url)?.let { "https://i.ytimg.com/vi/${it.groupValues[1]}/hq720.jpg" }

/** The channel's picture, or its first letter while loading and when there is none. */
@Composable
fun ChannelPicture(url: String?, name: String, size: Dp, loading: Boolean = false) {
    val color = PictureColors[Math.floorMod(name.hashCode(), PictureColors.size)]
    if (loading) return Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape))
    Box(Modifier.size(size).clip(CircleShape).background(color), Alignment.Center) {
        val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty()
        Text(letter, color = Color.White, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Medium)
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

private val PictureColors = listOf(0xFF7B4B94, 0xFF00695C, 0xFF455A64, 0xFFBF360C, 0xFF1565C0, 0xFF558B2F, 0xFFAD1457).map { Color(it) }

/** A small video with its text on the right, as next to an open video. */
@Composable
fun VideoRow(video: VideoSummary, state: AppState, thumbnailWidth: Dp = 168.dp, onRemove: (() -> Unit)? = null) {
    val color = remember(video.id) { PictureColor() }
    Row(Modifier.fillMaxWidth().videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.width(thumbnailWidth), radius = 8.dp, color = color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { VideoText(video, state, color) }
        VideoMenu(video, state, onRemove)
    }
}

@Composable
private fun Modifier.videoLink(video: VideoSummary, state: AppState, color: PictureColor): Modifier {
    val pointer = remember { MutableInteractionSource() }
    return highlight(pointer, color, previewed = { state.pointerOnVideo && state.preview?.video?.id == video.id }) { state.prepareAhead(video.id) }.pointerHoverIcon(PointerIcon.Hand)
        .clickable(pointer, indication = null) { if (video.isShort) state.openShorts(video) else state.openVideo(video.id, video) }
}

/**
 * Lights up a video in the color of its picture while the mouse is on it, a little beyond its edges, as on youtube.com.
 * The mouse may also be on its preview, which has a window of its own.
 */
@Composable
private fun Modifier.highlight(pointer: MutableInteractionSource, color: PictureColor, previewed: () -> Boolean = { false }, whileHovered: suspend () -> Unit = {}): Modifier {
    val onLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    LaunchedEffect(pointer) {
        // Nothing here is read while composing, so that pointing at a video does not lay it out again.
        val onCard = pointer.interactions.filter { it is HoverInteraction }.map { it is HoverInteraction.Enter }.onStart { emit(false) }
        combine(onCard, snapshotFlow(previewed)) { card, preview -> card || preview }.distinctUntilChanged().collectLatest { hovered ->
            coroutineScope {
                if (hovered) {
                    color.tint = withContext(Dispatchers.Default) { color.find() }
                    launch { whileHovered() }
                }
                color.strength.animateTo(if (hovered) 1f else 0f, tween(300, easing = HighlightEasing))
            }
        }
    }
    return hovers(pointer).drawBehind {
        val strength = color.strength.value
        if (strength == 0f) return@drawBehind
        val beyond = 12.dp.toPx()
        val whole = Size(size.width + beyond * 2, size.height + beyond * 2)
        val scaled = whole * (0.9f + 0.1f * strength)
        drawRoundRect(
            color.tint.card(onLight), Offset(center.x - scaled.width / 2, center.y - scaled.height / 2), scaled, CornerRadius(16.dp.toPx()), alpha = strength,
        )
    }
}

private val HighlightEasing = CubicBezierEasing(0.05f, 0f, 0f, 1f)

/** The picture of a video. Turns into a preview when the mouse rests on it. */
@Composable
private fun Thumbnail(video: VideoSummary, state: AppState, modifier: Modifier, radius: Dp = 12.dp, color: PictureColor? = null) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val place = remember { PlaceHolder() }
    val density = LocalDensity.current
    val pointed = hovered || state.pointerOnVideo && state.preview?.video?.id == video.id
    LaunchedEffect(pointed) {
        if (pointed) {
            delay(500)
            place.at(density, radius)?.let { state.startPreview(video, it) }
        } else if (state.preview?.video?.id == video.id) {
            // Moving from the picture to the preview above it leaves one before entering the other.
            delay(150)
            state.endPreview()
        }
    }
    Box(
        modifier.aspectRatio(16f / 9f).onGloballyPositioned { place.coordinates = it }.hovers(pointer)
            .clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val listed = video.thumbnailUrl
        val sharp = remember(listed) { listed?.let(::sharpPicture) }
        var missing by remember(sharp) { mutableStateOf(false) }
        val picture = remember(listed, missing) { if (listed?.startsWith("file:") == true) File(URI(listed)) else sharp.takeIf { !missing } ?: listed }
        AsyncImage(
            picture, null, Modifier.fillMaxSize(), onSuccess = { color?.picture = it.result.image }, onError = { if (sharp != null) missing = true },
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium,
        )
        if (video.watchedPercent > 0) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxWidth(video.watchedPercent.coerceAtMost(100) / 100f).fillMaxHeight().background(Color(0xFFFF0033)))
            }
        }
        val badge = when {
            video.isLive -> "LIVE"
            video.isShort -> "SHORT"
            video.durationSeconds > 0 -> formatDuration(video.durationSeconds)
            else -> null
        }
        if (badge != null) {
            Text(
                badge,
                Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (video.isLive) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** Remembers where something is without drawing it again when it moves. */
private class PlaceHolder {
    var coordinates: LayoutCoordinates? = null

    /** Null while a part of it is hidden, because a preview could not be hidden with it. */
    fun at(density: Density, radius: Dp): VideoPlace? {
        val now = coordinates?.takeIf { it.isAttached } ?: return null
        val all = now.positionInRoot()
        val visible = now.boundsInRoot()
        if (visible.height < now.size.height - 1 || visible.width < now.size.width - 1) return null
        return with(density) { VideoPlace(all.x.toDp(), all.y.toDp(), now.size.width.toDp(), now.size.height.toDp(), corner = radius) }
    }
}

@Composable
private fun VideoText(video: VideoSummary, state: AppState, color: PictureColor, titleStyle: TextStyle = MaterialTheme.typography.titleSmall, textStyle: TextStyle = MaterialTheme.typography.bodySmall) {
    Text(video.title, color = MaterialTheme.colorScheme.onSurface, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(4.dp))
    if (video.channel.isNotEmpty()) {
        TintedText(video.channel, color, textStyle, Modifier.channelLink(video.channelId, state))
    }
    TintedText(video.statsLine(), color, textStyle)
}
