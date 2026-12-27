package youthoob.windows

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfficialPlayerTest {
    @Test
    fun `reads what the page says`() {
        val values = OfficialPlayer.parse("n=3&t=12.5&d=600&s=1&v=40&m=false&r=1.5&title=Caf%C3%A9+%26+more&author=Someone&full=true")
        val state = OfficialPlayer.stateOf("abc", values)
        assertEquals(OfficialPlayer.State("abc", 12.5, 600.0, paused = false, waiting = false, ended = false, 40, muted = false, 1.5, "Café & more", "Someone", fullscreen = true), state)
        assertTrue(OfficialPlayer.stateOf("abc", mapOf("s" to "0")).ended)
        assertTrue(OfficialPlayer.stateOf("abc", mapOf("s" to "3", "t" to "NaN")).waiting)
    }

    @Test
    fun `knows YouTube's reasons for not playing`() {
        assertEquals(OfficialPlayer.Problem.NOT_ALLOWED, OfficialPlayer.problemOf("150"))
        assertEquals(OfficialPlayer.Problem.GONE, OfficialPlayer.problemOf("100"))
        assertEquals(OfficialPlayer.Problem.OTHER, OfficialPlayer.problemOf("5"))
    }
}

class BackupUpdaterTest {
    private val command = listOf("python", "-m", "yt_dlp", "--js-runtimes", "node")
    private val check = File(Files.createTempDirectory("youthoob-test").toFile(), "check.txt")
    private val installed = mutableListOf<String>()
    private var version = "1.0"

    private fun updater(command: List<String> = this.command, starts: Boolean = true) = BackupUpdater(command, YtDlpLoader(command), check, run = { call ->
        when {
            "pip" in call -> "".also {
                installed += call.drop(call.indexOf(":all:") + 1)
                call.firstOrNull { it.startsWith("yt-dlp==") }?.let { version = it.substringAfter("==") }
            }
            "pypi.org" in call.last() -> "2.0\n"
            "distributions" in call.last() -> "yt-dlp-ejs==0.1\n"
            "requires" in call.last() -> "yt-dlp-ejs==0.2\n"
            else -> if (version == "2.0" && !starts) error("does not start") else "$version\n"
        }
    })

    @Test
    fun `installs a new version with the helper it needs, once a day`() {
        updater().updateIfDue()
        assertEquals(listOf("yt-dlp==2.0", "yt-dlp-ejs==0.2"), installed)
        version = "1.0"
        updater().updateIfDue()
        assertEquals(2, installed.size)
    }

    @Test
    fun `goes back when the new version does not start`() {
        updater(starts = false).updateIfDue()
        assertEquals("1.0", version)
        assertEquals("yt-dlp-ejs==0.1", installed.last())
    }

    @Test
    fun `leaves the current version and other programs alone`() {
        version = "2.0"
        updater().updateIfDue()
        assertTrue(installed.isEmpty())
        check.delete()
        updater(listOf("yt-dlp.exe")).updateIfDue()
        assertFalse(check.exists())
    }
}
