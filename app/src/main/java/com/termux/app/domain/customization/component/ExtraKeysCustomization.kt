package com.termux.app.domain.customization.component

/** One extra key or macro: a key name/literal text or macro sequence, optional label and popup. */
data class ExtraKeySpec(
    val value: String,
    val label: String? = null,
    val popup: ExtraKeySpec? = null,
    val isMacro: Boolean = false,
)

/** One extra-keys page as rows of keys. */
data class ExtraKeysPage(
    val rows: List<List<ExtraKeySpec>>,
)

/** Style overrides for the extra-keys parts. */
data class ExtraKeysStyle(
    val bar: PartStyle = PartStyle(),
    val keyNormal: PartStyle = PartStyle(),
    val keyModifier: PartStyle = PartStyle(),
    val keyModifierActive: PartStyle = PartStyle(),
    val keyPressed: PartStyle = PartStyle(),
    val keyPopup: PartStyle = PartStyle(),
    val writingField: PartStyle = PartStyle(),
    val snippetChip: PartStyle = PartStyle(),
    val pageDots: PartStyle = PartStyle(),
)

/** Bundled display glyph sets an app layout can choose; null follows the property. */
enum class ExtraKeysGlyphSet(val styleName: String) {
    DEFAULT("default"),
    ARROWS_ONLY("arrows-only"),
    ARROWS_ALL("arrows-all"),
    ALL("all"),
    NONE("none"),
    SYMBOLS("symbols"),
    TRIANGLES("triangles"),
    ;

    companion object {
        fun fromStyle(styleName: String?): ExtraKeysGlyphSet? {
            val clean = styleName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.styleName.equals(clean, ignoreCase = true) }
        }
    }
}

/** Extra-keys style and optional app layouts; null pages use property/preset/default. */
data class ExtraKeysCustomization(
    val style: ExtraKeysStyle = ExtraKeysStyle(),
    val page1: ExtraKeysPage? = null,
    val page2: ExtraKeysPage? = null,
    val glyphSet: ExtraKeysGlyphSet? = null,
)
