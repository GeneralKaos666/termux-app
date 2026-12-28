package com.termux.app.ui.help

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ManPageWebViewTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `settings sandbox the WebView and load html without a base url`() {
        val html = "<!DOCTYPE html><html><body><p>git</p></body></html>"
        compose.setContent {
            ManPageWebView(html = html, title = "git(1)")
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        val settings = webView.settings
        assertFalse(settings.javaScriptEnabled)
        assertFalse(settings.domStorageEnabled)
        assertFalse(settings.databaseEnabled)
        assertFalse(settings.allowFileAccess)
        assertFalse(settings.allowContentAccess)
        assertFalse(settings.allowFileAccessFromFileURLs)
        assertFalse(settings.allowUniversalAccessFromFileURLs)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.mixedContentMode)
        assertEquals(WebSettings.LOAD_NO_CACHE, settings.cacheMode)
        assertTrue(settings.blockNetworkLoads)
        assertEquals(100, settings.textZoom)

        val load = shadowOf(webView).lastLoadDataWithBaseURL
        assertNotNull(load)
        assertNull(load.baseUrl)
        assertEquals(html, load.data)
        assertEquals("text/html", load.mimeType)
        assertEquals("UTF-8", load.encoding)
        assertNull(load.historyUrl)
        assertEquals("git(1)", webView.contentDescription)
    }

    @Test
    fun `text zoom follows the system font scale`() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.5f)) {
                ManPageWebView(html = "<p>large</p>", title = "large")
            }
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        assertEquals(150, webView.settings.textZoom)
    }

    @Test
    fun `same document anchors load and every other url is blocked`() {
        val blocked = ArrayList<String>()
        compose.setContent {
            ManPageWebView(
                html = "<p id=\"anchor\">anchor</p>",
                title = "man",
                onNavigationBlocked = { blocked.add(it) },
            )
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        val client = shadowOf(webView).webViewClient

        assertFalse(client.shouldOverrideUrlLoading(webView, "about:blank#anchor"))
        assertTrue(blocked.isEmpty())

        for (
            url in listOf(
                "https://example.com",
                "file:///etc/passwd",
                "javascript:alert(1)",
                "about:blank",
                "data:text/html;charset=utf-8;base64,",
            )
        ) {
            assertTrue("expected $url to be blocked", client.shouldOverrideUrlLoading(webView, url))
            assertEquals(url, blocked.last())
        }

        assertFalse(client.shouldOverrideUrlLoading(webView, request("about:blank#anchor")))
        assertTrue(client.shouldOverrideUrlLoading(webView, request("https://example.com")))
        assertEquals("https://example.com", blocked.last())
    }

    @Test
    fun `non-document resource requests are refused`() {
        compose.setContent {
            ManPageWebView(html = "<p>man</p>", title = "man")
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        val client = shadowOf(webView).webViewClient

        for (url in listOf("https://example.com/x.png", "file:///data/x", "content://x/y", "data:image/png;base64,AAAA")) {
            val response = client.shouldInterceptRequest(webView, request(url))
            assertNotNull("expected $url to be refused", response)
            assertEquals(403, response!!.statusCode)
        }
        assertNull(client.shouldInterceptRequest(webView, request("about:blank")))
    }

    @Test
    fun `the main frame document data request is allowed while other data requests are refused`() {
        compose.setContent {
            ManPageWebView(html = "<p>man</p>", title = "man")
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        val client = shadowOf(webView).webViewClient
        val documentUrl = "data:text/html;charset=utf-8;base64,"

        assertNull(client.shouldInterceptRequest(webView, request(documentUrl, isForMainFrame = true)))

        val subresource = client.shouldInterceptRequest(webView, request(documentUrl, isForMainFrame = false))
        assertNotNull("expected a non-main-frame data document request to be refused", subresource)
        assertEquals(403, subresource!!.statusCode)
    }

    @Test
    fun `leaving composition stops and destroys the WebView`() {
        var show by mutableStateOf(true)
        compose.setContent {
            if (show) {
                ManPageWebView(html = "<p>man</p>", title = "man")
            }
        }
        compose.waitForIdle()

        val webView = compose.findWebView()
        assertFalse(shadowOf(webView).wasDestroyCalled())

        show = false
        compose.waitForIdle()

        assertTrue(shadowOf(webView).wasDestroyCalled())
    }

    private fun request(url: String, isForMainFrame: Boolean = true): WebResourceRequest = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame(): Boolean = isForMainFrame
        override fun isRedirect(): Boolean = false
        override fun hasGesture(): Boolean = false
        override fun getMethod(): String = "GET"
        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, ComponentActivity>.findWebView(): WebView {
        val root = activity.window.decorView
        return findWebView(root) ?: error("WebView not found in decor view")
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
}
