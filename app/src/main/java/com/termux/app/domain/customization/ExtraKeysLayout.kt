package com.termux.app.domain.customization

/** Pure layout arithmetic for the extra-key bar. */
fun scaledExtraKeysHeight(basePx: Int, percent: Int): Int {
    val clamped = percent.coerceIn(LayoutLimits.MIN_EXTRA_KEYS_SCALE, LayoutLimits.MAX_EXTRA_KEYS_SCALE)
    return (basePx * clamped / 100f).toInt()
}

/** Number of key grids the pager exposes. The text-send page is always present. */
fun extraKeysPageCount(settings: LayoutSettings): Int =
    settings.sanitized().extraKeysPages

/** Whether the shared ExtraKeysView draws keycap depth; outlined and elevated both keep it. */
fun keycapVisualsEnabled(style: KeycapStyle): Boolean = style != KeycapStyle.FLAT
