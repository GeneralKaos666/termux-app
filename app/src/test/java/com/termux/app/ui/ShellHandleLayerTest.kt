package com.termux.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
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
class ShellHandleLayerTest {

    @get:Rule
    val compose = createComposeRule()

    private var expandCount = 0

    private fun setLayer(keysVisible: Boolean = false) {
        compose.setContent {
            TermuxShellTheme {
                Box(
                    Modifier
                        .size(320.dp)
                        .testTag(TEST_ROOT),
                ) {
                    ShellHandleLayer(
                        sessionsVisible = { true },
                        keysVisible = { keysVisible },
                        sessionsAtTop = true,
                        extraKeysExpanded = false,
                        bottomObstructionPx = 0,
                        bellFlash = false,
                        onExpandSessions = { expandCount++ },
                        onToggleKeys = {},
                        animationsEnabled = false,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `tapping a handle still runs its action`() {
        setLayer()
        compose.onNodeWithTag(ShellHandleTags.SESSIONS).performClick()
        assertEquals(1, expandCount)
    }

    @Test
    fun `the keys chevron is absent while its visibility is off`() {
        setLayer(keysVisible = false)

        compose.onNodeWithTag(ShellHandleTags.KEYS).assertDoesNotExist()
        compose.onNodeWithTag(ShellHandleTags.SESSIONS).assertExists()
    }

    @Test
    fun `the keys chevron is present while its visibility is on`() {
        setLayer(keysVisible = true)

        compose.onNodeWithTag(ShellHandleTags.KEYS).assertExists()
    }

    @Test
    fun `hiding the chevron keeps the key grid expanded`() {
        assertTrue(extraKeysGridExpanded(extraKeysExpanded = true, handleVisible = true))
        assertFalse(extraKeysGridExpanded(extraKeysExpanded = false, handleVisible = true))
        assertTrue(extraKeysGridExpanded(extraKeysExpanded = false, handleVisible = false))
        assertTrue(extraKeysGridExpanded(extraKeysExpanded = true, handleVisible = false))
    }

    @Test
    fun `dragging a handle moves it and clamps it inside the shell`() {
        setLayer()
        val handle = compose.onNodeWithTag(ShellHandleTags.SESSIONS)
        val before = handle.fetchSemanticsNode().boundsInRoot

        handle.performTouchInput {
            swipe(start = center, end = center + Offset(-1000f, 1000f), durationMillis = 200)
        }
        compose.waitForIdle()

        assertEquals("a drag must not fire the tap action", 0, expandCount)
        val after = handle.fetchSemanticsNode().boundsInRoot
        val root = compose.onNodeWithTag(TEST_ROOT).fetchSemanticsNode().boundsInRoot
        assertTrue("handle did not move left: $before -> $after", after.left < before.left)
        assertTrue("handle did not move down: $before -> $after", after.top > before.top)
        assertTrue("handle escaped the left edge: $after", after.left >= root.left)
        assertTrue("handle escaped the top edge: $after", after.top >= root.top)
        assertTrue("handle escaped the right edge: $after / $root", after.right <= root.right)
        assertTrue("handle escaped the bottom edge: $after / $root", after.bottom <= root.bottom)
    }

    private companion object {
        const val TEST_ROOT = "shell_handle_layer_test_root"
    }
}
