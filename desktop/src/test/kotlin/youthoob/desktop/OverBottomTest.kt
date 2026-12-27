package youthoob.desktop

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class OverBottomTest {
    private var scrolling = false
    private val last = arrayOfNulls<IntOffset>(1)

    private fun place(top: Int) =
        OverBottom(scrolling, last).calculatePosition(IntRect(20, top, 1320, top + 730), IntSize(1920, 1040), LayoutDirection.Ltr, IntSize(1300, 370))

    @Test
    fun `the controls end where the video ends`() = assertEquals(IntOffset(20, 460), place(100))

    @Test
    fun `the controls keep still while the page scrolls, and catch up afterwards`() {
        place(100)
        scrolling = true
        assertEquals(IntOffset(20, 460), place(-50))
        scrolling = false
        assertEquals(IntOffset(20, 310), place(-50))
    }
}
