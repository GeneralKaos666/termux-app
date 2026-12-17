package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants

/** Where a resolved extra-keys page came from. */
enum class ExtraKeysLayoutSource { APP_LAYOUT, PROPERTY, PRESET, DEFAULT }

data class ResolvedExtraKeysPage(val json: String, val source: ExtraKeysLayoutSource)

data class ExtraKeysLayoutResolution(
    val page1: ResolvedExtraKeysPage,
    val page2: ResolvedExtraKeysPage,
)

/**
 * Resolves each extra-keys page independently: saved app layout, explicit property value,
 * selected preset, then the built-in default. Property and preset strings are returned raw.
 */
fun resolveExtraKeysLayouts(
    customization: ExtraKeysCustomization,
    propertyPage1: String?,
    propertyPage2: String?,
    presetPage1: String?,
    presetPage2: String?,
    defaultPage1: String,
    defaultPage2: String,
): ExtraKeysLayoutResolution = ExtraKeysLayoutResolution(
    page1 = resolveExtraKeysPage(
        appJson = customization.page1?.toExtraKeysJson(),
        propertyJson = propertyPage1,
        presetJson = presetPage1,
        defaultJson = defaultPage1,
    ),
    page2 = resolveExtraKeysPage(
        appJson = customization.page2?.toExtraKeysJson(),
        propertyJson = propertyPage2,
        presetJson = presetPage2,
        defaultJson = defaultPage2,
    ),
)

private fun resolveExtraKeysPage(
    appJson: String?,
    propertyJson: String?,
    presetJson: String?,
    defaultJson: String,
): ResolvedExtraKeysPage = when {
    appJson != null -> ResolvedExtraKeysPage(appJson, ExtraKeysLayoutSource.APP_LAYOUT)
    propertyJson != null -> ResolvedExtraKeysPage(propertyJson, ExtraKeysLayoutSource.PROPERTY)
    presetJson != null -> ResolvedExtraKeysPage(presetJson, ExtraKeysLayoutSource.PRESET)
    else -> ResolvedExtraKeysPage(defaultJson, ExtraKeysLayoutSource.DEFAULT)
}

/**
 * Resolves the two terminal extra-keys pages from the raw loader inputs: saved app customization,
 * explicit property strings (already checked present by the loader), and selected preset ids.
 *
 * Raw property strings (including macro objects) are passed through unchanged. Only non-default
 * presets map to preset JSON; absent or default presets fall through to the built-in defaults.
 */
fun resolveTerminalExtraKeysLayouts(
    customization: ExtraKeysCustomization,
    propertyPage1: String?,
    propertyPage2: String?,
    presetPage1Id: String?,
    presetPage2Id: String?,
): ExtraKeysLayoutResolution = resolveExtraKeysLayouts(
    customization = customization,
    propertyPage1 = propertyPage1,
    propertyPage2 = propertyPage2,
    presetPage1 = presetPage1Id
        ?.takeIf { it != KeySetPresets.PRESET_DEFAULT }
        ?.let { KeySetPresets.jsonFor(it) },
    presetPage2 = presetPage2Id
        ?.takeIf { it != ExtraKeysPage2Presets.PRESET_DEFAULT }
        ?.let { ExtraKeysPage2Presets.jsonFor(it) },
    defaultPage1 = TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS,
    defaultPage2 = TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2,
)
