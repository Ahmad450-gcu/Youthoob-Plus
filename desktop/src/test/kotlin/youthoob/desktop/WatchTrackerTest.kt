package youthoob.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import youthoob.core.WatchReport
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import youthoob.shared.WatchTracker

class WatchTrackerTest {
    private val sent = mutableListOf<String>()
    private val logged = mutableListOf<String>()
    private val report = object : WatchReport {
        override fun started(at: Double) { sent += "started $at" }
        override fun watched(from: Double, to: Double) { sent += "$from-$to" }
    }
    private val tracker = WatchTracker("a", { report }, CoroutineScope(Dispatchers.Unconfined), logged::add)

    private fun watch(seconds: IntRange, speed: Double = 1.0) = seconds.forEach { tracker.update(it * speed, speed, playing = true) }

    @Test
    fun `reports in parts while watching, and the rest at the end`() {
        watch(0..45)
        tracker.finish()
        tracker.finish()
        assertEquals(listOf("started 0.0", "0.0-20.0", "20.0-40.0", "40.0-45.0"), sent)
    }

    @Test
    fun `leaves out skipped and paused parts`() {
        watch(0..5)
        watch(100..105)
        tracker.update(105.0, 1.0, playing = false)
        watch(105..108)
        tracker.finish()
        assertEquals(listOf("started 0.0", "0.0-5.0", "100.0-105.0", "105.0-108.0"), sent)
    }

    @Test
    fun `fast playback is not mistaken for skipping`() {
        watch(0..5, speed = 4.0)
        assertEquals(listOf("started 0.0", "0.0-20.0"), sent)
    }

    @Test
    fun `sends nothing more after being switched off`() {
        watch(0..5)
        tracker.stop()
        tracker.finish()
        assertEquals(listOf("started 0.0"), sent)
    }

    @Test
    fun `a failed report is only logged`() {
        val failing = WatchTracker("a", { throw IOException("refused") }, CoroutineScope(Dispatchers.Unconfined), logged::add)
        (0..25).forEach { failing.update(it.toDouble(), 1.0, playing = true) }
        assertEquals(1, logged.size)
    }
}
