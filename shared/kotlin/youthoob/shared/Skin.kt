package youthoob.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

/** How much work the glass may be. */
enum class GlassEffects(val title: String, val about: String) {
    AUTO("Auto", "Real blur where it runs smoothly"),
    FULL("Full", "Real blur behind the panels that float over the page"),
    LITE("Lite", "The same look without real blur, for older devices"),
}

/** Whether the northern lights of the Aurora look drift. */
enum class MovingLights(val title: String, val about: String) {
    AUTO("Auto", "The lights move where it runs smoothly, and rest while a video plays"),
    MOVING("Moving", "The lights always move, except on the page of a video"),
    STILL("Still", "The same lights, without movement"),
}

/** How large the words are in the Paper look. */
enum class TextSize(val title: String, val scale: Float) { NORMAL("Normal", 1f), LARGE("Large", 1.12f), LARGER("Larger", 1.25f) }

/** How large the pictures on Home are in the Cinema look. */
enum class PictureSize(val title: String) { LARGE("Large"), MEDIUM("Medium"), SMALL("Small") }

/** Null in the YouTube look. Everything that is drawn for another look asks this first, so that the YouTube look stays as it is. */
val LocalSkin = staticCompositionLocalOf<Skin?> { null }

/** The colors and shapes of a look. [accent] is null when the user has not picked a color, and the look brings its own. */
class Skin(val kind: Kind, val shade: Shade, accent: Color?, val blurs: Boolean = false, val moves: Boolean = false) {
    enum class Kind { GLASS, AURORA, PAPER, CINEMA }
    enum class Shade { LIGHT, DARK, BLACK }

    private val glass = kind == Kind.GLASS
    private val onLight = shade == Shade.LIGHT

    private fun <T> pick(glass: T, aurora: T, paper: T, cinema: T) = when (kind) {
        Kind.GLASS -> glass
        Kind.AURORA -> aurora
        Kind.PAPER -> paper
        Kind.CINEMA -> cinema
    }

    /** The circle for "no color" in Settings. Glass is then plain, so the circle has the color of its page. */
    val plain: Color? = if (!glass) null else if (onLight) Color.White else Color.Black

    /** What the look uses when no color is picked. */
    val ownAccent = pick(if (onLight) Color(0xFF101828) else Color.White, Color(0xFF3FE0B8), Color(0xFF1F5F8B), RED)
    val accent = (accent ?: ownAccent).legible(onLight)

    private val picked = accent != null

    /** The hue that the other colors of Glass and Aurora are gathered around, and how much color a picked one leaves them. */
    private val center = pick(222f, ownAccent.hsv().hue, 0f, 0f)
    private val depth = if (picked) minOf(1f, this.accent.hsv().saturation * 2) else 1f

    /** The grey of dark glass, with a breath of the picked color. */
    private fun grey(argb: Long) = Color(argb).let { if (picked) lerp(it, accent, 0.12f).copy(alpha = it.alpha) else it }

    private fun Color.tinted(): Color {
        if (!picked || kind == Kind.PAPER || kind == Kind.CINEMA) return this
        val from = hsv()
        // They stay a little apart, but close enough that orange does not end up as olive.
        val apart = (from.hue - center + 540) % 360 - 180
        return Color.hsv((this@Skin.accent.hsv().hue + apart * 0.3f + 360) % 360, from.saturation * depth, from.value, alpha)
    }

    /** For the progress of a video. White would be lost there too, so Glass without a color has the red of YouTube. The deep colors that suit white paper would be lost on a dark picture. */
    val accentOverVideo = if (kind == Kind.PAPER) lerp(this.accent, Color.White, 0.4f) else if (glass && !picked) RED else this.accent
    val onAccent = if (this.accent.luminance() > 0.3f) Color(0xFF04211B) else Color.White

