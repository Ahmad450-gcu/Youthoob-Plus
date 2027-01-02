package youthoob.desktop

import youthoob.shared.titleOf
import youthoob.shared.drawPane
import youthoob.shared.LocalSkin
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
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
import youthoob.core.ageOf
import youthoob.core.formatCount
import youthoob.core.formatDuration
import youthoob.core.formatSubscribers
import youthoob.core.formatViews
import youthoob.core.shortAge
import youthoob.core.statsLine
import youthoob.shared.MarkIcon
import youthoob.shared.markIcon
import youthoob.shared.ViewsIcon
import youthoob.shared.NoteIcon
import youthoob.shared.PlaylistIcon
import youthoob.shared.ShortsMark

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
    Column(Modifier.padding(bottom = if (simple || LocalSkin.current != null) 24.dp else 36.dp).videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.fillMaxWidth(), color = color)
        Spacer(Modifier.height(if (simple) 8.dp else 12.dp))
        Row {
            if (!simple && video.channel.isNotEmpty()) {
                Box(Modifier.channelLink(video.channelId, state)) { ChannelPicture(video.channelAvatarUrl, video.channel, 36.dp, loading = video.channelAvatarUrl == null && state.awaitsPicture(video)) }
                Spacer(Modifier.width(8.dp))
            }
            // Always the room of a title with two lines, so that the cards beside each other are equally high.
            val room = with(LocalDensity.current) { (MaterialTheme.typography.titleMedium.lineHeight * 2).toDp() + MaterialTheme.typography.bodyMedium.lineHeight.toDp() } + 4.dp
            Column(Modifier.weight(1f).heightIn(min = if (simple) 0.dp else room)) {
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
    Text(titleOf(video.id, video.title), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (video.channel.isNotEmpty()) {
            ChannelName(video, state, color, style, Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
        }
        Numbers(video, color, style)
    }
}

@Composable
private fun ChannelName(video: VideoSummary, state: AppState, color: PictureColor, style: TextStyle, modifier: Modifier = Modifier) {
    TintedText(video.channel, color, style, modifier.channelLink(video.channelId, state))
    if (video.verified) TintedIcon(markIcon(video.isArtist), if (video.isArtist) "Official artist" else "Verified", color, Modifier.padding(start = 4.dp).size(14.dp))
}

@Composable
private fun Numbers(video: VideoSummary, color: PictureColor, style: TextStyle) {
    video.viewCount?.let {
        TintedIcon(ViewsIcon, "Views", color, Modifier.size(12.dp))
        TintedText(formatCount(it) + if (video.isLive) " watching" else "", color, style, Modifier.padding(start = 4.dp, end = 8.dp))
    }
    video.published?.let { TintedText(shortAge(it), color, style) }
}

/** The text of the smaller cards: title, channel, and numbers below each other. */
@Composable
private fun SmallText(video: VideoSummary, state: AppState, color: PictureColor, lines: Int = 2, title: TextStyle = MaterialTheme.typography.titleSmall) {
    val small = MaterialTheme.typography.bodySmall
    Text(titleOf(video.id, video.title), color = MaterialTheme.colorScheme.onSurface, style = title, maxLines = lines, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(3.dp))
    if (video.channel.isNotEmpty()) Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) { ChannelName(video, state, color, small, Modifier.weight(1f, fill = false)) }
    Row(verticalAlignment = Alignment.CenterVertically) { Numbers(video, color, small) }
}

/** A video in a row of a channel's Home. */
@Composable
fun SmallCard(video: VideoSummary, state: AppState, modifier: Modifier = Modifier) {
    val color = remember(video.id) { PictureColor() }
    Column(modifier.videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.fillMaxWidth(), radius = 8.dp, color = color)
        Row(Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) { SmallText(video, state, color) }
            Box(Modifier.offset(x = 6.dp, y = (-6).dp).width(30.dp).height(34.dp)) { VideoMenu(video, state) }
        }
    }
}

