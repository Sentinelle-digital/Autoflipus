package com.sentinelledigital.autoflip.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Background
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import org.json.JSONArray

/** Reads the posts shown on the page; one text per post when the site marks them. */
private const val READ_POSTS_JS = """
(function(){
  try {
    var sels = ['[role="article"]','div[data-ad-preview="message"]','.bubble .message','.message','article','div.story_body_container'];
    var out = [];
    for (var i = 0; i < sels.length; i++) {
      var nodes = document.querySelectorAll(sels[i]);
      if (nodes.length) {
        nodes.forEach(function(e){ var t = (e.innerText || '').trim(); if (t.length > 15) out.push(t.slice(0, 4000)); });
        break;
      }
    }
    if (!out.length && document.body) out.push((document.body.innerText || '').slice(-60000));
    FlipusReader.onBlocks(JSON.stringify(out.slice(-60)));
  } catch (e) {}
})();
"""

private class ReaderBridge(private val onBlocks: (List<String>) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    /** Updated on every navigation: only Facebook / Telegram pages may send posts. */
    @Volatile
    var pageAllowed: Boolean = false

    @JavascriptInterface
    fun onBlocks(json: String) {
        if (!pageAllowed || json.length > 400_000) return
        val blocks = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        main.post { onBlocks(blocks) }
    }
}

/**
 * In-app reader for a Facebook group, a Facebook post or a Telegram Web chat, with the user's
 * own session (they sign in once in this screen). Flipus only reads the posts the user has on
 * screen while scrolling; it never posts, likes or scrolls by itself.
 *
 * [singlePost] = opened from a shared Facebook link: the first advert found is offered for
 * analysis ([onAnalyze]). Otherwise every new advert seen is sent to [onCapture].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GroupReaderDialog(
    title: String,
    url: String,
    singlePost: Boolean,
    onCapture: (String) -> Unit,
    onAnalyze: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val captured = remember { mutableStateMapOf<String, String>() }
    var capturedCount by remember { mutableIntStateOf(0) }
    var firstAd by remember { mutableStateOf<String?>(null) }
    var firstKey by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    val bridge = remember {
        ReaderBridge { blocks ->
            GroupReaderEngine.newAds(captured, blocks).forEach { (key, ad) ->
                val isNew = key !in captured
                captured[key] = ad
                if (singlePost) {
                    // The shared post is the first advert on the page; keep its longest version.
                    if (firstKey == null) firstKey = key
                    if (key == firstKey) firstAd = ad
                } else if (captured.size <= GroupReaderEngine.MAX_CAPTURES) {
                    onCapture(ad)
                    if (isNew) capturedCount++
                }
            }
        }
    }

    // Reads the screen every 2.5 s while the reader is open.
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        while (true) {
            delay(2_500)
            runCatching { view.evaluateJavascript(READ_POSTS_JS, null) }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            webView?.destroy()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler {
            val view = webView
            if (view != null && view.canGoBack()) view.goBack() else onDismiss()
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (singlePost) "Connecte-toi si besoin : Flipus lit l'annonce affichée"
                        else "$capturedCount annonce(s) captée(s) • fais défiler le groupe",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (capturedCount > 0) Primary else TextSecondary,
                        modifier = Modifier.testTag("group_reader_count")
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.testTag("group_reader_close")) {
                    Text("Terminer", color = Primary)
                }
            }
            if (progress in 1..99) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = Primary)
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        // Same identity as Chrome mobile: some sites refuse "wv" embedded browsers.
                        settings.userAgentString = settings.userAgentString.replace("; wv", "")
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        addJavascriptInterface(bridge, "FlipusReader")
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                when (val target = GroupReaderEngine.webTarget(request.url.toString())) {
                                    GroupReaderEngine.WebTarget.Load -> false
                                    is GroupReaderEngine.WebTarget.Open -> {
                                        view.loadUrl(target.url)
                                        true
                                    }
                                    // fb:// "open in the app" links: stay on the web page.
                                    GroupReaderEngine.WebTarget.Ignore -> true
                                    is GroupReaderEngine.WebTarget.External -> {
                                        runCatching {
                                            view.context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(target.url)
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                        true
                                    }
                                }

                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                bridge.pageAllowed = url != null && GroupReaderEngine.isReaderUrl(url)
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                bridge.pageAllowed = url != null && GroupReaderEngine.isReaderUrl(url)
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                // Safety net: an app link that still slipped through shows Chrome's error page.
                                if (request.isForMainFrame &&
                                    GroupReaderEngine.webTarget(request.url.toString()) !is GroupReaderEngine.WebTarget.Load &&
                                    view.canGoBack()
                                ) {
                                    view.goBack()
                                }
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                bridge.pageAllowed = url != null && GroupReaderEngine.isReaderUrl(url)
                                if (bridge.pageAllowed) view.evaluateJavascript(READ_POSTS_JS, null)
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        // Only reader sites are opened here (a shared link is checked by host, not by substring).
                        if (GroupReaderEngine.isReaderUrl(url)) loadUrl(url)
                        webView = this
                    }
                }
            )
            val ad = firstAd
            if (singlePost && ad != null) {
                val draft = remember(ad) { ListingParserEngine.parseFromTextHeuristic(ad, "Partage Facebook") }
                val v = draft.vehicle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Annonce trouvée : " + listOfNotNull(
                            "${v.brand} ${v.model}".takeIf { v.brand != "À préciser" },
                            v.year.takeIf { draft.hasYear }?.toString(),
                            v.askingPrice.takeIf { draft.hasPrice }?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" }
                        ).joinToString(" • ").ifBlank { ad.take(60) },
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = { onAnalyze("$ad\n$url") },
                        colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Background),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("group_reader_analyze")
                    ) { Text(if (BuildConfig.AI_ENABLED) "Analyser avec l'IA" else "Analyser l'annonce") }
                }
            }
        }
    }
}
