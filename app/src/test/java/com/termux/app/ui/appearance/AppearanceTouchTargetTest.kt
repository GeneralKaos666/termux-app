package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.termux.R
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceTouchTargetTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `appearance toggle rows keep at least a 48dp touch target`() {
        compose.setContent {
            TermuxShellTheme {
                Column {
                    ToggleRow(
                        title = R.string.termux_terminal_view_terminal_margin_adjustment_title,
                        summary = R.string.termux_terminal_view_terminal_margin_adjustment_on,
                        checked = true,
                        tag = AppearanceTags.DISPLAY_MARGIN,
                        onChange = {},
                    )
                    LigaturesRow(enabled = true, onChange = {})
                }
            }
        }
        compose.waitForIdle()

        listOf(
            AppearanceTags.DISPLAY_MARGIN,
            AppearanceTags.DISPLAY_LIGATURES,
        ).forEach { tag ->
            val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag height ${bounds.height} must be at least 48dp", bounds.height >= 48.dp)
        }
    }
}
