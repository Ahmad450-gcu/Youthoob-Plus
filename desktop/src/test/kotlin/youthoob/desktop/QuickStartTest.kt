package youthoob.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuickStartTest {
    @Test
    fun `the copy that records shows no picture and writes the archive`() {
        val settings = "[JavaOptions]\njava-options=-XX:SharedArchiveFile=\$APPDIR/app.jsa\njava-options=-Xmx512m\njava-options=-splash:\$APPDIR/resources/splash.png\n"
        assertEquals(
            "[JavaOptions]\njava-options=-XX:ArchiveClassesAtExit=\$APPDIR/app.jsa\njava-options=-Xmx512m\njava-options=-Dcompose.aot.training-run=true\n",
            QuickStart.recording(settings),
        )
    }

    @Test
    fun `an archive of another version or folder does not count`() {
        val folder = Files.createTempDirectory("quick").toFile()
        val program = folder.resolve("Youthoob.exe").apply { writeText("x") }
        val app = folder.resolve("app").apply { mkdirs() }
        app.resolve("app.jsa").writeText("archive")
        fun of(version: String) = QuickStart(program, version, folder.resolve("work")) {}
        assertFalse(of("1.5.0").ready)
        app.resolve("app.jsa.txt").writeText("1.5.0 ${program.absolutePath} ${program.lastModified()}")
        assertTrue(of("1.5.0").ready)
        assertFalse(of("1.6.0").ready)
        folder.deleteRecursively()
    }
}
