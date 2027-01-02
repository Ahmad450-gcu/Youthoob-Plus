package youthoob.android.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import youthoob.android.SaveChoice
import youthoob.android.AppState
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import youthoob.shared.lineIcon

val ShareIcon: ImageVector by lazy { lineIcon("Share", "M13.5 4.5l7.500 7.500-7.500 7.500v-4.300c-4.800 0-8 1.300-10.500 4.300 1-5.500 4.300-9.700 10.500-10.700z") }
private const val THUMB = "M4 10.800h3.600l3.900-7.300c1.500 0 2.500 1.200 2.300 2.700l-.5 3.600h5a2 2 0 0 1 1.950 2.450l-1.500 6.200a2.300 2.300 0 0 1-2.250 1.750H9.200c-1.200 0-1.700-.900-2.700-.900H4z"
private const val THUMB_DOWN = "M20 13.200h-3.600l-3.900 7.300c-1.500 0-2.500-1.200-2.300-2.700l.5-3.600h-5a2 2 0 0 1-1.950-2.450l1.500-6.200a2.300 2.300 0 0 1 2.250-1.750h7.300c1.200 0 1.700.900 2.700.900h2.500z"
val LikeIcon: ImageVector by lazy { lineIcon("Like", THUMB) }
val LikedIcon: ImageVector by lazy { lineIcon("Liked", THUMB, THUMB) }
val DislikeIcon: ImageVector by lazy { lineIcon("Dislike", THUMB_DOWN) }
val DislikedIcon: ImageVector by lazy { lineIcon("Disliked", THUMB_DOWN, THUMB_DOWN) }
val CommentsIcon: ImageVector by lazy { lineIcon("Comments", "M5 3.800h14a1.700 1.700 0 0 1 1.700 1.700v10a1.700 1.700 0 0 1-1.700 1.700h-6.500l-4.500 3.500v-3.500h-3a1.700 1.700 0 0 1-1.700-1.700v-10a1.700 1.700 0 0 1 1.700-1.700zM7.500 8.500h9M7.500 12.500h6") }
val FilterIcon: ImageVector by lazy { lineIcon("Filters", "M3 7h9M17 7h4M12 7a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0-5 0M3 17h4M12 17h9M7 17a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0-5 0") }

/** A menu that comes up from the bottom, as YouTube's do. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), content = content)
    }

@Composable
fun SheetRow(icon: ImageVector, text: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(24.dp))
    Text(text, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
fun Spinner(modifier: Modifier = Modifier, size: Dp = 32.dp) = CircularProgressIndicator(modifier.size(size), color = MaterialTheme.colorScheme.onSurfaceVariant, strokeWidth = 2.dp)

/** The user's playlists, to tick the ones that a video should be in. */
@Composable
fun SaveSheet(choice: SaveChoice, state: AppState) = Sheet({ state.saving = null }) {
    Text("Save to...", Modifier.padding(start = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
    val playlists = choice.playlists
    var creating by remember { mutableStateOf(false) }
    if (creating) NameDialog("New private playlist", "", "Create", { creating = false }) { state.createPlaylist(choice, it) }
    val error = choice.error
    when {
        error != null -> Text(error, Modifier.padding(16.dp))
        playlists == null -> Spinner(Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
        playlists.isEmpty() -> Text("You have no playlists yet.", Modifier.padding(16.dp))
        else -> for (playlist in playlists) Row(
            Modifier.fillMaxWidth().toggleable(playlist.contains, role = Role.Checkbox) { state.setInPlaylist(choice, playlist, it) }.height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(playlist.contains, null)
            Text(playlist.title, Modifier.weight(1f).padding(horizontal = 16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (playlist.isPrivate) Icon(Icons.Outlined.Lock, "Private", Modifier.size(20.dp))
        }
    }
    SheetRow(Icons.Default.Add, "New playlist") {
        if (state.websiteSignedIn) creating = true else {
            state.saving = null
            state.go(youthoob.android.Page.Website())
        }
    }
}
