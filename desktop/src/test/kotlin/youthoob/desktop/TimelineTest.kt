package youthoob.desktop

import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.event.MouseEvent
import java.util.Collections
import javax.swing.JWindow
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import org.junit.jupiter.api.Assumptions.assumeFalse

class TimelineTest {
    /** The controls are a window of their own above the video, so this moves a mouse over a real one. */
    @Test
    fun `the preview goes away as soon as the mouse leaves the line`() {
        assumeFalse(GraphicsEnvironment.isHeadless())
        val before = System.setProperty("compose.layers.type", "WINDOW")
        var shown = false
        val realPointer = HoverWatch.pointer
        HoverWatch.pointer = { null }
        val seen = Collections.synchronizedList(mutableListOf<Boolean>())
        val mouse = thread(isDaemon = true) {
            fun controls() = java.awt.Window.getWindows().firstOrNull { it is JWindow && it.isShowing && it.width in 380..450 }
            while (controls() == null) Thread.sleep(50)
            Thread.sleep(800)
            fun send(type: Int, x: Int, y: Int) {
                // A real mouse sends many events while it moves.
                for (step in if (type == MouseEvent.MOUSE_MOVED) 0..3 else 0..0) EventQueue.invokeAndWait {
                    val window = controls()!!
                    val target = SwingUtilities.getDeepestComponentAt(window, 100, 100)
                    val point = SwingUtilities.convertPoint(window, x + step, y, target)
                    target.dispatchEvent(MouseEvent(target, type, System.currentTimeMillis(), 0, point.x, point.y, 0, false))
                }
                Thread.sleep(250)
                seen += shown
            }
            val line = PreviewRoom.value.toInt() + 8
            send(MouseEvent.MOUSE_MOVED, 200, line)
            // Straight down to a button, back, up to the video, back, and out of the window.
            send(MouseEvent.MOUSE_MOVED, 60, line + 40)
            send(MouseEvent.MOUSE_MOVED, 120, line)
            send(MouseEvent.MOUSE_MOVED, 200, 30)
            send(MouseEvent.MOUSE_MOVED, 250, line)
            send(MouseEvent.MOUSE_EXITED, 250, -20)
            // Over the video, which belongs to another program: the mouse is gone, but no event says so.
            send(MouseEvent.MOUSE_MOVED, 200, line)
            HoverWatch.pointer = { controls()!!.locationOnScreen.apply { translate(200, line) } }
            Thread.sleep(250)
            seen += shown
            HoverWatch.pointer = { controls()!!.locationOnScreen.apply { translate(200, -50) } }
            Thread.sleep(250)
            seen += shown
        }
        try {
            application(exitProcessOnExit = false) {
                Window(::exitApplication, rememberWindowState(position = WindowPosition(3000.dp, 20.dp), size = DpSize(600.dp, 400.dp)), focusable = false) {
                    LaunchedEffect(Unit) {
                        while (mouse.isAlive) delay(50)
                        exitApplication()
                    }
                    val pointer = remember { MutableInteractionSource() }
                    LaunchedEffect(pointer) { pointer.interactions.collect { shown = it is HoverInteraction.Enter } }
                    AppTheme(Settings()) {
                        Popup {
                            Column(Modifier.width(400.dp)) {
                                Timeline(0.0, 100.0, 0.0, emptyList(), emptyList(), null, {}, {}, pointer = pointer)
                                Row { repeat(4) { IconButton({}, Modifier.size(48.dp)) { Text("$it") } } }
                            }
                        }
                    }
                }
            }
        } finally {
            HoverWatch.pointer = realPointer
            if (before == null) System.clearProperty("compose.layers.type") else System.setProperty("compose.layers.type", before)
        }
        assertEquals(listOf(true, false, true, false, true, false, true, true, false), seen.toList())
    }
}
