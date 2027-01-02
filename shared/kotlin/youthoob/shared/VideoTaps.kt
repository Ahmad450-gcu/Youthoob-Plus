package youthoob.shared

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Touches on a video. The usual double tap of Android asks for two quick taps with a still finger, which a thumb often misses:
 * the time between them is short, and a finger that slides a little counts as dragging. Here both may be less exact, and once
 * the video jumps, each further tap jumps again, as on YouTube.
 *
 * [onTap] hears at once about a tap. [onSkip] may follow it, which means that it was the first of two. [onHold] says when a
 * finger begins and ends to rest on the video. What buttons on the video use is left alone.
 */
@Composable
fun Modifier.videoTaps(key: Any?, onTap: () -> Unit, onSkip: (forward: Boolean) -> Unit, onHold: (Boolean) -> Unit): Modifier {
    val tapped by rememberUpdatedState(onTap)
    val skipped by rememberUpdatedState(onSkip)
    val held by rememberUpdatedState(onHold)
    return pointerInput(key) {
        var last = -1L
        var lastSide = 0
        var skipping = false
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val side = sideOf(down.position.x / size.width)
            val soon = last >= 0 && down.uptimeMillis - last < if (skipping) NEXT_TAP_MS else SECOND_TAP_MS
            if (soon && side != 0 && (skipping || side == lastSide)) {
                // Before any button that came up in between can take it.
                down.consume()
                skipping = true
                last = down.uptimeMillis
                skipped(side > 0)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                return@awaitEachGesture
            }
            last = -1
            skipping = false
            // The same touch again, after the buttons have seen it.
            if (awaitPointerEvent(PointerEventPass.Main).changes.any { it.isConsumed }) return@awaitEachGesture
            val slide = MAY_SLIDE.toPx()
            // 1 for a tap, -1 for anything else, and null when the finger rests.
            val end = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var result = 0
                while (result == 0) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    result = if (change == null || event.changes.size > 1 || (change.position - down.position).getDistance() > slide) -1 else if (!change.pressed) {
                        last = change.uptimeMillis
                        1
                    } else 0
                }
                result
            }
            if (end == 1) {
                lastSide = side
                tapped()
            }
            if (end != null) return@awaitEachGesture
            held(true)
            // Also when the video is left while the finger is still down.
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            } finally {
                held(false)
            }
        }
    }
}

/** -1 on the left, 1 on the right, and 0 in the middle, where the button to play is. */
private fun sideOf(part: Float) = if (part < 0.4f) -1 else if (part > 0.6f) 1 else 0

private const val SECOND_TAP_MS = 450L
private const val NEXT_TAP_MS = 800L

/** How far a finger may move and still have tapped. */
val MAY_SLIDE = 28.dp
