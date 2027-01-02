package youthoob.desktop

import java.io.File

/**
 * Makes the app open faster. Java can keep its loaded classes in an archive, but one made while packaging only works in
 * the folder where it was made. So each computer makes its own, once for every version: a second copy of the app runs
 * hidden for a moment, with an empty data folder and a low priority, and Java writes the archive when it ends.
 */
class QuickStart(private val program: File, version: String, private val work: File, private val log: (String) -> Unit) {
    private val app = File(program.parentFile, "app")
    private val archive = File(app, "app.jsa")
    private val note = File(app, "app.jsa.txt")
    private val copy = File(program.parentFile, "$COPY.exe")
    private val copySettings = File(app, "$COPY.cfg")
    private val key = "$version ${program.absolutePath} ${program.lastModified()}"

    val ready: Boolean get() = archive.isFile && note.isFile && note.readText() == key

    fun makeIfMissing() {
        runCatching {
            copy.delete()
            copySettings.delete()
            if (ready) return
            note.delete()
            archive.delete()
            if (archive.exists()) return
            program.copyTo(copy, overwrite = true)
            copySettings.writeText(recording(File(app, program.nameWithoutExtension + ".cfg").readText()))
            work.deleteRecursively()
            work.mkdirs()
            // Before the archive is written, so that the computer's next start knows it even if this app closes first.
            // Java itself refuses an archive that was not finished.
            val process = ProcessBuilder("cmd.exe", "/d", "/c", "start", "\"\"", "/low", "/b", "/wait", copy.absolutePath)
                .directory(program.parentFile).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .apply { environment()["APPDATA"] = work.absolutePath }.start()
            note.writeText(key)
            process.waitFor()
            copy.delete()
            copySettings.delete()
            work.deleteRecursively()
            if (!archive.isFile) note.delete()
            log(if (archive.isFile) "Prepared a faster start" else "The faster start could not be prepared")
        }.onFailure { log("The faster start could not be prepared: $it") }
    }

    companion object {
        private const val COPY = "Youthoob start"

        /** The settings of the program, changed so that it records instead of using an archive, and shows no picture. */
        internal fun recording(settings: String): String = settings.trimEnd().lines().mapNotNull {
            when {
                "-splash:" in it -> null
                "-XX:SharedArchiveFile=" in it -> it.replace("SharedArchiveFile", "ArchiveClassesAtExit")
                else -> it
            }
        }.plus("java-options=-Dcompose.aot.training-run=true").joinToString("\n", postfix = "\n")
    }
}
