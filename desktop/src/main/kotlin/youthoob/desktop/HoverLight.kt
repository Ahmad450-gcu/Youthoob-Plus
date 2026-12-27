package youthoob.desktop

import javax.swing.Timer
import javax.swing.SwingUtilities
import java.awt.MouseInfo
import java.awt.Point
import java.awt.event.MouseEvent
import java.awt.event.AWTEventListener
import java.awt.Toolkit
import java.awt.EventQueue
import java.awt.Component
import java.awt.AWTEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch

/** On youtube.com, everything that can be clicked gets a tenth lighter under the mouse, and a little more while pressed. */
data class HoverLight(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Light(interactionSource, color)

    private class Light(private val source: InteractionSource, private val color: Color) : Modifier.Node(), DrawModifierNode {
        private var hovered = false
        private var pressed = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect {
                    when (it) {
                        is HoverInteraction.Enter -> hovered = true
                        is HoverInteraction.Exit -> hovered = false
                        is PressInteraction.Press -> pressed = true
                        is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun onDetach() {
            hovered = false
            pressed = false
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (hovered || pressed) drawRect(color, alpha = if (pressed) 0.2f else 0.1f)
        }
    }
}

/**
 * Like Compose's hoverable, but reliable. When the mouse goes from one item straight to its neighbour, Compose sometimes
 * sends the new one only a "move" instead of an "enter", and later no "exit" either. So every move counts as being
 * inside here, and [HoverWatch] checks when the mouse is gone.
 */
fun Modifier.hovers(pointer: MutableInteractionSource) = this then HoverElement(pointer)

private data class HoverElement(private val pointer: MutableInteractionSource) : ModifierNodeElement<HoverNode>() {
    override fun create() = HoverNode(pointer)
    override fun update(node: HoverNode) = node.follow(pointer)
}

internal class HoverNode(private var pointer: MutableInteractionSource) : Modifier.Node(), PointerInputModifierNode {
    private var inside: HoverInteraction.Enter? = null
    private var size = IntSize.Zero

    // Where this item lies in the native component that the mouse events come from, in pixels.
    private var component: Component? = null
    private var corner = Offset.Zero
    private var latest: MouseEvent? = null

    fun follow(new: MutableInteractionSource) {
        if (new === pointer) return
        tell(false)
        pointer = new
    }

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        val change = pointerEvent.changes.firstOrNull() ?: return
        if (pass != PointerEventPass.Main || change.type != PointerType.Mouse) return
        val native = pointerEvent.awtEventOrNull
        // When the page changes, Compose repeats the last position of the mouse, even if the mouse has left since.
        val repeated = component != null && (native == null || native === latest)
        if (native != null) latest = native
        when (pointerEvent.type) {
            PointerEventType.Enter, PointerEventType.Move -> {
                if (repeated && inside == null) return
                if (native != null) component = native.component
                if (native != null) corner = native.pixels() - change.position
                size = bounds
                tell(true)
            }
            PointerEventType.Exit -> tell(false)
        }
    }

    override fun onCancelPointerInput() = tell(false)
    override fun onDetach() = tell(false)

    /** Ends the hovering if the mouse is elsewhere at [event]. */
    fun check(event: MouseEvent) {
        if (event.id == MouseEvent.MOUSE_EXITED || event.component !== component || !holds(event.pixels())) tell(false)
    }

    /** Ends the hovering if the mouse is not at this item any more, wherever it went. [onScreen] is where it is. */
    fun check(onScreen: Point) {
        val native = component ?: return
        val place = Point(onScreen)
        if (native.isShowing) SwingUtilities.convertPointFromScreen(place, native)
        if (!native.isShowing || !holds(place.inPixels(native))) tell(false)
    }

    private fun holds(pixel: Offset): Boolean {
        val place = pixel - corner
        // One pixel of leeway, because positions on the screen are rounded.
        return place.x >= -1 && place.y >= -1 && place.x <= size.width && place.y <= size.height
    }

    private fun Point.inPixels(on: Component) = (on.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0).toFloat().let { Offset(x * it, y * it) }

    private fun MouseEvent.pixels() = (component.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0).toFloat().let { Offset(x * it, y * it) }

    private fun tell(on: Boolean) {
        val before = inside
        if (on == (before != null)) return
        inside = if (on) HoverInteraction.Enter().also(pointer::tryEmit) else null
        if (before != null) pointer.tryEmit(HoverInteraction.Exit(before))
        if (on) HoverWatch.add(this) else HoverWatch.lit -= this
    }
}

/** Looks at every mouse event of the app, after Compose has handled it, for items that the mouse has left. */
internal object HoverWatch {
    val lit = mutableSetOf<HoverNode>()

    /** Where the mouse is on the screen. Tests that only pretend to have a mouse change this. */
    var pointer: () -> Point? = { MouseInfo.getPointerInfo()?.location }

    /** The video belongs to another program. Once the mouse is over it, no more events come, so this looks for itself. */
    private val timer: Timer = Timer(100) {
        val place = if (lit.isEmpty()) null else pointer()
        if (place != null) lit.toList().forEach { it.check(place) }
        if (lit.isEmpty()) stop()
    }

    private fun stop() { timer.stop() }

    fun add(node: HoverNode) {
        lit += node
        if (!timer.isRunning) timer.start()
    }

    init {
        val listener = AWTEventListener { event ->
            if (event is MouseEvent && event.id in Leaving && lit.isNotEmpty()) EventQueue.invokeLater { lit.toList().forEach { it.check(event) } }
        }
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK)
    }
}

private val Leaving = setOf(MouseEvent.MOUSE_MOVED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_EXITED)

/** Clickable, and lit while the mouse is on it, also when the mouse comes straight from a neighbour. For rows and lists. */
@Composable
fun Modifier.clickableRow(
    onClickLabel: String? = null, role: Role? = null, pointer: MutableInteractionSource = remember { MutableInteractionSource() }, onClick: () -> Unit,
) = hovers(pointer).clickable(pointer, LocalIndication.current, onClickLabel = onClickLabel, role = role, onClick = onClick)

/** The menu line of Material with [hovers]. */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null, enabled: Boolean = true,
) {
    val pointer = remember { MutableInteractionSource() }
    androidx.compose.material3.DropdownMenuItem(text, onClick, modifier.hovers(pointer), leadingIcon, trailingIcon, enabled, interactionSource = pointer)
}