    /** Solid, and close to what is behind the page, for whatever cannot be see-through. */
    val base = pick(when (shade) { Shade.LIGHT -> Color(0xFFE9EEF8); Shade.DARK, Shade.BLACK -> Color.Black }, Color(0xFF050B14), Color(0xFFEEEFEC), Color.Black).tinted()
    val ink = pick(if (onLight) Color(0xFF101828) else Color.White, Color(0xFFEEFCFF), Color(0xFF23282F), Color.White)
    val muted = pick(if (onLight) Color(0xFF475069) else Color(0xFFB4B6BD), Color(0xFFA9C3CF), Color(0xFF59616B), Color(0xFFB3B3B3)).tinted()

    /** Menus and dialogs have windows of their own, where nothing can be blurred. Text on the page would shine through. */
    val menu = pick(when (shade) { Shade.LIGHT -> Color(0xFFF7F9FD); Shade.DARK -> grey(0xFF1E1E21); Shade.BLACK -> grey(0xFF141416) }, Color(0xFF0C1D2B), Color.White, Color(0xFF1C1C1C)).tinted()
    val panel = pick(Color.White.copy(alpha = if (onLight) 0.5f else 0.07f), Color(0xDB091622), Color.White, Color(0xFF161616)).tinted()
    val button = pick(if (onLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f), Color(0xFF10273A), Color(0xFFF3F4F1), Color(0xFF262626)).tinted()
    val edge = pick(if (onLight) Color(0x26101828) else Color.White.copy(alpha = 0.2f), Color(0x4D82C8DC), Color(0xFFD9DBD6), Color(0xFF2C2C2C)).tinted()
    /** The upper edge of a pane, which catches the light in Glass. */
    val shine = pick(Color.White.copy(alpha = if (onLight) 0.95f else 0.42f), this.accent.copy(alpha = 0.42f), Color.Transparent, Color.Transparent)
    internal val rim = pick(edge, this.accent.copy(alpha = 0.36f), Color.Transparent, Color.Transparent)

    /** What the floating panels add to the blurred page, or have instead of it. Enough of it to read what is on them. */
    val floating = (if (glass && !onLight) grey(0xFF000000) else base).copy(alpha = if (blurs) 0.55f else 0.97f)

    /** The one choice that is on, and the most important button. */
    val strong = pick(if (picked) this.accent else ink, this.accent, this.accent, if (picked) this.accent else Color.White)
    val onStrong = pick(if (picked) onAccent else base, onAccent, onAccent, if (picked) onAccent else Color.Black)

    /** The light on whichever button of a glass bar is on, and null where a plain color is behind it. */
    val hereLight: Brush? = if (!glass || onLight) null else (if (picked) lerp(this.accent, Color.White, 0.45f) else Color.White).let {
        Brush.radialGradient(listOf(it.copy(alpha = 0.42f), it.copy(alpha = 0.16f)))
    }

