package com.termux.app.ui.palette

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.palette.PaletteEntry
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class CommandPaletteTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `palette groups actions, sessions and snippets under headings`() {
        val state = PaletteState().apply {
            updateEntries(
                listOf(
                    PaletteEntry("action", "New session", null, PaletteAction.NEW_SESSION),
                    PaletteEntry("session", "shell", "~/project", PaletteAction.JUMP_SESSION, "1"),
                    PaletteEntry("snippet", "Build", "npm run build", PaletteAction.RUN_SNIPPET, "npm run build"),
                ),
            )
            open()
        }
        compose.setContent {
            TermuxShellTheme {
                CommandPalette(state = state, onChoose = {}, onDismiss = {})
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Actions").assertExists()
        compose.onNodeWithText("Sessions").assertExists()
        compose.onNodeWithText("Snippets").assertExists()
    }
}
