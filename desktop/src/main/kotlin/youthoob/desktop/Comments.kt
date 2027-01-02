package youthoob.desktop

import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.mutableFloatStateOf
import youthoob.shared.threadStart
import youthoob.shared.threadBranch
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import youthoob.core.Comment
import youthoob.core.formatCount
import youthoob.core.shortAge

@Composable
fun Comments(list: CommentList, state: AppState, watch: Screen.Watch, onTime: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(
            when {
                list.disabled -> "Comments are turned off."
                list.started && list.comments.isEmpty() && !list.hasMore -> "No comments yet."
                else -> list.total?.let { "%,d ${if (it == 1L) "Comment" else "Comments"}".format(it) } ?: "Comments"
            },
            style = MaterialTheme.typography.titleLarge,
        )
            if (list.started && !list.disabled) SortMenu(watch, state)
        }
        if (list.started && !list.disabled) Row(Modifier.padding(top = 8.dp, bottom = 16.dp)) { OwnComment(list, state) }
        CommentLines(list, state, 36.dp, onTime)
    }
}

/** The user's picture, and the line to write a comment in. */
@Composable
internal fun OwnComment(list: CommentList, state: AppState) {
    ChannelPicture(state.accountPicture, state.commentName?.removePrefix("@") ?: "You", 24.dp)
    Spacer(Modifier.width(12.dp))
    CommentBox(list, null, state)
}

/** All comments that have been loaded, and what is happening with the rest. */
@Composable
internal fun CommentLines(list: CommentList, state: AppState, pictureSize: Dp, onTime: (Long) -> Unit) {
    CommentItems(list, state, pictureSize, onTime)
    Box(Modifier.fillMaxWidth().padding(bottom = 24.dp), Alignment.Center) {
        val error = list.error
        if (list.loading) CircularProgressIndicator() else if (error != null) ErrorMessage(error) { state.loadMore(list) }
    }
}

@Composable
internal fun SortMenu(watch: Screen.Watch, state: AppState, named: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = if (named) 24.dp else 0.dp)) {
        Row(Modifier.clip(RoundedCornerShape(18.dp)).clickable { open = true }.padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Sort, if (named) null else "Sort by")
            if (named) Text("Sort by", style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(open, { open = false }) {
            for ((newest, name) in listOf(false to "Top", true to "Newest")) {
                DropdownMenuItem({ Text(name, fontWeight = if (watch.newestComments == newest) FontWeight.Bold else null) }, {
                    open = false
                    state.sortComments(watch, newest)
                })
            }
        }
    }
}

@Composable
private fun CommentItems(list: CommentList, state: AppState, pictureSize: Dp, onTime: (Long) -> Unit, back: Dp? = null) {
    val color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
    val shown = list.comments.take(fewAtATime(list.comments.size, first = 2))
    shown.forEachIndexed { place, comment ->
        key(comment.id) {
            // The line to the next reply runs through the space between them, so that belongs to the reply.
            if (back == null) CommentItem(comment, list, state, pictureSize, onTime)
            else Box(Modifier.threadBranch(color, back, 14.dp + pictureSize / 2, last = place == shown.lastIndex && !list.hasMore && !list.loading).padding(top = 14.dp)) { CommentItem(comment, list, state, pictureSize, onTime) }
        }
    }
}

