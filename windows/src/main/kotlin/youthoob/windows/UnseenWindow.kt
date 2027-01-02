package youthoob.windows

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser

/** Keeps a window out of the taskbar and never lets it take the keyboard. To be called before it is shown. */
fun keepUnseen(windowId: Long) {
    val window = HWND(Pointer(windowId))
    val style = User32.INSTANCE.GetWindowLong(window, WinUser.GWL_EXSTYLE)
    User32.INSTANCE.SetWindowLong(window, WinUser.GWL_EXSTYLE, style or TOOL or NEVER_ACTIVE)
}

private const val TOOL = 0x80
private const val NEVER_ACTIVE = 0x08000000
