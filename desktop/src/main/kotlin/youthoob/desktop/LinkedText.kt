package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink

/** Makes web addresses and times such as 1:23 in [text] clickable. */
@Composable
fun linkedText(text: String, onLink: (String) -> Unit, onTime: (Long) -> Unit): AnnotatedString {
    val color = linkColor()
    return remember(text, color) {
        val style = TextLinkStyles(SpanStyle(color = color))
        buildAnnotatedString {
            var end = 0
            for (match in LINK.findAll(text)) {
                val found = match.value.trimEnd('.', ',', ')', '!', '?', ':', ';', '"', '\'')
                append(text, end, match.range.first)
                val action: () -> Unit = if (found.startsWith("http") || found.startsWith("#")) ({ onLink(found) }) else ({ onTime(secondsIn(found)) })
                withLink(LinkAnnotation.Clickable(found, style) { action() }) { append(found) }
                end = match.range.first + found.length
            }
            append(text, end, text.length)
        }
    }
}

/** YouTube's blue, in the shade that suits the theme. */
@Composable
fun linkColor() = if (MaterialTheme.colorScheme.background.red < 0.5f) Color(0xFF3EA6FF) else Color(0xFF065FD4)

internal fun secondsIn(time: String) = time.split(':').fold(0L) { total, part -> total * 60 + part.toLong() }

private val LINK = Regex("https?://\\S+|(?<![\\w#&/])#[\\p{L}\\p{M}\\p{N}_]+|(?<![\\d:])(?:\\d{1,2}:)?[0-5]?\\d:[0-5]\\d(?![\\d:])")
