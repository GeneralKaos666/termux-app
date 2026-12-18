package com.termux.app.ui.sessions

import androidx.compose.ui.graphics.Color
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.ui.fillColor

/** How strongly the visual bell tints the bar. */
internal const val BELL_FLASH_ALPHA = 0.45f

/** True when a bar-affecting token was explicitly set; content is not a bar background token. */
internal fun PartStyle.hasBarOverrideToken(): Boolean =
    fill != null || outline != null || outlineWidthDp != null ||
        transparencyPercent != null || cornerStyle != null || cornerRadiusDp != null ||
        size != null

/** The resolved fill opacity after applying the part's transparency percentage. */
internal fun ResolvedPartStyle.opacityAlpha(): Float =
    1f - transparencyPercent.coerceIn(0, ComponentLimits.MAX_TRANSPARENCY_PERCENT) / 100f

/**
 * Resolves the bar background. Without an explicit bar override the legacy surface fill and
 * chrome alpha are kept; with an override the resolved fill, layout/override transparency and
 * chrome alpha are combined consistently.
 */
internal fun resolveBarBackground(
    style: ResolvedPartStyle,
    hasBarOverride: Boolean,
    backgroundAlpha: Float,
    bellFlash: Boolean,
    primary: Color,
    legacyFill: Color,
): Color = when {
    bellFlash -> primary.copy(alpha = BELL_FLASH_ALPHA * backgroundAlpha)
    hasBarOverride -> Color(style.fill).copy(alpha = style.opacityAlpha() * backgroundAlpha)
    else -> legacyFill.copy(alpha = backgroundAlpha)
}

/**
 * Resolves the active-tab indicator colour. Size, content and other non-colour tokens keep the
 * legacy solid indicator; only a fill or transparency override changes its colour/opacity.
 */
internal fun resolveIndicatorColor(style: ResolvedPartStyle, override: PartStyle): Color =
    if (override.fill != null || override.transparencyPercent != null) {
        style.fillColor()
    } else {
        Color(style.fill)
    }
