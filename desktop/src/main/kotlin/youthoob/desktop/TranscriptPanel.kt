package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import youthoob.core.TranscriptLine
import youthoob.core.formatDuration

/** What is said in the video, line by line. A click on a line goes to that moment. Searching leaves only the lines that match. */
@Composable
fun TranscriptPanel(page: TranscriptPage, watch: Screen.Watch, state: AppState, player: PlayerController, modifier: Modifier) =
    TranscriptPanel(page, watch, state, { player.playback.position }, player::seekTo, modifier)

@Composable
internal fun TranscriptPanel(page: TranscriptPage, watch: Screen.Watch, state: AppState, position: () -> Double, onSeek: (Double) -> Unit, modifier: Modifier) {
    val transcript = page.transcript
    val found = remember(transcript, page.query) { transcript?.find(page.query).orEmpty() }
    var match by remember(found) { mutableStateOf(-1) }
    fun goTo(line: TranscriptLine) = onSeek(line.seconds)
    Column(modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Transcript", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            LanguagePicker(page, watch, state)
            IconButton({ watch.transcript = null }) { Icon(Icons.Default.Close, "Close transcript") }
        }
        SearchBox(page, state) {
            // Each Enter goes to the next place.
            if (transcript != null && found.isNotEmpty()) {
                match = (match + 1) % found.size
                goTo(transcript.lines[found[match]])
            }
        }
        val searching = page.query.isNotBlank()
        if (searching && transcript != null) {
            Text(
                if (found.isEmpty()) "Not found" else if (found.size == 1) "1 match" else "${found.size} matches. Press Enter to go through them.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val error = page.error
            when {
                error != null -> ErrorMessage(error) { state.openTranscript(watch, page.track) }
                transcript == null -> CircularProgressIndicator()
                transcript.lines.isEmpty() -> Text("Nothing is said in this video.", textAlign = TextAlign.Center)
                else -> {
                    val now by remember(transcript) { derivedStateOf { transcript.lineAt(position()) } }
                    val shown = if (searching) found else transcript.lines.indices.toList()
                    val scroll = rememberLazyListState()
                    // Follows the video until the user scrolls elsewhere, and again when the current line is back in view.
                    var follows by remember { mutableStateOf(true) }
                    LaunchedEffect(scroll.isScrollInProgress) {
                        if (!scroll.isScrollInProgress && !searching) follows = now < 0 || scroll.layoutInfo.visibleItemsInfo.let { it.isEmpty() || it.any { item -> item.index == now } }
                    }
                    LaunchedEffect(now, searching) { if (follows && !searching) scroll.scrollToItem((now - 2).coerceAtLeast(0)) }
                    LaunchedEffect(match) { if (match >= 0) scroll.scrollToItem((match - 1).coerceAtLeast(0)) }
                    LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(vertical = 8.dp)) {
                        itemsIndexed(shown, key = { _, line -> line }) { place, index ->
                            val line = transcript.lines[index]
                            Line(line, page.query, current = if (searching) place == match else index == now) {
                                if (searching) match = place
                                goTo(line)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(line: TranscriptLine, query: String, current: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (current) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent).clickableRow(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(
            formatDuration(line.seconds.toLong()), Modifier.background(linkColor().copy(alpha = 0.15f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            color = linkColor(), style = MaterialTheme.typography.labelMedium,
        )
        Text(marked(line.text, query.trim()), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Makes the searched words stand out where they are written the same way. */
@Composable
private fun marked(text: String, query: String): AnnotatedString {
    val style = SpanStyle(Color.Black, fontWeight = FontWeight.Medium, background = Color(0xFFFFD54F))
    return buildAnnotatedString {
        var from = 0
        while (query.isNotEmpty()) {
            val at = text.indexOf(query, from, ignoreCase = true)
            if (at < 0) break
            append(text.substring(from, at))
            withStyle(style) { append(text.substring(at, at + query.length)) }
            from = at + query.length
        }
        append(text.substring(from))
    }
}

@Composable
private fun SearchBox(page: TranscriptPage, state: AppState, onEnter: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(page.searchWanted) { focus.requestFocus() }
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(36.dp).background(colors.surfaceVariant, CircleShape).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, Modifier.size(18.dp), colors.onSurfaceVariant)
        Box(Modifier.weight(1f)) {
            if (page.query.isEmpty()) Text("Search in the video", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            BasicTextField(
                page.query, { page.query = it }, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { state.typing = it.isFocused }.semantics { contentDescription = "Search in the video" },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onEnter() }),
            )
        }
    }
}

@Composable
private fun LanguagePicker(page: TranscriptPage, watch: Screen.Watch, state: AppState) {
    val tracks = watch.stream?.details?.subtitles.orEmpty()
    if (tracks.size < 2) return
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text(page.track.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(open, { open = false }) {
            tracks.forEach { track ->
                DropdownMenuItem({ Text(track.name + if (track.automatic) " (automatic)" else "", style = MaterialTheme.typography.bodyMedium) }, {
                    open = false
                    state.openTranscript(watch, track)
                })
            }
        }
    }
}
