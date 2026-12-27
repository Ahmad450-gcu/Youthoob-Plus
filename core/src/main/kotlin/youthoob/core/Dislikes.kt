package youthoob.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

fun interface DislikeSource {
    /** About how many people dislike the video, or null when nobody knows. YouTube itself no longer tells. */
    fun dislikes(videoId: String): Long?
}

/** Estimates from the free Return YouTube Dislike project. It learns which video is asked about, but nothing about the account. */
class ReturnYouTubeDislike(private val address: String = "https://returnyoutubedislikeapi.com") : DislikeSource {
    private val http = Web.client()

    override fun dislikes(videoId: String): Long? {
        val response = http.send(WebRequest("$address/votes?videoId=$videoId"))
        // The project answers 400 or 404 for videos it cannot find.
        if (response.status == 404 || response.status == 400) return null
        if (response.status != 200) throw IOException("Return YouTube Dislike: error ${response.status}")
        return parse(response.text)
    }

    internal companion object {
        fun parse(json: String): Long? {
            val video = Json.parseToJsonElement(json) as? JsonObject ?: return null
            // A video it has never seen comes with zeros, which would look like a real count.
            if (video["rawDislikes"].let { it == null || it is JsonNull }) return null
            return (video["dislikes"] as? JsonPrimitive)?.longOrNull
        }
    }
}
