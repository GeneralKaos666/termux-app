package com.termux.app.ui.sessions

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.termux.app.domain.sessions.SessionItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.Config

/** The "+" starts a session directly; its long-press is the permanent palette shortcut. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionsBarNewSessionTest {

    @get:Rule
    val compose = createComposeRule()

    private var newSessions = 0
    private var paletteOpens = 0

    private fun setContent() {
        compose.setContent {
            SessionsBar(
                sessions = listOf(
                    SessionItem(
                        id = 1,
                        title = "bash",
                        running = true,
                        exitCode = 0,
                        active = true,
                        subtitle = null,
                    ),
                ),
                onSelect = {},
                onRename = {},
                onClose = {},
                onMove = { _, _ -> },
                onNewSession = { newSessions++ },
                onNewFloatSession = {},
                onCollapse = {},
                onOpenPalette = { paletteOpens++ },
            )
        }
    }

    @Test
    fun `tap on plus starts a session without opening a menu`() {
        setContent()
        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).performClick()

        assertEquals(1, newSessions)
        assertEquals(0, paletteOpens)
    }

    @Test
    fun `long press on plus opens the palette even with no bar actions`() {
        setContent()
        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).performTouchInput { longClick() }

        assertEquals(0, newSessions)
        assertEquals(1, paletteOpens)
    }
}
