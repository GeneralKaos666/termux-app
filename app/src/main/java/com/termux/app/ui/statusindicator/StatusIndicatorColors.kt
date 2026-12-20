package com.termux.app.ui.statusindicator

import androidx.compose.ui.graphics.Color
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings

/** Resolved fill, text and optional border colours for the status indicator card. */
data class StatusIndicatorResolvedColors(
    val background: Color,
    val text: Color,
    val border: Color?,
)

/**
 * Resolves card colours from [settings], falling back to the shell theme surface pair.
 *
 * Opacity applies only to the fill and border; text stays fully opaque so custom or dimmed
 * backgrounds never reduce readability.
 */
fun resolveStatusIndicatorColors(
    settings: StatusIndicatorSettings,
    themeSurface: Color,
    themeOnSurface: Color,
    themeBorder: Color = themeOnSurface,
): StatusIndicatorResolvedColors {
    val opacity = settings.opacityPercent.coerceIn(0, 100) / 100f
    val baseBackground = settings.backgroundArgb?.let(::Color) ?: themeSurface
    val baseText = settings.textArgb?.let(::Color) ?: themeOnSurface
    val baseBorder = settings.borderArgb?.let(::Color)
    val border = baseBorder?.copy(alpha = opacity)
        ?: themeBorder.copy(alpha = opacity).takeIf { settings.borderWidthDp > 0 }
    return StatusIndicatorResolvedColors(
        background = baseBackground.copy(alpha = opacity),
        text = baseText.copy(alpha = 1f),
        border = border,
    )
}
