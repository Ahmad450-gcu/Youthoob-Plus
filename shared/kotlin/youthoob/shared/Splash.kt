package youthoob.shared

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Behind the mark, in every theme. The pictures that show before the app has started have the same one. */
val SplashColor = Color(0xFF0F0F0F)
private const val LENGTH_MS = 760
private const val PATIENCE_NS = 1_100_000_000L
private val Glide = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/** Which part of the way from [from] to [to] is done, all in milliseconds. */
private fun part(now: Float, from: Int, to: Int) = Glide.transform(((now * LENGTH_MS - from) / (to - from)).coerceIn(0f, 1f))

/**
 * Starts as the picture that showed while the app was loading: only the mark. It moves aside for the name, and all of it fades.
 * The first page loads below it meanwhile, and clicks go through. The time is only read while drawing, so nothing is composed again.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // The first pictures of an app are slow. The time waits for them, so that the movement never jumps, but not for long.
        withFrameNanos { }
        val start = withFrameNanos { it }
        var last = start
        while (time.floatValue < 1) {
            val now = withFrameNanos { it }
            val step = (now - last) / 1_000_000f
            time.floatValue = (time.floatValue + (if (now - start < PATIENCE_NS) minOf(step, 25f) else step) / LENGTH_MS).coerceAtMost(1f)
            last = now
        }
        onDone()
    }
    val red = Color(0xFFFF0033)
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1 - part(time.floatValue, 560, LENGTH_MS) }.drawBehind {
            drawRect(SplashColor)
            val glow = part(time.floatValue, 0, 420)
            val reach = 260.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(red.copy(alpha = 0.22f * glow), Color.Transparent), center, reach), reach, center)
        },
        Alignment.Center,
    ) {
        Row(
            Modifier.graphicsLayer {
                val leaving = 1 + 0.06f * part(time.floatValue, 560, LENGTH_MS)
                scaleX = leaving
                scaleY = leaving
            },
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            val sizes = remember { FloatArray(1) }
            AppMark(64.dp, red, Modifier.graphicsLayer {
                val left = 1 - part(time.floatValue, 40, 460)
                // From the middle of the screen to its place beside the name.
                translationX = left * (sizes[0] + 12.dp.toPx()) / 2
                scaleX = 1 + left / 2
                scaleY = 1 + left / 2
            })
            Text(
                buildAnnotatedString {
                    append("Youthoob")
                    withStyle(SpanStyle(red)) { append("+") }
                },
                Modifier.graphicsLayer {
                    sizes[0] = size.width
                    val there = part(time.floatValue, 140, 500)
                    alpha = there
                    translationX = (there - 1) * 28.dp.toPx()
                },
                Color.White, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp), maxLines = 1, softWrap = false,
            )
        }
    }
}
