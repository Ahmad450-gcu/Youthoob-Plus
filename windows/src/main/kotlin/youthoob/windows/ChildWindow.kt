package youthoob.windows

import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT

/** A window inside another one, which can visit a third one and come back. Sizes are in pixels. */
class ChildWindow(handle: Long) {
    data class Place(val x: Int, val y: Int)

    private val user32 = User32.INSTANCE
    private val window = HWND(Pointer(handle))
    private var home: HWND? = null

    /** How far Windows moves the window when it returns.. */
    private var shift = Place(0, 0)

    /** From the top left of the parent's inside. */
    val place: Place
        get() {
            val corner = RECT()
            user32.GetWindowRect(window, corner)
            val point = POINT(corner.left, corner.top)
            Function.getFunction("user32", "ScreenToClient").invokeInt(arrayOf(user32.GetParent(window), point))
            return Place(point.x, point.y)
        }

    fun visit(other: Long) {
        home = user32.GetParent(window)
        user32.SetParent(window, HWND(Pointer(other)))
    }

    /** Returns to exactly this place, in front of everything else there. */
    fun returnTo(target: Place) {
        val home = home ?: return
        this.home = null
        moveTo(Place(target.x - shift.x, target.y - shift.y))
        user32.SetParent(window, home)
        val actual = place
        if (actual == target) return
        shift = Place(shift.x + actual.x - target.x, shift.y + actual.y - target.y)
        moveTo(target)
    }

    // 0x15: keeps the size and the order, and does not take the keyboard.
    private fun moveTo(to: Place) = user32.SetWindowPos(window, null, to.x, to.y, 0, 0, 0x15)
}
