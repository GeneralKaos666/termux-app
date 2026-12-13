package com.termux.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.HandleShape
import com.termux.app.domain.customization.handleBackgroundAlpha
import com.termux.app.ui.theme.LocalAppCustomization

/**
 * A floating shell handle: the circled chevron that restores the sessions bar or the extra keys.
 *
 * The outline and the background opacity come from the user's layout customization
 * ([com.termux.app.domain.customization.LayoutSettings.handleShape] and
 * [com.termux.app.domain.customization.LayoutSettings.handleTransparencyPercent]); the chevron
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
    val shape = handleShapeFor(layout.handleShape)
    val background = containerColor.copy(
        alpha = handleBackgroundAlpha(layout.handleTransparencyPercent),
    )
    val view = LocalView.current
    IconButton(
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        },
        modifier = modifier
            .clip(shape)
            .background(background, shape)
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

/** The outline for a [HandleShape]; rounded squares use a 16dp corner. */
internal fun handleShapeFor(shape: HandleShape): Shape = when (shape) {
    HandleShape.CIRCLE -> CircleShape
    HandleShape.ROUNDED_SQUARE -> RoundedCornerShape(16.dp)
    HandleShape.SQUARE -> RectangleShape
}
