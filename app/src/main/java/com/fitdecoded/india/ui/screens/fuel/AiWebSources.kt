package com.fitdecoded.india.ui.screens.fuel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fitdecoded.india.domain.WebSources
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD

/**
 * The websites an AI internet search used, each opening in the browser, and Google's own search suggestions, which its
 * terms ask apps to show with a searched answer exactly as Google sends them (so in a WebView, with scripts off).
 */
@Composable
fun AiWebSources(web: WebSources) {
    val ctx = LocalContext.current
    Column {
        Text("Where this came from", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        web.sources.take(4).forEach { s ->
            TextButton({ openLink(ctx, s.uri) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 40.dp)) {
                androidx.compose.material3.Text(s.title, style = MaterialTheme.typography.bodySmall, color = FD.Accent, maxLines = 1)
            }
        }
        web.searchHtml?.let { html ->
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                openLink(view.context, request.url.toString())
                                return true
                            }
                        }
                    }
                },
                update = { v -> if (v.tag != html) { v.tag = html; v.loadDataWithBaseURL(null, html, "text/html", "utf-8", null) } },
                onRelease = { it.destroy() },
                modifier = Modifier.fillMaxWidth().height(64.dp),
            )
        }
    }
}

private fun openLink(ctx: Context, uri: String) {
    if (uri.startsWith("https://")) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
