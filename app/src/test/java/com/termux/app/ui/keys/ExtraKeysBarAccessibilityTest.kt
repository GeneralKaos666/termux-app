package com.termux.app.ui.keys

import android.view.ContextThemeWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysBarAccessibilityTest {

    @get:Rule
    val compose = createComposeRule()

    private val callbacks = object : ShellHostCallbacks {
        override fun onSessionSelected(id: Int) {}
        override fun onSessionRename(id: Int) {}
        override fun onSessionClose(id: Int) {}
        override fun onSessionMoved(id: Int, toIndex: Int) {}
        override fun onNewSession() {}
        override fun onNewFloatSession() {}
        override fun onStarterCommand(command: String) {}
        override fun onOpenPalette() {}
        override fun onPaletteAction(action: PaletteAction, payload: String?) {}
        override fun onInsertText(text: String) {}
        override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) {}
        override fun onExtraKeysViewReleased(page: Int) {}
        override fun onExtraKeysTextSend(text: String) {}
        override fun onSnackbarUndo() {}
        override fun onFirstRunInstall() {}
        override fun onFirstRunSkip() {}
        override fun onLinkAction(action: LinkAction, url: String) {}
    }

    @Test
    fun `page dot controls expose 48dp touch targets and edge clicks invoke callbacks`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            grid2HeightPx = 208
        }
        var hidden = 0

        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(
                    base,
                    com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
                )
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    ExtraKeysBar(
                        state = state,
                        keysVisible = true,
                        initialText = null,
                        animationsEnabled = false,
                        callbacks = callbacks,
                        onLeaveWritingPage = {},
                        keysCollapsible = true,
                        onHideKeys = { hidden++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        val next = compose.onNodeWithContentDescription("Next extra-keys page")
        val hide = compose.onNodeWithContentDescription("Hide keys")
        val nextBounds = next.getBoundsInRoot()
        val hideBounds = hide.getBoundsInRoot()
        assertTrue(
            "next-page width ${nextBounds.right - nextBounds.left} must be at least 48dp",
            (nextBounds.right - nextBounds.left).value >= 47.9f,
        )
        assertTrue(
            "next-page height ${nextBounds.bottom - nextBounds.top} must be at least 48dp",
            (nextBounds.bottom - nextBounds.top).value >= 47.9f,
        )
        assertTrue(
            "hide-keys width ${hideBounds.right - hideBounds.left} must be at least 48dp",
            (hideBounds.right - hideBounds.left).value >= 47.9f,
        )
        assertTrue(
            "hide-keys height ${hideBounds.bottom - hideBounds.top} must be at least 48dp",
            (hideBounds.bottom - hideBounds.top).value >= 47.9f,
        )
        val pagerTop = compose.onNodeWithTag(ExtraKeysBarTags.PAGER).getBoundsInRoot().top
        assertTrue(
            "next-page target bottom ${nextBounds.bottom} must not cover the key grid top $pagerTop",
            nextBounds.bottom.value <= pagerTop.value + 0.5f,
        )
        assertTrue(
            "hide-keys target bottom ${hideBounds.bottom} must not cover the key grid top $pagerTop",
            hideBounds.bottom.value <= pagerTop.value + 0.5f,
        )
        assertTrue(
            "distinct page actions need an 8dp gap, got ${(hideBounds.left - nextBounds.right).value}",
            (hideBounds.left - nextBounds.right).value >= 7.9f,
        )

        // Click at the top edge of each expanded 48dp target, well outside the 28dp visual pill,
        // to prove the full target is live and clears the key grid below.
        next.performTouchInput { click(Offset(width - 2f, 2f)) }
        compose.waitForIdle()
        assertEquals(ExtraKeysState.PAGE_KEYS_2, state.page)

        hide.performTouchInput { click(Offset(2f, 2f)) }
        compose.waitForIdle()
        assertEquals(1, hidden)
    }

    @Test
    fun `short single-row grid keeps its own height under the page pill touch targets`() {
        val state = ExtraKeysState().apply { gridHeightPx = 38 }

        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(
                    base,
                    com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
                )
            }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    ExtraKeysBar(
                        state = state,
                        keysVisible = true,
                        initialText = null,
                        animationsEnabled = false,
                        callbacks = callbacks,
                        onLeaveWritingPage = {},
                        keysCollapsible = true,
                        onHideKeys = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        val bounds = compose.onRoot().getBoundsInRoot()
        assertEquals(
            "the page pill touch targets must not grow a short grid's bar height",
            38f,
            (bounds.bottom - bounds.top).value,
            0.5f,
        )
        val hideBounds = compose.onNodeWithContentDescription("Hide keys").getBoundsInRoot()
        assertTrue(
            "hide target height ${hideBounds.bottom - hideBounds.top} must stay at least 48dp",
            (hideBounds.bottom - hideBounds.top).value >= 47.9f,
        )
        val pagerTop = compose.onNodeWithTag(ExtraKeysBarTags.PAGER).getBoundsInRoot().top
        assertTrue(
            "hide target must not cover the key grid top $pagerTop",
            hideBounds.bottom.value <= pagerTop.value + 0.5f,
        )
    }
}
