package youthoob.core.tv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Google's official service for comments and playlists. See https://developers.google.com/youtube/v3/docs/commentThreads/insert. */
class CommentService internal constructor(private val base: String) {
    constructor() : this("https://www.googleapis.com/youtube/v3")

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    /** The name of the user's own channel. Asking also shows whether the service accepts [token]. */
    fun channelName(token: String): String? {
        val channel = (send(request("/channels?part=snippet&mine=true", token).GET().build())["items"] as? JsonArray)?.firstOrNull() as? JsonObject
        return (channel?.get("snippet") as? JsonObject)?.text("title")
    }

    /** Publishes a comment, or a reply to [replyTo]. Returns the new comment's ID. */
    fun post(token: String, videoId: String, text: String, replyTo: String?): String? {
        val body = buildJsonObject {
            putJsonObject("snippet") {
                if (replyTo != null) {
                    put("parentId", replyTo)
                    put("textOriginal", text)
                } else {
                    put("videoId", videoId)
                    putJsonObject("topLevelComment") { putJsonObject("snippet") { put("textOriginal", text) } }
                }
            }
        }
        val path = if (replyTo != null) "/comments?part=snippet" else "/commentThreads?part=snippet"
        return send(request(path, token).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build()).text("id")
    }

    /** Returns the new playlist's ID. See https://developers.google.com/youtube/v3/docs/playlists/insert. */
    fun createPlaylist(token: String, title: String, isPrivate: Boolean): String {
        val body = buildJsonObject {
            putJsonObject("snippet") { put("title", title) }
            putJsonObject("status") { put("privacyStatus", if (isPrivate) "private" else "public") }
        }
        val reply = send(request("/playlists?part=snippet,status", token).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build())
        return reply.text("id") ?: throw IOException("Google sent an incomplete answer.")
    }

    fun addToPlaylist(token: String, playlistId: String, videoId: String) {
        val body = buildJsonObject {
            putJsonObject("snippet") {
                put("playlistId", playlistId)
                putJsonObject("resourceId") {
                    put("kind", "youtube#video")
                    put("videoId", videoId)
                }
            }
        }
        send(request("/playlistItems?part=snippet", token).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build())
    }

    fun deletePlaylist(token: String, playlistId: String) {
        send(request("/playlists?id=${URLEncoder.encode(playlistId, Charsets.UTF_8)}", token).DELETE().build())
    }

    private fun request(path: String, token: String) = HttpRequest.newBuilder(URI.create(base + path))
        .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer $token").header("Content-Type", "application/json")

    private fun send(request: HttpRequest): JsonObject {
        val reply = http.send(request, HttpResponse.BodyHandlers.ofString())
        val json = runCatching { Json.parseToJsonElement(reply.body()).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        if (reply.statusCode() in 200..299) return json
        val error = json["error"] as? JsonObject
        val reason = ((error?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject)?.text("reason")
        val message = when (reason) {
            "accessNotConfigured" -> "The YouTube service is not on yet. Do step 2 of the setup, wait a few minutes, and try again."
            "quotaExceeded" -> "Google's limit for today is used up. Try again tomorrow."
            "commentsDisabled" -> "Comments are turned off for this video."
            else -> error?.text("message").orEmpty().replace(Regex("<[^>]*>"), "").ifEmpty { "YouTube did not accept this." }
        }
        throw CommentRefused(reply.statusCode(), reason.orEmpty(), message)
    }
}

/** The official service said no. [reason] is Google's short name for why. */
class CommentRefused(val status: Int, val reason: String, message: String) : IOException("$message ($status $reason)".trimEnd())
