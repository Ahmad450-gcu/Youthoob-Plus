package youthoob.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/** The hue from 0 to 360, the saturation and the brightness of a color. */
internal class Hsv(val hue: Float, val saturation: Float, val value: Float)

internal fun Color.hsv(): Hsv {
    val high = maxOf(red, green, blue)
    val range = high - minOf(red, green, blue)
    val hue = when {
        range < 0.0001f -> 0f
        high == red -> ((green - blue) / range + 6) % 6
        high == green -> (blue - red) / range + 2
        else -> (red - green) / range + 4
    } * 60
    return Hsv(hue.coerceIn(0f, 360f), if (high == 0f) 0f else range / high, high)
}

/** The same color, but deep enough to be read on a bright page, or bright enough for a dark one. */
fun Color.legible(onLight: Boolean): Color = when {
    onLight && luminance() > 0.3f -> Color(red * 0.55f, green * 0.55f, blue * 0.55f)
    !onLight && luminance() < 0.1f -> lerp(this, Color.White, 0.35f)
    else -> this
}

/** From a pale color at 0, over the pure one in the middle, to a deep one at 1. */
internal fun shadeOf(hue: Float, shade: Float) =
    if (shade <= 0.5f) Color.hsv(hue, 0.2f + 1.6f * shade, 1f) else Color.hsv(hue, 1f, 1 - (shade - 0.5f) * 0.8f)

internal fun shadeIn(color: Hsv) = if (color.value > 0.99f) ((color.saturation - 0.2f) / 1.6f).coerceIn(0f, 0.5f) else (0.5f + (1 - color.value) / 0.8f).coerceIn(0.5f, 1f)

private fun Color.rgb() = toArgb() and 0xFFFFFF

/**
 * Ready colors, and two bars to mix any other one. [chosen] is null for the color that the look brings, which is [own]. A look without color has a [plain] circle for that.
 * A color is only handed on when the finger or the mouse lets go, because the whole app is painted anew with it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorChoice(chosen: Int?, own: Color, ready: List<Pair<String, Int>>, modifier: Modifier = Modifier, plain: Color? = null, onChoose: (Int?) -> Unit) = Column(modifier, Arrangement.spacedBy(14.dp)) {
    val mixed = chosen != null && ready.none { it.second == chosen }
    var mixing by remember { mutableStateOf(mixed) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val first = plain ?: own
        Swatch(if (plain != null) "No color" else "The color of this look", chosen == null || chosen == own.rgb(), SolidColor(first), plain != null) { onChoose(null) }
        for ((name, rgb) in ready) if (rgb != own.rgb()) Color(0xFF000000 or rgb.toLong()).let { color -> Swatch(name, chosen == rgb, Brush.linearGradient(listOf(color, color))) { onChoose(rgb) } }
        Swatch("Mix your own color", mixed, Brush.sweepGradient(Rainbow)) { mixing = !mixing }
    }
    if (mixing) {
        val start = remember(chosen, own) { (chosen?.let { Color(0xFF000000 or it.toLong()) } ?: own).hsv() }
        var hue by remember(start) { mutableFloatStateOf(start.hue) }
        var shade by remember(start) { mutableFloatStateOf(shadeIn(start)) }
        val done = { onChoose(shadeOf(hue, shade).rgb()) }
        ColorBar("Color", Rainbow, hue / 360, Color.hsv(hue, 1f, 1f), { hue = it * 360 }, done)
        ColorBar("Shade", List(9) { shadeOf(hue, it / 8f) }, shade, shadeOf(hue, shade), { shade = it }, done)
    }
}

private val Rainbow = List(13) { Color.hsv(it * 30f % 360, 1f, 1f) }

@Composable
private fun Swatch(name: String, chosen: Boolean, brush: Brush, plain: Boolean = false, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.onBackground
    // The ring stands apart from the color, so that it shows around every color.
    Box(
        Modifier.size(40.dp).clip(CircleShape).then(if (chosen) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .clickable(onClick = onClick).semantics { contentDescription = name; selected = chosen },
        Alignment.Center,
    ) { Box(Modifier.size(if (chosen) 30.dp else 36.dp).clip(CircleShape).background(brush).border(1.dp, ring.copy(alpha = if (plain) 0.6f else 0.2f), CircleShape)) }
}

@Composable
private fun ColorBar(name: String, colors: List<Color>, at: Float, here: Color, onMove: (Float) -> Unit, onDone: () -> Unit) {
    val move by rememberUpdatedState(onMove)
    val done by rememberUpdatedState(onDone)
    Canvas(
        Modifier.widthIn(max = 460.dp).fillMaxWidth().height(36.dp).semantics {
            contentDescription = name
            progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
            setProgress { move(it.coerceIn(0f, 1f)); done(); true }
        }.pointerInput(Unit) {
            detectTapGestures { move((it.x / size.width).coerceIn(0f, 1f)); done() }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(onDragEnd = { done() }, onDragCancel = { done() }) { change, _ ->
                change.consume()
                move((change.position.x / size.width).coerceIn(0f, 1f))
            }
        },
    ) {
        val thick = 16.dp.toPx()
        drawRoundRect(Brush.horizontalGradient(colors), Offset(0f, (size.height - thick) / 2), Size(size.width, thick), CornerRadius(thick / 2))
        val knob = 13.dp.toPx()
        val middle = Offset(knob + (size.width - 2 * knob) * at, size.height / 2)
        drawCircle(here, knob, middle)
        drawCircle(Color.White, knob - 1.5.dp.toPx(), middle, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black.copy(alpha = 0.35f), knob, middle, style = Stroke(1.dp.toPx()))
    }
}
