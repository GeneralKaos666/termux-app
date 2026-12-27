package com.termux.app.ui.appearance

import android.os.Looper
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.height
import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.ui.studio.StudioTags
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceHubTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `shared apply bar is hidden while clean on every tab`() {
        setScreen(controller())
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertDoesNotExist()
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
        compose.onNodeWithText("Layout").performClick()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
        compose.onNodeWithText("Controls").performClick()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
    }

    @Test
    fun `all five tabs are reachable from the row without an overflow menu`() {
        setScreen(controller())

        listOf("Terminal", "App theme", "Layout", "Status indicator", "Controls").forEach { label ->
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("All appearance tabs").assertDoesNotExist()
        compose.onNodeWithText("Controls").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Session bar").assertIsDisplayed()
        compose.onNodeWithTag("studio_reset").assertExists()
    }

    @Test
    fun `editing a control enables apply and discard without writing`() {
        val controller = controller()
        setScreen(controller)
        controller.state.setForeground(0xFF123456.toInt())
        compose.waitForIdle()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsEnabled()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertIsEnabled()
        compose.onNodeWithTag(AppearanceTags.UNSAVED_CHANGES).assertExists()
        assertTrue(controller.hasUnsavedChanges)
        assertFalse(File(folder.root, "colors.properties").exists())
    }

    @Test
    fun `discard restores all drafts and disables the bar after confirmation`() {
        var backs = 0
        val controller = controller()
        setScreen(controller, onBack = { backs++ })
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.chrome = controller.state.chrome.copy(accent = 0xFF00FF00.toInt())
        controller.state.layout = controller.state.layout.copy(cornerRadiusDp = 3)
        controller.state.display = controller.state.display.copy(dim = 10)
        compose.waitForIdle()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithText("Your staged appearance changes will be lost.").assertExists()
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, backs)
        compose.onNodeWithTag(AppearanceTags.CANCEL_DISCARD).performClick()
        compose.waitForIdle()
        assertTrue(controller.hasUnsavedChanges)

        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).performClick()
        compose.onNodeWithTag(AppearanceTags.CONFIRM_DISCARD).performClick()
        compose.waitForIdle()
        assertFalse(controller.hasUnsavedChanges)
        assertEquals(ChromeThemeSettings(), controller.state.chrome)
        assertEquals(LayoutSettings(), controller.state.layout)
        assertEquals(60, controller.state.display.dim)
        assertEquals("discard keeps the user on the appearance screen", 0, backs)
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertDoesNotExist()
    }

    @Test
    fun `apply bar shows saving progress and disables actions while in flight`() {
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.markApplySaving()
        controller.state.markBusy(true)
        setScreen(controller)

        compose.onNodeWithTag(AppearanceTags.APPLY_PROGRESS).assertExists()
        compose.onNodeWithText("Saving…").assertExists()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsNotEnabled()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertIsNotEnabled()
    }

    @Test
    fun `apply failure appears inline in the bar and retries apply`() {
        var applies = 0
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.markApplyFailed()
        setScreen(controller, onApply = { applies++ })

        compose.onNodeWithTag(AppearanceTags.APPLY_ERROR).assertExists()
        compose.onNodeWithText("The appearance could not be saved").assertExists()
        compose.onNodeWithText("Retry").assertIsEnabled().performClick()

        assertEquals(1, applies)
    }

    @Test
    fun `back while saving explains that the current change must finish`() {
        var backs = 0
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.markApplySaving()
        controller.state.markBusy(true)
        setScreen(controller, onBack = { backs++ })

        compose.onNodeWithTag(AppearanceTags.BACK).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0, backs)
        assertEquals(
            "Wait for the current change to finish before leaving",
            ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun `applying calls the apply callback only while dirty`() {
        var applies = 0
        val controller = controller()
        setScreen(controller, onApply = { applies++ })
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
        controller.state.setForeground(0xFF123456.toInt())
        compose.waitForIdle()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).performClick()
        assertEquals(1, applies)
    }

    @Test
    fun `changing the source stages it and marks the chrome draft dirty`() {
        val controller = controller()
        setScreen(controller)
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Theme source").performClick()
        compose.onNodeWithText("Built-in palettes").performClick()
        assertEquals(ChromeThemeSource.BUNDLED, controller.state.chrome.source)
        assertTrue(controller.hasUnsavedChanges)
    }

    @Test
    fun `staged terminal edit survives a tab switch`() {
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        setScreen(controller)
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Terminal").performClick()
        assertTrue(controller.state.isDirty)
        assertEquals(0xFF123456.toInt(), controller.state.draft.colors.foreground)
    }

    @Test
    fun `custom low contrast follow-terminal scheme warns`() {
        val controller = controller()
        controller.state.setBackground(0xFF000000.toInt())
        controller.state.setForeground(0xFF111111.toInt())
        setScreen(controller)
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText(
            "This preset is below WCAG AA before adjustment; the app palette will correct it.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `terminal categories start collapsed with current-value summaries`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)

        compose.onNodeWithText("Colour scheme").assertIsDisplayed()
        compose.onNodeWithText("Termux Default").assertIsDisplayed()
        compose.onNodeWithText("Custom colours").assertExists()
        compose.onNodeWithText("Font & text").assertExists()
        compose.onNodeWithText("Cursor").assertExists()
        compose.onNodeWithText("Terminal background").assertExists()
        compose.onNodeWithText("Terminal padding").assertExists()
        compose.onNodeWithText("Link handling").assertExists()
        compose.onNodeWithText("Background #000000 · foreground #ffffff").assertExists()
        compose.onNodeWithText("14 px · Regular · Monospace (default)").assertExists()
        compose.onNodeWithText("Style: Default · blink: Default").assertExists()
        compose.onNodeWithText("Solid colour · opacity 100%").assertDoesNotExist()
        compose.onNodeWithText("Keyboard margin: off · padding: Use termux.properties").assertExists()
        assertTrue(
            compose.onAllNodesWithTag(AppearanceTags.SWATCH_STRIP, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        compose.onNodeWithText("Import iTerm colours").assertDoesNotExist()
        compose.onNodeWithText("Export iTerm colours").assertDoesNotExist()
        compose.onNodeWithText("Choose font").assertDoesNotExist()
    }

    @Test
    fun `expanding colour scheme shows presets and keeps state across tab switches`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)

        compose.onNodeWithText("Nord").assertDoesNotExist()
        compose.onNodeWithText("Colour scheme").performClick()
        compose.onNodeWithText("Nord").assertExists()
        compose.onNodeWithText("Import iTerm colours").assertExists()
        compose.onNodeWithText("Export iTerm colours").assertExists()
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Terminal").performClick()
        compose.onNodeWithText("Nord").assertExists()
    }

    @Test
    fun `app theme categories are descriptive and start collapsed`() {
        setScreen(controller(), initialTab = AppearanceTab.INTERFACE)

        compose.onNodeWithText("Theme source").assertIsDisplayed()
        compose.onNodeWithText("Brightness").assertIsDisplayed()
        compose.onNodeWithText("App transparency").assertExists()
        compose.onNodeWithText("Match terminal").assertIsDisplayed()
        compose.onNodeWithText("Dark").assertIsDisplayed()
        compose.onNodeWithText("Built-in palettes").assertDoesNotExist()
    }

    @Test
    fun `layout categories start collapsed with current-value summaries`() {
        setScreen(controller(), initialTab = AppearanceTab.LAYOUT)

        compose.onNodeWithText("Session bar").assertIsDisplayed()
        compose.onNodeWithText("Top · Regular").assertIsDisplayed()
        compose.onNodeWithText("Extra keys").assertExists()
        compose.onNodeWithText("100% · Flat · 2 pages").assertExists()
        compose.onNodeWithText("Command palette").assertExists()
        compose.onNodeWithText("Open from Both").assertExists()
        compose.onNodeWithText("Floating bubble").assertExists()
        compose.onNodeWithText("Medium").assertExists()
        compose.onNodeWithText("Corners and buttons").assertExists()
        compose.onNodeWithText("Rounded · 24 dp").assertExists()
        compose.onNodeWithTag("layout_entry_session_bar").assertDoesNotExist()
    }

    @Test
    fun `terminal tab owns spacing and links controls`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
        compose.onNodeWithText("Link handling").performScrollTo().assertExists()
        compose.onNodeWithText("Ask before opening links").assertDoesNotExist()
        compose.onNodeWithText("Link handling").performClick()
        compose.onNodeWithText("Ask first").assertExists()
        compose.onNodeWithText("Ask before opening links").performScrollTo().assertExists()
        compose.onNodeWithText("Terminal padding").performScrollTo().performClick()
        compose.onNodeWithText("Keyboard margin adjustment").assertExists()
        compose.onNodeWithText("Padding source").assertExists()
        compose.onNode(hasText("Custom padding") and hasClickAction())
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Horizontal padding").assertExists()
        compose.onNodeWithText("Vertical padding").assertExists()
    }

    @Test
    fun `staged link toggle updates its summary and changed badge`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.TERMINAL)
        controller.state.display = controller.state.display.copy(linkActionSheet = false)
        compose.waitForIdle()

        compose.onNodeWithText("Open directly").performScrollTo().assertExists()
        assertTrue(compose.onAllNodesWithText("Changed").fetchSemanticsNodes().isNotEmpty())

        compose.onNodeWithText("Link handling").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AppearanceTags.DISPLAY_LINK_ACTION_SHEET)
            .performScrollTo()
            .performClick()
        assertTrue(controller.state.display.linkActionSheet)
    }

    @Test
    fun `layout tab no longer owns terminal margins`() {
        setScreen(controller(), initialTab = AppearanceTab.LAYOUT)
        compose.onNodeWithText("Terminal padding").assertDoesNotExist()
        compose.onNodeWithText("Use termux.properties").assertDoesNotExist()
    }

    @Test
    fun `target key auto-expands terminal section and scrolls into view`() {
        setScreen(
            controller(),
            initialTab = AppearanceTab.TERMINAL,
            initialTargetKey = "leaf.display.font_size",
        )
        compose.mainClock.advanceTimeBy(1000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        compose.waitForIdle()
        compose.onNodeWithText("Font size").assertExists()
        compose.onNodeWithText("Choose font").assertExists()
    }

    @Test
    fun `target key auto-expands layout section`() {
        setScreen(
            controller(),
            initialTab = AppearanceTab.LAYOUT,
            initialTargetKey = "leaf.layout.extra_keys_scale",
        )
        compose.onNodeWithText("Key height").assertExists()
        compose.onNodeWithText("Keycap style").assertExists()
    }

    @Test
    fun `target key auto-expands app theme section`() {
        setScreen(
            controller(),
            initialTab = AppearanceTab.INTERFACE,
            initialTargetKey = "leaf.chrome.source",
        )
        compose.onNodeWithText("Built-in palettes").assertExists()
    }

    @Test
    fun `terminal spacing controls edit staged state and survive tab switches`() {
        val controller = controller()
        val initialMargin = controller.state.display.marginEnabled
        setScreen(controller, initialTab = AppearanceTab.TERMINAL)

        compose.onNodeWithText("Terminal padding").performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.DISPLAY_MARGIN).performScrollTo().performClick()
        assertEquals(!initialMargin, controller.state.display.marginEnabled)
        compose.onNodeWithText("Link handling").performScrollTo().performClick()
        compose.onNodeWithText("Ask before opening links").performScrollTo()
        compose.onNode(hasText("Custom padding") and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(MarginMode.OVERRIDE, controller.state.layout.marginMode)
        compose.waitForIdle()
        assertEquals(
            2,
            compose.onAllNodesWithText("0–64 dp.").fetchSemanticsNodes().size,
        )
        assertTrue(controller.hasUnsavedChanges)

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Terminal").performClick()
        compose.onNode(hasText("Custom padding") and hasClickAction())
            .performScrollTo()
            .assertIsSelected()
    }

    @Test
    fun `selected tab survives state restoration`() {
        val controller = controller()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = 10..30,
                    onPickFont = {},
                    onImport = {},
                    onExport = {},
                    onPickBackgroundImage = {},
                    onRemoveBackgroundImage = {},
                    onApply = {},
                )
            }
        }
        compose.onNodeWithText("App theme").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Theme source").assertIsDisplayed()
    }

    @Test
    fun `settings search target opens the requested tab`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.INTERFACE)
        compose.onNodeWithText("Theme source").assertIsDisplayed()
    }

    @Test
    fun `appearance previews scroll with their controls`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
        compose.onNodeWithTag(AppearanceTags.PREVIEW_TERMINAL)
            .assert(hasAnyAncestor(hasScrollAction()))

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithTag(AppearanceTags.PREVIEW_CHROME)
            .assert(hasAnyAncestor(hasScrollAction()))

        compose.onNodeWithText("Layout").performClick()
        compose.onNodeWithTag(AppearanceTags.PREVIEW_LAYOUT)
            .assert(hasAnyAncestor(hasScrollAction()))

        compose.onNodeWithText("Status indicator").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.PREVIEW)
            .assert(hasAnyAncestor(hasScrollAction()))

        compose.onNodeWithText("Controls").performClick()
        compose.onNodeWithTag(StudioTags.PREVIEW)
            .assert(hasAnyAncestor(hasScrollAction()))
    }

    @Test
    @Config(qualifiers = "w440dp-h973dp-442dpi")
    fun `cut-corner collapsible gallery stays clickable below the 8192px clip limit`() {
        val presets = (0 until 144).map { index ->
            ColorSchemePreset(
                name = "preset-%03d".format(index),
                colors = ColorSchemes.TERMUX_DEFAULT.colors.copy(
                    background = 0xFF000000.toInt() or
                        (index shl 16) or
                        (((index * 3) % 100) shl 8) or
                        ((index * 5) % 100),
                ),
            )
        }
        val controller = controller(
            initialChrome = ChromeThemeSettings(source = ChromeThemeSource.BUNDLED),
            initialLayout = LayoutSettings(cornerStyle = CornerStyle.CUT),
        )
        setScreen(
            controller,
            initialTab = AppearanceTab.INTERFACE,
            initialTargetKey = "leaf.chrome.theme",
            customPresets = presets,
        )
        val target = "preset-143"
        compose.onNodeWithText(target).performScrollTo()
        compose.waitForIdle()
        compose.onNodeWithText(target).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(target, controller.state.chrome.presetName)
    }

    @Test
    fun `chrome gallery offers a user scheme and stages its name`() {
        val custom = ColorSchemePreset(
            "gruvbox/mine",
            ColorSchemes.GRUVBOX_DARK.colors.copy(background = 0xFF123456.toInt()),
        )
        val controller = controller(initialChrome = ChromeThemeSettings(source = ChromeThemeSource.BUNDLED))
        setScreen(controller, initialTab = AppearanceTab.INTERFACE, customPresets = listOf(custom))
        compose.onNodeWithText("App colour scheme").performScrollTo().performClick()
        compose.onNodeWithText("gruvbox/mine").performScrollTo().performClick()
        assertEquals("gruvbox/mine", controller.state.chrome.presetName)
        assertTrue(controller.hasUnsavedChanges)
    }

    @Test
    fun `scoped resets stage defaults and keep the draft dirty`() {
        val controller = controller(
            initialChrome = ChromeThemeSettings(accent = 0xFF00FF00.toInt()),
            initialLayout = LayoutSettings(extraKeysScalePercent = 120),
        )
        controller.state.display = controller.state.display.copy(interfaceTransparency = 70, dim = 20)
        controller.state.setForeground(0xFF000000.toInt())
        setScreen(controller)

        compose.onNodeWithText("Restore colours and cursor defaults").performScrollTo().performClick()
        compose.onNodeWithText("Restore colours and cursor defaults?").assertExists()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(ColorSchemes.TERMUX_DEFAULT.colors, controller.state.draft.colors)
        assertEquals(20, controller.state.display.dim)
        assertTrue(controller.hasUnsavedChanges)

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Restore app theme defaults").performScrollTo().performClick()
        compose.onNodeWithText("Restore app theme defaults?").assertExists()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(ChromeThemeSettings(), controller.state.chrome)
        assertEquals(30, controller.state.display.interfaceTransparency)
        assertEquals(20, controller.state.display.dim)

        compose.onNodeWithText("Layout").performClick()
        compose.onNodeWithText("Restore layout defaults").performScrollTo().performClick()
        compose.onNodeWithText("Restore layout defaults?").assertExists()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(100, controller.state.layout.extraKeysScalePercent)
        assertTrue(controller.hasUnsavedChanges)
        assertFalse(File(folder.root, "colors.properties").exists())
    }

    @Test
    fun `status indicator tab appears after layout and stages edits`() {
        val controller = controller()
        setScreen(controller)

        assertEquals(
            listOf(
                AppearanceTab.TERMINAL,
                AppearanceTab.INTERFACE,
                AppearanceTab.LAYOUT,
                AppearanceTab.STATUS_INDICATOR,
                AppearanceTab.BAR_KEYS,
            ),
            AppearanceTab.entries,
        )
        compose.onNodeWithText("Status indicator").assertIsDisplayed().performClick()

        compose.onNodeWithText("When it appears").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.SHOW).performScrollTo().performClick()
        assertFalse(controller.state.statusIndicator.enabled)
        assertTrue(controller.hasUnsavedChanges)
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsEnabled()

        compose.onNodeWithText("Content").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TEMPLATE).performScrollTo().performTextReplacement("[{name}] staged")
        compose.waitForIdle()
        val stagedTemplate = controller.state.statusIndicator.template
        assertEquals("[{name}] staged", stagedTemplate)

        compose.onNodeWithText("Layout").performClick()
        compose.onNodeWithText("Status indicator").performClick()
        compose.waitForIdle()
        assertEquals(stagedTemplate, controller.state.statusIndicator.template)
        compose.onNodeWithTag(StatusIndicatorTags.TEMPLATE).assertExists()
    }

    @Test
    fun `bar and keys tab is the fourth tab with shared apply and inline editor`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.BAR_KEYS)

        compose.onNodeWithText("Session bar").assertIsDisplayed()
        compose.onNodeWithText("Extra keys").assertIsDisplayed()
        compose.onNodeWithTag("studio_tab_session_bar").assertExists()
        compose.onNodeWithTag("studio_reset").assertExists()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()

        compose.onNodeWithTag("studio_tab_extra_keys").performClick()
        compose.onNodeWithTag("studio_reset").assertExists()
        compose.onNodeWithTag("studio_save").assertDoesNotExist()
        compose.onNodeWithTag("studio_discard").assertDoesNotExist()
    }

    @Test
    fun `layout tab has no studio entry cards`() {
        setScreen(controller(), initialTab = AppearanceTab.LAYOUT)

        compose.onNodeWithTag("layout_entry_session_bar").assertDoesNotExist()
        compose.onNodeWithTag("layout_entry_extra_keys").assertDoesNotExist()
    }

    @Test
    fun `component draft edits enable apply and discard restores them`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.BAR_KEYS)
        controller.state.resetExtraKeys()
        compose.waitForIdle()
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsEnabled()
        compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).performClick()
        compose.onNodeWithTag(AppearanceTags.CONFIRM_DISCARD).performClick()
        compose.waitForIdle()
        assertFalse(controller.hasUnsavedChanges)
        compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertDoesNotExist()
    }

    @Test
    fun `back with dirty draft confirms discard and cancel keeps the draft`() {
        var backs = 0
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        setScreen(controller, onBack = { backs++ })

        compose.onNodeWithTag(AppearanceTags.BACK).performClick()
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithTag(AppearanceTags.CANCEL_DISCARD).performClick()
        assertTrue(controller.hasUnsavedChanges)
        assertEquals(0, backs)

        compose.onNodeWithTag(AppearanceTags.BACK).performClick()
        compose.onNodeWithTag(AppearanceTags.CONFIRM_DISCARD).performClick()
        assertFalse(controller.hasUnsavedChanges)
        assertEquals(1, backs)
    }

    @Test
    fun `back is ignored while apply is busy`() {
        var backs = 0
        val controller = controller()
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.markBusy(true)
        setScreen(controller, onBack = { backs++ })

        compose.onNodeWithTag(AppearanceTags.BACK).performClick()

        assertEquals(0, backs)
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertTrue(controller.hasUnsavedChanges)
    }

    @Test
    fun `dirty bar counts changed sections and section headers carry changed badges`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.TERMINAL)
        controller.state.setForeground(0xFF123456.toInt())
        controller.state.layout = controller.state.layout.copy(cornerRadiusDp = 3)
        compose.waitForIdle()

        compose.onNodeWithText("3 sections changed").assertExists()
        assertTrue(compose.onAllNodesWithText("Changed").fetchSemanticsNodes().size >= 2)
        compose.onNodeWithText("Layout").performClick()
        assertTrue(compose.onAllNodesWithText("Changed").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `validation alert jumps to the failing controls sub-tab and shows the issue count`() {
        val invalid = ComponentCustomization(
            extraKeys = ExtraKeysCustomization(page1 = ExtraKeysPage(listOf(emptyList()))),
        )
        val controller = controller(initialComponents = invalid)
        setScreen(controller, initialTab = AppearanceTab.TERMINAL)
        val issues = validateComponentCustomization(controller.state.studio.draft)
        controller.state.markComponentValidationIssues(issues)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        compose.waitForIdle()

        compose.onNodeWithTag(StudioTags.TAB_EXTRA_KEYS).assertIsSelected()
        compose.onNodeWithTag(StudioTags.VALIDATION_COUNT).assertExists()
        compose.onNodeWithText("1 issue").assertExists()
        compose.onNodeWithTag(StudioTags.validationIssue("extraKeys.page1")).assertIsDisplayed()
    }

    @Test
    fun `collapsible section animates expansion when motion is enabled`() {
        var expanded by mutableStateOf(false)
        compose.setContent {
            TermuxShellTheme {
                CollapsibleSection(
                    title = "Animated",
                    summary = "Summary",
                    expanded = expanded,
                    onToggle = { expanded = !expanded },
                    modifier = Modifier.testTag("collapsible_test"),
                ) {
                    Text("Section body")
                }
            }
        }
        compose.waitForIdle()
        val collapsedHeight = compose.onNodeWithTag("collapsible_test")
            .getUnclippedBoundsInRoot().height
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Animated").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        var midHeight = collapsedHeight
        var frames = 0
        while (midHeight <= collapsedHeight && frames < 20) {
            compose.mainClock.advanceTimeBy(16)
            shadowOf(Looper.getMainLooper()).idle()
            midHeight = compose.onNodeWithTag("collapsible_test")
                .getUnclippedBoundsInRoot().height
            frames++
        }
        compose.mainClock.advanceTimeBy(500)
        shadowOf(Looper.getMainLooper()).idle()
        val openHeight = compose.onNodeWithTag("collapsible_test")
            .getUnclippedBoundsInRoot().height

        assertTrue(
            "expected expansion to be in progress (collapsed=$collapsedHeight mid=$midHeight open=$openHeight)",
            midHeight > collapsedHeight,
        )
        assertTrue("expected expansion to finish taller", openHeight > midHeight)
    }

    @Test
    fun `collapsible section opens instantly when motion is disabled`() {
        var expanded by mutableStateOf(false)
        compose.setContent {
            TermuxShellTheme {
                CompositionLocalProvider(LocalShellAnimationsEnabled provides false) {
                    CollapsibleSection(
                        title = "Animated",
                        summary = "Summary",
                        expanded = expanded,
                        onToggle = { expanded = !expanded },
                        modifier = Modifier.testTag("collapsible_test"),
                    ) {
                        Text("Section body")
                    }
                }
            }
        }
        compose.waitForIdle()
        val collapsedHeight = compose.onNodeWithTag("collapsible_test")
            .getUnclippedBoundsInRoot().height
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Animated").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        var openHeight = collapsedHeight
        var frames = 0
        while (openHeight <= collapsedHeight && frames < 20) {
            compose.mainClock.advanceTimeBy(16)
            shadowOf(Looper.getMainLooper()).idle()
            openHeight = compose.onNodeWithTag("collapsible_test")
                .getUnclippedBoundsInRoot().height
            frames++
        }
        compose.mainClock.advanceTimeBy(500)
        shadowOf(Looper.getMainLooper()).idle()
        val laterHeight = compose.onNodeWithTag("collapsible_test")
            .getUnclippedBoundsInRoot().height

        assertTrue(openHeight > collapsedHeight)
        assertEquals(openHeight, laterHeight)
    }

    @Test
    fun `each preview is visible on its tab`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
        compose.onNodeWithTag(AppearanceTags.PREVIEW_TERMINAL).assertExists()

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithTag(AppearanceTags.PREVIEW_CHROME).assertExists()

        compose.onNodeWithText("Layout").performClick()
        compose.onNodeWithTag(AppearanceTags.PREVIEW_LAYOUT).assertExists()

        compose.onNodeWithText("Status indicator").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.PREVIEW).assertExists()
    }

    @Test
    fun `terminal palette entry opens the palette dialog and then the colour picker`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
        compose.onNodeWithText("Custom colours").performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.PALETTE_OPEN).performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.PALETTE_DIALOG).assertExists()
        compose.onNodeWithTag("palette_swatch_17").performScrollTo().performClick()
        compose.onNodeWithText("Edit colour").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hex").assertExists()
    }

    @Test
    fun `initial studio sub-tab is selected`() {
        setScreen(
            controller(),
            initialTab = AppearanceTab.BAR_KEYS,
            initialStudioTab = com.termux.app.ui.studio.StudioTab.EXTRA_KEYS,
        )

        compose.onNodeWithTag("studio_tab_extra_keys").assertIsSelected()
    }

    private fun setScreen(
        controller: AppearanceController,
        initialTab: AppearanceTab = AppearanceTab.TERMINAL,
        initialTargetKey: String? = null,
        initialStudioTab: com.termux.app.ui.studio.StudioTab = com.termux.app.ui.studio.StudioTab.SESSION_BAR,
        customPresets: List<ColorSchemePreset> = emptyList(),
        onApply: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        compose.setContent {
            TermuxShellTheme {
                AppearanceScreen(
                    controller = controller,
                    fontSizeRange = 10..30,
                    onPickFont = {},
                    onImport = {},
                    onExport = {},
                    onPickBackgroundImage = {},
                    onRemoveBackgroundImage = {},
                    onApply = onApply,
                    initialTab = initialTab,
                    initialTargetKey = initialTargetKey,
                    initialStudioTab = initialStudioTab,
                    customPresets = customPresets,
                    onBack = onBack,
                )
            }
        }
    }

    private fun controller(
        initialChrome: ChromeThemeSettings = ChromeThemeSettings(),
        initialLayout: LayoutSettings = LayoutSettings(),
        initialComponents: ComponentCustomization = ComponentCustomization(),
    ): AppearanceController {
        val store = AppearanceStore(
            colorsFile = File(folder.root, "colors.properties"),
            fontFile = File(folder.root, "font.ttf"),
            preferences = HubAppearancePreferences(),
        )
        return AppearanceController(
            store,
            HubDisplayPreferences(),
            initialChrome,
            initialLayout,
            initialComponents,
        )
    }
}

