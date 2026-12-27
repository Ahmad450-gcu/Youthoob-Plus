package youthoob.windows

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.CallbackReference

/**
 * Keeps the title bar as it is while one of the app's own menus is open. A menu is a window of its own, so Windows took
 * the main window for inactive and gave its title bar another color, for as long as the menu was open. It still changes
 * when the user goes to another app.
 */
class SteadyTitleBar(windowId: Long) {
    private val user32 = User32.INSTANCE
    private val window = HWND(Pointer(windowId))
    private var original: Pointer? = null

    // Windows keeps only its address, so this must live as long as the window.
    private val listener = object : WinUser.WindowProc {
        override fun callback(target: HWND, message: Int, first: WPARAM, second: LPARAM): LRESULT {
            when (message) {
                WM_NCACTIVATE -> if (first.toInt() == 0) return user32.DefWindowProc(target, message, WPARAM(1), second)
                WM_ACTIVATEAPP -> user32.DefWindowProc(target, WM_NCACTIVATE, WPARAM(if (first.toInt() == 0) 0 else 1), LPARAM(0))
            }
            return user32.CallWindowProc(original, target, message, first, second)
        }
    }

    fun install() {
        if (original != null) return
        original = user32.GetWindowLongPtr(window, WinUser.GWL_WNDPROC).toPointer()
        user32.SetWindowLongPtr(window, WinUser.GWL_WNDPROC, CallbackReference.getFunctionPointer(listener))
    }

    private companion object {
        const val WM_NCACTIVATE = 0x86
        const val WM_ACTIVATEAPP = 0x1C
    }
}
