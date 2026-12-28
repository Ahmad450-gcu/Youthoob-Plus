package youthoob.desktop

import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import youthoob.core.Comment
import youthoob.core.CommentPage
import youthoob.shared.pageBackground

@OptIn(ExperimentalTestApi::class)
class ThreadTest {
    private val state = appState(FakeSource())

    @Test
    fun `lines lead to every reply`() = runComposeUiTest {
        val long = "A longer reply that needs more than one line, because whoever wrote it had a lot to say about the best part of this video and did not stop."
        val replies = CommentPage(listOf(Comment("c.1", "@two", "A reply", published = "2 days ago", likes = 12), Comment("c.2", "@High Trails", long, byCreator = true), Comment("c.3", "@four", "The last one so far")), next = { CommentPage(listOf(Comment("c.4", "@five", "One more")), next = null) })
        val list = CommentList("video") {
            CommentPage(listOf(Comment("c", "@one", "See 1:05 for the best part", published = "3 weeks ago", likes = 1_200, pinned = true, hearted = true, replyCount = 4, replies = { replies }), Comment("d", "@six", "Another one", replyCount = 2, replies = { replies })), next = null)
        }
        setContent {
            AppTheme(state.settings.current) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    Box(Modifier.pageBackground(MaterialTheme.colorScheme.background).padding(16.dp).width(620.dp)) { Column { CommentLines(list, state, 36.dp) {} } }
                }
            }
        }
        runOnUiThread { state.loadMore(list) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("4 replies").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("4 replies").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Show more replies").fetchSemanticsNodes().isNotEmpty() }
        save("thread-more")
        onNodeWithText("Show more replies").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("One more").fetchSemanticsNodes().isNotEmpty() }
        save("thread-all")
    }

    @Test
    fun `the graph of replayed parts stands on the line, below the preview`() = runComposeUiTest {
        val pointer = androidx.compose.foundation.interaction.MutableInteractionSource()
        val replayed = List(100) { (kotlin.math.sin(it / 7.0) / 2 + 0.5).toFloat() * if (it in 55..65) 1f else 0.6f }
        setContent {
            AppTheme(state.settings.current) {
                Box(Modifier.padding(top = 40.dp).width(700.dp)) { Timeline(40.0, 200.0, 90.0, listOf(youthoob.core.Chapter("The best part", 0)), listOf(youthoob.core.Skip(150.0, 170.0), youthoob.core.Skip(0.0, 10.0, youthoob.core.SkipKind.INTRO)), null, {}, {}, pointer = pointer, replayed = replayed) }
            }
        }
        onNodeWithContentDescription("Timeline").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(400f, 10f)) }
        kotlinx.coroutines.runBlocking { pointer.emit(androidx.compose.foundation.interaction.HoverInteraction.Enter()) }
        save("replayed")
        onNodeWithText("The best part").assertExists()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.save(name: String) {
        waitForIdle()
        val folder = File("build/looks").apply { mkdirs() }
        ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }
}
