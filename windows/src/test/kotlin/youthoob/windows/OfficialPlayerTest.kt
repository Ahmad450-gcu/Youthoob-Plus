package youthoob.windows

import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun `only pages of Google and YouTube open in the sign-in window`() {
        for (good in listOf("https://accounts.google.com/v3/signin", "https://www.youtube.com/signin?next=/", "https://accounts.google.com.pk/accounts/SetSID", "https://gds.google.com/web"))
            assertTrue(WebAccount.isGooglePage(good), good)
        for (bad in listOf("http://accounts.google.com/", "https://google.com.evil.example/", "https://notyoutube.com/", "https://evil.example/?a=.google.com", "https://accounts.google.evil.com/", "https://accounts.google.com@evil.example/"))
            assertTrue(!WebAccount.isGooglePage(bad), bad)
    }

    @Test
    fun `knows YouTube's reasons for not playing`() {
        assertEquals(OfficialPlayer.Problem.NOT_ALLOWED, OfficialPlayer.problemOf("150"))
        assertEquals(OfficialPlayer.Problem.GONE, OfficialPlayer.problemOf("100"))
        assertEquals(OfficialPlayer.Problem.OTHER, OfficialPlayer.problemOf("5"))
    }
}
