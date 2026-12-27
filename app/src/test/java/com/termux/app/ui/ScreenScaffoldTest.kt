package com.termux.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ScreenScaffoldTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `title and back stay outside the body and back runs the callback`() {
        var back = false
        compose.setContent {
            ScreenScaffold(title = "Screen", onBack = { back = true }) { body ->
                Text("Body", modifier = body)
            }
        }

        compose.onNodeWithText("Screen").assertExists()
        compose.onNodeWithText("Body").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }

    @Test
    fun `optional help action names the offline hub and runs its callback`() {
        var help = false
        compose.setContent {
            ScreenScaffold(title = "Screen", onBack = {}, onHelp = { help = true }) { body ->
                Text("Body", modifier = body)
            }
        }

        val helpDescription = compose.activity.getString(R.string.settings_help_summary)
        assertFalse("help label should not name the wiki", helpDescription.contains("wiki", ignoreCase = true))
        assertTrue("help label should name the offline hub", helpDescription.contains("Offline", ignoreCase = true))
        compose.onNodeWithContentDescription(helpDescription).performClick()
        assertTrue(help)
    }

    @Test
    fun `unrelated recomposition keeps the window backdrop`() {
        var title by mutableStateOf("Screen")
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF101010))) {
                ScreenScaffold(title = title, onBack = {}) { body ->
                    Text("Body", modifier = body)
                }
            }
        }
        compose.waitForIdle()
        val first = shadowOf(compose.activity.window).backgroundDrawable

        title = "Changed"
        compose.waitForIdle()

        assertSame(
            "recomposition replaced the window background drawable",
            first,
            shadowOf(compose.activity.window).backgroundDrawable,
        )
    }

    @Test
    fun `changing the scheme backdrop updates the window background`() {
        var light by mutableStateOf(true)
        compose.setContent {
            val scheme = if (light) {
                lightColorScheme(background = Color(0xFFFFFFFF))
            } else {
                darkColorScheme(background = Color(0xFF000000))
            }
            MaterialTheme(colorScheme = scheme) {
                ScreenScaffold(title = "Screen", onBack = {}) { body ->
                    Text("Body", modifier = body)
                }
            }
        }
        compose.waitForIdle()
        val first = shadowOf(compose.activity.window).backgroundDrawable

        light = false
        compose.waitForIdle()

        assertNotSame(first, shadowOf(compose.activity.window).backgroundDrawable)
    }
}
