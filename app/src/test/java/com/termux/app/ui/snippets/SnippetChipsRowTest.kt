package com.termux.app.ui.snippets

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SnippetChipsRowTest {

    @get:Rule
    val compose = createComposeRule()

    private val items = listOf(
        Snippet(id = "1", label = "git status", command = "git status"),
        Snippet(id = "2", label = "make", command = "make"),
    )

    @Test
    fun `chips keep a 48dp touch cell`() {
        compose.setContent {
            TermuxShellTheme {
                SnippetChipsRow(items = items, onInsert = {})
            }
        }

        compose.onNodeWithText("git status").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("make").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `chips keep at least 8dp between their touch cells`() {
        compose.setContent {
            TermuxShellTheme {
                SnippetChipsRow(items = items, onInsert = {})
            }
        }

        val first = compose.onNodeWithText("git status").getBoundsInRoot()
        val second = compose.onNodeWithText("make").getBoundsInRoot()
        val gap = second.left - first.right

        assertTrue("expected an 8dp gap, got $gap", gap >= 8.dp)
    }
}