    /** Light that falls across a pane of glass from one corner to the other. */
    internal fun sheen(size: Rect): Brush? = if (!glass || onLight) null else Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.1f), 0.45f to Color.Transparent, 1f to Color.White.copy(alpha = 0.06f), start = size.topLeft, end = size.bottomRight,
    )

    /** Behind the page that is open, in a list of pages, and the color of its name. */
    val here = pick(button, Color.Transparent, this.accent.copy(alpha = 0.13f), Color.Transparent)
    val onHere = pick(ink, this.accent, this.accent, Color.White)

    val menuEdge = BorderStroke(1.dp, edge)

    /** The settings that open over a video, which are dark in every look. */
    val overVideo = pick(grey(0xF21A1A1D), Color(0xF20C1D2B), Color(0xF223282F), Color(0xF2161616)).tinted()

    /** Whether the bars float over the page. Otherwise they lie at its edges, on [bar]. */
    val floats = glass
    val bar = pick(base, Color(0xFF07141F), Color.White, Color.Black).tinted()

    /** Whether each video lies on a pane of its own. */
    val cards = kind == Kind.AURORA || kind == Kind.PAPER

    /** How much of its picture shines through the pane of a video. */
    val shinesThrough = 0f

    val buttonShape: Shape = if (kind == Kind.CINEMA) RoundedCornerShape(6.dp) else CircleShape

    /** The rounding of a pane that has [usual] in Glass. */
    fun corner(usual: Dp): Dp = if (glass) usual else minOf(usual, pick(usual, 16.dp, 18.dp, 6.dp))
    fun shape(usual: Dp = 20.dp) = RoundedCornerShape(corner(usual))

    /** What surrounds a pane: a glow in Aurora, and a shadow in Paper. */
    internal class Halo(val color: Color, val strength: Float, val reach: Dp, val down: Dp)
    internal val halo = pick(null, Halo(this.accent, 0.13f, 14.dp, 0.dp), Halo(Color(0xFF23282F), 0.09f, 11.dp, 3.dp), null)

    /** How far the lights have drifted, from 0 to 1 and on. */
    internal var drift by mutableFloatStateOf(0f)

    // On dark glass there are none until a color is picked: everything is plain black then.
    private val lights = if (!glass || !picked && !onLight) emptyList() else run {
        // One warm light among the blue ones, until a color is picked.
        val warm = if (!picked) Color(0xFFB0502F) else lerp(this.accent, base, 0.35f)
        val strength = when (shade) { Shade.LIGHT -> 0.34f; Shade.DARK -> 0.5f; Shade.BLACK -> 0.26f }
        listOf(
            Light(warm, 0.02f, 0f, 0.62f, strength), Light(Color(0xFF3556B8).tinted(), 1f, 0.3f, 0.68f, strength), Light(Color(0xFF1F6F8F).tinted(), 0.35f, 1.05f, 0.66f, strength),
        )
    }

    private class Light(val color: Color, val x: Float, val y: Float, val reach: Float, val strength: Float)

    /** The lights behind everything. Painted once and very small: stretching it costs nothing, and blurs it for free. */
    private val backdrop: ImageBitmap? by lazy(LazyThreadSafetyMode.NONE) {
        if (kind != Kind.GLASS && kind != Kind.AURORA) return@lazy null
        ImageBitmap(BACKDROP, BACKDROP).also { image ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(BACKDROP.toFloat(), BACKDROP.toFloat())) {
                drawRect(base)
                for (light in lights) {
                    val steps = (0..8).map { it / 8f to light.color.copy(alpha = light.strength * (1 - it / 8f) * (1 - it / 8f)) }.toTypedArray()
                    drawRect(Brush.radialGradient(*steps, center = Offset(size.width * light.x, size.height * light.y), radius = size.width * light.reach))
                }
                if (kind == Kind.AURORA) for (curtain in Curtains) drawCurtain(curtain)
            }
        }
    }

    /** A band of northern light. Its middle waves, and it is stronger in some places than in others. */
    private class Curtain(val color: Color, val middle: Float, val wave: Float, val turns: Float, val from: Float, val thick: Float, val strength: Float)

    private fun DrawScope.drawCurtain(curtain: Curtain) = with(curtain) {
        val color = color.tinted()
        for (x in 0 until BACKDROP) {
            val along = x / BACKDROP.toFloat()
            val y = middle + wave * sin((along * turns + from) * 2 * PI.toFloat())
            val here = strength * (0.62f + 0.38f * cos((along * turns * 1.7f + from * 3) * 2 * PI.toFloat()))
            val steps = (0..12).map { val away = it / 6f - 1; it / 12f to color.copy(alpha = here * exp(-away * away * 4.5f)) }.toTypedArray()
            drawRect(Brush.verticalGradient(*steps, startY = (y - thick) * BACKDROP, endY = (y + thick) * BACKDROP), Offset(x.toFloat(), 0f), Size(1f, size.height))
        }
    }

    /** Draws what is behind a page of the size [page], as if this began at [from] on it. */
    internal fun DrawScope.drawBackdrop(page: IntSize, from: Offset = Offset.Zero) {
        val image = backdrop ?: return drawRect(base)
        translate(-from.x, -from.y) {
            if (kind != Kind.AURORA) return@translate drawImage(image, dstSize = page, filterQuality = FilterQuality.Medium)
            // Larger than the page, so that there is more of it wherever it drifts.
            val turn = drift * 2 * PI.toFloat()
            val spare = Size(page.width * 0.8f, page.height * 0.28f)
            val at = Offset(-spare.width * (0.5f + 0.5f * sin(turn)), -spare.height * (0.5f + 0.5f * sin(turn * 2 + 1)))
            drawImage(image, dstOffset = IntOffset(at.x.toInt(), at.y.toInt()), dstSize = IntSize((page.width + spare.width).toInt() + 1, (page.height + spare.height).toInt() + 1), filterQuality = FilterQuality.Medium)
        }
    }

    private companion object {
        const val BACKDROP = 128
        val RED = Color(0xFFFF0033)
        val Curtains = listOf(
            Curtain(Color(0xFF14785F), 0.10f, 0.09f, 1.1f, 0.1f, 0.26f, 0.72f), Curtain(Color(0xFF1C5F96), 0.36f, 0.10f, 0.9f, 0.55f, 0.24f, 0.50f),
            Curtain(Color(0xFF2B3F8C), 0.62f, 0.07f, 1.3f, 0.3f, 0.20f, 0.26f), Curtain(Color(0xFF127A72), 0.96f, 0.08f, 1f, 0.8f, 0.24f, 0.46f),
        )
    }
}

