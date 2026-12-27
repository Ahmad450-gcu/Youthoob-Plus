package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import youthoob.core.formatDuration

/** In percent. */
val Boosts = listOf(100, 150, 200, 300)

/** Volume boost, equalizer, and skipping of silence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundTools(store: SettingsStore, live: Boolean, saved: Double) {
    val sound = store.current.sound
    fun change(next: Sound) = store.update { it.copy(sound = next) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.width(420.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Volume boost", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Boosts.forEach { FilterChip(sound.boost == it, { change(sound.copy(boost = it)) }, { Text(if (it == 100) "Off" else "$it%") }) }
        }
        Text("Equalizer", Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SoundPreset.entries.forEach { FilterChip(sound.bands == it.bands, { change(sound.copy(bands = it.bands)) }, { Text(it.label) }) }
        }
        Bands.forEachIndexed { index, hertz ->
            // Saved when the mouse lets go, so that one drag is one change.
            var dragged by remember(sound.bands) { mutableStateOf<Float?>(null) }
            val gain = dragged ?: sound.bands[index].toFloat()
            val name = if (hertz < 1000) "$hertz Hz" else "${"%.1f".format(hertz / 1000f).removeSuffix(".0")} kHz"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.width(60.dp), muted, style = MaterialTheme.typography.bodySmall)
                ThinSlider(
                    gain, { dragged = it }, { dragged?.let { value -> change(sound.copy(bands = sound.bands.toMutableList().also { it[index] = value.roundToInt() })) } },
                    -BAND_LIMIT.toFloat()..BAND_LIMIT.toFloat(), Modifier.weight(1f).height(28.dp).semantics { contentDescription = name },
                )
                Text("%+d dB".format(gain.roundToInt()), Modifier.width(52.dp), muted, textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (live) return@Column
        Row(Modifier.fillMaxWidth().toggleable(sound.skipSilence, role = Role.Switch) { change(sound.copy(skipSilence = it)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Skip silence", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (sound.skipSilence && saved >= 1) "Saved ${formatDuration(saved.toLong())} in this video" else "Rushes through pauses in lectures and podcasts",
                    color = muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(sound.skipSilence, null)
        }
    }
}

/** Under the video while the user picks a part of it, to repeat or to save. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionBar(watch: Screen.Watch, state: AppState, player: PlayerController) {
    val section = watch.section ?: return
    val duration = player.playback.duration
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 2.dp),
        Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        MomentPicker("Start", section.from, { watch.section = section.startingAt(it, duration) }) { player.playback.position }
        MomentPicker("End", section.to, { watch.section = section.endingAt(it, duration) }) { player.playback.position }
        FilterChip(section.loops, { watch.section = section.copy(loops = !section.loops) }, { Text("Repeat") }, leadingIcon = { Icon(Icons.Outlined.Repeat, null, Modifier.size(18.dp)) })
        PillButton(if (watch.savingClip) "Saving..." else "Save clip", { state.saveClip(watch) }, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, 34.dp) {
            if (watch.savingClip) CircularProgressIndicator(Modifier.size(16.dp), MaterialTheme.colorScheme.onPrimary, 2.dp) else Icon(Icons.Outlined.ContentCut, null, Modifier.size(18.dp))
        }
        IconButton({ watch.section = null }, Modifier.size(36.dp)) { Icon(Icons.Default.Close, "Stop repeating", Modifier.size(20.dp)) }
    }
}

@Composable
private fun MomentPicker(name: String, seconds: Double, onPick: (Double) -> Unit, now: () -> Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        IconButton({ onPick(seconds - 0.5) }, Modifier.size(28.dp)) { Icon(Icons.Default.Remove, "$name half a second earlier", Modifier.size(16.dp)) }
        Text("${formatDuration(seconds.toLong())}.${(seconds * 10).toLong() % 10}", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        IconButton({ onPick(seconds + 0.5) }, Modifier.size(28.dp)) { Icon(Icons.Default.Add, "$name half a second later", Modifier.size(16.dp)) }
        Text(
            "Now", Modifier.clickable(onClickLabel = "Set the ${name.lowercase()} to the current moment") { onPick(now()) }.padding(horizontal = 6.dp, vertical = 6.dp),
            MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
        )
    }
}
