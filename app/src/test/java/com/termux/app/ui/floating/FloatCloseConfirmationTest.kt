package com.termux.app.ui.floating

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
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

    @Test
    fun `escape cancels the confirmation`() {
        var cancels = 0
        var closes = 0
        compose.setContent {
            TermuxShellTheme {
                FloatCloseConfirmation(
                    visible = true,
                    onCancel = { cancels++ },
                    onClose = { closes++ },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("float_close_confirmation").performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertEquals(1, cancels)
        assertEquals(0, closes)
    }

    @Test
    fun `small window at large font can still scroll to and press both actions`() {
        var cancels = 0
        var closes = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                TermuxShellTheme {
                    Box(Modifier.size(200.dp)) {
                        FloatCloseConfirmation(
                            visible = true,
                            onCancel = { cancels++ },
                            onClose = { closes++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Keep open").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, cancels)

        compose.onNodeWithText("Close").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, closes)
    }
}
