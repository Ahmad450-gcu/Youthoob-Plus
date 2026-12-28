package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import youthoob.shared.Glass
import youthoob.shared.GlassEffects
import youthoob.shared.floatingGlass
import youthoob.shared.keptFor
import youthoob.shared.rememberPageBehind

@OptIn(ExperimentalTestApi::class)
class GlassTest {
    /** The color in the middle of a pane over a page of stripes, before and after the page has moved. */
    private fun SkikoComposeUiTest.throughThePane(effects: GlassEffects): Pair<Color, Color> {
        val look = Settings(LayoutChoice.GLASS, glassEffects = effects)
        lateinit var scroll: androidx.compose.foundation.ScrollState
        setContent {
            AppTheme(look) {
                val behind = rememberPageBehind()
                scroll = rememberScrollState()
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().keptFor(behind).verticalScroll(scroll)) {
                        repeat(6) { Box(Modifier.fillMaxWidth().height(400.dp).background(if (it % 2 == 0) Color.Red else Color.Blue)) }
                    }
                    Box(Modifier.offset(50.dp, 150.dp).size(200.dp, 100.dp).floatingGlass(glassOf(look) as Glass, behind, RoundedCornerShape(20.dp)))
                }
            }
        }
        fun middle() = onRoot().captureToImage().toPixelMap()[150, 200]
        val before = middle()
        runOnUiThread { runBlocking { scroll.scrollTo(400) } }
        waitForIdle()
        return before to middle()
    }

    @Test
    fun `real blur shows the page behind a floating pane, also after it has moved`() = runSkikoComposeUiTest(Size(300f, 400f)) {
        val (before, after) = throughThePane(GlassEffects.FULL)
        assertTrue(before.red > before.blue + 0.1f, "$before")
        assertTrue(after.blue > after.red + 0.1f, "$after")
    }

    @Test
    fun `without blur a floating pane hides the page`() = runSkikoComposeUiTest(Size(300f, 400f)) {
        val (before, after) = throughThePane(GlassEffects.LITE)
        assertTrue(abs(before.red - after.red) < 0.12f && abs(before.blue - after.blue) < 0.12f, "$before $after")
    }

    @Test
    fun `the look and its effects are chosen in the settings, and saved`() = runComposeUiTest {
        val state = appState(FakeSource())
        setContent { AppTheme(state.settings.current) { SettingsScreen(state) } }
        onNodeWithText("Glass effects").assertDoesNotExist()
        onNodeWithText("Glass").performScrollTo().performClick()
        assertEquals(LayoutChoice.GLASS, state.settings.current.layout)
        for (effects in listOf(GlassEffects.LITE, GlassEffects.FULL)) {
            onNodeWithText(effects.title).performScrollTo().performClick()
            assertEquals(effects, state.settings.current.glassEffects)
        }
        onNodeWithText("YouTube style").performScrollTo().performClick()
        assertEquals(LayoutChoice.YOUTUBE, state.settings.current.layout)
        onNodeWithText("Glass effects").assertDoesNotExist()

        val file = java.io.File(tempDir(), "settings.properties")
        SettingsStore(file).update { it.copy(layout = LayoutChoice.GLASS, glassEffects = GlassEffects.FULL) }
        assertEquals(Settings(LayoutChoice.GLASS, glassEffects = GlassEffects.FULL), SettingsStore(file).current)
    }
}
