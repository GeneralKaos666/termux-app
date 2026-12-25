package com.termux.app.ui.splash

import androidx.compose.material3.MaterialTheme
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
class TypewriterTextTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `accessibility exposes the complete text while animation is mid-way`() {
        compose.setContent {
            TermuxShellTheme {
                TypewriterText(
                    text = "Welcome to Termux",
                    animationsEnabled = true,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    durationMs = 10_000,
                )
            }
        }

        compose.onNodeWithContentDescription("Welcome to Termux")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
    }
}
