package com.termux.app.ui.help

import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.termux.app.data.help.HelpManPageHtml
import com.termux.app.domain.help.ManPageFailure
import com.termux.app.domain.help.ManPageReaderState
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpReaderScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val background = 0xFF102030.toInt()
    private val foreground = 0xFFE0E0E0.toInt()
    private val accent = 0xFF00AAFF.toInt()

    @Test
    fun `loading shows progress in a polite live region and scaffold back works`() {
        var back = false
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.Loading,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = { back = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER).assertExists()
        compose.onNodeWithText("git(1)").assertExists()
        compose.onNodeWithTag(HelpTags.READER_CONTENT).assert(hasScrollAction())
        compose.onNodeWithTag(HelpReaderTags.READER_LOADING)
            .assertExists()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE).assertDoesNotExist()

        compose.onNodeWithTag(HelpTags.READER_BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun `idle and connecting states show loading instead of a blank body`() {
        var state by mutableStateOf<ManPageReaderState>(ManPageReaderState.Idle)
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = state,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpReaderTags.READER_LOADING).assertExists()
            .assertTextContains("Loading manual page", substring = true)
        compose.onNodeWithTag(HelpTags.READER_CONTENT).assert(hasScrollAction())

        state = ManPageReaderState.Connecting
        compose.waitForIdle()
        compose.onNodeWithTag(HelpReaderTags.READER_LOADING).assertExists()
            .assertTextContains("Connecting to terminal", substring = true)
    }

    @Test
    fun `ready wraps rendered html and hosts the sandboxed WebView`() {
        val rendered = "<h1>GIT(1)</h1><p>git manual</p>"
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.Ready(rendered),
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val webView = findWebView(compose.activity.window.decorView)
        assertNotNull("WebView not found in decor view", webView)
        val load = shadowOf(webView!!).lastLoadDataWithBaseURL
        assertNotNull(load)
        assertEquals(
            HelpManPageHtml.wrap(rendered, background, foreground, accent),
            load.data,
        )
        assertEquals("git(1)", webView.contentDescription)
    }

    @Test
    fun `missing mandoc shows package hint with retry and back actions`() {
        var retries = 0
        var backActions = 0
        var back = false
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.MissingTool,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = { retries += 1 },
                    onBack = {
                        backActions += 1
                        back = true
                    },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE).assertExists()
            .assertTextContains("Could not open manual page")
            .assertTextContains("pkg install mandoc", substring = true)
            .assertIsFocused()
        compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL).performClick()
        compose.waitForIdle()
        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
        assertEquals(
            "pkg install mandoc",
            clipboard.primaryClip?.getItemAt(0)?.text?.toString(),
        )
        assertEquals(
            "Termux Help",
            clipboard.primaryClip?.description?.label?.toString(),
        )
        compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL)
            .assertTextContains("Copied")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        compose.onNodeWithTag(HelpTags.READER_RETRY).performClick()
        assertEquals(1, retries)
        compose.onNodeWithTag(HelpTags.READER_BACK_ACTION).performClick()
        assertEquals(1, backActions)
        compose.onNodeWithTag(HelpTags.READER_BACK).performClick()
        assertTrue(back)
    }

    @Test
    fun `every failure reason shows its classified message in a focused polite error`() {
        var state by mutableStateOf<ManPageReaderState>(
            ManPageReaderState.Failed(ManPageFailure.RENDER_FAILED),
        )
        var retries = 0
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = state,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = { retries += 1 },
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val expected = mapOf(
            ManPageFailure.RENDER_FAILED to "The manual page could not be rendered.",
            ManPageFailure.TIMED_OUT to "Rendering the manual page timed out.",
            ManPageFailure.EMPTY_OUTPUT to "The manual page produced no output.",
            ManPageFailure.SERVICE_UNAVAILABLE to
                "Manual pages cannot open because the terminal is not ready. Try again.",
        )
        for ((reason, message) in expected) {
            state = ManPageReaderState.Failed(reason)
            compose.waitForIdle()

            compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE)
                .assertExists()
                .assertTextContains("Could not open manual page")
                .assertTextContains(message)
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
                .assertIsFocused()
            compose.onNodeWithTag(HelpTags.READER_CONTENT).assert(hasScrollAction())
        }

        compose.onNodeWithTag(HelpTags.READER_RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `empty index shows its message with a back action`() {
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.EmptyIndex,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE).assertExists()
            .assertTextContains("This manual page is not in the local index.")
        compose.onNodeWithTag(HelpTags.READER_BACK_ACTION).assertExists()
    }

    @Test
    fun `blocked manpage link shows visible offline feedback`() {
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.Ready("<p><a href=\"https://example.com\">link</a></p>"),
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        val webView = findWebView(compose.activity.window.decorView)
        assertNotNull("WebView not found in decor view", webView)
        val client = shadowOf(webView!!).webViewClient
        assertTrue(client.shouldOverrideUrlLoading(webView, "https://example.com"))
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER_LINK_BLOCKED).assertExists()
            .assertTextContains("Links are disabled in offline manual pages.")
        compose.onNodeWithTag(HelpTags.READER_LINK_BLOCKED_DISMISS).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.READER_LINK_BLOCKED).assertDoesNotExist()
    }

    @Test
    fun `missing tool copy reports failure when the clipboard is unavailable`() {
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides NoClipboardContext(compose.activity),
            ) {
                TermuxShellTheme {
                    HelpReaderScreen(
                        title = "git(1)",
                        state = ManPageReaderState.MissingTool,
                        backgroundArgb = background,
                        foregroundArgb = foreground,
                        accentArgb = accent,
                        onRetry = {},
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL)
            .assertTextContains("Could not copy")
    }

    @Test
    fun `install copy feedback stays full width and visible at large font scales`() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 2f)) {
                TermuxShellTheme {
                    HelpReaderScreen(
                        title = "git(1)",
                        state = ManPageReaderState.MissingTool,
                        backgroundArgb = background,
                        foregroundArgb = foreground,
                        accentArgb = accent,
                        onRetry = {},
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL).performClick()
        compose.waitForIdle()
        val status = compose.onNodeWithTag(HelpTags.READER_COPY_INSTALL)
            .assertTextContains("Copied")
        assertTrue(status.getUnclippedBoundsInRoot().width > 0.dp)
        assertTrue(status.getUnclippedBoundsInRoot().height >= 48.dp)
    }

    @Test
    fun `error retry and back buttons meet the 48 dp touch target`() {
        compose.setContent {
            TermuxShellTheme {
                HelpReaderScreen(
                    title = "git(1)",
                    state = ManPageReaderState.MissingTool,
                    backgroundArgb = background,
                    foregroundArgb = foreground,
                    accentArgb = accent,
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()

        assertTrue(
            compose.onNodeWithTag(HelpTags.READER_RETRY)
                .getUnclippedBoundsInRoot().height >= 48.dp,
        )
        assertTrue(
            compose.onNodeWithTag(HelpTags.READER_BACK_ACTION)
                .getUnclippedBoundsInRoot().height >= 48.dp,
        )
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

    private class NoClipboardContext(base: Context) : ContextWrapper(base) {
        override fun getSystemService(name: String): Any? =
            if (name == Context.CLIPBOARD_SERVICE) null else super.getSystemService(name)
    }
}
