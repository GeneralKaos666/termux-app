package com.termux.app.ui.keys

import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ShellExtraKeys
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.extrakeys.ExtraKeysView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysDraftTest {

    @get:Rule
    val compose = createComposeRule()

    private fun findEditText(view: View?): EditText? = when (view) {
        null -> null
        is EditText -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findEditText(view.getChildAt(it)) }
        else -> null
    }

    @Test
    fun `unsent writing text survives hiding and re-showing the toolbar`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
            visible = true
        }
        val callbacks = object : ShellHostCallbacks {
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
        var rootView: View? = null

        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(
                    base,
                    com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
                )
            }
            val terminalView = remember { View(themed) }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        ShellExtraKeys(
                            extraKeysState = state,
                            extraKeysExpanded = true,
                            animationsEnabled = false,
                            callbacks = callbacks,
                            terminalView = terminalView,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val editText = requireNotNull(findEditText(rootView)) {
            "writing field EditText was not created"
        }
        editText.setText("unsent draft line")
        compose.waitForIdle()

        // Hide the whole toolbar, disposing the bar and its writing field.
        state.visible = false
        state.page = ExtraKeysState.PAGE_KEYS
        compose.waitForIdle()
        assertNull("the writing field must leave composition with the hidden toolbar", findEditText(rootView))

        // Show it again and return to the writing page: the typed draft must be restored.
        state.visible = true
        compose.waitForIdle()
        state.page = ExtraKeysState.PAGE_WRITING
        compose.waitForIdle()

        val restored = requireNotNull(findEditText(rootView)) {
            "writing field EditText was not recreated"
        }
        assertEquals("unsent draft line", restored.text.toString())
    }

    @Test
    fun `sending clears the draft only after the send callback`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
            visible = true
        }
        var sent: String? = null
        var rootView: View? = null
        val callbacks = object : ShellHostCallbacks {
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
            override fun onExtraKeysTextSend(text: String) {
                sent = text
                assertEquals("draft to send", findEditText(rootView)?.text?.toString())
            }
            override fun onSnackbarUndo() {}
            override fun onFirstRunInstall() {}
            override fun onFirstRunSkip() {}
            override fun onLinkAction(action: LinkAction, url: String) {}
        }

        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(
                    base,
                    com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
                )
            }
            val terminalView = remember { View(themed) }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = 1),
                        ),
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        ShellExtraKeys(
                            extraKeysState = state,
                            extraKeysExpanded = true,
                            animationsEnabled = false,
                            callbacks = callbacks,
                            terminalView = terminalView,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val editText = requireNotNull(findEditText(rootView)) {
            "writing field EditText was not created"
        }
        editText.setText("draft to send")
        compose.waitForIdle()

        editText.onEditorAction(EditorInfo.IME_ACTION_DONE)
        compose.waitForIdle()

        assertEquals("draft to send", sent)
        assertEquals("", editText.text.toString())

        // Hide and show again: the sent draft must not come back.
        state.visible = false
        compose.waitForIdle()
        state.visible = true
        compose.waitForIdle()
        val recreated = findEditText(rootView)
        assertNotNull("writing field EditText was not recreated", recreated)
        assertEquals("", recreated!!.text.toString())
    }

    @Test
    fun `writing page recreated within the composed bar restores its draft`() {
        val state = ExtraKeysState().apply {
            gridHeightPx = 208
            page = ExtraKeysState.PAGE_WRITING
            visible = true
        }
        var pages by mutableStateOf(1)
        val callbacks = object : ShellHostCallbacks {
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
        var rootView: View? = null

        compose.setContent {
            val base = LocalContext.current
            val themed = remember(base) {
                ContextThemeWrapper(
                    base,
                    com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
                )
            }
            val terminalView = remember { View(themed) }
            CompositionLocalProvider(LocalContext provides themed) {
                TermuxShellTheme {
                    CompositionLocalProvider(
                        LocalAppCustomization provides AppCustomization(
                            layout = LayoutSettings(extraKeysPages = pages),
                        ),
                    ) {
                        val view = LocalView.current
                        SideEffect { rootView = view }
                        ShellExtraKeys(
                            extraKeysState = state,
                            extraKeysExpanded = true,
                            animationsEnabled = false,
                            callbacks = callbacks,
                            terminalView = terminalView,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val first = requireNotNull(findEditText(rootView)) {
            "writing field EditText was not created"
        }
        first.setText("draft kept across page-count change")
        compose.waitForIdle()

        // One key page -> two key pages moves the writing page from pager index 1 to 2, so the
        // writing field is disposed and recreated while the bar itself stays composed.
        pages = 2
        compose.waitForIdle()

        val recreated = requireNotNull(findEditText(rootView)) {
            "writing field EditText was not recreated"
        }
        assertNotSame("the page-count change must recreate the writing field", first, recreated)
        assertEquals("draft kept across page-count change", recreated.text.toString())
    }
}
