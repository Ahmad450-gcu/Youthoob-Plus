package youthoob.desktop

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assumptions.assumeFalse
import kotlinx.coroutines.delay
import kotlin.concurrent.thread
import javax.swing.SwingUtilities
import java.util.Collections
import java.awt.event.MouseEvent
import java.awt.EventQueue
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.Window
import androidx.compose.ui.unit.DpSize
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import kotlin.test.assertNotEquals
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import java.awt.GraphicsEnvironment
import youthoob.core.Feed
import youthoob.core.SearchKind
import youthoob.core.VideoSummary
import javax.swing.JWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MenusTest {
    @Test
    fun `a see-through menu catches the mouse, and other windows stay as they are`() {
        if (GraphicsEnvironment.isHeadless()) return
        val menu = JWindow().apply { background = java.awt.Color(0, 0, 0, 0) }
        PopupMouse.catchMouse(menu)
        assertEquals(1, menu.background.alpha)
        val solid = JWindow().apply { background = java.awt.Color.RED }
        PopupMouse.catchMouse(solid)
        assertEquals(java.awt.Color.RED, solid.background)
        menu.dispose()
        solid.dispose()
    }

    @Test
    fun `the three lines in the open menu close it`() = runComposeUiTest {
        var closed by mutableStateOf(0)
        val state = appState(FakeSource())
        val player = PlayerController("unused", tempDir(), 50, onToggleFullscreen = {}, onError = { _, _ -> })
        setContent { AppTheme(Settings()) { if (closed == 0) MenuDrawer(state, player) { closed++ } } }
        waitForIdle()
        assertEquals(0, closed)
        onAllNodesWithContentDescription("Menu").onFirst().performClick()
        waitUntil { closed == 1 }
        waitForIdle()
        // Otherwise the video would stay with the page, and Escape would do nothing.
        assertTrue(!player.menuOver && state.closeMenu == null)
    }

    @Test
    fun `the list of the bell can be closed with its own button`() = runComposeUiTest {
        val state = appState(FakeSource())
        setContent { AppTheme(Settings()) { NotificationBell(state) } }
        onNodeWithContentDescription("Notifications").performClick()
        onNodeWithContentDescription("Close notifications").performClick()
        waitUntil { onAllNodesWithContentDescription("Close notifications").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `a video lights up in the main color of its picture`() {
        val red = 0xFFC01020.toInt()
        val orange = 0xFFC04010.toInt()
        val blue = 0xFF1030C0.toInt()
        val grey = 0xFF808080.toInt()
        assertEquals(355f, PictureColor.hueOf(List(60) { red } + List(200) { grey })!!, 3f)
        // Two colors that are close to each other count more than a single one.
        assertTrue(PictureColor.hueOf(List(40) { red } + List(40) { orange } + List(60) { blue })!!.let { it > 340 || it < 30 })
        assertEquals(null, PictureColor.hueOf(List(100) { grey }))
        assertEquals(PictureColor.Tint(null), PictureColor().find())
    }

    @Test
    fun `the light and the text have the strengths of youtube`() {
        // Measured on youtube.com: a blue card, on a background of 15, 15, 15.
        val card = PictureColor.Tint(219f).card(onLight = false).compositeOver(Color(15, 15, 15))
        assertEquals(20f, card.red * 255, 6f)
        assertEquals(30f, card.green * 255, 6f)
        assertEquals(48f, card.blue * 255, 6f)
        val color = PictureColor()
        assertEquals(Color.Gray, color.text(Color.Gray, onLight = false))
    }

    @Test
    fun `Shorts that arrive after the videos still join the row`() = runComposeUiTest {
        val state = appState(FakeSource())
        val list = Screen.FeedPage(Feed.HOME).apply {
            videos += FakeSource().search("x", SearchKind.ALL).videos
            started = true
        }
        val shelf = mutableStateListOf<VideoSummary>()
        setContent { AppTheme(Settings()) { VideoGrid(list, state, asRows = false, shelf = shelf) } }
        waitForIdle()
        onAllNodesWithText("Title s1").assertCountEquals(0)
        runOnUiThread { shelf += FakeSource().shorts().videos }
        waitUntil { onAllNodesWithText("Title s1").fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun `a line of a menu lights up under the mouse`() = runComposeUiTest {
        // An open menu keeps the mouse from everything else, so it opens last.
        var open by mutableStateOf(false)
        setContent {
            AppTheme(Settings()) {
                Column {
                    MenuEntry("Plain", {}, Modifier.width(300.dp), icon = {})
                    IconButton({}, Modifier.size(40.dp)) { Text("Button", Modifier.padding(start = 12.dp), maxLines = 1) }
                    DropdownMenu(open, {}) { MenuEntry("In a menu", {}, Modifier.width(300.dp), icon = {}) }
                }
            }
        }
        for (name in listOf("Plain", "Button", "In a menu")) {
            open = name == "In a menu"
            waitForIdle()
            // The left end of the line, where nothing is written.
            fun color() = onNode(hasText(name) and hasClickAction()).captureToImage().toPixelMap()[6, 20]
            val before = color()
            onNode(hasText(name) and hasClickAction()).performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(500)
            assertNotEquals(before, color(), name)
        }
    }

    @Test
    fun `the next line of a real menu lights up when the mouse comes straight from its neighbour`() {
        assumeFalse(GraphicsEnvironment.isHeadless())
        val before = System.setProperty("compose.layers.type", "WINDOW")
        val realPointer = HoverWatch.pointer
        HoverWatch.pointer = { null }
        val lit = Collections.synchronizedSet(mutableSetOf<Int>())
        val seen = mutableListOf<Set<Int>>()
        val mouse = thread(isDaemon = true) {
            fun menu() = java.awt.Window.getWindows().firstOrNull { it is JWindow && it.isShowing && it.width in 200..400 }
            while (menu() == null) Thread.sleep(50)
            Thread.sleep(800)
            for (y in listOf(30, 70, 110, 70, 30, 110, 30)) {
                EventQueue.invokeAndWait {
                    val menu = menu()!!
                    val target = SwingUtilities.getDeepestComponentAt(menu, 100, y)
                    val point = SwingUtilities.convertPoint(menu, 100, y, target)
                    target.dispatchEvent(MouseEvent(target, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, point.x, point.y, 0, false))
                }
                Thread.sleep(200)
                seen += lit.toSet()
            }
        }
        try {
            application(exitProcessOnExit = false) {
                Window(::exitApplication, rememberWindowState(position = WindowPosition(3000.dp, 20.dp), size = DpSize(500.dp, 400.dp)), focusable = false) {
                    var open by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        open = true
                        while (mouse.isAlive) delay(50)
                        exitApplication()
                    }
                    AppTheme(Settings()) {
                        Box(Modifier.size(50.dp)) {
                            DropdownMenu(open, {}, Modifier.width(300.dp)) {
                                for (row in 1..3) {
                                    val pointer = remember { MutableInteractionSource() }
                                    LaunchedEffect(pointer) {
                                        pointer.interactions.collect { if (it is HoverInteraction.Enter) lit += row else lit -= row }
                                    }
                                    Box(Modifier.fillMaxWidth().height(40.dp).clickableRow(pointer = pointer) {})
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            HoverWatch.pointer = realPointer
            if (before == null) System.clearProperty("compose.layers.type") else System.setProperty("compose.layers.type", before)
        }
        assertEquals(listOf(setOf(1), setOf(2), setOf(3), setOf(2), setOf(1), setOf(3), setOf(1)), seen)
    }
}
