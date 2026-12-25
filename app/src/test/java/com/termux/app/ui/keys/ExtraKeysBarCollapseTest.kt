package com.termux.app.ui.keys

import android.view.ContextThemeWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/**
 * Collapsing the extra-keys pager gives its pages zero height. Reopening must restore both key rows
 * instead of stretching the first row to the full bar height.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysBarCollapseTest {

    @get:Rule
    val compose = createComposeRule()

    private val layout = """[
        ['ESC','/',{key: '-', popup: '|'},'HOME','UP','END','PGUP'],
        ['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN']
    ]"""

    private var firstView: ExtraKeysView? = null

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
        override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) {
            if (page == ExtraKeysState.PAGE_KEYS) firstView = view
            view.setKeycapStyle(ExtraKeysView.KEYCAP_STYLE_DIVIDED)
            view.reload(
                ExtraKeysInfo(layout, "default", ExtraKeysConstants.CONTROL_CHARS_ALIASES),
                104f,
            )
        }
        override fun onExtraKeysViewReleased(page: Int) {}
        override fun onExtraKeysTextSend(text: String) {}
        override fun onSnackbarUndo() {}
        override fun onFirstRunInstall() {}
        override fun onFirstRunSkip() {}
        override fun onLinkAction(action: LinkAction, url: String) {}
    }

    @Test
    fun `collapsing from the writing page hands focus back`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
        }
        var keysVisible by mutableStateOf(true)
        var leftWritingPage = 0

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
                        keysVisible = keysVisible,
                        initialText = null,
                        animationsEnabled = false,
                        callbacks = callbacks,
                        onLeaveWritingPage = { leftWritingPage++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        keysVisible = false
        compose.waitForIdle()

        assertTrue("expected focus hand-back when collapsing", leftWritingPage >= 1)
        assertEquals(ExtraKeysState.PAGE_KEYS, state.page)
    }

    @Test
    fun `reducing from two key pages while page two is showing returns to the first grid`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_KEYS_2
        }
        var customization by mutableStateOf(
            AppCustomization(layout = LayoutSettings(extraKeysPages = 2)),
        )
        var leftWriting = 0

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
                    CompositionLocalProvider(LocalAppCustomization provides customization) {
                        ExtraKeysBar(
                            state = state,
                            keysVisible = true,
                            initialText = null,
                            animationsEnabled = false,
                            callbacks = callbacks,
                            onLeaveWritingPage = { leftWriting++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(ExtraKeysState.PAGE_KEYS_2, state.page)

        customization = customization.copy(
            layout = customization.layout.copy(extraKeysPages = 1),
        )
        compose.waitForIdle()

        assertEquals(ExtraKeysState.PAGE_KEYS, state.page)
        assertEquals(0, leftWriting)
    }

    @Test
    fun `the page dots float above the bar without adding a header row`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }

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

        compose.onNodeWithTag(ExtraKeysBarTags.PAGE_DOTS, useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Hide keys").assertExists()
        compose.onNodeWithContentDescription("Next extra-keys page").assertExists()
        compose.onNodeWithTag(ExtraKeysBarTags.PAGER).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "Keys, page 1 of 3",
            ),
        )
        val pagerTop = compose.onNodeWithTag(ExtraKeysBarTags.PAGER).getBoundsInRoot().top
        val dotsBounds = compose.onNodeWithTag(ExtraKeysBarTags.PAGE_DOTS, useUnmergedTree = true).getBoundsInRoot()
        assertTrue(
            "dots must sit wholly above the grid top: dots bottom ${dotsBounds.bottom} vs $pagerTop",
            dotsBounds.bottom.value <= pagerTop.value + 0.5f,
        )
        val bounds = compose.onRoot().getBoundsInRoot()
        assertEquals("dots must not add a row above the grid", 208f, (bounds.bottom - bounds.top).value, 0.5f)
    }

    @Test
    fun `tapping the visible page dots advances to the next page`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }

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
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysBarTags.PAGE_DOTS, useUnmergedTree = true).performTouchInput { click() }
        compose.waitForIdle()

        assertEquals(ExtraKeysState.PAGE_KEYS_2, state.page)
    }

    @Test
    fun `tapping the page pill advances to the next page`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }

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
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Next extra-keys page").performClick()
        compose.waitForIdle()

        assertEquals(ExtraKeysState.PAGE_KEYS_2, state.page)
    }

    @Test
    fun `tapping the pill chevron hides keys`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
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

        compose.onNodeWithContentDescription("Hide keys").performClick()
        compose.waitForIdle()

        assertEquals(1, hidden)
    }

    @Test
    fun `page dots show even when keys cannot be collapsed`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }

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
                        keysCollapsible = false,
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysBarTags.PAGE_DOTS, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `writing page with one key page reports second of two pages`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
        }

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
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                    ) {
                        ExtraKeysBar(
                            state = state,
                            keysVisible = true,
                            initialText = null,
                            animationsEnabled = false,
                            callbacks = callbacks,
                            onLeaveWritingPage = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(ExtraKeysBarTags.PAGER).assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "Text input, page 2 of 2",
            ),
        )
    }

    @Test
    fun `swiping down on the bar hides keys when collapsible`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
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

        compose.onRoot().performTouchInput { swipeDown() }
        compose.waitForIdle()

        assertEquals(1, hidden)
    }

    @Test
    fun `swiping down does nothing when keys are not collapsible`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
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
                        keysCollapsible = false,
                        onHideKeys = { hidden++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onRoot().performTouchInput { swipeDown() }
        compose.waitForIdle()

        assertEquals(0, hidden)
    }

    @Test
    fun `bar exposes a hide keys accessibility action`() {
        val state = ExtraKeysState().apply { gridHeightPx = 208 }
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

        val actions = compose.onNodeWithTag(ExtraKeysBarTags.PAGER)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        actions.first { it.label == "Hide keys" }.action()
        compose.waitForIdle()

        assertEquals(1, hidden)
    }

    @Test
    fun `reopening the collapsed keys keeps every row half of the grid height`() {
        val state = ExtraKeysState()
        state.gridHeightPx = 208
        var keysVisible by mutableStateOf(true)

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
                        keysVisible = keysVisible,
                        initialText = null,
                        animationsEnabled = false,
                        callbacks = callbacks,
                        onLeaveWritingPage = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        val view = requireNotNull(firstView) { "first key grid was not created" }
        assertEquals(208, view.height)
        val initialRow = view.getChildAt(0).height
        assertTrue("initial row height: $initialRow", initialRow in 100..104)

        keysVisible = false
        compose.waitForIdle()
        keysVisible = true
        compose.waitForIdle()

        assertEquals("the bar must reopen at its full two-row height", 208, view.height)
        val firstRow = view.getChildAt(0).height
        val secondRow = view.getChildAt(7).height
        assertTrue("first row stretched to the whole bar: $firstRow", firstRow <= 104)
        assertTrue("second row stretched open: $secondRow", secondRow <= 104)
        assertTrue("second row must be laid out below the first", view.getChildAt(7).top >= firstRow)
    }
}
