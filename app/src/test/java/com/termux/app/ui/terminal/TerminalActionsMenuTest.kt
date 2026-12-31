package com.termux.app.ui.terminal

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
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
    fun `checkable row keeps its label aligned with other rows when toggled`() {
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction("share", "Share") {},
                TerminalAction("keep", "Keep screen on", checked = false, checkable = true, onSelect = {}),
            ),
        )
        compose.setContent { TermuxShellTheme { TerminalActionsMenu(state) } }

        val shareLeft = compose.onNodeWithText("Share").getUnclippedBoundsInRoot().left
        val uncheckedLeft = compose.onNodeWithText("Keep screen on").getUnclippedBoundsInRoot().left
        assertEquals(shareLeft.value, uncheckedLeft.value, 0.5f)

        state.show(
            listOf(
                TerminalAction("share", "Share") {},
                TerminalAction("keep", "Keep screen on", checked = true, checkable = true, onSelect = {}),
            ),
        )
        compose.waitForIdle()
        val checkedLeft = compose.onNodeWithText("Keep screen on").getUnclippedBoundsInRoot().left
        assertEquals(shareLeft.value, checkedLeft.value, 0.5f)
    }

    @Test
    fun `escape dismisses the menu from its root`() {
        val state = TerminalActionsState()
        state.show(listOf(TerminalAction("share", "Share") {}))

        compose.setContent { TermuxShellTheme { TerminalActionsMenu(state) } }
        compose.waitForIdle()
        compose.onNodeWithTag(TerminalActionsMenuTags.ROOT)
            .performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertFalse("Escape must close the menu", state.expanded)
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
