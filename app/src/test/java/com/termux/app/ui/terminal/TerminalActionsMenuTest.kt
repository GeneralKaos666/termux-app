package com.termux.app.ui.terminal

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
    fun `checkable action exposes its checked state`() {
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction(
                    label = "Keep screen on",
                    checked = true,
                    checkable = true,
                    onSelect = {},
                ),
            ),
        )

        compose.setContent { TerminalActionsMenu(state) }

        compose.onNodeWithText("Keep screen on").assertIsOn()
    }
}
