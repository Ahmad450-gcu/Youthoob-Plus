package youthoob.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val Speeds = listOf(0.25, 0.5, 0.75, 1.0, 1.1, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 4.0)

internal fun speedLabel(speed: Double) = "${speed.toString().removeSuffix(".0")}x"

/** To the nearest 0.05, without the crumbs of binary fractions. */
internal fun tidySpeed(speed: Double, fastest: Double = 4.0) = ((speed * 20).roundToInt() / 20.0).coerceIn(Speeds.first(), fastest)

private val PanelWidth = 324.dp
private val ChipWidth = 60.dp
private val ChipGap = 8.dp

/** The speed in large, a slider with small steps, and the usual speeds in a row that scrolls sideways. Stays open while choosing. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SpeedPanel(speed: Double, onPick: (Double) -> Unit, fastest: Double = 4.0) {
    // Shown at once. The player confirms a moment later, and must not undo a newer choice.
    var picked by remember { mutableStateOf(speed) }
    var dragged by remember { mutableStateOf<Double?>(null) }
    val chosen = dragged ?: picked
    LaunchedEffect(speed) {
        delay(500)
        picked = speed
    }
    fun pick(next: Double) {
        picked = next
        onPick(next)
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.width(PanelWidth).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(speedLabel(chosen), Modifier.semantics { contentDescription = "Speed now" }, colors.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RoundButton(Icons.Default.Remove, "Slower") { pick(tidySpeed(chosen - 0.05, fastest)) }
            // The player changes when the mouse lets go. Changing it all along the way made the sound stutter.
            ThinSlider(
                sliderPlace(chosen, fastest), { dragged = tidySpeed(speedAt(it, fastest), fastest) },
                {
                    dragged?.let(::pick)
                    dragged = null
                },
                0f..1f,
                Modifier.weight(1f).height(28.dp).semantics { contentDescription = "Speed" },
            )
            RoundButton(Icons.Default.Add, "Faster") { pick(tidySpeed(chosen + 0.05, fastest)) }
        }
        val options = Speeds.filter { it <= fastest }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        val step = with(LocalDensity.current) { (ChipWidth + ChipGap).toPx() }
        val middle = with(LocalDensity.current) { ((PanelWidth - ChipWidth) / 2 - 16.dp).toPx() }
        val current = options.indexOf(chosen)
        var target by remember { mutableStateOf(0f) }
        var opened by remember { mutableStateOf(false) }
        LaunchedEffect(current) {
            if (current >= 0) (current * step - middle).roundToInt().let { if (opened) scroll.animateScrollTo(it) else scroll.scrollTo(it) }
            opened = true
        }
        Row(
            Modifier.fillMaxWidth().fadingEnds(colors.surfaceContainer, before = { scroll.value > 0 }, after = { scroll.value < scroll.maxValue })
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    val turned = event.changes.first().scrollDelta
                    event.changes.forEach { it.consume() }
                    // Each turn adds to the ones before it, also while the row still moves.
                    val from = if (scroll.isScrollInProgress) target else scroll.value.toFloat()
                    target = (from + (turned.y + turned.x) * step * 1.5f).coerceIn(0f, scroll.maxValue.toFloat())
                    scope.launch { scroll.animateScrollTo(target.roundToInt(), tween(180)) }
                }
                .horizontalScroll(scroll).padding(horizontal = 16.dp),
            Arrangement.spacedBy(ChipGap),
        ) {
            options.forEach { option -> SpeedChip(option, option == chosen) { pick(option) } }
        }
    }
}

@Composable
private fun SpeedChip(speed: Double, isChosen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val back by animateColorAsState(if (isChosen) colors.onSurface else colors.onSurface.copy(alpha = 0.1f), tween(160))
    val front by animateColorAsState(if (isChosen) colors.surface else colors.onSurface, tween(160))
    Box(Modifier.width(ChipWidth).height(34.dp).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Text(if (speed == 1.0) "Normal" else speedLabel(speed), color = front, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun RoundButton(icon: ImageVector, name: String, onClick: () -> Unit) = Box(
    Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)).clickable(role = Role.Button, onClick = onClick), Alignment.Center,
) { Icon(icon, name, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurface) }

/** Shows that there is more beside the edge. */
@Composable
private fun Modifier.fadingEnds(color: Color, before: () -> Boolean, after: () -> Boolean): Modifier {
    val left by animateFloatAsState(if (before()) 1f else 0f)
    val right by animateFloatAsState(if (after()) 1f else 0f)
    return drawWithContent {
        drawContent()
        val wide = 36.dp.toPx()
        drawRect(Brush.horizontalGradient(listOf(color, color.copy(alpha = 0f)), 0f, wide), alpha = left)
        drawRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color), size.width - wide, size.width), alpha = right)
    }
}

/** The normal speed is in the middle of the slider, so that the slow speeds are not squeezed into its first fifth. */
internal fun sliderPlace(speed: Double, fastest: Double): Float =
    (if (speed <= 1) (speed - Speeds.first()) / (1 - Speeds.first()) / 2 else 0.5 + (speed - 1) / (fastest - 1) / 2).toFloat().coerceIn(0f, 1f)

internal fun speedAt(place: Float, fastest: Double): Double =
    if (abs(place - 0.5f) < 0.012f) 1.0 else if (place <= 0.5f) Speeds.first() + place * 2 * (1 - Speeds.first()) else 1 + (place - 0.5) * 2 * (fastest - 1)
