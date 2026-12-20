package com.termux.app.data.customization

import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.MAX_INTERFACE_TRANSPARENCY_PERCENT
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.sanitized
import com.termux.app.domain.customization.statusindicator.sanitized as sanitizedStatusIndicator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for app-wide customization.
 *
 * The repository is owned by `TermuxApplication` so every activity and Compose host reads the same
 * snapshot. Writes are immediate: the store persists first, then the flow emits, so a Compose
 * collector never sees a value the next process start would not restore.
 */
class CustomizationRepository(
    private val store: CustomizationStore,
    defaultMode: AppearanceMode,
    initialTransparency: Int = 30,
    private val readTerminalColorsAvailable: () -> Boolean = { true },
    private val readColorSchemes: () -> List<ColorSchemePreset> = { emptyList() },
    private val readTerminalColors: () -> TerminalColorSet,
) {

    private val _state = MutableStateFlow(store.load(defaultMode))
    val state: StateFlow<AppCustomization> = _state.asStateFlow()

    /** The user's own schemes from `~/.termux/colors`, offered by the chrome gallery too. */
    private val _colorSchemes = MutableStateFlow(
        runCatching(readColorSchemes).getOrDefault(emptyList()),
    )
    val colorSchemes: StateFlow<List<ColorSchemePreset>> = _colorSchemes.asStateFlow()

    private val _terminalColors = MutableStateFlow(
        runCatching(readTerminalColors).getOrDefault(ColorSchemes.TERMUX_DEFAULT.colors),
    )
    val terminalColors: StateFlow<TerminalColorSet> = _terminalColors.asStateFlow()

    private val _terminalColorsAvailable = MutableStateFlow(
        runCatching(readTerminalColorsAvailable).getOrDefault(true),
    )

    /** False when the applied colors file is missing or unreadable. */
    val terminalColorsAvailable: StateFlow<Boolean> = _terminalColorsAvailable.asStateFlow()

    private val _transparency = MutableStateFlow(
        initialTransparency.coerceIn(0, MAX_INTERFACE_TRANSPARENCY_PERCENT),
    )

    /** Interface transparency, 0–100; provided to Compose app surfaces. */
    val transparency: StateFlow<Int> = _transparency.asStateFlow()

    fun updateChromeTransparency(percent: Int) {
        _transparency.value = percent.coerceIn(0, MAX_INTERFACE_TRANSPARENCY_PERCENT)
    }

    fun updateChrome(settings: ChromeThemeSettings) {
        val sanitized = settings.sanitized()
        store.saveChrome(sanitized)
        _state.update { it.copy(chrome = sanitized) }
    }

    fun updateLayout(settings: LayoutSettings) {
        val sanitized = settings.sanitized()
        store.saveLayout(sanitized)
        _state.update { it.copy(layout = sanitized) }
    }

    fun updateStatusIndicator(settings: StatusIndicatorSettings) {
        val sanitized = settings.sanitizedStatusIndicator()
        store.saveStatusIndicator(sanitized)
        _state.update { it.copy(statusIndicator = sanitized) }
    }

    /** Re-reads the user's colour schemes after the colors directory may have changed. */
    fun refreshColorSchemes() {
        runCatching(readColorSchemes).onSuccess { _colorSchemes.value = it }
    }

    /** Re-reads the applied terminal palette; follow-terminal chrome redraws from this flow. */
    fun refreshTerminalColors() {
        val available = runCatching(readTerminalColorsAvailable).getOrDefault(true)
        _terminalColorsAvailable.value = available
        if (available) {
            runCatching(readTerminalColors).onSuccess { _terminalColors.value = it }
        }
    }

    companion object {
        /** Maps the legacy `night-mode` property, with absent/invalid values starting dark. */
        @JvmStatic
        fun modeForRawNightMode(raw: String?): AppearanceMode = when (raw?.trim()?.lowercase()) {
            "true" -> AppearanceMode.DARK
            "false" -> AppearanceMode.LIGHT
            "system" -> AppearanceMode.SYSTEM
            else -> AppearanceMode.DARK
        }
    }
}
