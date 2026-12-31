package com.termux.app.ui.snippets

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.termux.app.data.snippets.SnippetStore
import com.termux.app.data.ui.UiPreferences
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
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
class SnippetsScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakePrefs : UiPreferences {
        private val values = mutableMapOf<String, Any?>()
        override fun getBoolean(key: String, def: Boolean): Boolean = values[key] as? Boolean ?: def
        override fun setBoolean(key: String, value: Boolean) {
            values[key] = value
        }

        override fun getString(key: String, def: String?): String? = values[key] as? String ?: def
        override fun setString(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    private fun state(): SnippetsState = SnippetsState(SnippetStore(FakePrefs()))

    private fun show(state: SnippetsState) {
        compose.setContent {
            TermuxShellTheme {
                SnippetsScreen(state = state, onApply = {}, onDiscard = {})
            }
        }
        compose.waitForIdle()
    }

    private fun assertActionsBottomAnchored() {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val add = compose.onNodeWithText("Add snippet").getUnclippedBoundsInRoot()
        assertTrue(
            "Add snippet bottom ${add.bottom} must sit at the bottom of the screen, not hug " +
                "the message near the top (root bottom ${root.bottom})",
            add.bottom >= root.bottom - 24.dp,
        )
    }

    @Test
    fun `empty snippets keep the action row bottom anchored and hide apply`() {
        show(state())

        assertActionsBottomAnchored()
        compose.onNodeWithTag(SnippetsTags.EMPTY).assertExists()
        compose.onNodeWithText("Apply").assertDoesNotExist()
        compose.onNodeWithTag(SnippetsTags.UNSAVED).assertDoesNotExist()
    }

    @Test
    fun `editing shows unsaved state and apply`() {
        val state = state()
        show(state)

        compose.onNodeWithText("Add snippet").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SnippetsTags.UNSAVED).assertExists()
        compose.onNodeWithText("Apply").assertExists()
    }

    @Test
    fun `deleting a snippet offers undo`() {
        val state = state()
        state.add("build", "npm run build")
        show(state)

        compose.onNodeWithContentDescription("Delete build").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Snippet deleted").assertExists()
        assertEquals(0, state.items.size)

        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals("build", state.items.single().label)
    }

    @Test
    fun `populated snippets keep the action row bottom anchored`() {
        val state = state()
        state.add("build", "npm run build")
        show(state)

        assertActionsBottomAnchored()
    }

    @Test
    fun `help action opens the snippets topic`() {
        var help = false
        compose.setContent {
            TermuxShellTheme {
                SnippetsScreen(
                    state = state(),
                    onApply = {},
                    onDiscard = {},
                    onHelp = { help = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Help").performClick()
        assertTrue(help)
    }
}
