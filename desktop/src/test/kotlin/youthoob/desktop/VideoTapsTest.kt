package youthoob.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import youthoob.shared.videoTaps

@OptIn(ExperimentalTestApi::class)
class VideoTapsTest {
    /** What a video hears of [touches]. A button is in its middle, and around it is the page, which can be dragged. */
    private fun heard(touches: TouchInjectionScope.() -> Unit): List<String> {
        val heard = mutableListOf<String>()
        runSkikoComposeUiTest(Size(400f, 200f)) {
            setContent {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectVerticalDragGestures { change, _ -> change.consume() } }) {
                    Box(Modifier.fillMaxSize().videoTaps(Unit, { heard += "tap" }, { heard += if (it) "forward" else "back" }, { heard += if (it) "hold" else "release" })) {
                        Box(Modifier.align(Alignment.Center).size(40.dp).clickable { heard += "button" })
                    }
                }
            }
            onRoot().performTouchInput(touches)
            waitForIdle()
        }
        return heard
    }

    private fun TouchInjectionScope.tap(x: Float, slide: Float = 0f) {
        down(Offset(x, 100f))
        if (slide != 0f) moveBy(Offset(0f, slide), delayMillis = 40)
        advanceEventTime(40)
        up()
    }

    @Test
    fun `two taps jump, also slow ones with a finger that slides`() {
        assertEquals(listOf("tap", "forward"), heard { tap(350f); advanceEventTime(120); tap(350f) })
        assertEquals(listOf("tap", "back"), heard { tap(50f, slide = 22f); advanceEventTime(390); tap(60f, slide = -22f) })
    }

    @Test
    fun `every further tap jumps again`() =
        assertEquals(listOf("tap", "forward", "forward", "forward"), heard { tap(350f); repeat(3) { advanceEventTime(if (it == 0) 200 else 600); tap(340f) } })

    @Test
    fun `taps that are far apart only show and hide the buttons`() {
        assertEquals(listOf("tap", "tap"), heard { tap(350f); advanceEventTime(700); tap(350f) })
        assertEquals(listOf("tap", "tap"), heard { tap(50f); advanceEventTime(200); tap(350f) })
    }

    @Test
    fun `buttons, drags and a resting finger keep their meaning`() {
        assertEquals(listOf("button"), heard { tap(200f) })
        assertEquals(emptyList(), heard { tap(350f, slide = 80f) })
        assertEquals(listOf("hold", "release"), heard { down(Offset(350f, 100f)); advanceEventTime(1500); move(); up() })
    }
}