/** Lets the lights drift as long as [resting] is false. Slow enough that half of the usual pictures in a second look smooth. */
@Composable
fun DriftingLights(resting: Boolean) {
    val skin = LocalSkin.current?.takeIf { it.moves } ?: return
    LaunchedEffect(skin, resting) {
        if (resting) return@LaunchedEffect
        val begun = skin.drift
        val first = withFrameNanos { it }
        while (true) {
            delay(25)
            withFrameNanos { skin.drift = (begun + (it - first) / 1e9f / ROUND_TRIP_SECONDS) % 1f }
        }
    }
}

private const val ROUND_TRIP_SECONDS = 26f

/** The same colors as a Material theme. The background stays solid, because the window and all fades use it. */
fun ColorScheme.asSkin(skin: Skin) = copy(
    primary = if (skin.kind == Skin.Kind.GLASS) primary else skin.accent, onPrimary = if (skin.kind == Skin.Kind.GLASS) onPrimary else skin.onAccent,
    secondaryContainer = if (skin.kind == Skin.Kind.GLASS) secondaryContainer else skin.accent.copy(alpha = 0.22f).compositeOver(skin.menu), onSecondaryContainer = if (skin.kind == Skin.Kind.GLASS) onSecondaryContainer else skin.ink,
    background = skin.base, surface = skin.base, onBackground = skin.ink, onSurface = skin.ink, onSurfaceVariant = skin.muted,
    surfaceVariant = skin.button, surfaceContainerLowest = skin.menu, surfaceContainerLow = skin.menu, surfaceContainer = skin.menu,
    surfaceContainerHigh = skin.menu, surfaceContainerHighest = skin.menu, surfaceBright = skin.menu, surfaceDim = skin.base, outlineVariant = skin.edge,
)

/** The background of a whole page: what the look has behind it, or [usual] in the YouTube look. */
@Composable
fun Modifier.pageBackground(usual: Color): Modifier {
    val skin = LocalSkin.current ?: return background(usual)
    val behind = drawBehind { with(skin) { drawBackdrop(size.toIntSize()) } }
    // With a layer for what is on it, drifting lights do not draw the whole page again.
    return if (skin.moves) behind.graphicsLayer() else behind
}

/** The background of something that is part of a page. In the other looks, what is behind the page shows. */
@Composable
fun Modifier.partBackground(usual: Color): Modifier = if (LocalSkin.current == null) background(usual) else this

