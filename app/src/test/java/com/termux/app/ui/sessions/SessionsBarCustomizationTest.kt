package com.termux.app.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.LocalAppCustomization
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
@Config(qualifiers = "w411dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionsBarCustomizationTest {

    @get:Rule
    val compose = createComposeRule()

    private val session = SessionItem(
        id = 1,
        title = "bash",
        running = true,
        exitCode = 0,
        active = true,
        subtitle = null,
    )

    private fun setBar(
        sessions: List<SessionItem> = listOf(session),
        customization: SessionBarCustomization = SessionBarCustomization(),
        layout: LayoutSettings = LayoutSettings(),
        onNewSession: () -> Unit = {},
        onSessionBarAction: (SessionBarAction) -> Unit = {},
    ) {
        compose.setContent {
            TermuxShellTheme {
                CompositionLocalProvider(LocalAppCustomization provides AppCustomization(layout = layout)) {
                    SessionsBar(
                        sessions = sessions,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onNewSession = onNewSession,
                        onNewFloatSession = {},
                        onCollapse = {},
                        customization = customization,
                        onSessionBarAction = onSessionBarAction,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `custom leading and trailing controls render and dispatch callbacks`() {
        val actions = mutableListOf<SessionBarAction>()
        var newSessions = 0
        setBar(
            customization = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "send",
                        action = SessionBarAction.SendText("hello", false),
                        slot = SessionBarSlot.LEADING,
                        label = "Send hello",
                    ),
                    SessionBarControl(
                        id = "run",
                        action = SessionBarAction.RunCommand("ls"),
                        slot = SessionBarSlot.TRAILING,
                        label = "Run ls",
                    ),
                    SessionBarControl(
                        id = "new",
                        action = SessionBarAction.NewSession,
                        slot = SessionBarSlot.TRAILING,
                    ),
                ),
            ),
            onNewSession = { newSessions++ },
            onSessionBarAction = { actions += it },
        )

        compose.onNodeWithContentDescription("Send hello").performClick()
        compose.onNodeWithContentDescription("Run ls").performClick()
        compose.onNodeWithTag(SessionsBarTags.control("new")).performClick()

        assertEquals(
            listOf(
                SessionBarAction.SendText("hello", false),
                SessionBarAction.RunCommand("ls"),
            ),
            actions,
        )
        assertEquals(1, newSessions)
    }

    @Test
    fun `disabled and hidden palette controls do not render`() {
        setBar(
            layout = LayoutSettings(paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT),
            customization = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "disabled",
                        action = SessionBarAction.SendText("x", false),
                        slot = SessionBarSlot.LEADING,
                        enabled = false,
                        label = "Disabled action",
                    ),
                    SessionBarControl(
                        id = "palette",
                        action = SessionBarAction.OpenPalette,
                        slot = SessionBarSlot.TRAILING,
                        label = "Palette action",
                    ),
                    SessionBarControl(
                        id = "visible",
                        action = SessionBarAction.NewSession,
                        slot = SessionBarSlot.TRAILING,
                        label = "Visible action",
                    ),
                ),
            ),
        )

        compose.onNodeWithTag(SessionsBarTags.control("disabled")).assertDoesNotExist()
        compose.onNodeWithTag(SessionsBarTags.control("palette")).assertDoesNotExist()
        compose.onNodeWithTag(SessionsBarTags.control("visible")).assertExists()
    }

    @Test
    fun `custom icon size does not shrink the 48dp touch target`() {
        setBar(
            customization = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "small",
                        action = SessionBarAction.SendText("hi", false),
                        slot = SessionBarSlot.LEADING,
                        label = "Small action",
                        style = PartStyle(size = 16f),
                    ),
                ),
            ),
        )

        val bounds = compose.onNodeWithTag(SessionsBarTags.control("small"))
            .getUnclippedBoundsInRoot()
        assertTrue("width ${bounds.right - bounds.left} < 48dp", bounds.right - bounds.left >= 48.dp)
        assertTrue("height ${bounds.bottom - bounds.top} < 48dp", bounds.bottom - bounds.top >= 48.dp)
    }

    @Test
    fun `empty sessions keep a start action when new-session control is hidden`() {
        setBar(
            sessions = emptyList(),
            customization = SessionBarCustomization(
                controls = listOf(
                    SessionBarControl(
                        id = "send",
                        action = SessionBarAction.SendText("hi", false),
                        slot = SessionBarSlot.LEADING,
                        label = "Send hi",
                    ),
                ),
            ),
        )

        compose.onNodeWithContentDescription("Start a session").assertExists()
        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).assertDoesNotExist()
    }

    @Test
    fun `legacy layout still renders collapse plus and visible actions`() {
        setBar(
            customization = SessionBarCustomization(controls = null),
            layout = LayoutSettings(visibleSessionActions = listOf(SessionAction.FLOAT)),
        )

        compose.onNodeWithTag(SessionsBarTags.COLLAPSE).assertExists()
        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).assertExists()
        compose.onNodeWithTag(SessionsBarTags.control("builtin.float")).assertExists()
        compose.onNodeWithTag(SessionsBarTags.control("builtin.palette")).assertDoesNotExist()
    }
}
