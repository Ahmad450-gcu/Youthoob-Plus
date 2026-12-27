package youthoob.windows

import kotlin.math.abs
import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Controls one mpv window through its JSON pipe. Not thread-safe. */
class MpvPlayer(executable: String, log: File, options: List<String>) : AutoCloseable {
    private val pipeName = "\\\\.\\pipe\\youthoob-${ProcessHandle.current().pid()}-${nextPipe.incrementAndGet()}"
    private val process = ProcessBuilder(
        listOf(
            executable, "--no-config",
            // The usual profile makes slower laptops drop more than half of the pictures of a 60 fps video.
            "--profile=fast", "--idle=yes", "--force-window=yes", "--ytdl=no", "--hwdec=auto-safe",
            // The app handles the keyboard and mouse itself.
            "--priority=abovenormal", "--osc=no", "--input-default-bindings=no", "--input-vo-keyboard=no", "--input-cursor=no",
            // Jumps go exactly where the user wants. The quick kind lands on the nearest full picture, seconds away, and
            // the sound, which comes from a file of its own, then started up to 2 seconds later than the picture.
            "--hr-seek=yes",
            // YouTube throttles open-ended requests heavily, so ask for small pieces.
            "--curl-max-request-size=4MiB",
            "--msg-level=all=warn", "--log-file=${log.absolutePath}", "--input-ipc-server=$pipeName",
        ) + options,
    ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    private val pipe = connect()
    private var lastRequest = 0

    fun load(videoUrl: String, audioUrl: String?, startSeconds: Double = 0.0, quickStart: Boolean = false, quality: Int = 1080, fast: Boolean = false) {
        val options = buildJsonObject {
            audioUrl?.let { put("audio-files", it) }
            // Otherwise mpv studies several seconds of a stream before it shows anything.
            if (quickStart) put("demuxer-lavf-analyzeduration", "0.5")
            // Some graphics drivers take over a second to answer the questions of the usual decoder. This one asks far
            // fewer, but copies each picture, which is too much work for the largest sizes.
            put("hwdec", if (fast) FAST_DECODER else if (quality <= 1080) "dxva2-copy,auto-safe" else "auto-safe")
            if (startSeconds > 0) put("start", startSeconds.toString())
        }
        command("loadfile", videoUrl, "replace", -1, options)
    }

    /** Changes to the decoder that manages more than twice as many pictures. The video stands still for a moment. */
    fun decodeFaster() = command("set_property", "hwdec", FAST_DECODER)

    /** How many pictures per second must be decoded now, or null when unknown. */
    fun picturesNeeded(): Double? = number("container-fps")?.let { it * (number("speed") ?: 1.0) }

    /** Seconds between the picture and the sound that belongs to it. */
    fun soundAhead(): Double? = number("avsync")?.let(::abs)

    /** Brings the picture back to where the sound is. */
    fun catchUp() {
        number("audio-pts")?.let { command("seek", it, "absolute+exact") }
    }

    /** Plays a moment of a video in silence, so that the decoder and the speakers are ready for the first real one. */
    fun rehearse(videoUrl: String, audioUrl: String?) {
        // These settings end with the file.
        val options = buildJsonObject {
            audioUrl?.let { put("audio-files", it) }
            put("volume", "0")
            put("hwdec", "dxva2-copy,auto-safe")
            put("length", "0.3")
        }
        command("loadfile", videoUrl, "replace", -1, options)
    }

    private var skipsSilence = false

    /** Sets the sound [filters], and whether quiet parts are played fast. The [speed] is what the user chose for the rest. */
    fun setSound(filters: String, skipSilence: Boolean, speed: Double, scriptFolder: File) {
        if (skipSilence && !skipsSilence) {
            // Loaded only when wanted, so that it costs nothing before.
            val script = File(scriptFolder, "youthoob-silence.lua").apply { writeText(SILENCE_SCRIPT) }
            command("load-script", script.absolutePath)
            skipsSilence = true
        }
        if (skipsSilence) command("set_property", "user-data/youthoob-silence", if (skipSilence) "yes" else "no")
        setSpeed(speed)
        command("set_property", "af", filters)
    }

    fun setSpeed(speed: Double) = if (skipsSilence) command("set_property", "user-data/youthoob-speed", speed) else command("set_property", "speed", speed)

    /** Seconds saved in this video by playing quiet parts fast. */
    fun secondsSaved(): Double = if (skipsSilence) runCatching { number("user-data/youthoob-saved") }.getOrNull() ?: 0.0 else 0.0

    fun number(property: String): Double? = (get(property) as? JsonPrimitive)?.doubleOrNull
    fun text(property: String): String? = (get(property) as? JsonPrimitive)?.contentOrNull

    /** Loudness in decibels, or null when no sound is being played. */
    fun soundLevel(): Double? = (get("af-metadata/level") as? JsonObject)
        ?.get("lavfi.astats.Overall.RMS_level")?.let { (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() }
        ?.takeIf { it.isFinite() }

    fun command(vararg args: Any) {
        request(*args)
    }

    private fun request(vararg args: Any): JsonElement? {
        val id = ++lastRequest
        val message = buildJsonObject {
            putJsonArray("command") {
                args.forEach {
                    when (it) {
                        is Number -> add(it)
                        is JsonElement -> add(it)
                        else -> add(it.toString())
                    }
                }
            }
            put("request_id", id)
        }
        pipe.write("$message\n".toByteArray())
        while (true) {
            val reply = Json.parseToJsonElement(readLine()).jsonObject
            if ((reply["request_id"] as? JsonPrimitive)?.intOrNull != id || "event" in reply) continue
            val error = (reply["error"] as? JsonPrimitive)?.contentOrNull
            if (error == "property unavailable") return null
            check(error == "success") { "mpv ${args.first()}: $error" }
            return reply["data"]
        }
    }

    private fun get(property: String) = request("get_property", property)

    private fun readLine(): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val byte = pipe.read()
            check(byte >= 0) { "mpv closed" }
            if (byte == '\n'.code) return line.toString(Charsets.UTF_8)
            line.write(byte)
        }
    }

    private fun connect(): RandomAccessFile {
        repeat(100) {
            try {
                return RandomAccessFile(pipeName, "rw")
            } catch (_: java.io.IOException) {
                check(process.isAlive) { "mpv did not start" }
                Thread.sleep(100)
            }
        }
        error("Could not connect to mpv")
    }

    /** Makes mouse input over the video go to the [parent] window, so that the app receives it instead of mpv. */
    fun passInputTo(parent: Long) {
        User32.INSTANCE.EnumChildWindows(WinDef.HWND(Pointer(parent)), { child, _ ->
            val name = CharArray(64)
            val length = User32.INSTANCE.GetClassName(child, name, name.size)
            if (String(name, 0, length) == "mpv") enableWindow.invokeInt(arrayOf(child, 0))
            true
        }, null)
    }

    private companion object {
        const val FAST_DECODER = "d3d11va,auto-safe"
        val enableWindow: Function = Function.getFunction("user32", "EnableWindow")
        val nextPipe = AtomicInteger()
    }

    override fun close() {
        runCatching { command("quit") }
        runCatching { pipe.close() }
        if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
    }
}
