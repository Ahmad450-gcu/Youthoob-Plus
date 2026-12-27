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
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Opens videos the way YouTube's app for creators does. That one also gets videos made for children, which the main
 * source cannot open.
 */
class KidsLoader(private val address: String = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false") : VideoLoader {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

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
        val request = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("User-Agent", "com.google.ios.youtubeproducer/$VERSION (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)")
            .header("X-YouTube-Client-Name", "92").header("X-YouTube-Client-Version", VERSION)
            .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() == 429) throw RefusedException()
        if (response.statusCode() != 200) throw IOException("YouTube refused this video (error ${response.statusCode()}).")
        return parse(videoId, Json.parseToJsonElement(response.body()).jsonObject)
    }

    private fun parse(videoId: String, json: JsonObject): VideoDetails {
        val about = json.obj("videoDetails")
        val status = json.obj("playabilityStatus")
        if (isRefusal(status?.text("reason"))) throw RefusedException()
        if (status?.text("status") != "OK" || about == null) throw IOException(status?.text("reason") ?: "This video is not available")
        if (about.text("videoId") != videoId) throw IOException("YouTube sent a different video.")
        val streams = json.obj("streamingData")
        val formats = streams.list("adaptiveFormats").filter { it.text("url") != null }
        fun kind(format: JsonObject) = format.text("mimeType").orEmpty()
        fun codec(format: JsonObject) = kind(format).substringAfter("codecs=\"", "").substringBefore('"')
        return VideoDetails(
            id = videoId,
            title = about.text("title").orEmpty(),
            channel = about.text("author").orEmpty(),
            durationSeconds = about.text("lengthSeconds")?.toLongOrNull() ?: 0,
            isLive = (about["isLive"] as? JsonPrimitive)?.booleanOrNull == true,
            video = formats.filter { kind(it).startsWith("video/") }.map {
                VideoTrack(it.text("url")!!, Regex("^\\d+").find(it.text("qualityLabel").orEmpty())?.value?.toInt() ?: 0, codec(it), hasAudio = false)
            }.sortedByDescending { it.quality },
            audio = formats.filter { kind(it).startsWith("audio/") }.map {
                val track = it.obj("audioTrack")
                AudioTrack(
                    it.text("url")!!, (it.text("bitrate")?.toIntOrNull() ?: 0) / 1000, codec(it),
                    language = track?.text("id")?.substringBefore('.'),
                    isOriginal = track == null || (track["audioIsDefault"] as? JsonPrimitive)?.booleanOrNull == true,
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
