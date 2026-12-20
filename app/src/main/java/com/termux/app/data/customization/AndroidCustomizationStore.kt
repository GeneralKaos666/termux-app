package com.termux.app.data.customization

import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.BubbleSize
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.domain.customization.PaletteTrigger
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.sanitized
import androidx.core.content.edit

/** The persistence seam the repository and its tests use. */
interface CustomizationStore {
    fun load(defaultMode: AppearanceMode): AppCustomization
    fun saveChrome(settings: ChromeThemeSettings)
    fun saveLayout(settings: LayoutSettings)
    fun saveStatusIndicator(settings: StatusIndicatorSettings)
}

/**
 * Shared-preferences storage for chrome and layout.
 *
 * The file is app-private (`/data/data/<package>/shared_prefs/termux_appearance`), not under
 * `$HOME` or `$PREFIX/etc`, so the `termux-backup` CLI does not archive it: a restore keeps the
 * terminal appearance (`colors.properties`, `font.ttf`) but not the chrome/layout choices. It shares
 * the file with the terminal appearance preferences so both are read and written in one place.
 */
class AndroidCustomizationStore(context: android.content.Context) : CustomizationStore {

    private val preferences = context.applicationContext.getSharedPreferences(
        com.termux.app.data.appearance.AppearancePreferenceKeys.PREFERENCES_FILE,
        android.content.Context.MODE_PRIVATE,
    )

    override fun load(defaultMode: AppearanceMode): AppCustomization = runCatching {
        AppCustomization(
            chrome = readChrome(defaultMode),
            layout = readLayout(),
            statusIndicator = readStatusIndicator(),
        ).sanitized()
    }.getOrElse {
        AppCustomization(chrome = ChromeThemeSettings(mode = defaultMode))
    }

    override fun saveChrome(settings: ChromeThemeSettings) {
        val chrome = settings.sanitized()
        preferences.edit {
            putString(KEY_SOURCE, chrome.source.name.lowercase())
            putString(KEY_MODE, chrome.mode.name.lowercase())
            putString(KEY_PRESET, chrome.presetName)
            if (chrome.accent == null) remove(KEY_ACCENT) else putInt(KEY_ACCENT, chrome.accent)
        }
    }

    override fun saveStatusIndicator(settings: StatusIndicatorSettings) {
        preferences.edit {
            putString(KEY_STATUS_INDICATOR, StatusIndicatorCodec.encode(settings))
            remove(LEGACY_KEY_INDICATOR)
        }
    }

    override fun saveLayout(settings: LayoutSettings) {
        val layout = settings.sanitized()
        preferences.edit {
            putString(KEY_PLACEMENT, layout.sessionBarPlacement.name.lowercase())
            putString(KEY_DENSITY, layout.sessionBarDensity.name.lowercase())
            putString(KEY_ACTIONS, layout.visibleSessionActions.joinToString(",") { it.name.lowercase() })
            putInt(KEY_EXTRA_KEYS_SCALE, layout.extraKeysScalePercent)
            putString(KEY_KEYCAP_STYLE, layout.keycapStyle.name.lowercase())
            putInt(KEY_EXTRA_KEYS_PAGES, layout.extraKeysPages)
            putString(KEY_MARGIN_MODE, layout.marginMode.name.lowercase())
            putString(KEY_PALETTE_TRIGGER, layout.paletteTrigger.name.lowercase())
            putString(KEY_BUBBLE_SIZE, layout.bubbleSize.name.lowercase())
            putString(KEY_CORNER_STYLE, layout.cornerStyle.name.lowercase())
            putInt(KEY_CORNER_RADIUS, layout.cornerRadiusDp)
            putInt(KEY_CORNER_TRANSPARENCY, layout.cornerTransparencyPercent)
            if (layout.outlineColor == null) remove(KEY_OUTLINE_COLOR) else
                putInt(KEY_OUTLINE_COLOR, layout.outlineColor)
            if (layout.marginHorizontalDp == null) remove(KEY_MARGIN_H) else
                putInt(KEY_MARGIN_H, layout.marginHorizontalDp)
            if (layout.marginVerticalDp == null) remove(KEY_MARGIN_V) else
                putInt(KEY_MARGIN_V, layout.marginVerticalDp)
        }
    }

    private fun readStatusIndicator(): StatusIndicatorSettings {
        val raw = preferences.getString(KEY_STATUS_INDICATOR, null)
            ?: preferences.getString(LEGACY_KEY_INDICATOR, null)
        return StatusIndicatorCodec.decode(raw)
    }

