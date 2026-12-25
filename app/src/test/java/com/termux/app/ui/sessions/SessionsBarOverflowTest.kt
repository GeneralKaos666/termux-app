package com.termux.app.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.TermuxShellTheme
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
class SessionsBarOverflowTest {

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
        customization: SessionBarCustomization,
        onSessionBarAction: (SessionBarAction) -> Unit = {},
    ) {
        val layout = LayoutSettings()
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        val componentCustomization = ComponentCustomization(sessionBar = customization)
        val resolved = resolveComponentStyles(palette, layout, componentCustomization)
        compose.setContent {
            TermuxShellTheme {
                CompositionLocalProvider(
                    LocalAppCustomization provides AppCustomization(layout = layout),
                    LocalComponentCustomization provides componentCustomization,
                    LocalResolvedComponentStyles provides resolved,
                    LocalShellAnimationsEnabled provides false,
                ) {
                    SessionsBar(
                        sessions = listOf(session),
                        onSelect = {},
                        onRename = {},
                        onClose = {},
                        onMove = { _, _ -> },
                        onNewSession = {},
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
    fun `six enabled controls keep a usable tab strip and move overflow into a menu`() {
        val actions = mutableListOf<SessionBarAction>()
        val controls =
            (1..3).map { index ->
                SessionBarControl(
                    id = "lead$index",
                    action = SessionBarAction.RunCommand("lead$index"),
                    slot = SessionBarSlot.LEADING,
                    label = "Lead $index",
                )
            } + (1..3).map { index ->
                SessionBarControl(
                    id = "trail$index",
                    action = SessionBarAction.RunCommand("trail$index"),
                    slot = SessionBarSlot.TRAILING,
                    label = "Trail $index",
                )
            }
        setBar(SessionBarCustomization(controls = controls)) { actions += it }

        val tabs = compose.onNodeWithTag(SessionsBarTags.TABS).getUnclippedBoundsInRoot()
        assertTrue(
            "tab strip width ${tabs.right - tabs.left} must stay usable",
            tabs.right - tabs.left >= 96.dp,
        )
        compose.onNodeWithTag(SessionsBarTags.OVERFLOW).assertExists().performClick()
        compose.onNodeWithText("Trail 2").performClick()
        assertTrue(actions.contains(SessionBarAction.RunCommand("trail2")))
    }
}
