package youthoob.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import youthoob.desktop.SyncKeeper.Help

class SyncKeeperTest {
    private var time = 0L
    private val keeper = SyncKeeper { time }

    /** Checks five times a second, as the player does, and returns the help it asked for. */
    private fun play(seconds: Double, needed: Double, behind: Double) = (1..(seconds * 5).toInt()).map {
        time += 200
        keeper.check(needed, behind)
    }.filter { it != Help.NONE }

    @Test
    fun `leaves a normal video alone`() {
        keeper.started(fast = false)
        assertTrue(play(60.0, needed = 60.0, behind = 0.02).isEmpty())
        assertFalse(keeper.startsFast(1.0, skipsSilence = false))
    }

    @Test
    fun `gets the faster decoder once when the speed goes up`() {
        keeper.started(fast = false)
        play(5.0, needed = 60.0, behind = 0.0)
        assertEquals(listOf(Help.FASTER_DECODER), play(20.0, needed = 150.0, behind = 0.02))
        // The next video starts quickly again at the normal speed, and with the faster decoder at a high one.
        assertFalse(keeper.startsFast(1.0, skipsSilence = false))
        assertTrue(keeper.startsFast(2.5, skipsSilence = false))
        assertTrue(keeper.startsFast(1.0, skipsSilence = true))
    }

    @Test
    fun `helps a busy laptop that falls behind at normal speed, and remembers it`() {
        keeper.started(fast = false)
        assertEquals(listOf(Help.FASTER_DECODER), play(6.0, needed = 60.0, behind = 0.2))
        assertTrue(keeper.startsFast(1.0, skipsSilence = false))
    }

    @Test
    fun `catches up when even the faster decoder is far behind, but not all the time`() {
        keeper.started(fast = true)
        val helps = play(10.0, needed = 240.0, behind = 2.0)
        assertTrue(helps.isNotEmpty() && helps.all { it == Help.CATCH_UP } && helps.size <= 3, "$helps")
    }

    @Test
    fun `a single late moment is no reason to act`() {
        keeper.started(fast = false)
        play(3.0, needed = 30.0, behind = 0.0)
        assertTrue(play(0.4, needed = 30.0, behind = 0.5).isEmpty())
        assertTrue(play(3.0, needed = 30.0, behind = 0.0).isEmpty())
    }
}
