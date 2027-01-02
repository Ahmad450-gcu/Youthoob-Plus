package youthoob.shared

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.Snapshot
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
 * What the home feed leaves out or gets wrong: the pictures of channels, and the channel's name, where it gives the artist
 * instead. It asks for many videos together, because asking for every card on its own once got the whole connection refused.
 */
class ChannelBook(
    private val file: File,
    private val scope: CoroutineScope,
    private val ask: (videoIds: List<String>) -> Map<String, CardDetails>,
    private val refused: () -> Boolean,
    private val log: (String) -> Unit = {},
    private val pause: Long = 250,
    private val rest: Rest = Rest(),
) {
    private val known = mutableStateMapOf<String, CardDetails>()
    private val videos = mutableStateMapOf<String, CardDetails>()
    private val waiting = LinkedHashSet<String>()
    private val unanswered = HashSet<String>()
    private var working = false
    private var unsaved = false

    init {
        file.readJson()?.forEach { (name, entry) ->
            if (entry is JsonObject) known[name] = CardDetails(name, entry.value("id")?.contentOrNull, entry.value("picture")?.contentOrNull, entry.value("verified")?.booleanOrNull == true)
        }
    }

    operator fun get(name: String): CardDetails? = known[name]

    /** What is known about the channel of [video]. */
    fun about(video: VideoSummary): CardDetails? = videos[video.id] ?: known[video.channel]

    /** [video] with the channel's real name and everything else that is known by now. */
    fun complete(video: VideoSummary): VideoSummary {
        if (video.channelAvatarUrl != null) return video
        val more = about(video) ?: return video
        return video.copy(
            channel = more.channel.ifEmpty { video.channel }, channelId = more.channelId ?: video.channelId,
            channelAvatarUrl = more.avatarUrl, verified = video.verified || more.verified,
        )
    }

    fun isWaiting(video: VideoSummary) = about(video) == null && video.id !in unanswered && !resting

    private val resting get() = rest.active || refused()

    /** Keeps what another page said about a channel. */
    fun learn(name: String, id: String?, picture: String?, verified: Boolean = false) {
        if (name.isBlank() || picture == null) return
        val old = known[name]
        val new = CardDetails(name, id ?: old?.channelId, picture, verified || old?.verified == true)
        if (new == old) return
        known[name] = new
        unsaved = true
        work()
    }

    fun want(video: VideoSummary) {
        if (video.channelAvatarUrl != null || video.id in videos || video.id in unanswered) return
        // The newest wish comes first, and cards that are long gone are forgotten.
        waiting.remove(video.id)
        waiting += video.id
        while (waiting.size > 2 * TOGETHER) waiting.remove(waiting.first())
        work()
    }

    /** Asks about [list] now, and returns once the answer is there. */
    suspend fun find(list: List<VideoSummary>) {
        val open = list.map { it.id }.filter { it !in videos && it !in unanswered }
        for (some in open.chunked(TOGETHER)) if (!resting) askFor(some)
        if (unsaved) work()
    }

    fun clear() {
        known.clear()
        videos.clear()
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
                    if (waiting.isNotEmpty() && !resting) askFor(waiting.toList().takeLast(TOGETHER))
                    if (unsaved && (waiting.isEmpty() || resting)) save()
                    if (resting && waiting.isNotEmpty()) delay(pause * 100)
                }
            } finally {
                working = false
            }
        }
    }

    private suspend fun askFor(ids: List<String>) {
        val reply = withContext(Dispatchers.IO) { runCatching { ask(ids) } }
        reply.exceptionOrNull()?.let {
            log("No details of channels: $it")
            if (it is RefusedException) return rest.refused()
        }
        rest.over()
        waiting -= ids.toSet()
        val found = reply.getOrDefault(emptyMap()).filterValues { it.avatarUrl != null && it.channel.isNotBlank() }
        unanswered += ids - found.keys
        // All at once, so that the page is only drawn again once.
        Snapshot.withMutableSnapshot {
            if (videos.size > 3_000) videos.clear()
            for ((id, about) in found) {
                videos[id] = about
                learn(about.channel, about.channelId, about.avatarUrl, about.verified)
            }
        }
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

    private companion object {
        /** As many as YouTube takes in one question. */
        const val TOGETHER = 48
    }
}