private class HubAppearancePreferences : AppearancePreferences {
    private var fontSize = 14
    private var cursorStyle: Int? = null
    private var blinkRate: Int? = null
    private var ligatures = true

    override fun getFontSize(): Int = fontSize
    override fun setFontSize(size: Int) {
        fontSize = size
    }

    override fun getCursorStyleOverride(): Int? = cursorStyle
    override fun getDefaultCursorStyle(): Int? = null
    override fun setCursorStyle(style: Int?) {
        cursorStyle = style
    }

    override fun getCursorBlinkRateOverride(): Int? = blinkRate
    override fun setCursorBlinkRate(rate: Int?) {
        blinkRate = rate
    }

    override fun getLigatures(): Boolean = ligatures
    override fun setLigatures(enabled: Boolean) {
        ligatures = enabled
    }
}

private class HubDisplayPreferences : DisplayPreferences {
    private var settings = DisplaySettings(
        mode = "solid",
        imagePresent = false,
        dim = 60,
        blur = 0,
        opacity = 100,
        marginEnabled = false,
        linkActionSheet = true,
        interfaceTransparency = 30,
    )

    override fun getMode(): String = settings.mode
    override fun setMode(value: String) {
        settings = settings.copy(mode = value)
    }

    override fun getImagePath(): String? = null
    override fun setImagePath(value: String?) = Unit
    override fun getDim(): Int = settings.dim
    override fun setDim(value: Int) {
        settings = settings.copy(dim = value)
    }

    override fun getBlur(): Int = settings.blur
    override fun setBlur(value: Int) {
        settings = settings.copy(blur = value)
    }

    override fun getOpacity(): Int = settings.opacity
    override fun setOpacity(value: Int) {
        settings = settings.copy(opacity = value)
    }

    override fun isMarginEnabled(): Boolean = settings.marginEnabled
    override fun setMarginEnabled(value: Boolean) {
        settings = settings.copy(marginEnabled = value)
    }

    override fun isLinkActionSheetEnabled(): Boolean = settings.linkActionSheet
    override fun setLinkActionSheetEnabled(value: Boolean) {
        settings = settings.copy(linkActionSheet = value)
    }

    override fun getInterfaceTransparency(): Int = settings.interfaceTransparency
    override fun setInterfaceTransparency(value: Int) {
        settings = settings.copy(interfaceTransparency = value)
    }

    override fun imageExists(path: String): Boolean = false
}
