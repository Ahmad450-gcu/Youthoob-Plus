package youthoob.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import youthoob.shared.QualityKeeper
import youthoob.shared.Turning

/** Parts of the phone's app that need no phone. */
class PhoneHelpersTest {
    @Test
    fun `turning the phone is noticed once`() {
        val turning = Turning()
        assertEquals(listOf(null, null, null, true, null, null, false), listOf(0, 10, 45, 90, 100, 50, 350).map(turning::hear))
        assertEquals(true, turning.hear(270))
        assertNull(turning.hear(-1))
        turning.forget()
        assertEquals(true, turning.hear(270), "a phone that is already on its side counts")
    }

    @Test
    fun `quality goes down after repeated trouble and comes back later`() {
        var now = 0L
        val keeper = QualityKeeper { now }
        keeper.startedVideo()
        assertFalse(keeper.stalled(), "waiting at the start is normal")
        now += 10_000
        assertFalse(keeper.stalled())
        now += 20_000
        assertTrue(keeper.stalled())
        assertEquals(480, keeper.lower(720, listOf(1080, 720, 480, 360, 144)))
        assertEquals(480, keeper.best)
        now += 601_000
        assertEquals(Int.MAX_VALUE, keeper.best)
        assertNull(keeper.lower(240, listOf(240, 144)))
    }

    @Test
    fun `only many lost pictures count`() {
        var now = 10_000L
        val keeper = QualityKeeper { now }
        repeat(3) { assertFalse(keeper.lost(50, 60_000)) }
        assertFalse(keeper.lost(50, 5_000))
        now += 5_000
        assertTrue(keeper.lost(50, 5_000))
        keeper.settle()
        assertFalse(keeper.lost(50, 1_000), "a jump loses pictures too")
    }
}
