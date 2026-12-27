package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.termux.R
import com.termux.app.TermuxApplication
import com.termux.app.domain.customization.nightModeName
import com.termux.app.ui.theme.barIconsShouldBeLight
import com.termux.app.ui.theme.shellColors
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.theme.NightMode

/** Basic embedded browser for viewing help pages, with retry and external-browser recovery. */
class HelpActivity : AppCompatActivity() {

    private lateinit var mWebView: WebView
    private lateinit var mProgressView: View
    private lateinit var mErrorView: ScrollView
    private lateinit var mErrorTitle: TextView
    private var loadFailed = false

    private val helpUrl: String get() = TermuxConstants.TERMUX_WIKI_URL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val customization = (application as? TermuxApplication)?.customizationRepository
        AppCompatActivityUtils.setNightMode(
            this,
            customization?.state?.value?.chrome?.mode?.nightModeName()
                ?: NightMode.TRUE.getName(),
            true,
        )

        val colors = shellColors(this)
        window.setBackgroundDrawable(ColorDrawable(colors.background))
        @Suppress("DEPRECATION")
        window.statusBarColor = colors.background
        @Suppress("DEPRECATION")
        window.navigationBarColor = colors.background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !barIconsShouldBeLight(colors.background, colors.background)
            isAppearanceLightNavigationBars = !barIconsShouldBeLight(colors.background, colors.background)
        }

        mWebView = WebView(this).apply {
            setBackgroundColor(colors.background)
            visibility = View.INVISIBLE
        }
        val settings: WebSettings = mWebView.getSettings()
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        mWebView.clearCache(true)

        mProgressView = FrameLayout(this).apply {
            setBackgroundColor(colors.background)
            addView(
                ProgressBar(this@HelpActivity).apply { isIndeterminate = true },
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }

        val errorTitle = TextView(this).apply {
            text = getString(R.string.help_error_title)
            setTextColor(colors.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val errorMessage = TextView(this).apply {
            text = getString(R.string.help_error_message)
            setTextColor(colors.onBackground)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        }
        val retryButton = actionButton(getString(R.string.help_retry_action), colors.primary, colors.onPrimary) {
            showLoading()
            mWebView.stopLoading()
            mWebView.clearCache(true)
            mWebView.loadUrl(helpUrl)
        }
        val openBrowserButton = actionButton(
            getString(R.string.help_open_browser_action),
            Color.TRANSPARENT,
            colors.primary,
        ) { openExternal(helpUrl) }
        val errorContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(errorTitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(errorMessage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(retryButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })
            addView(openBrowserButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            })
        }
        ViewCompat.setAccessibilityLiveRegion(
            errorContent,
            ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE,
        )
        mErrorTitle = errorTitle
        mErrorView = ScrollView(this).apply {
            setBackgroundColor(colors.background)
            isFillViewport = true
            visibility = View.GONE
            addView(
                errorContent,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(colors.background)
            minimumHeight = dp(56)
            setPadding(dp(4), 0, dp(16), 0)
            addView(
                TextView(this@HelpActivity).apply {
                    text = "\u2190"
                    contentDescription = getString(R.string.settings_back)
                    setTextColor(colors.onBackground)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    minimumWidth = dp(48)
                    minimumHeight = dp(48)
                    setOnClickListener { navigateBack() }
                    applyBorderlessBackground(this)
                },
                LinearLayout.LayoutParams(dp(48), dp(48)),
            )
            addView(
                TextView(this@HelpActivity).apply {
                    text = getString(R.string.settings_help_title)
                    setTextColor(colors.onBackground)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                    gravity = Gravity.CENTER_VERTICAL
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(4)
                },
            )
        }

        val content = FrameLayout(this).apply {
            addView(mWebView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(mProgressView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(mErrorView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.background)
            addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (mWebView.visibility == View.VISIBLE && mWebView.canGoBack()) {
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
                if (url == helpUrl || url.startsWith("$helpUrl/")) {
                    showLoading()
                    return false
                }
                openExternal(url)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!loadFailed) showLoading()
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (!loadFailed) showWebView()
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame) showError()
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse,
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request.isForMainFrame) showError()
            }
        })
        showLoading()
        mWebView.loadUrl(helpUrl)
    }

    private fun showLoading() {
        loadFailed = false
        mErrorView.visibility = View.GONE
        mProgressView.visibility = View.VISIBLE
        mWebView.visibility = View.INVISIBLE
    }

    private fun showWebView() {
        mProgressView.visibility = View.GONE
        mErrorView.visibility = View.GONE
        mWebView.visibility = View.VISIBLE
    }

    private fun showError() {
        loadFailed = true
        mWebView.stopLoading()
        mProgressView.visibility = View.GONE
        mWebView.visibility = View.INVISIBLE
        mErrorView.visibility = View.VISIBLE
        mErrorView.scrollTo(0, 0)
        mErrorTitle.requestFocus()
        ViewCompat.performAccessibilityAction(
            mErrorTitle,
            AccessibilityNodeInfoCompat.ACTION_ACCESSIBILITY_FOCUS,
            null,
        )
    }

    private fun navigateBack() {
        onBackPressedDispatcher.onBackPressed()
    }

    private fun applyBorderlessBackground(view: View) {
        val value = TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)) {
            view.setBackgroundResource(value.resourceId)
        }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.help_no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun actionButton(label: String, background: Int, textColor: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(textColor)
            backgroundTintList = android.content.res.ColorStateList.valueOf(background)
            minimumHeight = dp(48)
            setOnClickListener { onClick() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onSupportNavigateUp(): Boolean {
        navigateBack()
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
