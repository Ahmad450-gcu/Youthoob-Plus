package youthoob.desktop

import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Notes problems and start times in a small file on this computer. Never records what was watched or searched. */
class AppLog(private val file: File) {
    @Synchronized
    fun add(message: String) {
        runCatching {
            file.parentFile.mkdirs()
            if (file.length() > MAX_BYTES) file.delete()
            file.appendText("${LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS)} ${message.replace(LINKS, "<link>")}\n")
        }
    }

    private companion object {
        const val MAX_BYTES = 500_000L
        val LINKS = Regex("https?://\\S+")
    }
}
