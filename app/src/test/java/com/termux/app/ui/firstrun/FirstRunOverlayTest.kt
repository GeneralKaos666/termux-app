package com.termux.app.ui.firstrun

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FirstRunOverlayTest {

    @get:Rule
    val compose = createComposeRule()

    private var skips = 0
    private var backOwner: OnBackPressedDispatcherOwner? = null

    private fun setOverlay(
        installing: Boolean = false,
        failed: Boolean = false,
        reason: String? = null,
    ) {
        compose.setContent {
            backOwner = LocalOnBackPressedDispatcherOwner.current
            TermuxShellTheme {
                FirstRunOverlay(
                    installing = installing,
                    stage = null,
                    failed = failed,
                    failureReason = reason,
                    hasSession = true,
                    onInstall = {},
                    onSkip = { skips++ },
                )
            }
        }
    }

    @Test
    fun `a failed install shows the installer reason`() {
        setOverlay(failed = true, reason = "Not enough free space")

        compose.onNodeWithText("Not enough free space").assertExists()
    }

    @Test
    fun `welcome title is a heading exposed as full text`() {
        setOverlay()

        compose.onNodeWithContentDescription("Welcome to Termux")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun `escape closes the overlay instead of dead-ending`() {
        setOverlay()

        compose.onNodeWithTag(FirstRunOverlayTags.ROOT)
            .performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertEquals(1, skips)
    }

    @Test
    fun `system back closes the overlay instead of dead-ending`() {
        setOverlay()

        compose.runOnUiThread { backOwner!!.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, skips)
    }

    @Test
    fun `escape while installing asks before leaving the overlay`() {
        setOverlay(installing = true)

        compose.onNodeWithTag(FirstRunOverlayTags.ROOT)
            .performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertEquals(0, skips)
        compose.onNodeWithText("Install still running").assertExists()
        compose.onNodeWithText(
            "Still preparing the download. Closing this panel lets the install continue in the " +
                "background while you use the terminal.",
        ).assertExists()
        compose.onNodeWithTag(FirstRunOverlayTags.LEAVE_CONFIRM).performClick()
        compose.waitForIdle()
        assertEquals(1, skips)
    }

    @Test
    fun `back while installing keeps the overlay until leave is confirmed`() {
        setOverlay(installing = true)

        compose.runOnUiThread { backOwner!!.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(0, skips)
        compose.onNodeWithText("Install still running").assertExists()
        compose.onNodeWithTag(FirstRunOverlayTags.LEAVE_STAY).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Install still running").assertDoesNotExist()
        assertEquals(0, skips)
    }

    @Test
    fun `installing shows the continue in background action`() {
        setOverlay(installing = true)

        compose.onNodeWithTag(FirstRunOverlayTags.BACKGROUND_ACTION).assertExists().performClick()
        compose.waitForIdle()

        assertEquals(1, skips)
    }
}
