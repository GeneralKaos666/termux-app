package com.termux.app.ui.studio

import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.keys.ExtraKey
import com.termux.app.domain.keys.ExtraKeysPage2Presets
import com.termux.app.domain.keys.KeySetPresets

internal val DefaultExtraKeysSourceSnapshot = ExtraKeysSourceSnapshot(
    propertyPage1Present = false,
    propertyPage2Present = false,
    presetPage1Selected = false,
    presetPage2Selected = false,
)

private fun <T> List<T>.presetRows(
    presetId: String?,
    defaultId: String,
    idOf: (T) -> String,
    rowsOf: (T) -> List<List<ExtraKey>>,
): List<List<ExtraKey>> {
    val default = firstOrNull { idOf(it) == defaultId }
    return (firstOrNull { idOf(it) == (presetId ?: defaultId) } ?: default ?: first()).let(rowsOf)
}

/**
 * Converts a preset's rows into an editable page. Unknown or unset ids fall back to the built-in
 * default preset for that page.
 */
internal fun seedExtraKeysPage(presetId: String?, page: Int): ExtraKeysPage {
    val rows: List<List<ExtraKey>> = if (page == EXTRA_KEYS_PAGE_2) {
        ExtraKeysPage2Presets.ALL.presetRows(
            presetId,
            ExtraKeysPage2Presets.PRESET_DEFAULT,
            { it.id },
            { it.rows },
        )
    } else {
        KeySetPresets.ALL.presetRows(
            presetId,
            KeySetPresets.PRESET_DEFAULT,
            { it.id },
            { it.rows },
        )
    }
    return ExtraKeysPage(
        rows.map { row ->
            row.map { key ->
                ExtraKeySpec(
                    value = key.key,
                    popup = key.popup?.let { popup -> ExtraKeySpec(value = popup) },
                )
            }
        },
    )
}

/**
 * The page shown in the editor: the saved app page when explicit, otherwise a valid imported
 * property page, otherwise the seeded preset/default.
 */
internal fun ExtraKeysCustomization.seededPage(
    page: Int,
    snapshot: ExtraKeysSourceSnapshot,
): ExtraKeysPage = if (page == EXTRA_KEYS_PAGE_2) {
    page2 ?: snapshot.propertyPage2 ?: seedExtraKeysPage(snapshot.presetPage2Id, EXTRA_KEYS_PAGE_2)
} else {
    page1 ?: snapshot.propertyPage1 ?: seedExtraKeysPage(snapshot.presetPage1Id, EXTRA_KEYS_PAGE_1)
}

/** Both pages with unset pages filled from the effective seed, used for the live preview. */
internal fun ExtraKeysCustomization.withSeededPages(
    snapshot: ExtraKeysSourceSnapshot,
): ExtraKeysCustomization = copy(
    page1 = seededPage(1, snapshot),
    page2 = seededPage(EXTRA_KEYS_PAGE_2, snapshot),
)
