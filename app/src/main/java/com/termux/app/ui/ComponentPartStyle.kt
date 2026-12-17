package com.termux.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.backgroundArgb

/** True when a part override carries at least one explicit non-null token. */
internal fun PartStyle.hasOverrideToken(): Boolean =
    fill != null || content != null || outline != null || outlineWidthDp != null ||
        transparencyPercent != null || cornerStyle != null || cornerRadiusDp != null ||
        size != null

/**
 * Returns the resolved style only when [override] carries an explicit token; otherwise the part
 * keeps its existing Material appearance.
 */
internal fun ResolvedPartStyle.onlyIfOverridden(override: PartStyle): ResolvedPartStyle? =
    takeIf { override.hasOverrideToken() }

/** The resolved corner shape for a component part. */
internal fun ResolvedPartStyle.partShape(): CornerBasedShape = cornerShape(cornerStyle, cornerRadiusDp)

/** The resolved fill with transparency applied. */
internal fun ResolvedPartStyle.fillColor(): Color = Color(backgroundArgb())

/** The resolved opaque content colour. */
internal fun ResolvedPartStyle.partContentColor(): Color = Color(content)

/** The resolved opaque outline colour. */
internal fun ResolvedPartStyle.partOutlineColor(): Color = Color(outline)

/**
 * Draws the resolved fill and outline with the resolved corner shape. Does not clip children, so
 * it is safe on containers that host native views or a pager.
 */
internal fun Modifier.partBackground(
    style: ResolvedPartStyle,
    shape: CornerBasedShape = style.partShape(),
    backgroundColor: Color = style.fillColor(),
): Modifier {
    val filled = background(backgroundColor, shape)
    return if (style.outlineWidthDp > 0) {
        filled.border(style.outlineWidthDp.dp, style.partOutlineColor(), shape)
    } else {
        filled
    }
}
