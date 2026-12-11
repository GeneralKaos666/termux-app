package com.termux.app.ui.sessions

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.termux.app.domain.sessions.SessionItem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

// A phone-width viewport: two fixed-width tabs must both fit on screen to be measured.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionTabTest {

    @get:Rule
    val compose = createComposeRule()

    private fun tab(title: String, subtitle: String? = null, active: Boolean = false) = SessionItem(
        id = title.hashCode(),
        title = title,
        running = true,
        exitCode = 0,
        active = active,
        subtitle = subtitle,
    )

    private fun setContent(vararg items: SessionItem) {
        compose.setContent {
            Row {
                items.forEachIndexed { index, item ->
                    SessionTab(
                        item = item,
                        unseen = false,
                        fromIndex = index,
                        sessionCount = items.size,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onTabBoundsChanged = { _, _ -> },
                        snapshotTabBounds = { emptyList() },
                        animationsEnabled = false,
                        onDragStateChanged = {},
                    )
                }
            }
        }
    }

    @Test
    fun `a live title does not resize the tab`() {
        setContent(
            tab("bash", active = true),
            tab("a terminal title far too long for a single tab, as an agent session produces"),
        )

        compose.onNodeWithContentDescription("bash").assertWidthIsEqualTo(SessionTabWidth)
        compose.onNodeWithContentDescription(
            "a terminal title far too long for a single tab, as an agent session produces",
        ).assertWidthIsEqualTo(SessionTabWidth)
    }

    @Test
    fun `a subtitle appearing does not resize the tab`() {
        setContent(
            tab("bash", subtitle = "~/repos/termux-app", active = true),
            tab("sh"),
        )

        compose.onNodeWithContentDescription("bash").assertWidthIsEqualTo(SessionTabWidth)
        compose.onNodeWithContentDescription("sh").assertWidthIsEqualTo(SessionTabWidth)
    }
}
