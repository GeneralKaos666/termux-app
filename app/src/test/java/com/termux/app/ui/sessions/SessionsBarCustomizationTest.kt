package com.termux.app.ui.sessions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarBuiltInIds
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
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
            layout = LayoutSettings(
                visibleSessionActions = listOf(SessionAction.FLOAT, SessionAction.PALETTE),
                paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT,
            ),
        )

        compose.onNodeWithTag(SessionsBarTags.COLLAPSE).assertExists()
        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).assertExists()
        compose.onNodeWithTag(SessionsBarTags.control("builtin.float")).assertExists()
        compose.onNodeWithTag(SessionsBarTags.control("builtin.palette")).assertDoesNotExist()
        // The legacy built-in tags alias the shared control tag scheme.
        compose.onNodeWithTag(SessionsBarTags.control(SessionBarBuiltInIds.COLLAPSE)).assertExists()
        compose.onNodeWithTag(SessionsBarTags.control(SessionBarBuiltInIds.NEW_SESSION)).assertExists()
    }

    @Test
    fun `indicator inset follows resolved active tab corner radius`() {
        setBar(
            sessions = listOf(session),
            customization = SessionBarCustomization(
                style = SessionBarStyle(tabActive = PartStyle(cornerRadiusDp = 4)),
            ),
            layout = LayoutSettings(cornerStyle = CornerStyle.ROUNDED, cornerRadiusDp = 24),
        )

        val tab = compose.onNodeWithContentDescription("bash").getUnclippedBoundsInRoot()
        val indicator = compose.onNodeWithTag(SessionsBarTags.INDICATOR).getUnclippedBoundsInRoot()
        val inset = indicator.left - tab.left
        assertEquals(
            "indicator starts ${inset} from the tab edge; expected 4dp from the active-tab radius",
            4f,
            inset.value,
            0.5f,
        )
    }

    @Test
    fun `legacy empty sessions still render trailing new-session control and start action`() {
        setBar(
            sessions = emptyList(),
            customization = SessionBarCustomization(controls = null),
        )

        compose.onNodeWithTag(SessionsBarTags.NEW_SESSION).assertExists()
        compose.onNodeWithContentDescription("Start a session").assertExists()
        compose.onNodeWithTag(SessionsBarTags.EMPTY_STATE).assertExists()
    }

    @Test
    fun `custom bar style with empty sessions renders empty state over the bar and keeps trailing control`() {
        setBar(
            sessions = emptyList(),
            customization = SessionBarCustomization(
                style = SessionBarStyle(
                    bar = PartStyle(fill = 0xFF112233.toInt(), transparencyPercent = 50),
                ),
                controls = listOf(
                    SessionBarControl(
                        id = "new",
                        action = SessionBarAction.NewSession,
                        slot = SessionBarSlot.TRAILING,
                    ),
                ),
            ),
        )

        compose.onNodeWithTag(SessionsBarTags.EMPTY_STATE).assertExists()
        compose.onNodeWithContentDescription("Start a session").assertExists()
        compose.onNodeWithTag(SessionsBarTags.control("new")).assertExists()
    }

    @Test
    fun `bar override with fill only inherits resolved transparency shape and outline`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        val layout = LayoutSettings(
            cornerStyle = CornerStyle.CUT,
            cornerRadiusDp = 7,
            cornerTransparencyPercent = 40,
        )
        val custom = ComponentCustomization(
            sessionBar = SessionBarCustomization(
                style = SessionBarStyle(bar = PartStyle(fill = 0xFF112233.toInt())),
            ),
        )
        val bar = resolveComponentStyles(palette, layout, custom).sessionBar.bar

        assertEquals(0xFF112233.toInt(), bar.fill)
        assertEquals(40, bar.transparencyPercent)
        assertEquals(CornerStyle.CUT, bar.cornerStyle)
        assertEquals(7, bar.cornerRadiusDp)
        assertEquals(palette.outlineVariant, bar.outline)
        assertTrue(PartStyle(fill = 0xFF112233.toInt()).hasBarOverrideToken())
        assertFalse(PartStyle(content = 0xFF000000.toInt()).hasBarOverrideToken())

        val overridden = resolveBarBackground(
            style = bar,
            hasBarOverride = true,
            backgroundAlpha = 0.7f,
            bellFlash = false,
            primary = Color.Red,
            legacyFill = Color.Blue,
        )
        assertEquals(Color(0xFF112233).copy(alpha = 0.6f * 0.7f), overridden)

        val legacy = resolveBarBackground(
            style = bar,
            hasBarOverride = false,
            backgroundAlpha = 0.7f,
            bellFlash = false,
            primary = Color.Red,
            legacyFill = Color.Blue,
        )
        assertEquals(Color.Blue.copy(alpha = 0.7f), legacy)
    }

    @Test
    fun `bar transparency of 100 clears the background`() {
        val style = ResolvedPartStyle(
            fill = 0xFF112233.toInt(),
            content = 0xFFFFFFFF.toInt(),
            outline = 0xFF000000.toInt(),
            outlineWidthDp = 0,
            transparencyPercent = 100,
            cornerStyle = CornerStyle.ROUNDED,
            cornerRadiusDp = 0,
            size = 48f,
        )
        assertEquals(0f, style.opacityAlpha(), 0f)
        assertEquals(
            Color(0xFF112233).copy(alpha = 0f),
            resolveBarBackground(
                style = style,
                hasBarOverride = true,
                backgroundAlpha = 1f,
                bellFlash = false,
                primary = Color.Red,
                legacyFill = Color.Blue,
            ),
        )
    }

    @Test
    fun `indicator size and content overrides keep legacy color while fill override changes it`() {
        val indicator = ResolvedPartStyle(
            fill = 0xFFC0C0C0.toInt(),
            content = 0xFF00FF00.toInt(),
            outline = 0xFF404040.toInt(),
            outlineWidthDp = 1,
            transparencyPercent = 40,
            cornerStyle = CornerStyle.ROUNDED,
            cornerRadiusDp = 1,
            size = 2f,
        )

        assertEquals(Color(0xFFC0C0C0), resolveIndicatorColor(indicator, PartStyle(size = 4f)))
        assertEquals(Color(0xFFC0C0C0), resolveIndicatorColor(indicator, PartStyle(content = 0xFF000000.toInt())))

        val filled = indicator.copy(fill = 0xFF112233.toInt())
        assertEquals(
            Color(0xFF112233).copy(alpha = 0.6f),
            resolveIndicatorColor(filled, PartStyle(fill = 0xFF112233.toInt())),
        )
    }
}
