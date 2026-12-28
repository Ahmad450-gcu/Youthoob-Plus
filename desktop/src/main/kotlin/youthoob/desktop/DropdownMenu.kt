package youthoob.desktop

import youthoob.shared.LocalGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * Like the menu of Material, but it only fades in. That one also grows, and because every menu is a window of its own, Windows
 * had to change the size of that window for each step, which stuttered.
 */
@Composable
fun DropdownMenu(
    expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, offset: DpOffset = DpOffset.Zero,
    shape: Shape = MenuDefaults.shape, content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val shift = with(LocalDensity.current) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) }
    Popup(remember(shift) { BesideAnchor(shift) }, onDismissRequest, properties = PopupProperties(focusable = true)) {
        val visible = remember { Animatable(0f) }
        LaunchedEffect(Unit) { visible.animateTo(1f, tween(90)) }
        val focus = LocalFocusManager.current
        Surface(
            Modifier.graphicsLayer {
                alpha = visible.value
                // Otherwise the shadow is cut off until the menu is fully there.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.onKeyEvent {
                val way = when (it.key) {
                    Key.DirectionDown -> FocusDirection.Next
                    Key.DirectionUp -> FocusDirection.Previous
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) focus.moveFocus(way)
                true
            },
            shape = shape, color = MenuDefaults.containerColor, shadowElevation = 3.dp, border = LocalGlass.current?.menuEdge,
        ) {
            Column(modifier.padding(vertical = 8.dp).width(IntrinsicSize.Max).verticalScroll(rememberScrollState()), content = content)
        }
    }
}

/** Below the button if there is room, else above it, and never outside the window. */
internal class BesideAnchor(private val shift: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val farX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val farY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val x = listOf(anchorBounds.left + shift.x, anchorBounds.right - shift.x - popupContentSize.width).firstOrNull { it in 0..farX } ?: farX
        val y = listOf(anchorBounds.bottom + shift.y, anchorBounds.top - shift.y - popupContentSize.height).firstOrNull { it in 0..farY } ?: farY
        return IntOffset(x, y)
    }
}
