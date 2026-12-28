package youthoob.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The titles that viewers wrote, as far as they are known. Must be used from the UI thread. */
class TitleBook(private val scope: CoroutineScope, private val log: (String) -> Unit, private val load: (String) -> String?) {
    private val known = mutableStateMapOf<String, String>()
    private val asked = HashSet<String>()
    private val gate = Semaphore(4)
    private var failures = 0

    operator fun get(videoId: String): String? = known[videoId]

    fun ask(videoId: String) {
        // A service that does not answer is left alone until the next start.
        if (failures >= 3 || !asked.add(videoId)) return
        scope.launch {
            gate.withPermit { withContext(Dispatchers.IO) { runCatching { load(videoId) } } }
                .onSuccess { title -> title?.let { known[videoId] = it } }.onFailure { failures++; log("Honest title failed: $it") }
        }
    }
}

/** Null while the user wants the original titles. */
val LocalTitles = staticCompositionLocalOf<TitleBook?> { null }

/** The [title] of a video, or what viewers wrote instead of it. */
@Composable
fun titleOf(videoId: String, title: String): String {
    val book = LocalTitles.current ?: return title
    LaunchedEffect(videoId) {
        // Not for everything that flies by while scrolling.
        delay(200)
        book.ask(videoId)
    }
    return book[videoId] ?: title
}
