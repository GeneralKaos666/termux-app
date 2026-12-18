package com.termux.app.ui.appearance

import com.termux.app.data.appearance.AppearancePreferences
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.theme.TermuxShellTheme
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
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
    fun `terminal tab shows apply while app theme tab does not`() {
        val controller = controller()
        setScreen(controller)
        compose.onNodeWithText("Apply").assertIsDisplayed()
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("App colour source").assertIsDisplayed()
        compose.onNodeWithText("Apply").assertDoesNotExist()
    }

    @Test
    fun `changing the source writes immediately`() {
        val controller = controller()
        var changed: ChromeThemeSettings? = null
        setScreen(controller, onChromeChanged = { changed = it })
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("App colour source").performClick()
        compose.onNodeWithText("Bundled").performClick()
        assertEquals(ChromeThemeSource.BUNDLED, changed?.source)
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
        ).assertIsDisplayed()
    }

    @Test
    fun `terminal categories start collapsed with current-value summaries`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)

        compose.onNodeWithText("Colour scheme").assertIsDisplayed()
        compose.onNodeWithText("Termux Default").assertIsDisplayed()
        compose.onNodeWithText("Custom colours").assertExists()
        compose.onNodeWithText("Text").assertExists()
        compose.onNodeWithText("Cursor").assertExists()
        compose.onNodeWithText("Terminal background").assertExists()
        compose.onNodeWithText("Terminal spacing").assertExists()
        compose.onNodeWithText("Link handling").assertExists()
        compose.onNodeWithText("Background #000000 · foreground #ffffff").assertExists()
        compose.onNodeWithText("14 · Regular · Monospace (default)").assertExists()
        compose.onNodeWithText("Style: Default · blink: Default").assertExists()
        compose.onNodeWithText("Solid colour · opacity 100%").assertExists()
        compose.onNodeWithText("Keyboard margin: off · padding: Follow properties").assertExists()
        compose.onNodeWithText("Import").assertDoesNotExist()
        compose.onNodeWithText("Choose font").assertDoesNotExist()
    }

    @Test
    fun `expanding colour scheme shows presets and keeps state across tab switches`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)

        compose.onNodeWithText("Nord").assertDoesNotExist()
        compose.onNodeWithText("Colour scheme").performClick()
        compose.onNodeWithText("Nord").assertExists()
        compose.onNodeWithText("Import").assertExists()
        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Terminal").performClick()
        compose.onNodeWithText("Nord").assertExists()
    }

    @Test
    fun `app theme categories are descriptive and start collapsed`() {
        setScreen(controller(), initialTab = AppearanceTab.INTERFACE)

        compose.onNodeWithText("App colour source").assertIsDisplayed()
        compose.onNodeWithText("Light or dark").assertIsDisplayed()
        compose.onNodeWithText("Interface transparency").assertExists()
        compose.onNodeWithText("Follow terminal").assertIsDisplayed()
        compose.onNodeWithText("Dark").assertIsDisplayed()
        compose.onNodeWithText("Bundled").assertDoesNotExist()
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
        compose.onNodeWithTag(StudioEntryTags.SESSION_BAR).assertDoesNotExist()
    }

    @Test
    fun `terminal tab owns spacing and links controls`() {
        setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
        compose.onNodeWithText("Ask before opening links").performScrollTo().assertExists()
        compose.onNodeWithText("Terminal spacing").performScrollTo().performClick()
        compose.onNodeWithText("Keyboard margin adjustment").assertExists()
        compose.onNodeWithText("Terminal padding").assertExists()
    }

    @Test
    fun `layout tab no longer owns terminal margins`() {
        setScreen(controller(), initialTab = AppearanceTab.LAYOUT)
        compose.onNodeWithText("Terminal padding").assertDoesNotExist()
        compose.onNodeWithText("Follow properties").assertDoesNotExist()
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
        compose.onNodeWithText("Bundled").assertExists()
    }

    @Test
    fun `terminal spacing controls invoke callbacks and survive tab switches`() {
        val controller = controller()
        val initialMargin = controller.state.display.marginEnabled
        val layout = mutableStateOf(LayoutSettings())
        var displayChange: DisplaySettings? = null
        var layoutChange: LayoutSettings? = null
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
                    onDisplayChanged = { displayChange = it },
                    onApply = {},
                    onDiscard = {},
                    initialTab = AppearanceTab.TERMINAL,
                    layout = layout.value,
                    onLayoutChanged = {
                        layoutChange = it
                        layout.value = it
                    },
                )
            }
        }

        compose.onNodeWithText("Terminal spacing").performScrollTo().performClick()
        compose.onNodeWithTag(AppearanceTags.DISPLAY_MARGIN).performScrollTo().performClick()
        assertEquals(!initialMargin, displayChange?.marginEnabled)
        compose.onNodeWithText("Ask before opening links").performScrollTo()
        compose.onNode(hasText("Override") and hasClickAction()).assertIsDisplayed().performClick()
        assertEquals(MarginMode.OVERRIDE, layoutChange?.marginMode)

        compose.onNodeWithText("App theme").performClick()
        compose.onNodeWithText("Terminal").performClick()
        compose.onNodeWithText("Ask before opening links").performScrollTo()
        compose.onNode(hasText("Override") and hasClickAction()).assertIsSelected()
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
                    onDisplayChanged = {},
                    onApply = {},
                    onDiscard = {},
                    chrome = ChromeThemeSettings(),
                    layout = LayoutSettings(),
                )
            }
        }
        compose.onNodeWithText("App theme").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("App colour source").assertIsDisplayed()
    }

    @Test
    fun `settings search target opens the requested tab`() {
        val controller = controller()
        setScreen(controller, initialTab = AppearanceTab.INTERFACE)
        compose.onNodeWithText("App colour source").assertIsDisplayed()
    }

    @Test
    fun `chrome gallery offers a user scheme and selects its name`() {
        val custom = ColorSchemePreset(
            "gruvbox/mine",
            ColorSchemes.GRUVBOX_DARK.colors.copy(background = 0xFF123456.toInt()),
        )
        var changed: ChromeThemeSettings? = null
        setScreen(
            controller(),
            initialTab = AppearanceTab.INTERFACE,
            chrome = ChromeThemeSettings(source = ChromeThemeSource.BUNDLED),
            customPresets = listOf(custom),
            onChromeChanged = { changed = it },
        )
        compose.onNodeWithText("App colour scheme").performScrollTo().performClick()
        compose.onNodeWithText("gruvbox/mine").performScrollTo().performClick()
        assertEquals("gruvbox/mine", changed?.presetName)
    }

    @Test
    fun `layout reset asks for confirmation and writes defaults`() {
        val controller = controller()
        var layout = LayoutSettings(extraKeysScalePercent = 120)
        var changed: LayoutSettings? = null
        setScreen(
            controller,
            layout = layout,
            onLayoutChanged = {
                changed = it
                layout = it
            },
        )
        compose.onNode(hasText("Layout") and hasClickAction()).performClick()
        compose.onNodeWithText("Reset layout").performScrollTo().performClick()
        compose.onNodeWithText("Reset").performClick()
        assertEquals(100, changed?.extraKeysScalePercent)
    }

    @Test
    fun `layout tab shows session bar and extra keys entry cards`() {
        val opened = mutableListOf<StudioTab>()
        setScreen(
            controller(),
            initialTab = AppearanceTab.LAYOUT,
            onOpenStudio = { opened += it },
        )
        compose.onNodeWithText("Session bar").performClick()
        compose.onNodeWithTag(StudioEntryTags.SESSION_BAR).performScrollTo().performClick()
        compose.onNodeWithText("Extra keys").performScrollTo().performClick()
        compose.onNodeWithTag(StudioEntryTags.EXTRA_KEYS).performScrollTo().performClick()
        assertEquals(listOf(StudioTab.SESSION_BAR, StudioTab.EXTRA_KEYS), opened)
    }

    private fun setScreen(
        controller: AppearanceController,
        layout: LayoutSettings = LayoutSettings(),
        initialTab: AppearanceTab = AppearanceTab.TERMINAL,
        initialTargetKey: String? = null,
        chrome: ChromeThemeSettings = ChromeThemeSettings(),
        customPresets: List<ColorSchemePreset> = emptyList(),
        onDisplayChanged: (DisplaySettings) -> Unit = {},
        onChromeChanged: (ChromeThemeSettings) -> Unit = {},
        onLayoutChanged: (LayoutSettings) -> Unit = {},
        onOpenStudio: (StudioTab) -> Unit = {},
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
                    onDisplayChanged = onDisplayChanged,
                    onApply = {},
                    onDiscard = {},
                    initialTab = initialTab,
                    initialTargetKey = initialTargetKey,
                    chrome = chrome,
                    layout = layout,
                    customPresets = customPresets,
                    onChromeChanged = onChromeChanged,
                    onLayoutChanged = onLayoutChanged,
                    onOpenStudio = onOpenStudio,
                )
            }
        }
    }

    private fun controller(): AppearanceController {
        val store = AppearanceStore(
            colorsFile = File(folder.root, "colors.properties"),
            fontFile = File(folder.root, "font.ttf"),
            preferences = HubAppearancePreferences(),
        )
        return AppearanceController(store, HubDisplayPreferences())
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