/** A suggestion below the video, while a panel takes the place beside it. */
@Composable
internal fun SuggestionCard(video: VideoSummary, state: AppState, modifier: Modifier) {
    val color = remember(video.id) { PictureColor() }
    Column(modifier.videoLink(video, state, color)) {
        Thumbnail(video, state, Modifier.fillMaxWidth(), color = color, isNew = isNew(video.published))
        Row(Modifier.padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) { SmallText(video, state, color, title = MaterialTheme.typography.titleMedium) }
            Box(Modifier.offset(x = 10.dp, y = (-6).dp).width(30.dp).height(34.dp)) { VideoMenu(video, state) }
        }
    }
}

/** YouTube marks what came out in the last week. */
internal fun isNew(published: String?): Boolean =
    published != null && Regex("^(\\d+(s|min|h)|[1-6]d) ago$").matches(ageOf(published))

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
                Text(titleOf(video.id, video.title), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                Icon(ShortsMark, null, tint = LocalSkin.current?.takeIf { it.floats }?.accentOverVideo ?: MaterialTheme.colorScheme.primary)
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
            Row(horizontalArrangement = Arrangement.spacedBy(if (cardWidth < 150.dp && LocalSkin.current == null) 8.dp else cardGap())) {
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
    val skin = LocalSkin.current
    Column(if (skin == null) Modifier.padding(bottom = 36.dp) else Modifier.padding(bottom = 24.dp).drawPane(skin, skin.corner(20.dp), PaneEdge)) {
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

/** Makes a row wider by [by] on both sides, so that it does not cut off what is drawn around its first and last card. */
internal fun Modifier.reaching(by: Dp) = layout { measurable, constraints ->
    val more = by.roundToPx()
    val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + more * 2, maxWidth = constraints.maxWidth + more * 2))
    layout(constraints.maxWidth, placed.height) { placed.place(-more, 0) }
}

/** A part of the width there is, up to [max]. */
private fun Modifier.share(part: Float, max: Dp) = layout { measurable, constraints ->
    val width = minOf((constraints.maxWidth * part).toInt(), max.roundToPx())
    val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

/** A wide search result, with the channel and the start of the description. [thumbnailWidth] makes it the smaller one of a search in a channel. */
@Composable
fun SearchResult(listed: VideoSummary, state: AppState, thumbnailWidth: Dp? = null) {
    LaunchedEffect(listed.id) { if (thumbnailWidth == null) state.wantDetails(listed) }
    val video = state.complete(listed)
    val small = MaterialTheme.typography.bodySmall
    val color = remember(video.id) { PictureColor() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val numbers = listOfNotNull(video.viewCount?.let { formatCount(it) + if (video.isLive) " watching" else "" }, video.published?.let(::shortAge)).joinToString(" • ")
    Row(Modifier.fillMaxWidth().videoLink(video, state, color)) {
        Thumbnail(video, state, if (thumbnailWidth != null) Modifier.width(thumbnailWidth) else Modifier.share(0.46f, 500.dp), color = color)
        Spacer(Modifier.width(16.dp))
        Column(if (thumbnailWidth != null) Modifier.weight(1f).widthIn(max = 600.dp) else Modifier.weight(1f)) {
            Text(titleOf(video.id, video.title), style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, lineHeight = 26.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (thumbnailWidth != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelName(video, state, color, small)
                    TintedText(numbers, color, small, Modifier.padding(start = 8.dp))
                }
            } else {
                TintedText(numbers, color, small)
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.channelLink(video.channelId, state)) { ChannelPicture(video.channelAvatarUrl, video.channel, 24.dp) }
                    Spacer(Modifier.width(8.dp))
                    ChannelName(video, state, color, small)
                }
            }
            video.snippet?.let { Text(it.replace('\n', ' '), Modifier.padding(top = if (thumbnailWidth != null) 6.dp else 0.dp), muted, style = small, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if (video.labels.isNotEmpty()) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp)) {
                video.labels.forEach { Text(it, Modifier.border(1.dp, muted.copy(alpha = 0.4f), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp), muted, style = MaterialTheme.typography.labelMedium) }
            }
        }
        Box(Modifier.offset(x = 10.dp).width(30.dp)) { VideoMenu(video, state) }
    }
}

/** Opens the channel on a click. Does nothing when YouTube did not say which channel it is. */
fun Modifier.channelLink(channelId: String?, state: AppState): Modifier =
    if (channelId == null) this else pointerHoverIcon(PointerIcon.Hand).clickable { state.openChannel(channelId) }

@Composable
fun ChannelRow(channel: ChannelSummary, state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).channelLink(channel.id, state), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.share(0.46f, 500.dp), Alignment.Center) { ChannelPicture(channel.avatarUrl, channel.name, 136.dp) }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, lineHeight = 26.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MarkIcon(channel.mark, Modifier.padding(start = 4.dp))
                }
                val facts = listOfNotNull(channel.handle, channel.subscribers?.let { "${formatSubscribers(it)} subscribers" }).joinToString(" • ")
                Text(facts, Modifier.padding(top = 8.dp), muted, style = small, maxLines = 1)
                Text(channel.description, Modifier.padding(top = 2.dp), muted, style = small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(16.dp))
        SubscribeButton(channel.id, state)
    }
}

