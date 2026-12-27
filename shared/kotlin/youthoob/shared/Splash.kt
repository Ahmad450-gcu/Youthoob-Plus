package youthoob.shared

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Behind the mark, in every theme. The pictures that show before the app has started have the same one. */
val SplashColor = Color(0xFF0F0F0F)
private const val LENGTH_MS = 1000
private const val OPENS_MS = 720
private const val PATIENCE_NS = 600_000_000L
private const val QUICK_NS = 25_000_000L
private const val NAME = "Youthoob+"
private const val SPARKS = 14
private val Glide = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
private val Hop = CubicBezierEasing(0.3f, 1.7f, 0.5f, 1f)
private val Leave = CubicBezierEasing(0.5f, 0f, 0.8f, 0.5f)
private val Red = Color(0xFFFF0033)

/** Which part of the way from [from] to [to] is done, all in milliseconds. */
private fun part(now: Float, from: Int, to: Int) = ((now * LENGTH_MS - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Starts as the picture that showed while the app was loading: only the mark. It is pressed like a button, which sends out a ring and
 * sparks, the letters of the name hop out of it, and all of it opens in a circle onto the first page.
 * That page loads below it meanwhile, and clicks go through. The time is only read while drawing, so nothing is composed again.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val time = remember { mutableFloatStateOf(0f) }
    // Shapes are drawn all but invisibly before it is their turn, because the first time takes long. Not in the first picture (0), which
    // should come as soon as it can. Then the circle that opens (1), and from then on what the beginning needs (2).
    var warm by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // The app is still busy with its first pictures. The mark stands still until they come quickly, so that its movement never
        // jumps, but nobody waits long for that.
        withFrameNanos { }
        warm = 1
        // Counts from the second picture: how long the first one takes depends on the device.
        val start = withFrameNanos { it }
        var last = start
        var quick = 0
        while (quick < 7 && last - start < PATIENCE_NS) {
            val now = withFrameNanos { it }
            quick = if (now - last < QUICK_NS) quick + 1 else 0
            warm = 2
            last = now
        }
        while (time.floatValue < 1) {
            val now = withFrameNanos { it }
            val step = (now - last) / 1_000_000f
            time.floatValue = (time.floatValue + minOf(step, 50f) / LENGTH_MS).coerceAtMost(1f)
            last = now
        }
        onDone()
    }
    Box(Modifier.fillMaxSize().drawBehind { drawStage(time.floatValue, warm) }, Alignment.Center) {
        Row(
            Modifier.graphicsLayer {
                val leaving = Leave.transform(part(time.floatValue, OPENS_MS - 40, OPENS_MS + 130))
                // Never quite whole, so that the layer for fading exists before the fading starts.
                alpha = if (warm > 0) 0.99f * (1 - leaving) else 1f
                scaleX = 1 + 0.25f * leaving
                scaleY = scaleX
            }.padding(56.dp), // The layer cuts off what sticks out of it: the large mark and the letters that hop.
            Arrangement.Start, Alignment.CenterVertically,
        ) {
            val nameWidth = remember { mutableFloatStateOf(0f) }
            // Above the letters, which come out from behind it.
            AppMark(64.dp, Red, Modifier.zIndex(1f).graphicsLayer {
                val left = 1 - Glide.transform(part(time.floatValue, 150, 480))
                val press = sin(part(time.floatValue, 0, 190) * PI.toFloat())
                // From the middle of the screen to its place beside the name.
                translationX = left * (nameWidth.floatValue + 12.dp.toPx()) / 2
                scaleX = (1 + left / 2) * (1 - 0.16f * press)
                scaleY = scaleX
            })
            Row(Modifier.padding(start = 12.dp).onSizeChanged { nameWidth.floatValue = it.width.toFloat() }) {
                val style = MaterialTheme.typography.headlineMedium.copy(fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp)
                NAME.forEachIndexed { i, letter ->
                    Text(letter.toString(), Modifier.graphicsLayer {
                        val from = 230 + i * 24
                        val there = part(time.floatValue, from, from + 230)
                        val hop = Hop.transform(there)
                        alpha = (there * 3).coerceIn(if (warm > 0) 0.01f else 0f, 1f)
                        translationY = (1 - hop) * 26.dp.toPx()
                        translationX = (hop - 1) * 14.dp.toPx()
                        if (letter == '+') rotationZ = (1 - hop) * -180
                    }, if (letter == '+') Red else Color.White, style = style, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** The dark background with the glow, the ring and the sparks, and the circle that opens in it. */
private fun DrawScope.drawStage(now: Float, warm: Int) {
    val open = Leave.transform(part(now, OPENS_MS, LENGTH_MS))
    val corner = size.minDimension.coerceAtLeast(size.maxDimension) * 0.75f
    if (open > 0) {
        // A very wide ring: dark outside, nothing inside. Cheaper than cutting a hole.
        val hole = corner * open
        drawCircle(SplashColor, hole + corner / 2, center, style = Stroke(corner))
        drawCircle(Red, hole, center, alpha = 1 - open, style = Stroke(3.dp.toPx()))
        return
    }
    // What is fully covered is not drawn at all. Once, the page below shows through a tiny bit, so that it is ready when the circle opens.
    drawRect(SplashColor, alpha = if (warm == 1) 0.99f else 1f)
    if (warm == 0) return
    val glow = Glide.transform(part(now, 90, 450)) * (1 - part(now, OPENS_MS - 120, OPENS_MS))
    val reach = 260.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(Red.copy(alpha = (0.24f * glow).coerceAtLeast(0.01f)), Color.Transparent), center, reach), reach, center)
    val burst = part(now, 95, 560)
    if (burst >= 1) return
    val strength = if (burst > 0) 1f else 0.01f
    if (warm == 1) {
        drawCircle(SplashColor, corner * 0.6f, center, alpha = 0.01f, style = Stroke(corner))
        drawCircle(Red, corner * 0.1f, center, alpha = 0.01f, style = Stroke(3.dp.toPx()))
    }
    val far = 1 - (1 - burst) * (1 - burst) * (1 - burst)
    drawCircle(Red, 40.dp.toPx() + 150.dp.toPx() * far, center, alpha = (1 - burst) * 0.7f * strength, style = Stroke((1 - burst) * 5.dp.toPx()))
    repeat(SPARKS) { i ->
        val angle = 2 * PI.toFloat() * i / SPARKS + 0.2f
        val away = 46.dp.toPx() + (if (i % 2 == 0) 165 else 115).dp.toPx() * far
        drawCircle(if (i % 3 == 0) Color.White else Red, (1 - burst) * (if (i % 2 == 0) 4 else 3).dp.toPx(), center + Offset(cos(angle) * away, sin(angle) * away), alpha = (1 - burst) * strength)
    }
}
