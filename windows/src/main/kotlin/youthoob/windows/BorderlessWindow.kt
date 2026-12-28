package youthoob.windows

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser

/** Fills the screen by removing the window's frame, then puts everything back, including a maximized window. */
class BorderlessWindow(windowId: Long) {
    private val user32 = User32.INSTANCE
    private val window = HWND(Pointer(windowId))
    private val before = WinUser.WINDOWPLACEMENT()
    private var styleBefore = 0
    private var active = false

    fun enter() {
        if (active) return
        val monitor = WinUser.MONITORINFO()
        user32.GetMonitorInfo(user32.MonitorFromWindow(window, WinUser.MONITOR_DEFAULTTONEAREST), monitor)
        if (!user32.GetWindowPlacement(window, before).booleanValue()) return
        styleBefore = user32.GetWindowLong(window, WinUser.GWL_STYLE)
        active = true
        user32.SetWindowLong(window, WinUser.GWL_STYLE, styleBefore and (FRAME or WinUser.WS_MAXIMIZE).inv())
        val screen = monitor.rcMonitor
        user32.SetWindowPos(
            window, null, screen.left, screen.top, screen.right - screen.left, screen.bottom - screen.top,
            WinUser.SWP_NOZORDER or WinUser.SWP_FRAMECHANGED,
        )
    }

    fun leave() {
        if (!active) return
        active = false
        // It must not count as maximized until Windows has maximized it again. Otherwise Java misses the new size, and
        // the video sits over the top bar.
        user32.SetWindowLong(window, WinUser.GWL_STYLE, styleBefore and WinUser.WS_MAXIMIZE.inv())
        user32.SetWindowPlacement(window, before)
        user32.SetWindowPos(
            window, null, 0, 0, 0, 0,
            WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE or WinUser.SWP_NOZORDER or WinUser.SWP_FRAMECHANGED,
        )
    }

    private companion object {
        const val FRAME = WinUser.WS_CAPTION or WinUser.WS_THICKFRAME
    }
}
