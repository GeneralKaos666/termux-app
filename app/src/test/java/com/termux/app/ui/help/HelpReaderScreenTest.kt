package com.termux.app.ui.help

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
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
        compose.onNodeWithTag(HelpReaderTags.READER_ERROR).assertDoesNotExist()

        compose.onNodeWithTag(HelpTags.READER_BACK).performClick()
        assertTrue(back)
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

        compose.onNodeWithTag(HelpReaderTags.READER_ERROR).assertExists()
            .assertTextContains("pkg install mandoc", substring = true)
        compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE).assertIsFocused()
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
                "The terminal service is not connected. Try again after the service is available.",
        )
        for ((reason, message) in expected) {
            state = ManPageReaderState.Failed(reason)
            compose.waitForIdle()

            compose.onNodeWithTag(HelpReaderTags.READER_ERROR)
                .assertExists()
                .assertTextContains(message)
            compose.onNodeWithTag(HelpTags.READER_ERROR_TITLE)
                .assertExists()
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

        compose.onNodeWithTag(HelpReaderTags.READER_ERROR).assertExists()
            .assertTextContains("This manual page is not in the local index.")
        compose.onNodeWithTag(HelpTags.READER_BACK_ACTION).assertExists()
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
}
