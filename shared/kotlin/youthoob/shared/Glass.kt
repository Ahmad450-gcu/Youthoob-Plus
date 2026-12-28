package youthoob.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** How much work the glass may be. */
enum class GlassEffects(val title: String, val about: String) {
    AUTO("Auto", "Real blur where it runs smoothly"),
    FULL("Full", "Real blur behind the panels that float over the page"),
    LITE("Lite", "The same look without real blur, for older devices"),
}

/** Null in every other look. All that is drawn for Glass asks this first, so that the other looks stay as they are. */
val LocalGlass = staticCompositionLocalOf<Glass?> { null }

/** The colors of the Glass look. [blurs] is whether floating panels blur what is behind them. */
class Glass(val shade: Shade, accent: Color, val blurs: Boolean) {
    enum class Shade { LIGHT, DARK, BLACK }

    private val onLight = shade == Shade.LIGHT

    /** Solid, and close to what is behind the page, for whatever cannot be see-through. */
    val base = when (shade) { Shade.LIGHT -> Color(0xFFE9EEF8); Shade.DARK -> Color(0xFF10192B); Shade.BLACK -> Color.Black }
    val ink = if (onLight) Color(0xFF101828) else Color.White
    val muted = if (onLight) Color(0xFF475069) else Color(0xFFD5DBE8)

    /** Menus and dialogs have windows of their own, where nothing can be blurred. Text on the page would shine through. */
    val menu = when (shade) { Shade.LIGHT -> Color(0xFFF7F9FD); Shade.DARK -> Color(0xFF27334C); Shade.BLACK -> Color(0xFF10141D) }
    val panel = Color.White.copy(alpha = if (onLight) 0.5f else if (shade == Shade.DARK) 0.11f else 0.08f)
    val button = if (onLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = if (shade == Shade.DARK) 0.15f else 0.12f)
    val edge = if (onLight) Color(0x26101828) else Color.White.copy(alpha = 0.2f)
    /** The light on the upper edge. */
    val shine = Color.White.copy(alpha = if (onLight) 0.95f else 0.42f)

    /** What the floating panels add to the blurred page, or have instead of it. Enough of it to read what is on them. */
    val floating = base.copy(alpha = if (blurs) 0.55f else 0.97f)

    val menuEdge = BorderStroke(1.dp, edge)

    private val lights = run {
        // The usual red would make a harsh light.
        val warm = if (accent == Color(0xFFFF0033)) Color(0xFFB0502F) else lerp(accent, base, 0.35f)
        val strength = when (shade) { Shade.LIGHT -> 0.34f; Shade.DARK -> 0.56f; Shade.BLACK -> 0.26f }
        listOf(
            Light(warm, 0.02f, 0f, 0.62f, strength), Light(Color(0xFF3556B8), 1f, 0.3f, 0.68f, strength), Light(Color(0xFF1F6F8F), 0.35f, 1.05f, 0.66f, strength),
        )
    }

    private class Light(val color: Color, val x: Float, val y: Float, val reach: Float, val strength: Float)

    /** The lights behind everything. Painted once and very small: stretching it costs nothing, and blurs it for free. */
    val backdrop: ImageBitmap by lazy(LazyThreadSafetyMode.NONE) {
        ImageBitmap(BACKDROP, BACKDROP).also { image ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(BACKDROP.toFloat(), BACKDROP.toFloat())) {
                drawRect(base)
                for (light in lights) {
                    val steps = (0..8).map { it / 8f to light.color.copy(alpha = light.strength * (1 - it / 8f) * (1 - it / 8f)) }.toTypedArray()
                    drawRect(Brush.radialGradient(*steps, center = Offset(size.width * light.x, size.height * light.y), radius = size.width * light.reach))
                }
            }
        }
    }

    private companion object { const val BACKDROP = 128 }
}

/** The same colors as a Material theme. The background stays solid, because the window and all fades use it. */
fun ColorScheme.asGlass(glass: Glass) = copy(
    background = glass.base, surface = glass.base, onBackground = glass.ink, onSurface = glass.ink, onSurfaceVariant = glass.muted,
    surfaceVariant = glass.button, surfaceContainerLowest = glass.menu, surfaceContainerLow = glass.menu, surfaceContainer = glass.menu,
    surfaceContainerHigh = glass.menu, surfaceContainerHighest = glass.menu, surfaceBright = glass.menu, surfaceDim = glass.base, outlineVariant = glass.edge,
)

/** The background of a whole page: the lights in Glass, and [usual] in the other looks. */
@Composable
fun Modifier.pageBackground(usual: Color): Modifier {
    val glass = LocalGlass.current ?: return background(usual)
    return drawBehind { drawImage(glass.backdrop, dstSize = size.toIntSize(), filterQuality = FilterQuality.Medium) }
}

/** The background of something that is part of a page. In Glass, what is behind the page shows. */
@Composable
fun Modifier.partBackground(usual: Color): Modifier = if (LocalGlass.current == null) background(usual) else this

