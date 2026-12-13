package com.termux.app.ui.sessions

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** The collapse control and the first pill must not share an edge. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionsBarGapTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setBar(sessions: List<SessionItem>) {
        compose.setContent {
            TermuxShellTheme {
                SessionsBar(
                    sessions = sessions,
                    onSelect = {},
                    onRename = {},
                    onClose = {},
                    onMove = { _, _ -> },
                    onNewSession = {},
                    onNewFloatSession = {},
                    onCollapse = {},
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the first pill starts one gap after the collapse control`() {
        setBar(
            listOf(
                SessionItem(
                    id = 1,
                    title = "bash",
                    running = true,
                    exitCode = 0,
                    active = true,
                    subtitle = null,
                ),
            ),
        )

        val collapse = compose.onNodeWithTag(SessionsBarTags.COLLAPSE)
            .fetchSemanticsNode().boundsInRoot
        val tabs = compose.onNodeWithTag(SessionsBarTags.TABS)
            .fetchSemanticsNode().boundsInRoot
        val expected = with(compose.density) { SESSION_CONTROL_GAP.toPx() }

        assertEquals(
            "chevron ends at ${collapse.right}, tabs start at ${tabs.left}",
            expected,
            tabs.left - collapse.right,
            0.5f,
        )
    }
}
