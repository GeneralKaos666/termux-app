package com.termux.app.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.backgroundArgb
import com.termux.app.ui.cornerShape

/** True when any token of a part style was explicitly set. */
internal fun PartStyle.hasAnyToken(): Boolean =
    fill != null || content != null || outline != null || outlineWidthDp != null ||
        transparencyPercent != null || cornerStyle != null || cornerRadiusDp != null ||
        size != null

/** The resolved corner shape for a session-bar part. */
internal fun ResolvedPartStyle.toShape(): CornerBasedShape = cornerShape(cornerStyle, cornerRadiusDp)

/** The resolved fill with its transparency applied as an opaque-safe ARGB colour. */
internal fun ResolvedPartStyle.backgroundColor(): Color = Color(backgroundArgb())

/** The resolved content/icon colour. */
internal fun ResolvedPartStyle.contentColor(): Color = Color(content)

/** The resolved outline colour. */
internal fun ResolvedPartStyle.outlineColor(): Color = Color(outline)

/** Applies the resolved fill, corner shape and (when wider than zero) the outline to a part. */
internal fun Modifier.partStyle(
    style: ResolvedPartStyle,
    shape: CornerBasedShape = style.toShape(),
    backgroundColor: Color = style.backgroundColor(),
): Modifier {
    val styled = clip(shape).background(backgroundColor, shape)
    return if (style.outlineWidthDp > 0) {
        styled.border(style.outlineWidthDp.dp, style.outlineColor(), shape)
    } else {
        styled
    }
}
