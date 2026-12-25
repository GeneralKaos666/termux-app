package com.termux.app.data.keys

import android.content.Context
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.keys.ExtraKeysLayoutSource
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.ExtraKeysPropertyParseResult
import com.termux.app.domain.keys.KeySetPresets
import com.termux.app.domain.keys.parseExtraKeysProperty
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants

/**
 * Presence flags for the sources that can provide an extra-keys page, parsed property pages for
 * the visual editor, plus the shell-property presentation values the preview must replay
 * (all-caps labels and the key display style).
 */
data class ExtraKeysSourceSnapshot(
    val propertyPage1Present: Boolean,
    val propertyPage2Present: Boolean,
    val presetPage1Selected: Boolean,
    val presetPage2Selected: Boolean,
    val presetPage1Id: String? = null,
    val presetPage2Id: String? = null,
    val textAllCaps: Boolean = true,
    val extraKeysDisplayStyle: String = TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
    val propertyPage1: ExtraKeysPage? = null,
    val propertyPage2: ExtraKeysPage? = null,
    val propertyPage1Error: Boolean = false,
    val propertyPage2Error: Boolean = false,
)

/**
 * Resolves the active source for [page] (1 or 2): a saved app layout wins, then an explicit
 * `termux.properties` value, then a non-default preset, then the built-in default.
 */
fun extraKeysSourceFor(
    customization: ExtraKeysCustomization,
    page: Int,
    snapshot: ExtraKeysSourceSnapshot,
): ExtraKeysLayoutSource {
    val appPage = if (page == EXTRA_KEYS_PAGE_2) customization.page2 else customization.page1
    if (appPage != null) return ExtraKeysLayoutSource.APP_LAYOUT
    val propertyPresent = if (page == EXTRA_KEYS_PAGE_2) {
        snapshot.propertyPage2Present
    } else {
        snapshot.propertyPage1Present
    }
    val propertyError = if (page == EXTRA_KEYS_PAGE_2) {
        snapshot.propertyPage2Error
    } else {
        snapshot.propertyPage1Error
    }
    if (propertyPresent && !propertyError) return ExtraKeysLayoutSource.PROPERTY
    val presetSelected = if (page == EXTRA_KEYS_PAGE_2) {
        snapshot.presetPage2Selected
    } else {
        snapshot.presetPage1Selected
    }
    if (presetSelected) return ExtraKeysLayoutSource.PRESET
    return ExtraKeysLayoutSource.DEFAULT
}

/** Page number for the first extra-keys grid in the studio editor. */
const val EXTRA_KEYS_PAGE_1 = 1

/**
 * The display style the live bar and preview use: an explicit app glyph set wins over the
 * `extra-keys-style` property captured in [propertyStyle].
 */
fun extraKeysDisplayStyleFor(
    customization: ExtraKeysCustomization,
    propertyStyle: String,
): String = customization.glyphSet?.styleName ?: propertyStyle

/** Page number for the second extra-keys grid in the studio editor. */
const val EXTRA_KEYS_PAGE_2 = 2

/**
 * Reads explicit `extra-keys` / `extra-keys-page2` property presence and the selected presets so the
 * studio can show where each page comes from without touching shared preferences from `ui`.
 */
class ExtraKeysSourceReader(
    context: Context,
    private val propertyLookup: (String) -> String? = { key ->
        TermuxAppSharedProperties.getProperties()?.getPropertyValue(key, null, true)
    },
    private val textAllCapsLookup: () -> Boolean = {
        TermuxAppSharedProperties.getProperties()?.shouldExtraKeysTextBeAllCaps() ?: true
    },
    private val extraKeysStyleLookup: () -> String? = {
        TermuxAppSharedProperties.getProperties()
            ?.getInternalPropertyValue(TermuxPropertyConstants.KEY_EXTRA_KEYS_STYLE, true) as? String
    },
) {
    private val preferences = TermuxAppSharedPreferences.build(context)

    fun snapshot(): ExtraKeysSourceSnapshot {
        val preset1 = preferences?.extraKeysPreset
            ?.takeIf { it != KeySetPresets.PRESET_DEFAULT }
        val preset2 = preferences?.extraKeysPage2Preset
            ?.takeIf { it != ExtraKeysPage2Presets.PRESET_DEFAULT }
        val displayStyle = extraKeysStyleLookup()
            ?.takeIf { it.isNotBlank() }
            ?: TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE
        val rawPage1 = propertyLookup(TermuxPropertyConstants.KEY_EXTRA_KEYS)
        val rawPage2 = propertyLookup(TermuxPropertyConstants.KEY_EXTRA_KEYS_PAGE2)
        val parsedPage1 = parseExtraKeysProperty(rawPage1)
        val parsedPage2 = parseExtraKeysProperty(rawPage2)
        return ExtraKeysSourceSnapshot(
            propertyPage1Present = rawPage1 != null,
            propertyPage2Present = rawPage2 != null,
            presetPage1Selected = preset1 != null,
            presetPage2Selected = preset2 != null,
            presetPage1Id = preset1,
            presetPage2Id = preset2,
            textAllCaps = textAllCapsLookup(),
            extraKeysDisplayStyle = displayStyle,
            propertyPage1 = (parsedPage1 as? ExtraKeysPropertyParseResult.Parsed)?.page,
            propertyPage2 = (parsedPage2 as? ExtraKeysPropertyParseResult.Parsed)?.page,
            propertyPage1Error = parsedPage1 is ExtraKeysPropertyParseResult.Invalid ||
                parsedPage1 is ExtraKeysPropertyParseResult.Oversized,
            propertyPage2Error = parsedPage2 is ExtraKeysPropertyParseResult.Invalid ||
                parsedPage2 is ExtraKeysPropertyParseResult.Oversized,
        )
    }
}
