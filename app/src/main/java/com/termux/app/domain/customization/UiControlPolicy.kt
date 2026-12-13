package com.termux.app.domain.customization

/** Resolves the terminal margins: app override or the `termux.properties` fallback. */
fun resolveMargins(
    settings: LayoutSettings,
    propertiesHorizontal: Int,
    propertiesVertical: Int,
): Pair<Int, Int> = when (settings.marginMode) {
    MarginMode.FOLLOW_PROPERTIES -> propertiesHorizontal to propertiesVertical
    MarginMode.OVERRIDE -> (settings.marginHorizontalDp ?: 0) to (settings.marginVerticalDp ?: 0)
}

/** Whether the Ctrl+Shift+K shortcut should open the palette. */
fun paletteShortcutEnabled(trigger: PaletteTrigger): Boolean =
    trigger != PaletteTrigger.SESSION_BAR

/** Whether a session-bar action should open the palette. */
fun paletteBarEnabled(trigger: PaletteTrigger): Boolean =
    trigger != PaletteTrigger.HARDWARE_SHORTCUT

/** Bubble diameter in dp, with a 48dp touch-target floor. */
fun bubbleDiameterDp(size: BubbleSize): Int = when (size) {
    BubbleSize.SMALL -> 48
    BubbleSize.MEDIUM -> 56
    BubbleSize.LARGE -> 72
}

/**
 * Background opacity of the floating handles for a handle transparency percentage: 0% keeps the
 * surface fully opaque, [LayoutLimits.MAX_HANDLE_TRANSPARENCY_PERCENT] leaves it at 30%.
 */
fun handleBackgroundAlpha(transparencyPercent: Int): Float =
    1f - transparencyPercent.coerceIn(0, LayoutLimits.MAX_HANDLE_TRANSPARENCY_PERCENT) / 100f
