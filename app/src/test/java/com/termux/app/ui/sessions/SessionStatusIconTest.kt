package com.termux.app.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1200dp-h891dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class SessionStatusIconTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setBar(
        sessions: List<SessionItem>,
        customization: SessionBarCustomization = SessionBarCustomization(),
    ) {
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        val layout = LayoutSettings()
        val componentCustomization = ComponentCustomization(sessionBar = customization)
        val resolvedStyles = resolveComponentStyles(palette, layout, componentCustomization)
        compose.setContent {
            TermuxShellTheme {
                CompositionLocalProvider(
                    LocalAppCustomization provides AppCustomization(layout = layout),
                    LocalComponentCustomization provides componentCustomization,
                    LocalResolvedComponentStyles provides resolvedStyles,
                    LocalShellAnimationsEnabled provides false,
                ) {
                    SessionsBar(
                        sessions = sessions,
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onNewSession = {},
                        onNewFloatSession = {},
                        onCollapse = {},
                        customization = customization,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun state(title: String, description: String) {
        compose.onNodeWithContentDescription(title)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description))
    }

    @Test
    fun `tab state descriptions distinguish idle busy unseen exited and error`() {
        setBar(
            listOf(
                SessionItem(1, "idle", true, 0, true, busy = false),
                SessionItem(2, "busy", true, 0, false, busy = true),
                SessionItem(3, "unseen", true, 0, false, busy = true, unseenOutput = true),
                SessionItem(4, "ok", false, 0, false),
                SessionItem(5, "bad", false, 1, false),
            ),
        )

        state("idle", "Idle")
        state("busy", "Working")
        state("unseen", "Working, New output")
        state("ok", "Exited")
        state("bad", "Exited with error")
    }

    @Test
    fun `status icon exposes a per-session test tag`() {
        setBar(
            listOf(
                SessionItem(7, "shell", true, 0, true),
            ),
        )
        compose.onNodeWithTag(SessionsBarTags.statusIcon(7), useUnmergedTree = true).assertExists()
    }
}
