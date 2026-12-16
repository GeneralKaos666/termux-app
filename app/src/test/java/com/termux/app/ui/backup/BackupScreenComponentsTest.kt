package com.termux.app.ui.backup

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupScreenComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tapping the backup switch label toggles the row`() {
        var toggled = false
        compose.setContent {
            SwitchRow(
                text = "Include home directory",
                checked = false,
                enabled = true,
                onCheckedChange = { toggled = it },
            )
        }

        compose.onNodeWithText("Include home directory").performClick()

        assertTrue(toggled)
    }
}