/** For a part of the page that others move under. In Glass it is the piece of the lights that belongs to its place, so it does not stand out. */
@Composable
fun Modifier.coverBackground(usual: Color): Modifier {
    val glass = LocalGlass.current ?: return background(usual)
    var place by remember { mutableStateOf(Offset.Zero) }
    var page by remember { mutableStateOf(IntSize.Zero) }
    return onGloballyPositioned {
        place = it.positionInRoot()
        page = it.findRootCoordinates().size
    }.drawBehind { clipRect { translate(-place.x, -place.y) { drawImage(glass.backdrop, dstSize = page, filterQuality = FilterQuality.Medium) } } }
}

/** A pane of glass behind this in the Glass look, and [otherwise] in the others. */
@Composable
fun Modifier.glassPanel(corner: Dp = 20.dp, otherwise: Modifier = Modifier): Modifier {
    val glass = LocalGlass.current ?: return then(otherwise)
    return drawPane(glass, corner)
}

/** The edge of a menu, dialog or button in the Glass look. */
@Composable
fun Modifier.glassEdge(shape: Shape): Modifier = LocalGlass.current?.let { border(it.menuEdge, shape) } ?: this

/**
 * Draws the pane [beyond] the edges of this, so that nothing on it changes its place. [picture] shines through it when there is
 * one, which has to be tiny, and [lit] goes from 0 to 1 while the mouse is on it.
 */
fun Modifier.drawPane(glass: Glass, corner: Dp, beyond: Dp = 0.dp, picture: () -> ImageBitmap? = { null }, lit: () -> Float = { 0f }) = drawWithCache {
    val out = beyond.toPx()
    val line = 1.dp.toPx()
    val whole = Rect(-out, -out, size.width + out, size.height + out)
    val radius = CornerRadius(corner.toPx())
    val path = Path().apply { addRoundRect(RoundRect(whole, radius)) }
    val shine = Brush.verticalGradient(0f to glass.shine, 0.35f to glass.edge, 1f to glass.edge, startY = whole.top, endY = whole.bottom)
    val inner = Size(whole.width - line, whole.height - line)
    onDrawBehind {
        val light = lit()
        val image = picture()
        if (image != null) clipPath(path) {
            translate(whole.left, whole.top) { drawImage(image, dstSize = IntSize(whole.width.toInt() + 1, whole.height.toInt() + 1), alpha = PICTURE + 0.16f * light, filterQuality = FilterQuality.Medium) }
        }
        drawPath(path, glass.panel)
        if (light > 0) drawPath(path, glass.panel, alpha = light)
        drawRoundRect(shine, whole.topLeft + Offset(line / 2, line / 2), inner, radius, style = Stroke(line))
    }
}

private const val PICTURE = 0.36f

/** The page as it was drawn, for the panels that float over it. */
class PageBehind internal constructor(internal val layer: GraphicsLayer) {
    internal var place by mutableStateOf(Offset.Zero)
}

/** Null when nothing may blur, and in the other looks. */
@Composable
fun rememberPageBehind(): PageBehind? {
    if (LocalGlass.current?.blurs != true) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { PageBehind(layer) }
}

/** Keeps what this draws for [behind]. */
fun Modifier.keptFor(behind: PageBehind?): Modifier = if (behind == null) this else onGloballyPositioned { behind.place = it.positionInRoot() }.drawWithContent {
    behind.layer.record { this@drawWithContent.drawContent() }
    drawLayer(behind.layer)
}

/** A pane that floats over the page, which it blurs if it can. It must not be part of what [behind] keeps. */
@Composable
fun Modifier.floatingGlass(glass: Glass, behind: PageBehind?, shape: Shape): Modifier {
    val blurred = rememberGraphicsLayer()
    var place by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { place = it.positionInRoot() }.drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val radius = 22.dp.toPx()
        onDrawBehind {
            if (behind != null) {
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.record(size = size.toIntSize()) {
                    translate(behind.place.x - place.x, behind.place.y - place.y) { drawLayer(behind.layer) }
                }
                clipPath(path) { drawLayer(blurred) }
                drawPath(path, glass.floating)
            } else drawPath(path, glass.base.copy(alpha = 0.97f))
            drawPath(path, glass.panel)
            drawPath(path, Brush.verticalGradient(0f to glass.shine, 0.35f to glass.edge, 1f to glass.edge), style = Stroke(1.dp.toPx()))
        }
    }
}

/** Lets the ends of a row disappear, for a background that is not one color. */
fun Modifier.fadesAtEnds(start: () -> Boolean, end: () -> Boolean, width: Dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val part = (width.toPx() / size.width).coerceIn(0.01f, 0.5f)
    if (start()) drawRect(Brush.horizontalGradient(0f to Color.Transparent, part * 0.6f to Color.Transparent, part to Color.Black), blendMode = BlendMode.DstIn)
    if (end()) drawRect(Brush.horizontalGradient(1 - part to Color.Black, 1 - part * 0.6f to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Lets the lower part disappear from [from] on, for the same reason. */
fun Modifier.fadesBelow(from: Float) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(from to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}
