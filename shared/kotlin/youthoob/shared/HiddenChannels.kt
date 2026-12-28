package youthoob.shared

import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import youthoob.core.VideoSummary

/** Channels that the user does not want on Home or next to a video. They are kept on this device, so this works without YouTube too. */
class HiddenChannels(private val file: File) {
    /** The names by ID, or by the name itself where YouTube did not tell the ID. */
    private val names = mutableStateMapOf<String, String>().apply {
        val saved = file.readJson() ?: return@apply
        for (key in saved.keys) put(key, saved.value(key)?.contentOrNull ?: key)
    }
    val all: List<Pair<String, String>> get() = names.toList().sortedBy { it.second.lowercase() }

    /** Lists do not always tell the ID, so the name counts as well. */
    fun has(video: VideoSummary) = names.isNotEmpty() && (video.channelId in names || video.channel.isNotBlank() && video.channel in names.values)

    fun hide(video: VideoSummary) {
        if (video.channelId == null && video.channel.isBlank()) return
        names[video.channelId ?: video.channel] = video.channel
        save()
    }

    fun show(key: String) {
        names.remove(key)
        save()
    }

    private fun save() {
        runCatching { file.replaceWith(buildJsonObject { names.forEach { (key, name) -> put(key, name) } }.toString()) }
    }
}
