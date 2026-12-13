package com.termux.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
class ScreenScaffoldTest {

    @get:Rule
    val compose = createComposeRule()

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
}
