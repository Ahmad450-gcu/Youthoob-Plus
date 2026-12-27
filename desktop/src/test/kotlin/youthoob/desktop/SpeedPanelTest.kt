package youthoob.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SpeedPanelTest {
    private val settings = SettingsStore(File(tempDir(), "s.properties")).current

    @Test
    fun `every speed can be reached by scrolling, and the panel stays open`() = runComposeUiTest {
        var speed by mutableStateOf(1.0)
        setContent { AppTheme(settings) { SpeedPanel(speed, { speed = it }) } }
        onNodeWithText("Normal").assertIsDisplayed()
        onNodeWithText("4x").assertIsNotDisplayed()
        onNodeWithText("Normal").performMouseInput { moveTo(center); repeat(8) { scroll(1f, ScrollWheel.Vertical) } }
        waitForIdle()
        onNodeWithText("4x").assertIsDisplayed()
        onNodeWithText("4x").performClick()
        waitForIdle()
        assertEquals(4.0, speed)
        onNodeWithContentDescription("Speed now").assertTextEquals("4x")
        onNodeWithContentDescription("Slower").performClick()
        waitForIdle()
        assertEquals(3.95, speed)
    }

    @Test
    fun `the slider reaches both ends and has the normal speed in the middle`() = runComposeUiTest {
        var speed by mutableStateOf(1.5)
        val picked = mutableListOf<Double>()
        setContent { AppTheme(settings) { SpeedPanel(speed, { speed = it; picked += it }) } }
        // The slider reports a place that moves with its value, so this aims between the two buttons beside it.
        val slower = onNodeWithContentDescription("Slower").fetchSemanticsNode().boundsInRoot
        val faster = onNodeWithContentDescription("Faster").fetchSemanticsNode().boundsInRoot
        val gap = 12 * density.density
        fun at(part: Float) = Offset(slower.right + gap + (faster.left - slower.right - gap * 2) * part, slower.center.y)
        for ((part, expected) in listOf(0.5f to 1.0, 0.99f to 4.0, 0.01f to 0.25, 0.51f to 1.0)) {
            onRoot().performMouseInput { click(at(part)) }
            waitForIdle()
            assertEquals(expected, speed)
        }
        assertEquals(4, picked.size)
        // Dragging past the end counts as the end, and one drag is one change.
        onRoot().performMouseInput {
            moveTo(at(0.6f))
            press()
            for (step in 5 downTo 1) moveTo(at(step / 10f))
            for (step in 1..12) moveTo(at(step / 10f))
            release()
        }
        waitForIdle()
        assertEquals(4.0, speed)
        assertEquals(5, picked.size)
        for (option in Speeds) assertEquals(option, tidySpeed(speedAt(sliderPlace(option, 4.0), 4.0)), if (option == 1.1) 0.001 else 0.0)
    }

    @Test
    fun `YouTube's own player offers no more than it can do`() = runComposeUiTest {
        setContent { AppTheme(settings) { SpeedPanel(2.0, {}, fastest = 2.0) } }
        onNodeWithText("2.5x").assertDoesNotExist()
        assertEquals(2.0, tidySpeed(2.05, 2.0))
    }
}
