package youthoob.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** A look to choose, as a small picture with its name. [skin] draws it, or it is flat on [background]. */
@Composable
fun LookTile(name: String, chosen: Boolean, background: Color, ink: Color, accent: Color, skin: Skin?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).selectable(chosen, role = Role.RadioButton, onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val colors = MaterialTheme.colorScheme
        Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(shape).border(if (chosen) 2.dp else 1.dp, if (chosen) colors.primary else colors.outlineVariant, shape)) {
            if (skin != null) with(skin) { drawBackdrop(size.toIntSize()) } else drawRect(background)
            val (w, h) = size
            val pane = if (skin == null) ink.copy(alpha = 0.15f) else if (skin.kind == Skin.Kind.AURORA) skin.accent.copy(alpha = 0.45f) else if (skin.kind == Skin.Kind.PAPER) skin.panel else skin.button
            drawRoundRect(pane, Offset(w * 0.12f, h * 0.14f), Size(w * 0.76f, h * 0.4f), CornerRadius(w * if (skin?.floats == true) 0.06f else 0.03f))
            fun line(y: Float, width: Float, color: Color) = drawRoundRect(color, Offset(w * 0.12f, h * y), Size(w * width, h * 0.07f), CornerRadius(h * 0.035f))
            line(0.65f, 0.45f, skin?.accent ?: accent)
            line(0.79f, 0.6f, ink.copy(alpha = 0.35f))
        }
        Text(name, Modifier.padding(top = 6.dp, bottom = 2.dp), textAlign = TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}
