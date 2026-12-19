package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.RelativeLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.termux.app.TermuxApplication
import com.termux.app.domain.customization.nightModeName
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.theme.NightMode
import androidx.core.net.toUri

/** Basic embedded browser for viewing help pages. */
class HelpActivity : AppCompatActivity() {

    private lateinit var mWebView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val customization = (application as? TermuxApplication)?.customizationRepository
        AppCompatActivityUtils.setNightMode(
            this,
            customization?.state?.value?.chrome?.mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )

        val progressLayout = RelativeLayout(this)
        val lParams = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        lParams.addRule(RelativeLayout.CENTER_IN_PARENT)
        val progressBar = ProgressBar(this)
        progressBar.isIndeterminate = true
        progressBar.layoutParams = lParams
        progressLayout.addView(progressBar)

        mWebView = WebView(this)
        val settings: WebSettings = mWebView.getSettings()
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        setContentView(progressLayout)
        mWebView.clearCache(true)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (mWebView.canGoBack()) {
                    mWebView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        mWebView.setWebViewClient(object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (url == TermuxConstants.TERMUX_WIKI_URL || url.startsWith(TermuxConstants.TERMUX_WIKI_URL + "/")) {
                    // Inline help.
                    setContentView(progressLayout)
                    return false
                }

                try {
                    startActivity(
                        Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (e: ActivityNotFoundException) {
                    // Android TV does not have a system browser.
                    setContentView(progressLayout)
                    return false
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                setContentView(mWebView)
            }
        })
        mWebView.loadUrl(TermuxConstants.TERMUX_WIKI_URL)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    override fun onDestroy() {
        // Release the WebView's native renderer; an Activity-held WebView otherwise survives GC
        // until the process does.
        if (this::mWebView.isInitialized) {
            mWebView.stopLoading()
            mWebView.destroy()
        }
        super.onDestroy()
    }
}
