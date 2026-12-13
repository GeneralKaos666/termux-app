package com.termux.app.ui.terminal

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalActionsMenuTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `menu renders its rows and runs the selected action`() {
        var selected = false
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction("share", "Share") {},
                TerminalAction("close", "Close") { selected = true },
            ),
        )

        compose.setContent { TermuxShellTheme { TerminalActionsMenu(state) } }
        compose.onNodeWithText("Close").performClick()

        assertTrue(selected)
        assertFalse("menu must close after a selection", state.expanded)
    }

    @Test
    fun `checkable action exposes its checked state`() {
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction(
                    id = "keep-screen-on",
                    label = "Keep screen on",
                    checked = true,
                    checkable = true,
                    onSelect = {},
                ),
            ),
        )

        compose.setContent { TermuxShellTheme { TerminalActionsMenu(state) } }

        compose.onNodeWithText("Keep screen on").assertIsOn()
    }

    @Test
    fun `rows with identical labels keep distinct identities`() {
        var firstClicked = false
        var secondClicked = false
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction("action-1", "Copy") { firstClicked = true },
                TerminalAction("action-2", "Copy") { secondClicked = true },
            ),
        )

        compose.setContent { TermuxShellTheme { TerminalActionsMenu(state) } }
        compose.onAllNodesWithText("Copy").assertCountEquals(2)
        compose.onAllNodesWithText("Copy")[1].performClick()

        assertFalse(firstClicked)
        assertTrue(secondClicked)
    }
}
