package youthoob.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import youthoob.shared.AppUpdates
import youthoob.shared.WebFile

class UpdateTest {
    private val folder = createTempDirectory("update").toFile()
    private val program = ByteArray(200_000) { (it * 7).toByte() }
    private val asked = ArrayList<Pair<String, Long>>()
    private var sent = program

    @AfterTest fun clean() {
        folder.deleteRecursively()
    }

    private fun sum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun release(version: String, vararg files: String, digest: String = "sha256:" + sum(program), draft: Boolean = false, site: String = "https://github.com/Ahmad450-gcu/Youthoob-Plus") =
        """{"tag_name":"v$version","draft":$draft,"prerelease":false,"assets":[${files.joinToString(",") {
            """{"browser_download_url":"$site/releases/download/v$version/$it","size":${program.size},"digest":"$digest"}"""
        }}]}"""

    private fun updates(version: String?, vararg releases: String, stream: (Long) -> InputStream = { ByteArrayInputStream(sent, it.toInt(), sent.size) }) =
        AppUpdates(version, ".exe", folder, open = { url, from ->
            asked += url to from
            if ("api.github.com" in url) WebFile("[${releases.joinToString(",")}]".byteInputStream(), false) else WebFile(stream(from), from > 0)
        })

    @Test fun `finds the newest version that has a file for Windows`() = runBlocking {
        val updates = updates(
            "1.1.0", release("1.3.0", "Youthoob-1.3.0.apk"), release("1.9.0", "a.exe", draft = true), release("1.2.0", "a.apk", "Youthoob-1.2.0.exe"), release("1.10.0", "b.exe", site = "https://example.com"),
            release("1.0.0", "Youthoob-1.0.0.exe"),
        )
        updates.check()
        assertEquals("1.2.0", updates.found?.version)
        // Not again within half a day, unless the user asks.
        updates.check()
        assertEquals(1, asked.size)
        updates.check(byUser = true)
        assertEquals(2, asked.size)
    }

    @Test fun `says nothing while the newest version runs`() = runBlocking {
        val updates = updates("1.2.0", release("1.2.0", "Youthoob-1.2.0.exe"))
        updates.check(byUser = true)
        assertNull(updates.found)
        assertEquals("You have the newest version.", updates.message)
        val development = updates(null, release("9.0.0", "Youthoob-9.0.0.exe"))
        asked.clear()
        development.check(byUser = true)
        assertTrue(asked.isEmpty())
    }

    @Test fun `a download that stopped goes on from there`() = runBlocking {
        var broken = true
        val updates = updates("1.1.0", release("1.2.0", "Youthoob-1.2.0.exe")) { from ->
            val rest = ByteArrayInputStream(sent, from.toInt(), sent.size)
            if (!broken) rest else object : InputStream() {
                var left = 100_000
                override fun read() = throw IOException()
                override fun read(bytes: ByteArray, start: Int, length: Int): Int {
                    if (left == 0) throw IOException("gone")
                    return rest.read(bytes, start, minOf(length, left)).also { left -= it }
                }
            }
        }
        updates.check()
        updates.download()
        assertNull(updates.ready)
        assertNull(updates.progress)
        assertTrue("stopped" in updates.message!!)
        broken = false
        updates.download()
        assertEquals(100_000L, asked.last().second)
        assertEquals("Youthoob-1.2.0.exe", updates.ready?.name)
        assertContentEquals(program, updates.ready!!.readBytes())
    }

    @Test fun `a damaged download is thrown away`() = runBlocking {
        sent = program.copyOf().also { it[5]++ }
        val updates = updates("1.1.0", release("1.2.0", "Youthoob-1.2.0.exe"))
        updates.check()
        updates.download()
        assertNull(updates.ready)
        assertTrue(folder.listFiles().orEmpty().isEmpty())
    }

    @Test fun `a file without a checksum is not offered, and old files go away`() = runBlocking {
        val old = File(folder, "Youthoob-1.1.0.exe").apply { writeText("old") }
        val updates = updates("1.1.0", release("1.2.0", "Youthoob-1.2.0.exe", digest = ""))
        updates.check()
        assertNull(updates.found)
        assertFalse(old.exists())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `the notice downloads and then installs`() = runComposeUiTest {
        val updates = updates("1.1.0", release("1.2.0", "Youthoob-1.2.0.exe"))
        runBlocking { updates.check() }
        var installed: File? = null
        setContent { AppTheme(Settings()) { UpdateNotice(updates, CoroutineScope(Dispatchers.Default)) { installed = it } } }
        onNodeWithText("Youthoob+ 1.2.0 is available. You have 1.1.0.").assertIsDisplayed()
        onNodeWithText("Download", substring = true).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Update now")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Update now").performClick()
        assertEquals("Youthoob-1.2.0.exe", installed?.name)
        onNodeWithContentDescription("Later").performClick()
        waitForIdle()
        onNodeWithText("Update now").assertDoesNotExist()
    }

    @Test fun `the commands wait for the app and name no folder of the user`() {
        val commands = updateCommands("Youthoob-1.2.0.exe", 4321)
        assertTrue("PID eq 4321" in commands)
        assertTrue("\"%~dp0Youthoob-1.2.0.exe\" /passive /norestart\r\n" in commands)
        assertFalse("Users" in commands)
    }
}
