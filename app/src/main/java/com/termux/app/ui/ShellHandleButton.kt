package com.termux.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.cornerBackgroundAlpha
import com.termux.app.ui.theme.LocalAppCustomization

/** The stroke every customizable corner control shares. */
internal val CornerOutlineWidth = 1.dp

/**
 * A floating shell handle: the circled chevron that restores the sessions bar or the extra keys.
 *
 * The outline, background opacity and corner treatment come from the user's layout customization
 * ([com.termux.app.domain.customization.LayoutSettings.cornerStyle],
 * [com.termux.app.domain.customization.LayoutSettings.cornerRadiusDp],
 * [com.termux.app.domain.customization.LayoutSettings.outlineColor] and
 * [com.termux.app.domain.customization.LayoutSettings.cornerTransparencyPercent]); the chevron
 * keeps its full opacity so the handle stays findable however thin the background gets. Drag
 * handling lives with the caller ([ShellHandleLayer]) so this composable only owns its look and
 * its click.
 */
@Composable
internal fun ShellHandleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    val layout = LocalAppCustomization.current.layout
    val shape = cornerShape(layout.cornerStyle, layout.cornerRadiusDp)
    val background = containerColor.copy(
        alpha = cornerBackgroundAlpha(layout.cornerTransparencyPercent),
    )
    val outline = cornerOutlineColor(layout.outlineColor, MaterialTheme.colorScheme.outlineVariant)
    val view = LocalView.current
    IconButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        },
        modifier = modifier
            .clip(shape)
            .background(background, shape)
            .border(CornerOutlineWidth, outline, shape)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}