@Composable
private fun CommentItem(comment: Comment, list: CommentList, state: AppState, pictureSize: Dp, onTime: (Long) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    var replying by remember { mutableStateOf(false) }
    val openAuthor = Modifier.channelLink(comment.authorId, state)
    val line = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
    var repliesAt by remember { mutableFloatStateOf(0f) }
    val gap = if (pictureSize < 30.dp) 12.dp else 16.dp
    Row(if (comment.replies == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().threadStart(line, pictureSize, button = 40.dp) { if (list.threads[comment.id] != null) repliesAt else null }) {
        Box(openAuthor) { ChannelPicture(comment.avatarUrl, comment.author.removePrefix("@"), pictureSize) }
        Spacer(Modifier.width(gap))
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            if (comment.pinned) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.PushPin, null, Modifier.size(14.dp), tint = muted)
                    Text(" Pinned", color = muted, style = small)
                }
            }
            Row(Modifier.padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    comment.author,
                    if (comment.byCreator) {
                        openAuthor.background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp)
                    } else {
                        openAuthor
                    },
                    style = small, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
                Text("  ${comment.published?.let(::shortAge).orEmpty()}", color = muted, style = small, maxLines = 1)
            }
            CommentText(comment.text, state, onTime)
            Row(Modifier.padding(top = 2.dp).offset(x = (-8).dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ state.likeCommentInBrowser(list.videoId, comment) }, Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.ThumbUp, "Like on youtube.com", Modifier.size(16.dp))
                }
                if (comment.likes > 0) Text(formatCount(comment.likes), color = muted, style = small)
                Spacer(Modifier.width(8.dp))
                IconButton({ state.likeCommentInBrowser(list.videoId, comment) }, Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.ThumbDown, "Dislike on youtube.com", Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).clickable { replying = !replying }.padding(horizontal = 12.dp), Alignment.Center) {
                    Text("Reply", style = MaterialTheme.typography.labelMedium)
                }
                if (comment.hearted) {
                    Spacer(Modifier.width(16.dp))
                    Icon(Icons.Default.Favorite, "Liked by the creator", Modifier.size(16.dp), tint = Color(0xFFFF0033))
                }
            }
            if (replying) CommentBox(list, comment, state) { replying = false }
            list.ownReplies[comment.id]?.forEach { reply ->
                Row(Modifier.padding(top = 6.dp)) {
                    ChannelPicture(state.accountPicture, "You", 24.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("You  just now", color = muted, style = small)
                        Text(reply.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val thread = list.threads[comment.id]
            if (comment.replies != null) {
                val name = if (comment.replyCount > 0) "${formatCount(comment.replyCount.toLong())} ${if (comment.replyCount == 1) "reply" else "replies"}" else "Replies"
                val bright = MaterialTheme.colorScheme.onBackground
                Row(
                    Modifier.padding(top = 8.dp).offset(x = (-16).dp).height(40.dp).clip(RoundedCornerShape(20.dp)).clickable { state.toggleReplies(list, comment) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, Modifier.padding(end = 6.dp), color = bright, style = MaterialTheme.typography.titleSmall)
                    Icon(if (thread != null) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = bright)
                }
            }
            if (thread != null) {
                val back = pictureSize / 2 + gap
                Column(Modifier.fillMaxWidth().onPlaced { repliesAt = it.positionInParent().y }.padding(bottom = 10.dp)) {
                    CommentItems(thread, state, 24.dp, onTime, back)
                    val error = thread.error
                    when {
                        thread.loading -> CircularProgressIndicator(Modifier.padding(top = 14.dp).size(24.dp))
                        error != null -> ErrorMessage(error) { state.loadMore(thread) }
                        thread.hasMore -> TextButton({ state.loadMore(thread) }, Modifier.threadBranch(line, back, 24.dp, last = true)) { Text("Show more replies", color = Color(0xFF3EA6FF)) }
                    }
                }
            }
        }
    }
}

/** Where the user writes a comment, or a reply to [replyTo]. */
@Composable
private fun CommentBox(list: CommentList, replyTo: Comment?, state: AppState, onClose: () -> Unit = {}) {
    // A reply to a reply goes in the same thread, so it names the person.
    var text by remember { mutableStateOf(if (replyTo != null && '.' in replyTo.id) "${replyTo.author} " else "") }
    var active by remember { mutableStateOf(replyTo != null) }
    val focus = LocalFocusManager.current
    fun close() {
        text = ""
        active = false
        list.postError = null
        focus.clearFocus()
        onClose()
    }
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    Column(Modifier.fillMaxWidth()) {
        val colors = MaterialTheme.colorScheme
        BasicTextField(
            text, { text = it },
            Modifier.fillMaxWidth().padding(vertical = 2.dp).onFocusChanged {
                state.typing = it.isFocused
                if (it.isFocused) active = true
            },
            enabled = !list.posting, maxLines = 8, cursorBrush = SolidColor(colors.onBackground),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground),
        ) { line ->
            Box {
                if (text.isEmpty()) Text(if (replyTo == null) "Add a comment..." else "Add a reply...", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                line()
            }
        }
        if (active) HorizontalDivider(Modifier.padding(top = 4.dp), color = colors.onBackground)
        if (!active) return@Column
        list.postError?.let { error ->
            Text(error, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
            Row {
                if (list.needsChannel) TextButton(state::createChannel) { Text("Create a channel") }
                TextButton({ state.commentInBrowser(list.videoId, text) }) { Text("Copy the text and open youtube.com") }
            }
        }
        if (!state.commentsReady) {
            Text(if (state.websiteSignedIn != null) "Sign in on YouTube's own page to write comments. You only do this once." else "Writing comments needs a one-time setup.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton(state::openCommentSetup) { Text(if (state.websiteSignedIn != null) "Sign in" else "Set up commenting") }
                TextButton({ state.commentInBrowser(list.videoId, text) }) { Text("Comment on youtube.com instead") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End, Alignment.CenterVertically) {
            if (state.commentsReady) {
                Text("As ${state.commentName ?: "your channel"}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(::close, enabled = !list.posting) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button({ state.postComment(list, text, replyTo, ::close) }, enabled = text.isNotBlank() && !list.posting && state.commentsReady) {
                Text(if (list.posting) "Posting..." else if (replyTo == null) "Comment" else "Reply")
            }
        }
    }
}

@Composable
private fun CommentText(text: String, state: AppState, onTime: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var isLong by remember { mutableStateOf(false) }
    SelectionContainer {
        Text(
            linkedText(text, state::openLink, onTime), style = MaterialTheme.typography.bodyMedium,
            maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (it.hasVisualOverflow) isLong = true },
        )
    }
    if (isLong) {
        Text(
            if (open) "Show less" else "Read more",
            Modifier.clip(RoundedCornerShape(4.dp)).clickable { open = !open },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        )
    }
}
