package com.termux.app.ui.help

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

private const val DOCUMENT_URL = "about:blank"
private const val DOCUMENT_ANCHOR_PREFIX = "$DOCUMENT_URL#"
private const val DATA_DOCUMENT_URL = "data:text/html;charset=utf-8;base64,"

/** Read-only, network-blocked WebView for already validated local manpage HTML. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ManPageWebView(
    html: String,
    title: String,
    onNavigationBlocked: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val textZoom = (fontScale * 100f).roundToInt().coerceAtLeast(1)
    val currentOnBlocked by rememberUpdatedState(onNavigationBlocked)
    val holder = remember { WebViewHolder() }

    DisposableEffect(Unit) {
        onDispose {
            holder.webView?.let { webView ->
                webView.stopLoading()
                webView.removeAllViews()
                webView.destroy()
            }
            holder.webView = null
            holder.loadedHtml = null
        }
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .testTag(HelpReaderTags.READER_WEBVIEW),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                contentDescription = title
                configureSandbox(textZoom)
                webViewClient = sandboxClient { currentOnBlocked(it) }
                holder.loadedHtml = html
                holder.webView = this
                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.contentDescription = title
            webView.settings.textZoom = textZoom
            if (holder.loadedHtml != html) {
                holder.loadedHtml = html
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
    )
}

private class WebViewHolder {
    var webView: WebView? = null
    var loadedHtml: String? = null
}

@Suppress("DEPRECATION")
private fun WebView.configureSandbox(textZoom: Int) {
    settings.apply {
        javaScriptEnabled = false
        javaScriptCanOpenWindowsAutomatically = false
        domStorageEnabled = false
        databaseEnabled = false
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        cacheMode = WebSettings.LOAD_NO_CACHE
        blockNetworkLoads = true
        blockNetworkImage = true
        setSupportMultipleWindows(false)
        mediaPlaybackRequiresUserGesture = true
        this.textZoom = textZoom
    }
}

private fun sandboxClient(onNavigationBlocked: (String) -> Unit): WebViewClient =
    object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url?.toString()
            return decideNavigation(url, onNavigationBlocked)
        }

        @Deprecated("Used by older WebView versions")
        override fun shouldOverrideUrlLoading(view: WebView, url: String?): Boolean =
            decideNavigation(url, onNavigationBlocked)

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            val url = request.url?.toString()
            return if (isLocalDocumentRequest(url, request.isForMainFrame)) {
                null
            } else {
                WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    403,
                    "Forbidden",
                    emptyMap(),
                    ByteArrayInputStream(ByteArray(0)),
                )
            }
        }
    }

private fun decideNavigation(url: String?, onNavigationBlocked: (String) -> Unit): Boolean {
    if (isSameDocumentAnchor(url)) return false
    onNavigationBlocked(url.orEmpty())
    return true
}

private fun isSameDocumentAnchor(url: String?): Boolean =
    url != null &&
        url.startsWith(DOCUMENT_ANCHOR_PREFIX) &&
        url.length > DOCUMENT_ANCHOR_PREFIX.length

private fun isLocalDocumentRequest(url: String?, isForMainFrame: Boolean): Boolean {
    if (url == null) return false
    if (url == DOCUMENT_URL || url.startsWith(DOCUMENT_ANCHOR_PREFIX)) return true
    // Chromium routes the loadDataWithBaseURL main frame through shouldInterceptRequest as a
    // placeholder data: URL whose content is supplied separately by WebView.
    return isForMainFrame && url == DATA_DOCUMENT_URL
}
