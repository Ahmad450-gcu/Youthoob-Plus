package youthoob.core.newpipe

import kotlin.test.Test
import kotlin.test.assertEquals

class ReplayedTest {
    @Test
    fun `finds the graph and nothing behind it`() {
        val graph = """{"markerType":"MARKER_TYPE_HEATMAP","markers":[{"startMillis":"0","durationMillis":"2140","intensityScoreNormalized":1},{"startMillis":"2140","intensityScoreNormalized":0.425},{"intensityScoreNormalized":2.5E-3}],"x":[]}"""
        assertEquals(listOf(1f, 0.425f, 0.0025f), replayedIn("""{"a":[1],$graph,"other":[{"intensityScoreNormalized":0.9}]}"""))
        assertEquals(emptyList(), replayedIn("{}"))
    }
}
