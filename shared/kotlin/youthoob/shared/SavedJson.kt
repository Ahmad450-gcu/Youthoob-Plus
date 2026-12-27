package youthoob.shared

import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import youthoob.core.VideoSummary

/** What a file holds, or null when it is missing or damaged. */
fun File.readJson(): JsonObject? = runCatching { Json.parseToJsonElement(readText()).jsonObject }.getOrNull()

fun JsonObject.value(key: String) = this[key] as? JsonPrimitive

fun VideoSummary.toJson() = buildJsonObject {
    put("id", id)
    put("title", title)
    put("channel", channel)
    put("seconds", durationSeconds)
    put("live", isLive)
    put("short", isShort)
    put("thumbnail", thumbnailUrl)
    put("views", viewCount)
    put("published", published)
    put("picture", channelAvatarUrl)
    put("channelId", channelId)
}

fun videoFrom(json: JsonElement?): VideoSummary? {
    val video = json as? JsonObject ?: return null
    return VideoSummary(
        id = video.value("id")?.contentOrNull ?: return null,
        title = video.value("title")?.contentOrNull.orEmpty(),
        channel = video.value("channel")?.contentOrNull.orEmpty(),
        durationSeconds = video.value("seconds")?.longOrNull ?: 0,
        isLive = video.value("live")?.booleanOrNull == true,
        isShort = video.value("short")?.booleanOrNull == true,
        thumbnailUrl = video.value("thumbnail")?.contentOrNull,
        viewCount = video.value("views")?.longOrNull,
        published = video.value("published")?.contentOrNull,
        channelAvatarUrl = video.value("picture")?.contentOrNull,
        channelId = video.value("channelId")?.contentOrNull,
    )
}

/** Writes to a new file first, so that a crash cannot leave half a file. */
fun File.replaceWith(text: String) {
    parentFile.mkdirs()
    val new = File(parentFile, "$name.new")
    new.writeText(text)
    java.nio.file.Files.move(new.toPath(), toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
}
