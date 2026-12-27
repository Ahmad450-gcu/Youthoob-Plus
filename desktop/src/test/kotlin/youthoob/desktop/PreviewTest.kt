package youthoob.desktop

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PreviewTest {
    @Test
    fun `the buttons and the line of a preview do not open the video`() = runComposeUiTest {
        var sounds = 0
        var captions = 0
        var opened = 0
        val jumps = mutableListOf<Double>()
        setContent {
            AppTheme(Settings()) {
                PreviewControls(
                    Playback(position = 20.0, duration = 200.0), null, sound = false, captions = false, Modifier.size(400.dp, 225.dp).testTag("preview"),
                    { sounds++ }, { captions++ }, { jumps += it }, {}, { opened++ },
                )
            }
        }
        onNodeWithContentDescription("Turn the sound on", useUnmergedTree = true).performMouseInput { click() }
        onNodeWithContentDescription("Turn subtitles on", useUnmergedTree = true).performMouseInput { click() }
        val line = onNodeWithContentDescription("Preview timeline", useUnmergedTree = true)
        line.performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithText("1:40", useUnmergedTree = true).assertExists()
        line.performMouseInput { click() }
        waitForIdle()
        assertEquals(listOf(1, 1, 0), listOf(sounds, captions, opened))
        assertEquals(100.0, jumps.single(), 1.0)
        onNodeWithTag("preview").performMouseInput { click(Offset(100f, 60f)) }
        waitForIdle()
        assertEquals(1, opened)
    }
}
