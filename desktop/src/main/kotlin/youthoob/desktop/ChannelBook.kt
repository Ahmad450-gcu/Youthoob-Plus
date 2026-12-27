package youthoob.desktop

import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import youthoob.core.CardDetails
import youthoob.core.RefusedException
import youthoob.core.Rest
import youthoob.core.VideoSummary

/**
 * The pictures of channels, which the home feed leaves out. Everything the app comes across is kept on disk, so each
 * channel is asked for once at most. It asks slowly, one channel after the other, and stops when YouTube refuses:
 * asking for every card on its own once got the whole connection refused.
 */
class ChannelBook(
    private val file: File,
    private val scope: CoroutineScope,
    private val ask: (videoId: String) -> CardDetails?,
    private val refused: () -> Boolean,
    private val log: (String) -> Unit = {},
    private val pause: Long = 700,
    private val rest: Rest = Rest(),
) {
    private val known = mutableStateMapOf<String, CardDetails>()
    /** Channels to ask for, each with one of its videos. */
    private val waiting = LinkedHashMap<String, String>()
    private val unanswered = HashSet<String>()
    private var working = false
    private var unsaved = false

    init {
        file.readJson()?.forEach { (name, entry) ->
            if (entry is JsonObject) known[name] = CardDetails(entry.value("id")?.contentOrNull, entry.value("picture")?.contentOrNull, entry.value("verified")?.booleanOrNull == true)
        }
    }

    operator fun get(name: String): CardDetails? = known[name]

    fun isWaiting(name: String) = name !in known && name !in unanswered && !resting

    private val resting get() = rest.active || refused()

    /** Keeps what another page said about a channel. */
    fun learn(name: String, id: String?, picture: String?, verified: Boolean = false) {
        if (name.isBlank() || picture == null) return
        val old = known[name]
        val new = CardDetails(id ?: old?.channelId, picture, verified || old?.verified == true)
        if (new == old) return
        known[name] = new
        waiting.remove(name)
        unsaved = true
        work()
    }

    fun want(video: VideoSummary) {
        val name = video.channel
        if (name.isBlank() || name in known || name in unanswered) return
        // The newest wish comes first, and cards that are long gone are forgotten.
        waiting.remove(name)
        waiting[name] = video.id
        while (waiting.size > 30) waiting.remove(waiting.keys.first())
        work()
    }

    fun clear() {
        known.clear()
        waiting.clear()
        unanswered.clear()
        unsaved = false
        file.delete()
    }

    private fun work() {
        if (working) return
        working = true
        scope.launch {
            try {
                while (waiting.isNotEmpty() || unsaved) {
                    delay(pause)
                    if (waiting.isNotEmpty() && !resting) askNext()
                    if (unsaved && (waiting.isEmpty() || resting)) save()
                    if (resting && waiting.isNotEmpty()) delay(pause * 40)
                }
            } finally {
                working = false
            }
        }
    }

    private suspend fun askNext() {
        val (name, videoId) = waiting.entries.last()
        val reply = withContext(Dispatchers.IO) { runCatching { ask(videoId) } }
        val found = reply.getOrNull()
        reply.exceptionOrNull()?.let {
            log("No picture of a channel: $it")
            if (it is RefusedException) return rest.refused()
        }
        rest.over()
        waiting.remove(name)
        if (found?.avatarUrl != null) learn(name, found.channelId, found.avatarUrl, found.verified) else unanswered += name
    }

    private suspend fun save() {
        unsaved = false
        val json = buildJsonObject {
            known.toMap().entries.take(3_000).forEach { (name, it) ->
                putJsonObject(name) {
                    put("id", it.channelId)
                    put("picture", it.avatarUrl)
                    put("verified", it.verified)
                }
            }
        }
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(json.toString())
            }.onFailure { log("Channels were not saved: $it") }
        }
    }
}
