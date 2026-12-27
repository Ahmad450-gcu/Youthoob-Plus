package youthoob.windows

import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HBITMAP
import com.sun.jna.platform.win32.WinDef.HDC
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinGDI
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.platform.win32.WinNT.HANDLE
import com.sun.jna.ptr.PointerByReference

/**
 * Four bytes for each pixel: blue, green, red, and one without meaning. When the window sticks out above the one it is
 * in, Windows starts at that edge: the first row of the picture is row [skipped] of the window.
 */
class WindowPicture(val width: Int, val height: Int, val skipped: Int, val pixels: ByteArray)

/**
 * Takes pictures of a window, also when it draws with the graphics card or lies hidden behind another one. About 30 per
 * second for a playing video. For one thread at a time.
 */
class WindowCamera {
    private var width = 0
    private var height = 0
    private var target: HDC? = null
    private var bitmap: HBITMAP? = null
    private var before: HANDLE? = null
    private var pixels: Pointer? = null

    /** Null when Windows refuses. */
    fun take(handle: Long): WindowPicture? {
        val window = HWND(Pointer(handle))
        val size = RECT()
        if (!User32.INSTANCE.GetClientRect(window, size) || size.right < 16 || size.bottom < 16) return null
        if (size.right != width || size.bottom != height) prepare(size.right, size.bottom)
        val target = target ?: return null
        val own = RECT()
        val whole = RECT()
        User32.INSTANCE.GetWindowRect(window, own)
        User32.INSTANCE.GetWindowRect(User32.INSTANCE.GetAncestor(window, WinUser.GA_ROOT), whole)
        // 3: only the inside of the window, with what the graphics card drew.
        if (PrintWindow.invokeInt(arrayOf(window, target, 3)) == 0) return null
        return pixels?.let { WindowPicture(width, height, (whole.top - own.top).coerceIn(0, height), it.getByteArray(0, width * height * 4)) }
    }

    private fun prepare(newWidth: Int, newHeight: Int) {
        close()
        val info = WinGDI.BITMAPINFO()
        info.bmiHeader.biWidth = newWidth
        info.bmiHeader.biHeight = -newHeight
        info.bmiHeader.biPlanes = 1
        info.bmiHeader.biBitCount = 32
        val context = GDI32.INSTANCE.CreateCompatibleDC(null) ?: return
        val memory = PointerByReference()
        val image = GDI32.INSTANCE.CreateDIBSection(context, info, WinGDI.DIB_RGB_COLORS, memory, null, 0)
        if (image == null) {
            GDI32.INSTANCE.DeleteDC(context)
            return
        }
        before = GDI32.INSTANCE.SelectObject(context, image)
        target = context
        bitmap = image
        pixels = memory.value
        width = newWidth
        height = newHeight
    }

    fun close() {
        target?.let {
            GDI32.INSTANCE.SelectObject(it, before)
            GDI32.INSTANCE.DeleteObject(bitmap)
            GDI32.INSTANCE.DeleteDC(it)
        }
        target = null
        bitmap = null
        pixels = null
        width = 0
        height = 0
    }

    private companion object {
        val PrintWindow: Function = Function.getFunction("user32", "PrintWindow")
    }
}
