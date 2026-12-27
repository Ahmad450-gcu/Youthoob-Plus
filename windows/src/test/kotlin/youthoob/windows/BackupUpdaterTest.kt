package youthoob.windows

import youthoob.core.isNewer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupUpdaterTest {
    private val folder = Files.createTempDirectory("youthoob-test").toFile()
    private val packed = folder.resolve("packed").apply {
        mkdirs()
        resolve("version.txt").writeText("2026.9.30")
        resolve("yt-dlp.exe").writeText("packed")
    }
    private val updates = folder.resolve("updates")
    private val check = folder.resolve("check.txt")
    private val zip = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            for (name in listOf("yt-dlp.exe", "_internal/base.dll")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write("new".toByteArray())
            }
        }
    }.toByteArray()

    private fun updater(latest: String = "2026.10.02", sum: String = sha256(zip), starts: Boolean = true) = BackupUpdater(
        packed, updates, check,
        download = { url ->
            when {
                url.endsWith("/latest") -> """{"tag_name":"$latest"}""".toByteArray()
                url.endsWith("SHA2-256SUMS") -> "abc  yt-dlp.exe\n$sum  yt-dlp_win.zip\n".toByteArray()
                else -> zip
            }
        },
        versionOf = { if (starts) latest else "error" },
    )

    @Test
    fun `gets a new version once a day`() {
        updater().updateIfDue()
        assertEquals(updates.resolve("2026.10.02/yt-dlp.exe"), updater().program())
        assertTrue(updates.resolve("2026.10.02/_internal/base.dll").exists())
        updater("2026.11.01").updateIfDue()
        assertEquals(updates.resolve("2026.10.02/yt-dlp.exe"), updater().program())
        check.delete()
        updater("2026.11.01").updateIfDue()
        assertEquals(listOf("2026.11.01"), updates.list()!!.toList())
    }

    @Test
    fun `keeps the version it has when the new one is damaged or does not start`() {
        updater(sum = "0".repeat(64)).updateIfDue()
        check.delete()
        updater(starts = false).updateIfDue()
        assertEquals(packed.resolve("yt-dlp.exe"), updater().program())
    }

    @Test
    fun `uses the packed one when the app brings a newer version`() {
        updater().updateIfDue()
        File(packed, "version.txt").writeText("2026.12.12")
        assertEquals(packed.resolve("yt-dlp.exe"), updater().program())
        assertFalse(isNewer("2026.12.12", "2026.12.12"))
        assertTrue(isNewer("2026.12.12.1", "2026.12.12"))
        assertTrue(isNewer("2026.10.02", "2026.9.30"))
    }
}
