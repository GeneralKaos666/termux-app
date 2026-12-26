package com.termux.app.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SearchBarTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `match case reports the behaviour of the next search`() {
        var state by mutableStateOf(SearchUiState(ignoreCase = true))

        compose.setContent {
            TermuxShellTheme {
                SearchBar(
                    state = state,
                    onQueryChange = {},
                    onToggleCase = { state = state.copy(ignoreCase = !state.ignoreCase) },
                    onToggleRegex = {},
                    onToggleWord = {},
                    onPrevious = {},
                    onNext = {},
                    onClose = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Match case").assertIsOff()
        assertTrue(state.ignoreCase)

        compose.onNodeWithContentDescription("Match case").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Match case").assertIsOn()
        assertFalse(state.ignoreCase)
        compose.onNodeWithText("Find", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `escape closes the search from a toolbar control`() {
        var closed = 0

        compose.setContent {
            TermuxShellTheme {
                SearchBar(
                    state = SearchUiState(),
                    onQueryChange = {},
                    onToggleCase = {},
                    onToggleRegex = {},
                    onToggleWord = {},
                    onPrevious = {},
                    onNext = {},
                    onClose = { closed++ },
                )
            }
        }

        compose.onNodeWithContentDescription("Match case").requestFocus()
        compose.onNodeWithContentDescription("Match case")
            .performKeyInput { pressKey(Key.Escape) }
        compose.waitForIdle()

        assertEquals(1, closed)
    }
}
