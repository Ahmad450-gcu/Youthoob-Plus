package youthoob.desktop

import java.awt.AWTEvent
import java.awt.Color
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.WindowEvent
import javax.swing.JWindow

/**
 * Menus are see-through windows of their own, so that they can lie above the video. Windows lets the mouse through
 * wherever such a window is fully see-through, and does not notice that Compose has drawn a menu there. The mouse would
 * reach the page below instead. The faintest possible background, which nobody can see, makes the menu catch it.
 */
object PopupMouse {
    val Catching = Color(0, 0, 0, 1)

    private val listener = AWTEventListener { event -> if (event.id == WindowEvent.WINDOW_OPENED) (event.source as? JWindow)?.let(::catchMouse) }

    fun install() = Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.WINDOW_EVENT_MASK)

    internal fun catchMouse(popup: JWindow) {
        if (popup.background?.alpha == 0) popup.background = Catching
    }
}
