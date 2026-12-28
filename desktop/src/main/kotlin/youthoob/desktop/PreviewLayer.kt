package youthoob.desktop

import youthoob.shared.LocalSkin
import youthoob.core.Storyboard
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.awt.Rectangle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Plays the video under the mouse in its place in the list. */
@Composable
fun PreviewSession(preview: Preview, state: AppState, player: PlayerController) {
    val stream = preview.stream
    val place = preview.place
    val ready = player.playingId == stream.details.id && !player.playback.waiting
    val open = { state.openVideo(preview.video.id, preview.video) }
    LaunchedEffect(Unit) { player.preview(stream, state.previewSound) }
    LaunchedEffect(state.previewCaptions) { player.subtitles = if (state.previewCaptions) state.previewSubtitles(preview) else null }
    LaunchedEffect(ready) { if (ready) player.place = place }
    LaunchedEffect(Unit) {
        // The video and its buttons are windows of their own. Going from one to the other tells each that the mouse has
        // left, and a new window under a still mouse hears nothing at all. So this looks where the mouse is.
        val area = Rectangle(place.x.value.roundToInt(), place.y.value.roundToInt(), place.width.value.roundToInt(), place.height.value.roundToInt())
        while (true) {
            val page = player.frame.parent?.takeIf { it.isShowing }?.locationOnScreen
            val mouse = HoverWatch.pointer()
            state.pointerOnVideo = page != null && mouse != null && area.contains(mouse.x - page.x, mouse.y - page.y)
            delay(50)
        }
    }
    DisposableEffect(Unit) {
        player.onClick = open
        // The page moves away under the video.
        player.onWheel = { state.scrolled() }
        onDispose {
            player.onClick = null
            player.onWheel = null
            player.subtitles = null
            state.pointerOnVideo = false
            player.endPreview(opened = state.playing?.videoId == preview.video.id)
        }
    }
    if (!ready || player.place !== place) return
    val corner = with(LocalDensity.current) { IntOffset(place.x.roundToPx(), place.y.roundToPx()) }
    Popup(remember(corner) { At(corner) }, properties = PopupProperties(focusable = false)) {
        PreviewControls(
            player.playback, stream.details.storyboard, state.previewSound, state.previewCaptions.takeIf { stream.details.subtitles.isNotEmpty() },
            // The room below is for the half of the dot that hangs out of the picture.
            Modifier.padding(bottom = 8.dp).size(place.width, place.height), corner = place.corner,
            onSound = {
                state.previewSound = !state.previewSound
                player.hearPreview(state.previewSound)
            },
            onCaptions = { state.previewCaptions = !state.previewCaptions }, onSeek = player::seekTo, onWheel = state::scrolled, onOpen = open,
        )
    }
}

private class At(private val corner: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = corner
}

/** What YouTube shows over a preview: buttons for sound and subtitles, and a line to jump with. Null [captions] means there are none. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PreviewControls(
    playback: Playback, storyboard: Storyboard?, sound: Boolean, captions: Boolean?, modifier: Modifier,
    onSound: () -> Unit, onCaptions: () -> Unit, onSeek: (Double) -> Unit, onWheel: () -> Unit, onOpen: () -> Unit, corner: Dp = 0.dp,
) {
    Box(
        modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open the video", onClick = onOpen)
            .onPointerEvent(PointerEventType.Scroll) { onWheel() },
    ) {
        Column(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            PreviewButton(
                if (sound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, if (sound) "Turn the sound off" else "Turn the sound on", onSound,
            )
            if (captions != null) {
                PreviewButton(
                    if (captions) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaption, if (captions) "Turn subtitles off" else "Turn subtitles on", onCaptions,
                )
            }
        }
        if (playback.duration > 0) PreviewLine(playback, storyboard, corner, Modifier.align(Alignment.BottomStart), onSeek)
    }
}

@Composable
private fun PreviewButton(icon: ImageVector, name: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickableRow(onClick = onClick), Alignment.Center) {
        // The dark copy behind it keeps the button readable on a bright video.
        Icon(icon, null, Modifier.offset(1.dp, 1.dp).size(28.dp), Color.Black.copy(alpha = 0.5f))
        Icon(icon, name, Modifier.size(28.dp), Color.White)
    }
}

/** Pointing at it shows that moment, and pressing jumps there. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PreviewLine(playback: Playback, storyboard: Storyboard?, corner: Dp, modifier: Modifier, onSeek: (Double) -> Unit) {
    val pointer = remember { MutableInteractionSource() }
    val inside by pointer.collectIsHoveredAsState()
    var width by remember { mutableIntStateOf(1) }
    var pointed by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val active = inside || dragging
    val color = LocalSkin.current?.accentOverVideo ?: MaterialTheme.colorScheme.primary
    val duration = playback.duration
    val density = LocalDensity.current
    fun time() = (pointed / width).coerceIn(0f, 1f) * duration
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = 16.dp).fillMaxWidth()) {
            if (active) MomentPreview(time(), pointed - 12 * density.density, width - (24 * density.density).toInt(), emptyList(), storyboard, pictureWidth = 164.dp)
        }
        Canvas(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(24.dp).onSizeChanged { width = it.width.coerceAtLeast(1) }.hovers(pointer)
                .onPointerEvent(PointerEventType.Move) { pointed = it.changes.first().position.x }
                .onPointerEvent(PointerEventType.Press) {
                    it.changes.first().consume()
                    pointed = it.changes.first().position.x
                    dragging = true
                }
                .onPointerEvent(PointerEventType.Release) {
                    it.changes.first().consume()
                    if (dragging) onSeek(time())
                    dragging = false
                }
                .semantics { contentDescription = "Preview timeline" },
        ) {
            val thick = (if (active) 5.dp else 3.dp).toPx()
            val middle = size.height - thick / 2
            // The line runs along the edge of the picture, so its ends follow the round corners.
            val picture = Path().apply { addRoundRect(RoundRect(0f, size.height - 200.dp.toPx(), size.width, size.height, CornerRadius(corner.toPx()))) }
            fun bar(seconds: Double, color: Color) {
                drawRect(color, Offset(0f, middle - thick / 2), Size((seconds / duration).toFloat().coerceIn(0f, 1f) * size.width, thick))
            }
            val now = if (dragging) time() else playback.position
            clipPath(picture) {
                bar(duration, Color.White.copy(alpha = 0.4f))
                bar(playback.buffered, Color.White.copy(alpha = 0.6f))
                bar(now, color)
            }
            if (active) drawCircle(color, 6.dp.toPx(), Offset((now / duration).toFloat().coerceIn(0f, 1f) * size.width, middle))
        }
    }
}
