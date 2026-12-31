package com.termux.app.ui.statusindicator

import androidx.compose.ui.graphics.Color
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import kotlin.math.roundToInt

internal const val STATUS_INDICATOR_MIN_CONTRAST = 4.5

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

/** Contrast readings for the status card and its best accessible text-colour suggestion. */
data class StatusIndicatorContrast(
    val baseRatio: Double,
    val worstTransparentRatio: Double,
    val suggestedTextArgb: Int,
)

/**
 * Checks the status card's text against its background and against worst-case black/white terminal
 * content when the fill is translucent. Returns an accessible replacement for the text colour.
 */
fun statusIndicatorContrast(
    settings: StatusIndicatorSettings,
    themeSurfaceArgb: Int,
    themeOnSurfaceArgb: Int,
): StatusIndicatorContrast {
    val background = settings.backgroundArgb ?: themeSurfaceArgb
    val text = settings.textArgb ?: themeOnSurfaceArgb
    val baseRatio = ColorMath.contrastRatio(text, background)
    val suggestion = ColorMath.ensureContrast(text, background, STATUS_INDICATOR_MIN_CONTRAST)
    val alpha = settings.opacityPercent.coerceIn(0, 100) / 100f
    val worstTransparentRatio = if (alpha >= 1f) {
        baseRatio
    } else {
        val overBlack = blendOver(background, 0xFF000000.toInt(), alpha)
        val overWhite = blendOver(background, 0xFFFFFFFF.toInt(), alpha)
        minOf(
            ColorMath.contrastRatio(text, overBlack),
            ColorMath.contrastRatio(text, overWhite),
        )
    }
    return StatusIndicatorContrast(
        baseRatio = baseRatio,
        worstTransparentRatio = worstTransparentRatio,
        suggestedTextArgb = suggestion,
    )
}

private fun blendOver(background: Int, under: Int, alpha: Float): Int {
    fun channel(shift: Int): Int {
        val base = (background ushr shift) and 0xff
        val beneath = (under ushr shift) and 0xff
        return (base * alpha + beneath * (1f - alpha)).roundToInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
