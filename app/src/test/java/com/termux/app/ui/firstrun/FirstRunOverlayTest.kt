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
    fun `escape closes the overlay while installing`() {
        setOverlay(installing = true)

        compose.onNodeWithTag(FirstRunOverlayTags.ROOT)
            .performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertEquals(1, skips)
    }
}
