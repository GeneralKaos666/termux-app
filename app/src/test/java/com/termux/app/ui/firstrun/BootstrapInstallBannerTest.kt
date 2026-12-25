package com.termux.app.ui.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

    @Test
    fun `the install action stays visible at large font scale`() {
        compose.setContent {
            TermuxShellTheme {
                val density = LocalDensity.current
                Box(modifier = Modifier.width(360.dp)) {
                    CompositionLocalProvider(
                        LocalDensity provides Density(density.density, fontScale = 2f),
                    ) {
                        BootstrapInstallBanner(onInstall = {})
                    }
                }
            }
        }

        compose.onNodeWithText("Base packages are missing").assertIsDisplayed()
        compose.onNodeWithText("Install packages").assertIsDisplayed()
    }
}
