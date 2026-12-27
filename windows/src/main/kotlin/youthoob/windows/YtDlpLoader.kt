package youthoob.windows

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import youthoob.core.AudioTrack
import youthoob.core.RefusedException
import youthoob.core.VideoDetails
import youthoob.core.VideoLoader
import youthoob.core.VideoPage
import youthoob.core.VideoTrack
import youthoob.core.isRefusal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read

/** Windows fallback that runs yt-dlp as a separate program. */
class YtDlpLoader(private val command: List<String>) : VideoLoader {
    /** Held by loads together, and by an update alone. */
    internal val inUse = ReentrantReadWriteLock()

    override fun load(videoId: String): VideoDetails = inUse.read {
        try {
            run(videoId, FAST_CLIENT)
        } catch (e: RefusedException) {
            throw e
        } catch (_: Exception) {
            run(videoId, emptyList())
        }
    }

    private fun run(videoId: String, options: List<String>): VideoDetails {
        val process = ProcessBuilder(
            command + options + listOf("-J", "--no-playlist", "--no-warnings", "https://www.youtube.com/watch?v=$videoId"),
        ).start()
        val output = CompletableFuture.supplyAsync { process.inputStream.readBytes().decodeToString() }
        val errors = CompletableFuture.supplyAsync { process.errorStream.readBytes().decodeToString() }
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("yt-dlp did not finish within ${TIMEOUT_SECONDS}s")
        }
        if (process.exitValue() != 0) {
            val problem = errors.get().trim().lines().last()
            throw if (isRefusal(problem)) RefusedException() else IllegalStateException("yt-dlp: $problem")
        }
        return parse(videoId, Json.parseToJsonElement(output.get()).jsonObject)
    }

    private fun parse(videoId: String, info: JsonObject): VideoDetails {
        val formats = info["formats"]?.jsonArray.orEmpty().map { it.jsonObject }
        val direct = formats.filter { it.text("protocol") == "https" && it.text("url") != null }
        return VideoDetails(
            id = videoId,
            title = info.text("title").orEmpty(),
            channel = info.text("channel").orEmpty(),
            durationSeconds = info.number("duration")?.toLong() ?: 0,
            isLive = info.text("live_status") == "is_live",
            video = direct.filter { it.codec("vcodec") != null }.map {
                VideoTrack(
                    url = it.text("url")!!,
                    quality = qualityFromLabel(it.text("format_note")) ?: it.number("height")?.toInt() ?: 0,
                    codec = it.codec("vcodec")!!,
                    hasAudio = it.codec("acodec") != null,
                )
            }.sortedByDescending { it.quality },
            audio = direct.filter { it.codec("vcodec") == null && it.codec("acodec") != null }.map {
                AudioTrack(
                    url = it.text("url")!!,
                    bitrateKbps = it.number("abr")?.toInt() ?: 0,
                    codec = it.codec("acodec")!!,
                    language = it.text("language"),
                    // yt-dlp marks the original track 10, and leaves single-language videos at -1.
                    isOriginal = (it.number("language_preference") ?: -1.0).let { p -> p == 10.0 || p == -1.0 },
                )
            }.sortedByDescending { it.bitrateKbps },
            channelId = info.text("channel_id"),
            hlsUrl = formats.firstNotNullOfOrNull { it.text("manifest_url") },
            loadPage = {
                VideoPage(info.text("description").orEmpty(), info.number("view_count")?.toLong())
            },
        )
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.codec(key: String) = text(key)?.takeIf { it != "none" }
    private fun qualityFromLabel(label: String?) =
        label?.let { Regex("^(\\d+)p").find(it) }?.groupValues?.get(1)?.toInt()

    private companion object {
        const val TIMEOUT_SECONDS = 40L

        /** Asking one client takes about half as long as yt-dlp's default set. */
        val FAST_CLIENT = listOf("--extractor-args", "youtube:player_client=ios_producer;player_skip=webpage")
    }
}
