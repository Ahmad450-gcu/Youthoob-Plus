package youthoob.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import java.io.File
import kotlin.concurrent.thread

/** For development: logs how smoothly the window draws. Turned on with -Dyouthoob.frames=true. */
@Composable
fun FrameMeter(log: (String) -> Unit) {
    if (System.getProperty("youthoob.frames") != "true") return
    LaunchedEffect(Unit) {
        while (true) {
            val gaps = ArrayList<Long>()
            val start = withFrameNanos { it }
            var last = start
            while (last - start < 1_000_000_000) {
                val now = withFrameNanos { it }
                gaps += (now - last) / 1_000_000
                last = now
            }
            log("Frames: ${gaps.size} in a second, longest gap ${gaps.max()} ms, ${gaps.count { it > 34 }} over 34 ms")
        }
    }
}

/** For development: with -Dyouthoob.profile=<file>, notes for 20 seconds what the drawing thread is busy with. */
fun startProfiler() {
    val file = System.getProperty("youthoob.profile")?.let(::File) ?: return
    thread(isDaemon = true) {
        Thread.sleep(7_000)
        val drawing = Thread.getAllStackTraces().keys.first { it.name.startsWith("AWT-EventQueue") }
        val own = HashMap<String, Int>()
        val all = HashMap<String, Int>()
        var busy = 0
        val end = System.nanoTime() + 20_000_000_000
        while (System.nanoTime() < end) {
            Thread.sleep(8)
            val names = drawing.stackTrace.map { "${it.className}.${it.methodName}" }
            if (names.isEmpty() || names.any { it.endsWith(".getNextEvent") }) continue
            busy++
            own.merge(names[0], 1, Int::plus)
            names.toSet().forEach { all.merge(it, 1, Int::plus) }
        }
        fun top(counts: Map<String, Int>, size: Int) = counts.entries.sortedByDescending { it.value }.take(size).joinToString("\n") { "${it.value} ${it.key}" }
        file.writeText("busy $busy\n== itself\n${top(own, 30)}\n== with what it calls\n${top(all, 220)}\n")
    }
}
