package youthoob.desktop

import youthoob.shared.MARK_SHAPE
import youthoob.shared.drawAppMark
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.window.FrameWindowScope
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference

/** Makes the title bar and the area behind the content match the theme. */
@Composable
fun FrameWindowScope.MatchWindowTo(background: Color) {
    LaunchedEffect(background) {
        window.contentPane.background = java.awt.Color(background.toArgb())
        // Older versions of Windows do not support this, and keep their normal title bar.
        runCatching {
            val dark = IntByReference(if (background.luminance() < 0.5f) 1 else 0)
            Function.getFunction("dwmapi", "DwmSetWindowAttribute")
                .invokeInt(arrayOf(Pointer(Native.getWindowID(window)), DARK_TITLE_BAR, dark, Int.SIZE_BYTES))
        }
    }
}

private const val DARK_TITLE_BAR = 20

/** The mark on white, for the taskbar and the title bar. */
class AppIcon(private val accent: Color) : Painter() {
    override val intrinsicSize = Size(256f, 256f)

    override fun DrawScope.onDraw() {
        val unit = size.width
        drawRoundRect(Color.White, cornerRadius = CornerRadius(unit * 0.22f))
        drawAppMark(accent, Offset(unit * 0.1f, unit * (1 - 0.8f * MARK_SHAPE) / 2), unit * 0.8f)
    }
}
