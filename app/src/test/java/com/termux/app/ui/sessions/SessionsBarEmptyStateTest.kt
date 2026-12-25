package com.termux.app.ui.sessions

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionsBarEmptyStateTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `start a session is exposed as a button`() {
        compose.setContent {
            TermuxShellTheme {
                SessionsBarEmptyState(
                    starterCommands = emptyList(),
                    onNewSession = {},
                    onStarterCommand = {},
                    startSessionLabel = "Start a session",
                )
            }
        }

        compose.onNodeWithContentDescription("Start a session")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }
}
