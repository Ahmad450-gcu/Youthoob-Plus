package youthoob.android

import youthoob.android.ui.LocalPageShown
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.material.icons.outlined.VisibilityOff
import youthoob.shared.LocalTitles
import youthoob.android.ui.SaveSheet
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import youthoob.shared.DriftingLights
import youthoob.shared.MovingLights
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import youthoob.shared.rememberPageBehind
import youthoob.shared.pageBackground
import youthoob.shared.keptFor
import youthoob.shared.floatingPane
import youthoob.shared.PageBehind
import youthoob.shared.LocalSkin
import youthoob.shared.hereBackground
import youthoob.shared.Skin
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import youthoob.shared.Splash
import youthoob.android.ui.UpdateNotice
import youthoob.android.ui.DownloadSheet
import youthoob.android.ui.DownloadsScreen
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AccountCircle
import youthoob.shared.ShortsIcon
import youthoob.shared.ShortsMark
import youthoob.shared.SubscriptionsIcon
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import youthoob.android.ui.AppTheme
import youthoob.android.ui.ChannelPicture
import youthoob.android.ui.ChannelScreen
import youthoob.android.ui.FeedScreen
import youthoob.android.ui.HomeScreen
import youthoob.android.ui.NAVIGATION
import youthoob.android.ui.PlaylistScreen
import youthoob.android.ui.ResultsScreen
import youthoob.android.ui.SearchScreen
import youthoob.android.ui.SettingsScreen
import youthoob.android.ui.ShortsScreen
import youthoob.android.ui.DraftDialog
import youthoob.android.ui.SignInScreen
import youthoob.android.ui.WebsiteScreen
import youthoob.android.ui.SubscriptionsScreen
import youthoob.android.ui.WatchLayer
import youthoob.android.ui.YouScreen
import youthoob.android.ui.isDark
import youthoob.shared.Turning
import androidx.compose.runtime.DisposableEffect
import android.view.OrientationEventListener
import android.provider.Settings

