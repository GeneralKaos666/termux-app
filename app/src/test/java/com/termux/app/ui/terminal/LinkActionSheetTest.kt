package com.termux.app.ui.terminal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class LinkActionSheetTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `dismissing the sheet hides it`() {
        val state = LinkActionState().apply { show("https://example.com") }

        compose.setContent {
            TermuxShellTheme {
                LinkActionSheet(state, onAction = { _, _ -> }, onDismiss = state::dismiss)
            }
        }
        compose.onNodeWithText("https://example.com").assertExists()

        compose.onAllNodes(isRoot())[1].performTouchInput { click(Offset(1f, 1f)) }
        compose.waitForIdle()

        org.junit.Assert.assertFalse("onDismissRequest did not fire", state.visible)
        compose.onNodeWithText("https://example.com").assertDoesNotExist()
    }
}
