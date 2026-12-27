package youthoob.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import youthoob.shared.Splash

@OptIn(ExperimentalTestApi::class)
class SplashTest {
    @Test fun `the splash goes away by itself in less than a second`() = runComposeUiTest {
        mainClock.autoAdvance = false
        var done = false
        setContent { AppTheme(Settings()) { Splash { done = true } } }
        mainClock.advanceTimeBy(500)
        assertFalse(done)
        mainClock.advanceTimeBy(900)
        assertTrue(done)
    }
}
