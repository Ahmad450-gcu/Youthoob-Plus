package youthoob.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** A page that is longer than the window, with the scrollbar at the edge of the window. [inside] is for the content. */
@Composable
fun ScrollingPage(inside: Modifier, arrangement: Arrangement.Vertical = Arrangement.Top, scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).then(inside), arrangement, content = content)
    EdgeScrollbar(scroll)
}

@Composable
fun BoxScope.EdgeScrollbar(scroll: ScrollState) = VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())

@Composable
fun BoxScope.EdgeScrollbar(scroll: LazyListState) = VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())
