package com.termux.app.data.customization

import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomizationRepositoryTest {

    @Test
    fun `update chrome persists and emits`() {
        val store = FakeStore()
        val repository = CustomizationRepository(store, AppearanceMode.DARK) {
            ColorSchemes.NORD.colors
        }
        repository.updateChrome(repository.state.value.chrome.copy(source = ChromeThemeSource.BUNDLED))
        assertEquals(ChromeThemeSource.BUNDLED, repository.state.value.chrome.source)
        assertEquals(ChromeThemeSource.BUNDLED, store.savedChrome?.source)
    }

    @Test
    fun `update layout sanitizes before persisting`() {
        val store = FakeStore()
        val repository = CustomizationRepository(store, AppearanceMode.DARK) {
            ColorSchemes.NORD.colors
        }
        repository.updateLayout(LayoutSettings(extraKeysScalePercent = 999))
        assertEquals(140, repository.state.value.layout.extraKeysScalePercent)
        assertEquals(140, store.savedLayout?.extraKeysScalePercent)
    }

    @Test
    fun `update status indicator sanitizes before persisting`() {
        val store = FakeStore()
        val repository = CustomizationRepository(store, AppearanceMode.DARK) {
            ColorSchemes.NORD.colors
        }
        repository.updateStatusIndicator(StatusIndicatorSettings(durationMs = 99999))
        assertEquals(8000, repository.state.value.statusIndicator.durationMs)
        assertEquals(8000, store.savedStatusIndicator?.durationMs)
    }

    @Test
    fun `interface transparency accepts the full range through 100`() {
        val repository = CustomizationRepository(FakeStore(), AppearanceMode.DARK) {
            ColorSchemes.NORD.colors
        }
        repository.updateChromeTransparency(100)
        assertEquals(100, repository.transparency.value)
        repository.updateChromeTransparency(150)
        assertEquals(100, repository.transparency.value)
        repository.updateChromeTransparency(-5)
        assertEquals(0, repository.transparency.value)
    }

    @Test
    fun `refresh terminal colors emits new colors`() {
        var colors = ColorSchemes.NORD.colors
        val repository = CustomizationRepository(FakeStore(), AppearanceMode.DARK) { colors }
        colors = ColorSchemes.DRACULA.colors
        repository.refreshTerminalColors()
        assertEquals(ColorSchemes.DRACULA.colors, repository.terminalColors.value)
    }

    @Test
    fun `missing terminal colors mark the palette unavailable and keep the last good value`() {
        var available = true
        val repository = CustomizationRepository(
            FakeStore(),
            AppearanceMode.DARK,
            readTerminalColorsAvailable = { available },
        ) { ColorSchemes.NORD.colors }
        available = false
        repository.refreshTerminalColors()
        assertEquals(false, repository.terminalColorsAvailable.value)
        assertEquals(ColorSchemes.NORD.colors, repository.terminalColors.value)
    }

    @Test
    fun `unreadable terminal colors keep the last good value`() {
        var fail = false
        val repository = CustomizationRepository(FakeStore(), AppearanceMode.DARK) {
            if (fail) error("unreadable") else ColorSchemes.NORD.colors
        }
        fail = true
        repository.refreshTerminalColors()
        assertEquals(ColorSchemes.NORD.colors, repository.terminalColors.value)
    }

    @Test
    fun `refresh color schemes emits the new list and keeps the old one when unreadable`() {
        var schemes = listOf(ColorSchemePreset("mine", ColorSchemes.NORD.colors))
        var fail = false
        val repository = CustomizationRepository(
            FakeStore(),
            AppearanceMode.DARK,
            readColorSchemes = {
                if (fail) error("unreadable") else schemes
            },
        ) { ColorSchemes.NORD.colors }
        assertEquals(listOf("mine"), repository.colorSchemes.value.map { it.name })

        schemes = listOf(ColorSchemePreset("gruvbox/dark", ColorSchemes.DRACULA.colors))
        repository.refreshColorSchemes()
        assertEquals(listOf("gruvbox/dark"), repository.colorSchemes.value.map { it.name })

        fail = true
        repository.refreshColorSchemes()
        assertEquals(listOf("gruvbox/dark"), repository.colorSchemes.value.map { it.name })
    }

    @Test
    fun `night mode seed maps explicit values and defaults absent to dark`() {
        assertEquals(AppearanceMode.LIGHT, CustomizationRepository.modeForRawNightMode("false"))
        assertEquals(AppearanceMode.DARK, CustomizationRepository.modeForRawNightMode("true"))
        assertEquals(AppearanceMode.SYSTEM, CustomizationRepository.modeForRawNightMode("system"))
        assertEquals(AppearanceMode.DARK, CustomizationRepository.modeForRawNightMode(null))
        assertEquals(AppearanceMode.DARK, CustomizationRepository.modeForRawNightMode("nonsense"))
    }
}

private class FakeStore : CustomizationStore {
    var savedChrome: ChromeThemeSettings? = null
    var savedLayout: LayoutSettings? = null
    var savedStatusIndicator: StatusIndicatorSettings? = null

    override fun load(defaultMode: AppearanceMode): AppCustomization =
        AppCustomization(chrome = ChromeThemeSettings(mode = defaultMode))

    override fun saveChrome(settings: ChromeThemeSettings) {
        savedChrome = settings
    }

    override fun saveLayout(settings: LayoutSettings) {
        savedLayout = settings
    }

    override fun saveStatusIndicator(settings: StatusIndicatorSettings) {
        savedStatusIndicator = settings
    }
}