class MainActivity : ComponentActivity() {
    private val state get() = (application as YouthoobApp).state
    private var splash by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only when the app is really starting, and not for someone who opens a link.
        splash = savedInstanceState == null && intent.action == Intent.ACTION_MAIN && !shown
        shown = true
        if (!splash) window.setBackgroundDrawableResource(R.color.splash)
        if (savedInstanceState == null) openFrom(intent)
        setContent {
            val dark = isDark(state.settings.current)
            LaunchedEffect(dark, splash) {
                val style = if (dark || splash) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            ScreenRules()
            AppTheme(state.settings.current) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalTitles provides state.titles.takeIf { state.settings.current.honestTitles }) {
                App(state)
                if (splash) Splash {
                    splash = false
                    window.setBackgroundDrawableResource(R.color.splash)
                }
            } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    private companion object {
        /** False until the app has opened once since it was started. */
        var shown = false
    }

    /** Opens a link that another app gave to this one. */
    private fun openFrom(intent: Intent) {
        val text = if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else intent.dataString.takeIf { intent.action == Intent.ACTION_VIEW }
        text?.let(state::openLink)
    }

    /** Turns the screen for full screen, hides the bars there, and keeps the screen on while a video plays. */
    @Composable
    private fun ScreenRules() {
        val full = state.fullscreen
        val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val upright = state.player.shape < 1
        LaunchedEffect(full, state.expanded, upright) {
            requestedOrientation = when {
                state.inPictureInPicture -> return@LaunchedEffect
                full && !upright -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        // The screen itself stays upright outside full screen, so this is what makes turning the phone work.
        val watching = state.watch != null && state.expanded
        DisposableEffect(watching, upright) {
            val turning = Turning()
            val sensor = object : OrientationEventListener(this@MainActivity) {
                override fun onOrientationChanged(degrees: Int) {
                    if (Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 0) return turning.forget()
                    if (!state.inPictureInPicture) turning.hear(degrees)?.let { state.fullscreen = it }
                }
            }
            if (watching && !upright && sensor.canDetectOrientation()) sensor.enable()
            onDispose { sensor.disable() }
        }
        LaunchedEffect(full, sideways) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (full) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
        }
        LaunchedEffect(state.player.playing) {
            if (state.player.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /** Leaving the app while a video plays puts it in a small window over the other apps. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (state.watch == null || !state.player.playing || !state.settings.current.playInBackground || state.settings.current.soundOnlyOutside) return
        val shape = state.player.shape.coerceIn(0.45f, 2.3f)
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational((shape * 1000).toInt(), 1000)).build()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        state.inPictureInPicture = isInPictureInPictureMode
        if (isInPictureInPictureMode) return
        // The user closed the small window, rather than coming back to the app.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) state.player.engine.pause() else state.expanded = state.watch != null
    }

    override fun onStart() {
        super.onStart()
        state.player.wantPicture(true)
    }

    override fun onStop() {
        super.onStop()
        if (state.watch != null && state.settings.current.playInBackground) state.player.wantPicture(false) else state.player.engine.pause()
    }
}

@Composable
private fun App(state: AppState) {
    val whole = state.watch != null && (state.fullscreen || state.inPictureInPicture)
    val skin = LocalSkin.current
    val behind = rememberPageBehind()
    val seen by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    // Not while a video plays, which needs the graphics chip more, nor while nobody looks. Who wants them to move always only gets a rest on the page of a video.
    val busy = if (state.settings.current.movingLights == MovingLights.MOVING) state.watch != null && state.expanded else state.watch != null || state.preview != null
    DriftingLights(resting = busy || state.page is Page.Shorts || !seen.isAtLeast(Lifecycle.State.RESUMED))
    BackHandler(state.searching || state.fullscreen || !state.atStart || state.expanded) { if (state.searching) state.searching = false else state.back() }
    val inside = if (whole) Modifier else Modifier.systemBarsPadding()
    Box(if (whole) Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black) else Modifier.fillMaxSize()) {
        // What floats over the page blurs this, so nothing that floats may be in it.
        if (!whole) Column(Modifier.fillMaxSize().keptFor(behind).pageBackground(MaterialTheme.colorScheme.background).then(inside)) {
            if (state.incognito) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = state::switchIncognito).padding(vertical = 5.dp), Arrangement.Center, Alignment.CenterVertically) {
                Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(14.dp))
                Text("  You're incognito. Tap to turn off.", style = MaterialTheme.typography.labelMedium)
            }
            if (state.page !is Page.Shorts) UpdateNotice(state)
            Pages(state, Modifier.weight(1f))
            // A Short fills its page, so there the buttons stay below it.
            if (skin?.floats != true) Navigation(state) else if (state.page is Page.Shorts) FloatingNavigation(state, skin, null, Modifier.padding(top = 6.dp))
        }
        Box(Modifier.fillMaxSize().then(inside)) {
            if (!whole && skin?.floats == true && state.page !is Page.Shorts) FloatingNavigation(state, skin, behind, Modifier.align(Alignment.BottomCenter))
            WatchLayer(state)
            if (state.searching) SearchScreen(state)
            state.choosingDownload?.let { DownloadSheet(it, state) }
            state.saving?.let { SaveSheet(it, state) }
            state.draft?.let { DraftDialog(it, state) }
        }
    }
}

/**
 * The page that is open. The first pages of the tabs stay alive behind it: building one anew takes so long on a slow
 * phone that changing the tab would stutter. They are not measured or drawn there, so waiting costs nothing.
 */
@Composable
private fun Pages(state: AppState, modifier: Modifier) {
    val now = state.page
    var shown by remember { mutableStateOf(now) }
    val waiting = remember { mutableStateListOf<Page>() }
    val appear = remember { Animatable(1f) }
    LaunchedEffect(now) {
        if (now === shown || now is Page.Shorts || shown is Page.Shorts) {
            shown = now
            appear.snapTo(1f)
            return@LaunchedEffect
        }
        // The button lights up in this picture, and the page comes in the next one. So a touch is answered at once.
        withFrameNanos { }
        appear.snapTo(0f)
        shown = now
        appear.animateTo(1f, tween(180, easing = LinearOutSlowInEasing))
    }
    // A Short fills the page and has its own place for the buttons, so the two must change together.
    val page = if (now is Page.Shorts || shown is Page.Shorts) now else shown
    val roots = state.roots
    LaunchedEffect(page, roots) {
        waiting.removeAll { it !in roots }
        if (page in roots && page !is Page.Shorts && page !in waiting) waiting += page
    }
    Layout({
        for (one in if (page in waiting) waiting else waiting + page) key(one) {
            CompositionLocalProvider(LocalPageShown provides (one === page)) {
                Box(Modifier.layoutId(one).graphicsLayer { alpha = appear.value }) { PageContent(one, state) }
            }
        }
    }, modifier.fillMaxWidth()) { pages, room ->
        val open = pages.first { it.layoutId === page }.measure(room)
        layout(open.width, open.height) { open.place(0, 0) }
    }
}

@Composable
private fun PageContent(page: Page, state: AppState) = when (page) {
    is Page.Home -> HomeScreen(page, state)
    is Page.Shorts -> ShortsScreen(page, state)
    is Page.Subscriptions -> SubscriptionsScreen(page, state)
    is Page.You -> YouScreen(page, state)
    is Page.Feed -> FeedScreen(page, state)
    is Page.Search -> ResultsScreen(page, state)
    is Page.ChannelPage -> ChannelScreen(page, state)
    is Page.Playlist -> PlaylistScreen(page, state)
    Page.Settings -> SettingsScreen(state)
    Page.Downloads -> DownloadsScreen(state)
    Page.SignIn -> SignInScreen(state)
    is Page.Website -> WebsiteScreen(page, state)
}

@Composable
private fun Navigation(state: AppState) = Column {
    val skin = LocalSkin.current
    // Paper has round corners and a shadow in place of the line.
    val paper = skin?.kind == Skin.Kind.PAPER
    val shape = if (paper) RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) else RectangleShape
    if (!paper) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.then(if (paper) Modifier.shadow(12.dp, shape) else Modifier).fillMaxWidth().height(NAVIGATION).background(skin?.bar ?: MaterialTheme.colorScheme.background, shape)) {
        Tabs(state) { on -> if (on && skin != null && !paper) Modifier.drawBehind { drawRoundRect(skin.accent, Offset(size.width / 2 - 14.dp.toPx(), 0f), Size(28.dp.toPx(), 3.dp.toPx()), CornerRadius(2.dp.toPx())) } else Modifier }
    }
}

/** The same buttons on a pane that floats over the end of the page. */
@Composable
private fun FloatingNavigation(state: AppState, skin: Skin, behind: PageBehind?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    // Taps between the buttons must not reach the page below.
    Row(modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp).fillMaxWidth().height(NAVIGATION + 3.dp).floatingPane(skin, behind, shape).clip(shape).pointerInput(Unit) { detectTapGestures { } }.padding(5.dp)) {
        val tabs = Tab.entries.filter { it != Tab.SHORTS || !state.settings.current.hideShorts }
        val at = animateFloatAsState(tabs.indexOf(state.tab).coerceAtLeast(0).toFloat(), tween(260, easing = FastOutSlowInEasing), label = "tab")
        val round = RoundedCornerShape(21.dp)
        // The light slides over to the button that was touched.
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / tabs.size).graphicsLayer { translationX = size.width * at.value }.clip(round).hereBackground(skin.button))
            Row { Tabs(state) { Modifier.clip(round) } }
        }
    }
}

