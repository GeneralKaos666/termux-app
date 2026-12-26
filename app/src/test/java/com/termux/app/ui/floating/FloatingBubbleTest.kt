package com.termux.app.ui.floating

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.IntOffset
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FloatingBubbleTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `bubble exposes move and reset accessibility actions`() {
        var drag = IntOffset.Zero
        var resets = 0
        compose.setContent {
            TermuxShellTheme {
                Box {
                    FloatingBubble(
                        onTap = {},
                        onDrag = { drag = it },
                        onReset = { resets++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        val actions = compose.onNodeWithContentDescription("Open terminal")
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]

        listOf(
            "Move bubble up",
            "Move bubble down",
            "Move bubble left",
            "Move bubble right",
            "Reset bubble position",
        ).forEach { label ->
            assertTrue("missing action $label", actions.any { it.label == label })
        }
        actions.first { it.label == "Move bubble right" }.action()
        assertTrue(drag.x > 0)
        assertEquals(0, drag.y)
        actions.first { it.label == "Reset bubble position" }.action()
        assertEquals(1, resets)
    }
}
