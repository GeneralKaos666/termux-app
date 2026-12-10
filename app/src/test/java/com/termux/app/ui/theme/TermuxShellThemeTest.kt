package com.termux.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** The shell theme must provide readable default text, not the platform black. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxShellThemeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `default content color contrasts against the shell background`() {
        var contentColor = Color.Unspecified
        var backgroundColor = Color.Unspecified
        compose.setContent {
            TermuxShellTheme {
                contentColor = LocalContentColor.current
                backgroundColor = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()

        assertTrue(
            "content colour $contentColor on $backgroundColor must reach 4.5:1",
            contrast(contentColor, backgroundColor) >= 4.5f,
        )
    }

    private fun contrast(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun luminance(color: Color): Float {
        fun channel(value: Float): Float =
            if (value <= 0.03928f) value / 12.92f
            else Math.pow(((value + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        return 0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }
}
