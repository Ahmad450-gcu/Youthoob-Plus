package youthoob.android.ui

import youthoob.core.web.ORIGINAL_SOUND
import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONTokener
import youthoob.android.AppState
import youthoob.android.Draft
import youthoob.android.Watch
import youthoob.core.web.WebsiteScript

private const val SIGN_IN = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm%26next%3D%252F"

private fun isGooglePage(address: Uri): Boolean {
    val host = address.host.orEmpty()
    return address.scheme == "https" && (host == "youtube.com" || host.endsWith(".youtube.com") || host.endsWith(".google.com") || Regex("accounts\\.google\\.[a-z]{2,3}(\\.[a-z]{2})?").matches(host))
}

/** Google's own page. [onSignedIn] hears who signed in, and the page then goes on to [next], if there is one. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GooglePage(state: AppState, next: String?, first: String = SIGN_IN, onSignedIn: (String) -> Unit) {
    // Nobody should type a password without seeing whose page it is.
    var host by remember { mutableStateOf("accounts.google.com") }
    var page by remember { mutableStateOf<WebView?>(null) }
    val heard by rememberUpdatedState(onSignedIn)
    BackHandler { page?.takeIf { it.canGoBack() }?.goBack() ?: state.back() }
    LaunchedEffect(page) {
        val view = page ?: return@LaunchedEffect
        var done = false
        while (!done) {
            delay(700)
            host = Uri.parse(view.url.orEmpty()).host ?: host
            view.evaluateJavascript("/(^|\\.)youtube\\.com$/.test(location.hostname)?(${WebsiteScript.WHO}):null") { said ->
                val who = runCatching { JSONTokener(said).nextValue() as? String }.getOrNull()
                if (who != null && !done) {
                    done = true
                    heard(who)
                    if (next != null) view.loadUrl(next)
                }
            }
        }
        while (true) {
            delay(700)
            host = Uri.parse(view.url.orEmpty()).host ?: host
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Text("https://$host", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        AndroidView({ context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (isGooglePage(request.url)) return false
                        if (request.url.scheme == "https") state.openOutside(context, request.url.toString())
                        return true
                    }
                }
                loadUrl(first)
                page = this
            }
        }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
    }
}

/** YouTube's own player with the user's sign-in, for a video that YouTube refuses to unknown visitors. Its ads stay. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OfficialPicture(watch: Watch, state: AppState, modifier: Modifier = Modifier) {
    AndroidView({ context ->
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            setBackgroundColor(android.graphics.Color.BLACK)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (isGooglePage(request.url)) return false
                    if (request.url.scheme == "https") state.openOutside(context, request.url.toString())
                    return true
                }

                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(ONLY_PLAYER, null)
                    // The player comes a moment after the page, and maybe an ad before it.
                    view.evaluateJavascript("if(!window.youthoobTimer)window.youthoobTimer=setInterval(function(){$ORIGINAL_SOUND},700)", null)
                }
            }
            loadUrl("https://m.youtube.com/watch?v=${watch.id}")
        }
    }, modifier, onRelease = { it.destroy() })
}

private const val ONLY_PLAYER = """(function(){if(document.getElementById('youthoob'))return;var c=document.createElement('style');c.id='youthoob';
c.textContent='html,body{overflow:hidden!important;background:#000!important}#player-container-id,#player,#movie_player{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;z-index:2147483000!important;transform:none!important}';
document.head.appendChild(c);setTimeout(function(){window.dispatchEvent(new Event('resize'));var v=document.querySelector('video');if(v&&v.paused)v.play()},300)})()"""

/** Where a comment or a reply is written. */
@Composable
fun DraftDialog(draft: Draft, state: AppState) {
    AlertDialog(
        { if (!draft.sending) state.draft = null },
        confirmButton = { TextButton({ state.send(draft) }, enabled = draft.text.isNotBlank() && !draft.sending) { Text(if (draft.sending) "Posting..." else if (draft.replyTo == null) "Comment" else "Reply") } },
        dismissButton = {
            if (draft.needsChannel) TextButton(state::createChannel) { Text("Create a channel") }
            TextButton({ state.draft = null }, enabled = !draft.sending) { Text("Cancel") }
        },
        title = { Text(draft.replyTo?.let { "Reply to ${it.author}" } ?: "Add a comment") },
        text = {
            Column {
                OutlinedTextField(draft.text, { draft.text = it.take(10_000) }, Modifier.fillMaxWidth(), enabled = !draft.sending, minLines = 3, maxLines = 8)
                draft.error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}