/** For a part of the page that others move under. It gets the piece of the lights that belongs to its place, so it does not stand out. */
@Composable
fun Modifier.coverBackground(usual: Color): Modifier {
    val skin = LocalSkin.current ?: return background(usual)
    var place by remember { mutableStateOf(Offset.Zero) }
    var page by remember { mutableStateOf(IntSize.Zero) }
    return onGloballyPositioned {
        place = it.positionInRoot()
        page = it.findRootCoordinates().size
    }.drawBehind { clipRect { with(skin) { drawBackdrop(page, place) } } }
}

/** A pane of the look behind this, and [otherwise] in the YouTube look. */
@Composable
fun Modifier.skinPanel(corner: Dp = 20.dp, otherwise: Modifier = Modifier): Modifier {
    val skin = LocalSkin.current ?: return then(otherwise)
    return drawPane(skin, skin.corner(corner))
}

/** A round pane of glass behind a sign, [beyond] which it reaches. It changes no places. The other looks have none. */
@Composable
fun Modifier.glassCircle(beyond: Dp = 8.dp): Modifier = LocalSkin.current?.takeIf { it.floats }?.let { drawPane(it, 50.dp, beyond, bare = false) } ?: this

/** The background of the button that is on, in a bar, and [usual] where a look has no light for it. */
@Composable
fun Modifier.hereBackground(usual: Color, shape: Shape = RectangleShape): Modifier = LocalSkin.current?.hereLight?.let { background(it, shape) } ?: background(usual, shape)

/** Makes the dark [shape] behind buttons over a video look like glass. It stays dark enough for a white picture. */
@Composable
fun Modifier.glassOverVideo(shape: Shape = CircleShape): Modifier = if (LocalSkin.current?.floats != true) this else
    background(Brush.linearGradient(0f to Color.White.copy(alpha = 0.2f), 0.5f to Color.White.copy(alpha = 0.05f), 1f to Color.White.copy(alpha = 0.12f)), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.15f))), shape)

/** The edge of a menu, dialog or button in the other looks. */
@Composable
fun Modifier.skinEdge(shape: Shape): Modifier = LocalSkin.current?.takeIf { it.kind != Skin.Kind.CINEMA }?.let { border(it.menuEdge, shape) } ?: this

/** One of a few choices next to each other, above a list or in the settings. [inStrip], they share one pane. */
@Composable
fun Modifier.chip(chosen: Boolean, usual: Color, usualChosen: Color, inStrip: Boolean = false): Modifier {
    val skin = LocalSkin.current
    val shape = skin?.buttonShape ?: RoundedCornerShape(8.dp)
    if (inStrip && !chosen) return clip(shape)
    return clip(shape).background(if (chosen) skin?.strong ?: usualChosen else usual).skinEdge(shape)
}

/** The color of the words on such a choice. */
@Composable
fun chipText(chosen: Boolean, usual: Color, usualChosen: Color) = if (chosen) LocalSkin.current?.onStrong ?: usualChosen else usual

/**
 * Draws the pane [beyond] the edges of this, so that nothing on it changes its place. [picture] shines through it when there is
 * one, which has to be tiny, and [lit] goes from 0 to 1 while the mouse is on it. Something [bare] has no pane until then, like the
 * videos in Cinema and Glass.
 */