@Composable
private fun RowScope.Tabs(state: AppState, look: @Composable (on: Boolean) -> Modifier) {
    for (tab in Tab.entries) {
        if (tab == Tab.SHORTS && state.settings.current.hideShorts) continue
        val on = state.tab == tab
        Column(Modifier.weight(1f).fillMaxSize().then(look(on)).clickable { state.open(tab) }, Arrangement.Center, Alignment.CenterHorizontally) {
            val size = Modifier.size(24.dp)
            val skin = LocalSkin.current?.takeIf { !it.floats }
            CompositionLocalProvider(LocalContentColor provides if (skin == null) LocalContentColor.current else if (on) skin.onHere else skin.muted) {
            when (tab) {
                Tab.HOME -> Icon(if (on) Icons.Filled.Home else Icons.Outlined.Home, null, size)
                Tab.SHORTS -> Icon(if (on) ShortsMark else ShortsIcon, null, size)
                Tab.SUBSCRIPTIONS -> Icon(if (on) Icons.Filled.Subscriptions else SubscriptionsIcon, null, size)
                Tab.YOU -> if (state.owner?.pictureUrl != null) ChannelPicture(state.owner?.pictureUrl, "", 24.dp, if (on) Modifier.border(1.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier) else Icon(if (on) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle, null, size)
            }
            // The bar has room for one size only, also when the words of the pages are larger.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, minOf(LocalDensity.current.fontScale, 1.15f))) { Text(tab.title, style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}
