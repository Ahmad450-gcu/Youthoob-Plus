package youthoob.desktop

import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import youthoob.shared.Skin
import youthoob.shared.glassCircle
import youthoob.shared.skinPanel
import youthoob.shared.LocalSkin
import youthoob.shared.AppMark
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.input.key.key
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay
import youthoob.core.Feed
import youthoob.shared.SearchIcon

/** The bar at the top, with the search box in the middle, as on youtube.com. */
@Composable
fun TopBar(state: AppState, onMenu: (() -> Unit)?, onTyping: (Boolean) -> Unit) {
    val skin = LocalSkin.current
    val place = if (skin?.floats != true) Modifier.topBarLook(skin).fillMaxWidth().height(56.dp).background(skin?.bar ?: MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)
    else Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp).fillMaxWidth().height(48.dp).padding(horizontal = 12.dp)
    Row(
        place,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.widthIn(min = 220.dp), verticalAlignment = Alignment.CenterVertically) { MenuAndLogo(state, onMenu) }
        val cinema = inCinema()
        if (cinema && LocalWindowInfo.current.containerSize.width / LocalDensity.current.density >= 1180) PageNames(state)
        // A browser has a button for this. Its place stays free, so that the search box does not move.
        Box(Modifier.size(40.dp)) {
            if (state.canGoBack) IconButton(state::back, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.glassCircle()) }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            // Puts the box where it is on youtube.com, which has more buttons on its right.
            val rest = if (cinema) 0.dp else (maxWidth - SearchWidth).coerceIn(0.dp, 112.dp)
            Box(Modifier.fillMaxWidth().padding(end = rest), Alignment.Center) { SearchBox(state, onTyping) }
        }
        Row(Modifier.widthIn(min = if (cinema) 120.dp else 225.dp), Arrangement.End, Alignment.CenterVertically) {
            if (state.signedIn) {
                NotificationBell(state)
                LaunchedEffect(Unit) { state.loadOwner() }
                Spacer(Modifier.width(8.dp))
                AccountMenu(state) {
                    if (state.incognito) Icon(Icons.Outlined.VisibilityOff, "Your account, incognito", Modifier.size(24.dp)) else Icon(Icons.Default.AccountCircle, "Your account", Modifier.size(32.dp))
                    if (!state.incognito) state.accountPicture?.let { AsyncImage(it, null, Modifier.size(32.dp).clip(CircleShape), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) }
                }
            } else {
                AccountMenu(state) { Icon(Icons.Default.MoreVert, "Settings and more", Modifier.glassCircle()) }
                Row(
                    Modifier.height(36.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClick = state::openSignIn).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.AccountCircle, null, Modifier.size(24.dp), tint = callToAction())
                    Text("Sign in", color = callToAction(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun MenuAndLogo(state: AppState, onMenu: (() -> Unit)?) {
    if (onMenu != null) {
        IconButton(onMenu, Modifier.size(40.dp)) { Icon(Icons.Default.Menu, "Menu", Modifier.glassCircle()) }
        Spacer(Modifier.width(8.dp))
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { state.openFeed(Feed.HOME) }.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppMark(31.dp, accentColor(state.settings.current.accent))
        Spacer(Modifier.width(6.dp))
        Text("Youthoob", style = MaterialTheme.typography.titleLarge, letterSpacing = (-0.6).sp)
        // Red would be lost in the warm light behind it.
        Text("+", color = if (LocalSkin.current?.floats == true) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
    }
}

/** What sets the bar apart from the page below it. */
private fun Modifier.topBarLook(skin: Skin?) = when (skin?.kind) {
    Skin.Kind.PAPER -> zIndex(1f).shadow(6.dp, ambientColor = Color(0x5523282F), spotColor = Color(0x5523282F))
    Skin.Kind.AURORA -> drawWithContent {
        drawContent()
        drawRect(skin.edge, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
    }
    else -> this
}

/** With the space that the sign in front of the text takes while typing. */
private val SearchWidth = 632.dp

/** The menu behind the account picture. */
@Composable
private fun AccountMenu(state: AppState, icon: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var appearance by remember(open) { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.size(40.dp)) { icon() }
        DropdownMenu(open, { open = false }, Modifier.width(300.dp), offset = DpOffset(0.dp, 8.dp), shape = RoundedCornerShape(12.dp)) {
            @Composable
            fun entry(text: String, icon: ImageVector, action: () -> Unit) = MenuEntry(text, {
                open = false
                action()
            }, icon = { Icon(icon, null) })
            @Composable
            fun line() = HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f))
            if (appearance) {
                MenuEntry("Appearance", { appearance = false }, icon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") })
                line()
                ThemeChoice.entries.forEach { theme ->
                    MenuEntry(theme.label, {
                        open = false
                        state.settings.update { it.copy(theme = theme) }
                    }, icon = { if (theme == state.settings.current.theme) Icon(Icons.Default.Check, "Chosen") })
                }
                return@DropdownMenu
            }
            if (state.signedIn) {
                entry("Your videos and lists", Icons.Outlined.AccountCircle, state::openYou)
                entry(if (state.incognito) "Turn off Incognito" else "Turn on Incognito", Icons.Outlined.VisibilityOff, state::switchIncognito)
                entry("Sign out", Icons.AutoMirrored.Outlined.Logout, state::signOut)
                line()
            }
            if (state.settings.current.layout.hasThemes) MenuEntry(
                "Appearance: ${state.settings.current.theme.label}", { appearance = true },
                icon = { Icon(Icons.Outlined.DarkMode, null) }, after = { Icon(Icons.Default.ChevronRight, null) },
            )
            entry("Keyboard shortcuts", Icons.Outlined.Keyboard) { state.showsShortcuts = true }
            line()
            entry("Settings", Icons.Outlined.Settings, state::openSettings)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SearchBox(state: AppState, onTyping: (Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    /** The highlighted suggestion, chosen with the mouse or the arrow keys. */
    var selected by remember { mutableIntStateOf(-1) }
    var width by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
    val dark = colors.background.luminance() < 0.5f
    val skin = LocalSkin.current
    val glass = skin?.floats == true
    val outline = skin?.edge ?: if (dark) Color(0xFF303030) else Color(0xFFCCCCCC)
    val wantsFocus = remember { FocusRequester() }
    LaunchedEffect(state.searchWanted) { if (state.searchWanted > 0) wantsFocus.requestFocus() }

    fun close() {
        suggestions = emptyList()
        selected = -1
    }

    fun submit(query: String) {
        text = query
        close()
        focus.clearFocus()
        state.submit(query)
    }

    // Shows what the open results are for, also after going back to them or following a hashtag. Home starts afresh.
    val screen = state.screen
    LaunchedEffect(screen) {
        if (focused) return@LaunchedEffect
        if (screen is Screen.Results) text = screen.query else if ((screen as? Screen.FeedPage)?.feed == Feed.HOME) text = ""
    }

    LaunchedEffect(state.searchLeft) {
        if (state.searchLeft > 0) {
            close()
            focus.clearFocus()
        }
    }

    LaunchedEffect(text, focused) {
        delay(200)
        // A click on a suggestion can take the focus away first, so the list outlives the focus for a moment.
        if (!focused || text.length < 2 || text.startsWith("http")) {
            close()
        } else {
            suggestions = state.suggestions(text).take(10)
            selected = -1
        }
    }

    // While typing, the box grows to the left to make room for the sign.
    Row(Modifier.widthIn(max = SearchWidth).fillMaxWidth().onGloballyPositioned { state.searchArea = it.boundsInRoot() }) {
        if (!focused) Spacer(Modifier.width(32.dp))
        // In Glass both halves lie on one pane.
        Row(Modifier.weight(1f).then(if (glass) Modifier.skinPanel(20.dp).then(if (focused) Modifier.border(1.dp, skin!!.accent, CircleShape) else Modifier) else Modifier)) {
        Box(Modifier.weight(1f).onSizeChanged { width = it.width }) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).clip(shape).then(if (glass) Modifier else Modifier.background(skin?.button ?: if (dark) Color(0xFF121212) else Color.White)
                .border(1.dp, if (focused) Color(0xFF1C62B9) else outline, shape)).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (focused) Icon(SearchIcon, null, Modifier.padding(end = 14.dp).size(20.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text("Search", maxLines = 1, color = colors.onSurfaceVariant)
                BasicTextField(
                    text, { text = it },
                    Modifier.fillMaxWidth().focusRequester(wantsFocus).onFocusChanged {
                        focused = it.isFocused
                        state.searching = it.isFocused
                        onTyping(it.isFocused)
                    }.onPreviewKeyEvent { event ->
                        if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                            if (event.type == KeyEventType.KeyDown) submit(suggestions.getOrNull(selected) ?: text)
                            return@onPreviewKeyEvent true
                        }
                        val step = when (event.key) {
                            Key.DirectionDown -> 1
                            Key.DirectionUp -> -1
                            Key.Escape -> 0
                            else -> return@onPreviewKeyEvent false
                        }
                        if (event.type == KeyEventType.KeyDown) {
                            if (step == 0) {
                                close()
                                focus.clearFocus()
                            } else if (suggestions.isNotEmpty()) {
                                // One place more than there are suggestions, for the typed text itself.
                                selected = Math.floorMod(selected + 1 + step, suggestions.size + 1) - 1
                            }
                        }
                        true
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                )
            }
            if (text.isNotEmpty()) IconButton({ text = "" }) { Icon(Icons.Default.Close, "Clear") }
        }
        if (suggestions.isNotEmpty()) {
            Popup(offset = IntOffset(0, with(density) { 44.dp.roundToPx() })) {
                Column(
                    Modifier.width(with(density) { width.toDp() }).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerLow)
                        .then(if (dark && skin == null) Modifier else Modifier.border(1.dp, outline, RoundedCornerShape(12.dp))).padding(8.dp),
                ) {
                    suggestions.forEachIndexed { index, suggestion ->
                        Row(
                            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (index == selected) colors.onSurface.copy(alpha = 0.1f) else Color.Transparent)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .onPointerEvent(PointerEventType.Enter) { selected = index }
                                .onPointerEvent(PointerEventType.Move) { selected = index }
                                .onPointerEvent(PointerEventType.Exit) { if (selected == index) selected = -1 }
                                // Acts when the button goes down, so that nothing can close the list in between.
                                .onPointerEvent(PointerEventType.Press) { submit(suggestion) }
                                .semantics { isHighlighted(index == selected) }
                                .padding(start = 16.dp, end = 28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(SearchIcon, null, Modifier.size(20.dp), tint = colors.onSurface)
                            Spacer(Modifier.width(14.dp))
                            Text(suggestionText(suggestion, text), color = colors.onSurface, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        }
        Box(
            Modifier.width(64.dp).height(40.dp).clip(RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)).then(if (glass) Modifier else Modifier.background(colors.onSurface.copy(alpha = 0.08f))
                .border(1.dp, outline, RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp))).clickable { submit(text) },
            Alignment.Center,
        ) { Icon(SearchIcon, "Search") }
        }
    }
}

/** What YouTube adds to the typed words is stronger than the words themselves. */
private fun suggestionText(suggestion: String, typed: String) = buildAnnotatedString {
    append(suggestion)
    val from = if (suggestion.startsWith(typed.trim(), ignoreCase = true)) typed.trim().length else 0
    addStyle(SpanStyle(fontWeight = FontWeight.Medium), from, suggestion.length)
}

private fun SemanticsPropertyReceiver.isHighlighted(value: Boolean) {
    selected = value
}
