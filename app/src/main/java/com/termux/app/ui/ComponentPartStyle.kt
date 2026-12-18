package com.termux.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.backgroundArgb
import com.termux.app.domain.customization.component.sanitized

/** True when a part override carries at least one explicit non-null token. */
internal fun PartStyle.hasAnyToken(): Boolean =
    fill != null || content != null || outline != null || outlineWidthDp != null ||
        transparencyPercent != null || cornerStyle != null || cornerRadiusDp != null ||
        size != null

/**
 * True when [this] carries a token that [part] actually consumes. Uses the sanitizer's per-part
 * rules (for example the extra-keys bar ignores a size token), so an ignored token cannot flip a
 * part from its legacy appearance to a styled one.
 */
internal fun PartStyle.hasOverrideToken(part: ComponentPart): Boolean =
    sanitized(part).hasAnyToken()

/**
 * Returns the resolved style only when [override] carries a token applicable to [part]; otherwise
 * the part keeps its existing Material appearance.
 */
internal fun ResolvedPartStyle.onlyIfOverridden(
    override: PartStyle,
    part: ComponentPart,
): ResolvedPartStyle? = takeIf { override.hasOverrideToken(part) }

/** The resolved corner shape for a component part. */
internal fun ResolvedPartStyle.partShape(): CornerBasedShape = cornerShape(cornerStyle, cornerRadiusDp)

/** The resolved fill with transparency applied. */
internal fun ResolvedPartStyle.fillColor(): Color = Color(backgroundArgb())

/** The resolved opaque content colour. */
internal fun ResolvedPartStyle.partContentColor(): Color = Color(content)

/** The resolved opaque outline colour. */
internal fun ResolvedPartStyle.partOutlineColor(): Color = Color(outline)

/** Adds the resolved outline when the part has a non-zero outline width. */
internal fun Modifier.partOutline(
    style: ResolvedPartStyle,
    shape: CornerBasedShape,
    widthDp: Int = style.outlineWidthDp,
): Modifier = if (widthDp > 0) {
    border(widthDp.dp, style.partOutlineColor(), shape)
} else {
    this
}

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
