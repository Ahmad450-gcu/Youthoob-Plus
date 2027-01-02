package youthoob.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

/**
 * Opens videos the way YouTube's app for creators does. That one also gets videos made for children, which the main
 * source cannot open.
 */
class KidsLoader(private val address: String = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false") : VideoLoader {
    private val http = Web.client()

    override fun load(videoId: String): VideoDetails {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "IOS_PRODUCER")
                    put("clientVersion", VERSION)
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2")
                    put("osName", "iPhone")
                    put("osVersion", "18.3.2.22D82")
                    put("hl", "en")
                    put("gl", "US")
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val headers = listOf(
            "Content-Type" to "application/json",
            "User-Agent" to "com.google.ios.youtubeproducer/$VERSION (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            "X-YouTube-Client-Name" to "92", "X-YouTube-Client-Version" to VERSION,
        )
        val response = http.send(WebRequest(address, headers, body.toString().toByteArray(), timeoutSeconds = 15))
        if (response.status == 429) throw RefusedException()
        if (response.status != 200) throw IOException("YouTube refused this video (error ${response.status}).")
        return parse(videoId, Json.parseToJsonElement(response.text).jsonObject)
    }

    private fun parse(videoId: String, json: JsonObject): VideoDetails {
        val about = json.obj("videoDetails")
        val status = json.obj("playabilityStatus")
        if (isRefusal(status?.text("reason"))) throw RefusedException()
        if (status?.text("status") != "OK" || about == null) throw IOException(status?.text("reason") ?: "This video is not available")
        if (about.text("videoId") != videoId) throw IOException("YouTube sent a different video.")
        val streams = json.obj("streamingData")
        val formats = streams.list("adaptiveFormats").filter { it.text("url") != null }
        // The default is the language that YouTube expects the viewer to want, which can be a dubbed one.
        val marksOriginal = formats.any { AudioTrack.isOriginal(it.obj("audioTrack")?.text("id").orEmpty()) }
        fun kind(format: JsonObject) = format.text("mimeType").orEmpty()
        fun codec(format: JsonObject) = kind(format).substringAfter("codecs=\"", "").substringBefore('"')
        return VideoDetails(
            id = videoId,
            title = about.text("title").orEmpty(),
            channel = about.text("author").orEmpty(),
            durationSeconds = about.text("lengthSeconds")?.toLongOrNull() ?: 0,
            isLive = (about["isLive"] as? JsonPrimitive)?.booleanOrNull == true,
            video = formats.filter { kind(it).startsWith("video/") }.map {
                VideoTrack(it.text("url")!!, Regex("^\\d+").find(it.text("qualityLabel").orEmpty())?.value?.toInt() ?: 0, codec(it), hasAudio = false, fps = it.text("fps")?.toIntOrNull() ?: 0)
            }.sortedByDescending { it.quality },
            audio = formats.filter { kind(it).startsWith("audio/") }.map {
                val track = it.obj("audioTrack")
                AudioTrack(
                    it.text("url")!!, (it.text("bitrate")?.toIntOrNull() ?: 0) / 1000, codec(it),
                    language = track?.text("id")?.substringBefore('.'),
                    isOriginal = track == null || if (marksOriginal) AudioTrack.isOriginal(track.text("id").orEmpty()) else (track["audioIsDefault"] as? JsonPrimitive)?.booleanOrNull == true,
                    name = track?.text("displayName"),
                )
            }.sortedByDescending { it.bitrateKbps },
            hlsUrl = streams?.text("hlsManifestUrl"),
            subtitles = json.obj("captions")?.obj("playerCaptionsTracklistRenderer").list("captionTracks").mapNotNull {
                Subtitles(
                    url = (it.text("baseUrl") ?: return@mapNotNull null).replace(Regex("&fmt=\\w+"), "") + "&fmt=vtt",
                    language = it.text("languageCode").orEmpty(),
                    name = it.obj("name").let { name -> name?.text("simpleText") ?: name.list("runs").joinToString("") { run -> run.text("text").orEmpty() } },
                    automatic = it.text("kind") == "asr",
                )
            },
            channelId = about.text("channelId"),
            usedBackup = true,
            loadPage = { VideoPage(about.text("shortDescription").orEmpty(), about.text("viewCount")?.toLongOrNull()) },
        )
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject?.list(key: String) = (this?.get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

    private companion object {
        const val VERSION = "0.147.945"
    }
}
