package com.termux.app.ui.firstrun

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BootstrapInstallBannerTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the missing bootstrap offers an install action`() {
        var installs = 0
        compose.setContent {
            TermuxShellTheme {
                BootstrapInstallBanner(onInstall = { installs++ })
            }
        }

        compose.onNodeWithText("Base packages are missing").assertExists()
        compose.onNodeWithText("Install packages").performClick()

        assertEquals(1, installs)
    }
}
