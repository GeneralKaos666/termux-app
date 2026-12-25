package com.termux.app.ui.floating

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FloatCloseConfirmationTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the confirmation blocks taps from reaching the terminal behind it`() {
        var behindClicks = 0

        compose.setContent {
            TermuxShellTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clickable { behindClicks++ },
                    )
                    FloatCloseConfirmation(visible = true, onCancel = {}, onClose = {})
                }
            }
        }
        compose.waitForIdle()

        compose.onRoot().performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals("a tap inside the confirmation reached the window behind it", 0, behindClicks)
    }
}
