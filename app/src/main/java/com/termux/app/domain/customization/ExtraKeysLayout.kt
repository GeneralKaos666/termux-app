package com.termux.app.domain.customization

import kotlin.math.roundToInt

/** Pure layout arithmetic for the extra-key bar. */
fun scaledExtraKeysHeight(
    basePx: Int,
    percent: Int,
    toolbarHeightScale: Float = 1f,
): Int {
    val clamped = percent.coerceIn(LayoutLimits.MIN_EXTRA_KEYS_SCALE, LayoutLimits.MAX_EXTRA_KEYS_SCALE)
    val toolbarScale = toolbarHeightScale.takeIf { it.isFinite() && it > 0f } ?: 1f
    return (basePx * toolbarScale * clamped / 100f).roundToInt()
}

/** Number of key grids the pager exposes. The text-send page is always present. */
fun extraKeysPageCount(settings: LayoutSettings): Int =
    settings.sanitized().extraKeysPages

/** Whether the shared ExtraKeysView draws keycap depth; outlined and elevated both keep it. */
fun keycapVisualsEnabled(style: KeycapStyle): Boolean = style != KeycapStyle.FLAT