/** The picture of a playlist, with the edges of two more cards behind it. */
@Composable
internal fun PlaylistPicture(playlist: PlaylistSummary, radius: Dp, modifier: Modifier = Modifier) {
    val stack = playlist.color?.let { Color(0xFF000000 or it.toLong()) } ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Column(modifier) {
        val top = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(2.dp).background(stack.copy(alpha = stack.alpha * 0.6f), top))
        Spacer(Modifier.height(1.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(4.dp).background(stack, top))
        Spacer(Modifier.height(1.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(playlist.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val count = playlist.videoCount
            val word = if (playlist.isAlbum) "song" else "video"
            Badge(if (count == null) "Playlist" else if (count == 1L) "1 $word" else "$count ${word}s", if (playlist.isAlbum) NoteIcon else PlaylistIcon, Color(0xCC282828), Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
    }
}

/** A playlist or album. [small] ones stand five in a row. */
@Composable
fun PlaylistCard(playlist: PlaylistSummary, state: AppState, small: Boolean = false, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Column(modifier.pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, indication = null) { state.openPlaylist(playlist) }.padding(bottom = if (small) 0.dp else 20.dp)) {
        PlaylistPicture(playlist, if (small) 8.dp else 12.dp)
        Text(playlist.title, Modifier.padding(top = if (small) 8.dp else 10.dp, bottom = if (small) 3.dp else 4.dp), style = if (small) type.titleSmall else type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (playlist.channel.isNotEmpty()) Text(playlist.channel, Modifier.padding(bottom = 2.dp), muted, style = if (small) type.bodySmall else type.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (small || !playlist.isAlbum) Text("View full playlist", color = muted, style = if (small) type.labelMedium else type.titleSmall, maxLines = 1)
    }
}

/** A playlist between the videos of a search. */
@Composable
fun PlaylistResult(playlist: PlaylistSummary, state: AppState, thumbnailWidth: Dp? = null) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, indication = null) { state.openPlaylist(playlist) }) {
        PlaylistPicture(playlist, 12.dp, if (thumbnailWidth != null) Modifier.width(thumbnailWidth) else Modifier.share(0.46f, 500.dp))
        Column(Modifier.padding(start = 16.dp, top = 8.dp).weight(1f)) {
            Text(playlist.title, style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, lineHeight = 26.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(playlist.channel, color = muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text("View full playlist", Modifier.padding(top = 12.dp), muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** The dark label in the corner of a picture. */
@Composable
private fun Badge(text: String, icon: ImageVector? = null, background: Color = Color.Black.copy(alpha = 0.6f), modifier: Modifier = Modifier) =
    Row(modifier.clip(RoundedCornerShape(4.dp)).background(background).padding(horizontal = 4.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 4.dp).size(12.dp), Color.White)
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium)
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
fun VideoRow(video: VideoSummary, state: AppState, thumbnailWidth: Dp = 168.dp, onRemove: (() -> Unit)? = null, suggested: Boolean = false) {
    val color = remember(video.id) { PictureColor() }
    if (suggested) {
        val large = thumbnailWidth > 230.dp
        Row(Modifier.fillMaxWidth().videoLink(video, state, color, 6.dp)) {
            Thumbnail(video, state, Modifier.width(thumbnailWidth), radius = 8.dp, color = color, isNew = isNew(video.published))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).heightIn(min = thumbnailWidth * 9 / 16)) {
                Column { SmallText(video, state, color, lines = if (large) 3 else 2, title = if (large) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium) }
                Box(Modifier.align(Alignment.BottomEnd).size(40.dp), Alignment.Center) { VideoMenu(video, state) }
            }
        }
        return
    }
    // The smallest ones are in a panel or menu already.
    Row(Modifier.fillMaxWidth().videoLink(video, state, color, 6.dp.takeIf { thumbnailWidth > 130.dp })) {
        Thumbnail(video, state, Modifier.width(thumbnailWidth), radius = 8.dp, color = color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { SmallText(video, state, color, lines = if (thumbnailWidth > 200.dp) 3 else 2) }
        VideoMenu(video, state, onRemove)
    }
}

@Composable
private fun Modifier.videoLink(video: VideoSummary, state: AppState, color: PictureColor, pane: Dp? = PaneEdge): Modifier {
    val pointer = remember { MutableInteractionSource() }
    return highlight(pointer, color, pane, previewed = { state.pointerOnVideo && state.preview?.video?.id == video.id }) { state.prepareAhead(video.id) }.pointerHoverIcon(PointerIcon.Hand)
        .clickable(pointer, indication = null) { if (video.isShort) state.openShorts(video) else state.openVideo(video.id, video) }
}

/**
 * Lights up a video in the color of its picture while the mouse is on it, a little beyond its edges, as on youtube.com.
 * The mouse may also be on its preview, which has a window of its own.
 */
@Composable
private fun Modifier.highlight(pointer: MutableInteractionSource, color: PictureColor, pane: Dp? = PaneEdge, previewed: () -> Boolean = { false }, whileHovered: suspend () -> Unit = {}): Modifier {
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
    val skin = LocalSkin.current
    if (skin != null && pane != null) {
        LaunchedEffect(color.picture, skin) { if (color.light == null && color.picture != null) withContext(Dispatchers.Default) { color.findLight() } }
        return hovers(pointer).drawPane(skin, skin.corner(12.dp + pane), pane, { color.light }) { color.strength.value }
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

/** How far the pane around a video reaches beyond it. */
private val PaneEdge = 8.dp

private val HighlightEasing = CubicBezierEasing(0.05f, 0f, 0f, 1f)

/** Just the picture, for places where pointing at it does nothing. */
@Composable
fun PlainPicture(video: VideoSummary, state: AppState, modifier: Modifier, radius: Dp = 12.dp) = Box(modifier.pointerHoverIcon(PointerIcon.Hand).clickableRow { state.openVideo(video.id, video) }) {
    Thumbnail(video, state, Modifier.fillMaxWidth(), radius)
}

/** The picture of a video. Turns into a preview when the mouse rests on it. */
@Composable
private fun Thumbnail(video: VideoSummary, state: AppState, modifier: Modifier, radius: Dp = 12.dp, color: PictureColor? = null, isNew: Boolean = false) {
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
        if (isNew && !video.isLive) {
            Text(
                "New", Modifier.padding(4.dp).background(Color.White, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                color = Color(0xFF030303), style = MaterialTheme.typography.labelMedium,
            )
        }
        val badge = when {
            video.isLive -> "LIVE"
            video.isShort -> "SHORT"
            video.durationSeconds > 0 -> formatDuration(video.durationSeconds)
            else -> null
        }
        if (badge != null) {
            Badge(badge, NoteIcon.takeIf { video.isMusic && !video.isLive }, if (video.isLive) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.6f), Modifier.align(Alignment.BottomEnd).padding(if (radius < 12.dp) 4.dp else 8.dp))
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
    Text(titleOf(video.id, video.title), color = MaterialTheme.colorScheme.onSurface, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(4.dp))
    if (video.channel.isNotEmpty()) {
        TintedText(video.channel, color, textStyle, Modifier.channelLink(video.channelId, state))
    }
    TintedText(video.statsLine(), color, textStyle)
}
