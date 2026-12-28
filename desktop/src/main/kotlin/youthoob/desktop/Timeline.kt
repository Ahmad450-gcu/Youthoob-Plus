package youthoob.desktop

import youthoob.shared.LocalSkin
import androidx.compose.foundation.layout.offset
import youthoob.core.SkipKind
import youthoob.shared.drawReplayed
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlin.math.abs
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import youthoob.core.Chapter
import youthoob.core.Skip
import youthoob.core.Storyboard
import youthoob.core.formatDuration
import youthoob.shared.Section

/** Room above the line for the picture, the chapter, and the time. */
val PreviewRoom = 176.dp
private val Line = 20.dp
private val SectionColor = Color(0xFFFFD54F)
private const val PICTURE_WIDTH = 208

/**
 * The line under a video. Pointing at it shows the picture, chapter, and time of that moment, and pressing jumps there.
 * [skips] are drawn in colors of their own, and the [section] in yellow with ends that can be dragged. All times are in seconds.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Timeline(
    position: Double, duration: Double, buffered: Double, chapters: List<Chapter>, skips: List<Skip>, storyboard: Storyboard?,
    onMove: () -> Unit, onSeek: (Double) -> Unit, section: Section? = null, pointer: MutableInteractionSource = remember { MutableInteractionSource() },
    replayed: List<Float> = emptyList(), onSection: (Section) -> Unit = {},
) {
    val accent = LocalSkin.current?.accentOverVideo ?: MaterialTheme.colorScheme.primary
    var width by remember { mutableIntStateOf(1) }
    var pointed by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val inside by pointer.collectIsHoveredAsState()
    var draggedEnd by remember { mutableStateOf<Boolean?>(null) }
    val currentSection by rememberUpdatedState(section)
    val reach = with(LocalDensity.current) { 9.dp.toPx() }
    fun time(x: Float) = (x / width).coerceIn(0f, 1f) * duration
    Column(Modifier.fillMaxWidth()) {
        // The graph stands between the picture and the line.
        Box(Modifier.fillMaxWidth().height(PreviewRoom).offset(y = if (replayed.isEmpty()) 0.dp else -HILLS)) {
            pointed?.takeIf { (inside || dragging) && duration > 0 }?.let { MomentPreview(time(it), it, width, chapters, storyboard) }
        }
        val active = inside || dragging
        Canvas(
            Modifier.fillMaxWidth().height(Line).onSizeChanged { width = it.width.coerceAtLeast(1) }
                // Not Compose's own "exit", which sometimes never comes, so that the preview stayed.
                .hovers(pointer)
                .onPointerEvent(PointerEventType.Move) {
                    pointed = it.changes.first().position.x
                    val part = currentSection
                    if (part != null && draggedEnd != null) {
                        val seconds = time(it.changes.first().position.x)
                        // One end cannot be dragged past the other.
                        onSection(if (draggedEnd == true) part.copy(to = maxOf(seconds, part.from + Section.SHORTEST)) else part.copy(from = minOf(seconds, part.to - Section.SHORTEST)))
                    }
                    onMove()
                }
                .onPointerEvent(PointerEventType.Press) {
                    it.changes.forEach { change -> change.consume() }
                    val x = it.changes.first().position.x
                    pointed = x
                    val part = currentSection
                    fun distance(seconds: Double) = abs((seconds / duration).toFloat() * width - x)
                    draggedEnd = if (part == null || minOf(distance(part.from), distance(part.to)) > reach) null else distance(part.to) <= distance(part.from)
                    dragging = draggedEnd == null
                }
                .onPointerEvent(PointerEventType.Release) {
                    it.changes.forEach { change -> change.consume() }
                    if (dragging) pointed?.let { x -> onSeek(time(x)) }
                    dragging = false
                    draggedEnd = null
                }
                .semantics { contentDescription = "Timeline" },
        ) {
            if (duration <= 0) return@Canvas
            val now = if (dragging) time(pointed ?: 0f) else position
            val at = { seconds: Double -> (seconds / duration).toFloat().coerceIn(0f, 1f) * size.width }
            val thick = (if (active) 5.dp else 3.dp).toPx()
            val top = (size.height - thick) / 2
            fun bar(from: Float, to: Float, color: Color) {
                if (to > from) drawRect(color, Offset(from, top), Size(to - from, thick))
            }
            if (active) drawReplayed(replayed, top, HILLS.toPx())
            // Chapters are pieces of the line with small gaps between them.
            val starts = chapters.map { it.startSeconds.toDouble() }.filter { it > 0 && it < duration }
            val gap = 2.dp.toPx()
            (listOf(0.0) + starts).zip(starts + duration).forEach { (from, to) ->
                val left = at(from)
                val right = at(to) - if (to < duration) gap else 0f
                bar(left, right, Color.White.copy(alpha = 0.25f))
                bar(left, minOf(right, at(buffered)), Color.White.copy(alpha = 0.3f))
                for (skip in skips) bar(maxOf(left, at(skip.from)), minOf(right, at(skip.to)), skip.kind.color)
                bar(left, minOf(right, at(now)), accent)
            }
            if (section != null) {
                bar(at(section.from), at(section.to), SectionColor.copy(alpha = 0.55f))
                for (end in listOf(section.from, section.to)) {
                    drawRoundRect(SectionColor, Offset(at(end) - 2.dp.toPx(), 2.dp.toPx()), Size(4.dp.toPx(), size.height - 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                }
            }
            drawCircle(accent, (if (active) 7.dp else 5.dp).toPx(), Offset(at(now), size.height / 2))
        }
    }
}

/** The picture and the time of a moment, above the place [x] on a line this [width] wide. */
@Composable
internal fun BoxScope.MomentPreview(seconds: Double, x: Float, width: Int, chapters: List<Chapter>, storyboard: Storyboard?, pictureWidth: Dp = PICTURE_WIDTH.dp) {
    Column(
        Modifier.align(Alignment.BottomStart).layout { measurable, constraints ->
            val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(placed.width, placed.height) { placed.place((x - placed.width / 2f).toInt().coerceIn(0, (width - placed.width).coerceAtLeast(0)), 0) }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val picture = storyboard?.at(seconds)
        if (picture != null) {
            StoryboardPicture(picture, storyboard, Modifier.width(pictureWidth).aspectRatio(storyboard.width.toFloat() / storyboard.height).heightIn(max = 130.dp).clip(RoundedCornerShape(8.dp)).border(2.dp, Color.White, RoundedCornerShape(8.dp)))
        }
        chapterAt(chapters, seconds)?.let {
            Text(it.title, Modifier.widthIn(max = 260.dp).padding(top = 4.dp), Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatDuration(seconds.toLong()), Modifier.padding(top = 2.dp), Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

fun chapterAt(chapters: List<Chapter>, seconds: Double): Chapter? = chapters.lastOrNull { it.startSeconds <= seconds }

/** Cuts one picture out of a page of them. */
@Composable
private fun StoryboardPicture(picture: Storyboard.Picture, board: Storyboard, modifier: Modifier) {
    val context = LocalPlatformContext.current
    val request = remember(picture.pageUrl) { ImageRequest.Builder(context).data(picture.pageUrl).size(coil3.size.Size.ORIGINAL).build() }
    val page = rememberAsyncImagePainter(request)
    // Following the state is what makes the picture appear once its page has loaded.
    val state by page.state.collectAsState()
    Canvas(modifier.background(Color.Black)) {
        val whole = state.painter?.intrinsicSize?.takeIf { it.isSpecified } ?: return@Canvas
        val scale = size.width / board.width
        clipRect {
            translate(-picture.x * scale, -picture.y * scale) { with(page) { draw(Size(whole.width * scale, whole.height * scale)) } }
        }
    }
}

/** The colors that SponsorBlock uses for them too. */
private val SkipKind.color get() = when (this) {
    SkipKind.SPONSOR -> Color(0xFF00D400)
    SkipKind.INTRO -> Color(0xFF00FFFF)
    SkipKind.REMINDER -> Color(0xFFCC00FF)
}

/** How high the graph of the most replayed parts is. */
private val HILLS = 30.dp