    private fun readChrome(defaultMode: AppearanceMode): ChromeThemeSettings = ChromeThemeSettings(
        source = enumValue(KEY_SOURCE, ChromeThemeSource.entries, ChromeThemeSource.FOLLOW_TERMINAL),
        mode = enumValue(KEY_MODE, AppearanceMode.entries, defaultMode),
        presetName = preferences.getString(KEY_PRESET, null)
            ?: com.termux.app.domain.appearance.ColorSchemes.TERMUX_DEFAULT.name,
        accent = if (preferences.contains(KEY_ACCENT)) preferences.getInt(KEY_ACCENT, 0) else null,
    )

    private fun readLayout(): LayoutSettings {
        val defaults = LayoutSettings()
        return LayoutSettings(
            sessionBarPlacement = enumValue(
                KEY_PLACEMENT, SessionBarPlacement.entries, defaults.sessionBarPlacement,
            ),
            sessionBarDensity = enumValue(KEY_DENSITY, SessionBarDensity.entries, defaults.sessionBarDensity),
            visibleSessionActions = readActions(defaults.visibleSessionActions),
            extraKeysScalePercent = preferences.getInt(KEY_EXTRA_KEYS_SCALE, defaults.extraKeysScalePercent),
            keycapStyle = enumValue(KEY_KEYCAP_STYLE, KeycapStyle.entries, defaults.keycapStyle),
            extraKeysPages = preferences.getInt(KEY_EXTRA_KEYS_PAGES, defaults.extraKeysPages),
            marginMode = enumValue(KEY_MARGIN_MODE, MarginMode.entries, defaults.marginMode),
            marginHorizontalDp = readOptionalInt(KEY_MARGIN_H),
            marginVerticalDp = readOptionalInt(KEY_MARGIN_V),
            paletteTrigger = enumValue(KEY_PALETTE_TRIGGER, PaletteTrigger.entries, defaults.paletteTrigger),
            bubbleSize = enumValue(KEY_BUBBLE_SIZE, BubbleSize.entries, defaults.bubbleSize),
            cornerStyle = enumValue(KEY_CORNER_STYLE, CornerStyle.entries, defaults.cornerStyle),
            cornerRadiusDp = preferences.getInt(KEY_CORNER_RADIUS, defaults.cornerRadiusDp),
            outlineColor = readOptionalInt(KEY_OUTLINE_COLOR),
            cornerTransparencyPercent = preferences.getInt(
                KEY_CORNER_TRANSPARENCY,
                defaults.cornerTransparencyPercent,
            ),
        )
    }

    private fun readActions(defaults: List<SessionAction>): List<SessionAction> {
        val raw = preferences.getString(KEY_ACTIONS, null) ?: return defaults
        if (raw.isBlank()) return emptyList()
        val parsed = raw.split(",").mapNotNull { name ->
            SessionAction.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
        }.distinct()
        return parsed.ifEmpty { defaults }
    }

    private fun readOptionalInt(key: String): Int? =
        if (preferences.contains(key)) preferences.getInt(key, 0) else null

    private fun <T> enumValue(key: String, values: List<T>, default: T): T where T : Enum<T> {
        val raw = preferences.getString(key, null) ?: return default
        return values.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
    }

    private companion object {
        const val KEY_SOURCE = "chrome_source"
        const val KEY_MODE = "chrome_mode"
        const val KEY_PRESET = "chrome_preset"
        const val KEY_ACCENT = "chrome_accent"
        const val KEY_PLACEMENT = "layout_session_placement"
        const val KEY_DENSITY = "layout_session_density"
        const val KEY_ACTIONS = "layout_session_actions"
        const val KEY_EXTRA_KEYS_SCALE = "layout_extra_keys_scale"
        const val KEY_KEYCAP_STYLE = "layout_keycap_style"
        const val KEY_EXTRA_KEYS_PAGES = "layout_extra_keys_pages"
        const val KEY_MARGIN_MODE = "layout_margin_mode"
        const val KEY_MARGIN_H = "layout_margin_h"
        const val KEY_MARGIN_V = "layout_margin_v"
        const val KEY_PALETTE_TRIGGER = "layout_palette_trigger"
        const val KEY_BUBBLE_SIZE = "layout_bubble_size"
        const val KEY_CORNER_STYLE = "layout_corner_style"
        const val KEY_CORNER_RADIUS = "layout_corner_radius_dp"
        const val KEY_OUTLINE_COLOR = "layout_outline_color"
        const val KEY_CORNER_TRANSPARENCY = "layout_corner_transparency"
        const val KEY_STATUS_INDICATOR = "status_indicator"
        const val LEGACY_KEY_INDICATOR = "indicator"
    }
}
