package youthoob.desktop

import youthoob.shared.glassEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import youthoob.core.SearchKind

/** The buttons above search results, with YouTube's filters at the right end. */
@Composable
fun SearchBarBelow(list: Screen.Results, state: AppState) {
    var open by remember { mutableStateOf(false) }
    val filters = list.filters
    // The filters hold these two as well, and YouTube has them only there.
    val kinds = if (filters.isEmpty() && list.filter == null || list.kind in OnlyInFilters) SearchKind.entries else SearchKind.entries - OnlyInFilters
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Chips(kinds, list.kind.takeIf { list.filter == null }, { it.title }) { state.changeKind(list, it) } }
        if (filters.isNotEmpty()) Row(Modifier.padding(end = 40.dp).clip(CircleShape).clickableRow { open = true }.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text("Filters", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Outlined.Tune, null)
        }
    }
    if (open) FiltersDialog(list, state) { open = false }
}

private val OnlyInFilters = setOf(SearchKind.CHANNELS, SearchKind.PLAYLISTS)

@Composable
private fun FiltersDialog(list: Screen.Results, state: AppState, onClose: () -> Unit) = WideDialog(onClose) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.width(696.dp).heightIn(max = 560.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerLow).glassEdge(RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Search filters", Modifier.weight(1f), colors.onSurface, style = type.titleLarge)
            IconButton(onClose, Modifier.size(40.dp)) { Icon(Icons.Default.Close, "Close", tint = colors.onSurface) }
        }
        Row(Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp), Arrangement.spacedBy(16.dp)) {
            list.filters.forEach { group ->
                Column(Modifier.weight(1f)) {
                    Text(group.title.uppercase(), Modifier.padding(vertical = 14.dp), colors.onSurface, style = type.labelMedium)
                    HorizontalDivider(Modifier.padding(bottom = 12.dp), color = colors.onBackground.copy(alpha = 0.2f))
                    group.filters.forEach { filter ->
                        val code = filter.code
                        Row(
                            Modifier.fillMaxWidth().then(if (code == null) Modifier else Modifier.clickableRow { onClose(); state.useFilter(list, code) }).padding(vertical = 8.5.dp).heightIn(min = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                filter.title, Modifier.weight(1f, fill = false), if (filter.chosen) colors.onSurface else colors.onSurfaceVariant.copy(alpha = if (code == null) 0.4f else 1f),
                                style = type.bodyMedium, fontWeight = if (filter.chosen) FontWeight.Medium else null, maxLines = 1,
                            )
                            // Choosing it once more takes it away again.
                            if (filter.chosen && code != null) Icon(Icons.Default.Close, "Remove", Modifier.padding(start = 4.dp).size(16.dp), colors.onSurface)
                        }
                    }
                }
            }
        }
    }
}
