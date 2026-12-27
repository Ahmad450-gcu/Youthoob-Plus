package youthoob.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import youthoob.core.formatDuration

/** The equalizer for a phone: ready-made sounds, and a slider for each band under Custom. */
@Composable
fun EqualizerPanel(
    bands: List<Int>,
    onChange: (List<Int>) -> Unit,
    /** Name, whether it is chosen, and what a touch does. */
    chip: @Composable (String, Boolean, () -> Unit) -> Unit = { name, chosen, choose -> FilterChip(chosen, choose, { Text(name) }) },
) = Column {
    val preset = SoundPreset.entries.firstOrNull { it.bands == bands }
    var custom by remember { mutableStateOf(preset == null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        for (each in SoundPreset.entries) {
            chip(each.label, preset == each && !custom) {
                custom = false
                onChange(each.bands)
            }
            // Near the start, where it can be seen without scrolling.
            if (each == SoundPreset.FLAT) chip("Custom", custom) { custom = true }
        }
    }
    if (custom) Bands.forEachIndexed { index, hertz ->
        // Heard and saved when the finger lets go, so that one drag is one change.
        var dragged by remember(bands) { mutableStateOf<Float?>(null) }
        val gain = dragged ?: bands[index].toFloat()
        val name = bandName(hertz)
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.width(60.dp), muted, style = MaterialTheme.typography.bodySmall)
            Slider(
                gain, { dragged = it }, Modifier.weight(1f).semantics { contentDescription = name },
                onValueChangeFinished = { dragged?.let { value -> onChange(bands.toMutableList().also { it[index] = value.roundToInt() }) } },
                valueRange = -BAND_LIMIT.toFloat()..BAND_LIMIT.toFloat(),
            )
            Text(decibels(gain.roundToInt()), Modifier.width(52.dp), muted, textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun decibels(gain: Int) = (if (gain > 0) "+" else "") + "$gain dB"

/** Under the video of a phone while a part of it is chosen. [progress] is how much of the clip is saved, or null. */
@Composable
fun ClipPanel(
    section: Section, duration: Double, now: () -> Double, progress: Float?,
    /** The sharpness and the pictures a second of the video, and how many of them were chosen. */
    quality: Int, fps: Int, chosen: Int, onChoose: (Int) -> Unit,
    onChange: (Section) -> Unit, onSave: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier,
) = Surface(modifier.fillMaxWidth(), RoundedCornerShape(12.dp), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface) { Column(Modifier.padding(start = 12.dp, end = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Save a clip", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            IconButton(onClose) { Icon(Icons.Default.Close, "Close clip", Modifier.size(20.dp)) }
        }
        MomentPicker("Start", section.from, { onChange(section.startingAt(it, duration)) }, button = 44.dp, label = 36.dp, now = now)
        MomentPicker("End", section.to, { onChange(section.endingAt(it, duration)) }, button = 44.dp, label = 36.dp, now = now)
        val seconds = section.to - section.from
        fun size(speed: Int) = "about ${(clipSize(quality, speed, seconds) / 1_000_000.0).let { if (it < 9.95) "%.1f".format(it) else it.roundToInt().toString() }} MB"
        val speeds = clipSpeeds(fps)
        if (speeds.size > 1 && quality > 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (speed in speeds) FilterChip(speed == chosen, { onChoose(speed) }, { Text("$speed fps, ${size(speed)}", maxLines = 1) }, enabled = progress == null)
        } else Text("Size: ${size(fps)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(section.loops, { onChange(section.copy(loops = !section.loops)) }, { Text("Repeat") })
            Text(formatDuration((section.to - section.from).roundToInt().toLong()) + " long", Modifier.padding(start = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Button(onSave, enabled = progress == null) { Text(if (progress == null) "Save clip" else "Saving ${(progress * 100).toInt()}%") }
        }
    } }

/** Sets one end of a part: half a second at a time, or to the moment that is playing. */
@Composable
fun MomentPicker(name: String, seconds: Double, onPick: (Double) -> Unit, modifier: Modifier = Modifier, button: Dp = 28.dp, label: Dp = Dp.Unspecified, now: () -> Double) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        IconButton({ onPick(seconds - 0.5) }, Modifier.size(button)) { Icon(Icons.Default.Remove, "$name half a second earlier", Modifier.size(button * 0.57f)) }
        Text("${formatDuration(seconds.toLong())}.${(seconds * 10).toLong() % 10}", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        IconButton({ onPick(seconds + 0.5) }, Modifier.size(button)) { Icon(Icons.Default.Add, "$name half a second later", Modifier.size(button * 0.57f)) }
        Text(
            "Now", Modifier.clickable(onClickLabel = "Set the ${name.lowercase()} to the current moment") { onPick(now()) }.padding(horizontal = 6.dp, vertical = (button - 16.dp) / 2),
            MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
        )
    }
}
