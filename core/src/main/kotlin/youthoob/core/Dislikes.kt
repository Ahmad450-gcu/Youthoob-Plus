package youthoob.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

fun interface DislikeSource {
    /** About how many people dislike the video, or null when nobody knows. YouTube itself no longer tells. */
    fun dislikes(videoId: String): Long?
}

/** Estimates from the free Return YouTube Dislike project. It learns which video is asked about, but nothing about the account. */
class ReturnYouTubeDislike(private val address: String = "https://returnyoutubedislikeapi.com") : DislikeSource {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    override fun dislikes(videoId: String): Long? {
        val request = HttpRequest.newBuilder(URI.create("$address/votes?videoId=$videoId")).timeout(Duration.ofSeconds(10)).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        // The project answers 400 or 404 for videos it cannot find.
        if (response.statusCode() == 404 || response.statusCode() == 400) return null
        if (response.statusCode() != 200) throw IOException("Return YouTube Dislike: error ${response.statusCode()}")
        return parse(response.body())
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
