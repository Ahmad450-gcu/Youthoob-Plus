package youthoob.desktop

import youthoob.shared.toJson
import youthoob.shared.replaceWith
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import youthoob.core.VideoSummary
import youthoob.shared.readJson
import youthoob.shared.value
import youthoob.shared.videoFrom

/** New videos from followed channels. Must be used from the UI thread. */
class Uploads(private val file: File) {
    val items = mutableStateListOf<VideoSummary>()
    var unread by mutableIntStateOf(0)
        private set
    private var seen: Set<String>? = null

    init {
        file.readJson()?.let { json ->
            seen = (json["seen"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet()
            items += (json["items"] as? JsonArray).orEmpty().mapNotNull(::videoFrom)
            unread = (json.value("unread")?.intOrNull ?: 0).coerceIn(0, items.size)
        }
    }

    /** Takes in the latest videos of all channels, and returns the ones to tell the user about. */
    fun add(latest: List<VideoSummary>): List<VideoSummary> {
        val known = seen
        val unseen = latest.filter { known == null || it.id !in known }.distinctBy { it.id }
        // Following another channel brings its old videos along, which are not news.
        val new = if (known == null) emptyList() else unseen.filter(::isRecent)
        if (unseen.isEmpty()) return new
        seen = (unseen.map { it.id } + known.orEmpty()).take(2_000).toSet()
        items.addAll(0, if (known == null) unseen.filter(::isRecent) else new)
        while (items.size > 40) items.removeLast()
        unread = (unread + new.size).coerceAtMost(items.size)
        save()
        return new
    }

    fun markRead() {
        if (unread == 0) return
        unread = 0
        save()
    }

    fun clear() {
        seen = null
        items.clear()
        unread = 0
        file.delete()
    }

    private fun isRecent(video: VideoSummary) =
        video.isLive || Regex("(second|minute|hour)s? ago|^(Streamed )?1 day ago").containsMatchIn(video.published.orEmpty())

    private fun save() {
        val json = buildJsonObject {
            put("seen", JsonArray(seen.orEmpty().map(::JsonPrimitive)))
            put("items", JsonArray(items.map { it.toJson() }))
            put("unread", unread)
        }
        runCatching { file.replaceWith(json.toString()) }
    }
}
