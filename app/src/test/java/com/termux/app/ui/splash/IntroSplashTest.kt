package com.termux.app.ui.splash

import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class IntroSplashTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a tap finishes the intro immediately`() {
        var done = 0
        compose.setContent {
            TermuxShellTheme {
                IntroSplash(visible = true, onDone = { done++ })
            }
        }
        compose.waitForIdle()

        assertEquals("the intro must not finish before the tap", 0, done)

        compose.onRoot().performTouchInput { click() }
        compose.waitForIdle()

        assertEquals("a tap must skip the rest of the intro", 1, done)
    }

    @Test
    fun `system back finishes the intro immediately`() {
        var done = 0
        var backOwner: OnBackPressedDispatcherOwner? = null
        compose.setContent {
            backOwner = LocalOnBackPressedDispatcherOwner.current
            TermuxShellTheme {
                IntroSplash(visible = true, onDone = { done++ })
            }
        }
        compose.waitForIdle()

        compose.runOnUiThread { backOwner!!.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals("back must skip the rest of the intro", 1, done)
    }
}