fun Modifier.drawPane(skin: Skin, corner: Dp, beyond: Dp = 0.dp, picture: () -> ImageBitmap? = { null }, bare: Boolean = !skin.cards && beyond > 0.dp, lit: () -> Float = { 0f }) = drawWithCache {
    val out = beyond.toPx()
    val line = 1.dp.toPx()
    val whole = Rect(-out, -out, size.width + out, size.height + out)
    val radius = CornerRadius(corner.toPx())
    val path = Path().apply { addRoundRect(RoundRect(whole, radius)) }
    val shine = Brush.verticalGradient(0f to skin.shine, 0.35f to skin.rim, 1f to skin.rim, startY = whole.top, endY = whole.bottom)
    val inner = Size(whole.width - line, whole.height - line)
    val sheen = skin.sheen(whole)
    onDrawBehind {
        val light = lit()
        if (bare) {
            if (light > 0) drawPath(path, skin.panel, alpha = light)
            return@onDrawBehind
        }
        skin.halo?.let { drawHalo(it, whole, radius.x, 1 + 1.2f * light) }
        val image = picture().takeIf { skin.shinesThrough > 0 }
        if (image != null) clipPath(path) {
            translate(whole.left, whole.top) { drawImage(image, dstSize = IntSize(whole.width.toInt() + 1, whole.height.toInt() + 1), alpha = PICTURE + 0.16f * light, filterQuality = FilterQuality.Medium) }
        }
        drawPath(path, skin.panel)
        if (sheen != null) drawPath(path, sheen)
        if (light > 0) drawPath(path, if (skin.kind == Skin.Kind.GLASS) skin.panel else skin.accent.copy(alpha = 0.09f), alpha = light)
        if (skin.rim != Color.Transparent) drawRoundRect(shine, whole.topLeft + Offset(line / 2, line / 2), inner, radius, style = Stroke(line))
    }
}

/** Rings that become weaker further out. They do not overlap, so this costs little more than one line. */
private fun DrawScope.drawHalo(halo: Skin.Halo, around: Rect, corner: Float, more: Float) {
    val wide = halo.reach.toPx() / RINGS
    val down = halo.down.toPx()
    // The first rings lie under the pane, where it does not reach because of [down].
    val hidden = (down / wide).toInt() + 1
    for (ring in -hidden until RINGS) {
        val far = (ring + 0.5f) * wide
        val part = 1 - (ring + 0.5f).coerceAtLeast(0f) / RINGS
        val size = Size(around.width + far * 2, around.height + far * 2)
        if (size.width <= 0 || size.height <= 0) continue
        drawRoundRect(halo.color, Offset(around.left - far, around.top - far + down), size, CornerRadius((corner + far).coerceAtLeast(0f)), Stroke(wide + 0.5f), (halo.strength * part * part * more).coerceAtMost(1f))
    }
}

private const val RINGS = 7
private const val PICTURE = 0.36f

/** The page as it was drawn, for the panels that float over it. */
class PageBehind internal constructor(internal val layer: GraphicsLayer) {
    internal var place by mutableStateOf(Offset.Zero)
}

/** Null when nothing may blur, and in the other looks. */
@Composable
fun rememberPageBehind(): PageBehind? {
    if (LocalSkin.current?.blurs != true) return null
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
fun Modifier.floatingPane(skin: Skin, behind: PageBehind?, shape: Shape): Modifier {
    val blurred = rememberGraphicsLayer()
    var place by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { place = it.positionInRoot() }.drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val radius = 22.dp.toPx()
        val sheen = skin.sheen(Rect(Offset.Zero, size))
        onDrawBehind {
            if (behind != null) {
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.record(size = size.toIntSize()) {
                    translate(behind.place.x - place.x, behind.place.y - place.y) { drawLayer(behind.layer) }
                }
                clipPath(path) { drawLayer(blurred) }
                drawPath(path, skin.floating)
            } else drawPath(path, if (skin.floats) skin.floating else skin.menu)
            if (skin.floats) drawPath(path, skin.panel)
            sheen?.let { drawPath(path, it) }
            drawPath(path, if (skin.floats) Brush.verticalGradient(0f to skin.shine, 0.35f to skin.edge, 1f to skin.edge) else SolidColor(skin.edge), style = Stroke(1.dp.toPx()))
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

/** Lets the lower part disappear from [from] on, for the same reason, and with [top] also the beginning. */
fun Modifier.fadesBelow(from: Float, top: Float = 0f) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(if (top == 0f) Brush.verticalGradient(from to Color.Black, 1f to Color.Transparent) else Brush.verticalGradient(0f to Color.Transparent, top to Color.Black, from to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}
