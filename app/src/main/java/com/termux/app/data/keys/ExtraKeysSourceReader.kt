package com.termux.app.data.keys

import android.content.Context
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.keys.ExtraKeysLayoutSource
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.KeySetPresets
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants

/**
 * Presence flags for the sources that can provide an extra-keys page, plus the shell-property
 * presentation values the preview must replay (all-caps labels and the key display style).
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
    if (propertyPresent) return ExtraKeysLayoutSource.PROPERTY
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
        return ExtraKeysSourceSnapshot(
            propertyPage1Present = propertyLookup(TermuxPropertyConstants.KEY_EXTRA_KEYS) != null,
            propertyPage2Present = propertyLookup(TermuxPropertyConstants.KEY_EXTRA_KEYS_PAGE2) != null,
            presetPage1Selected = preset1 != null,
            presetPage2Selected = preset2 != null,
            presetPage1Id = preset1,
            presetPage2Id = preset2,
            textAllCaps = textAllCapsLookup(),
            extraKeysDisplayStyle = displayStyle,
        )
    }
}
