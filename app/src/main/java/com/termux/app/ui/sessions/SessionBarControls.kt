package com.termux.app.ui.sessions

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.ui.fillColor
import com.termux.app.ui.partBackground
import com.termux.app.ui.partContentColor
import com.termux.app.ui.partShape

/** The base resolved style a control inherits from its action role. */
internal fun baseControlStyle(
    action: SessionBarAction,
    styles: ResolvedSessionBarStyle,
): ResolvedPartStyle = when (action) {
    SessionBarAction.Collapse -> styles.collapse
    SessionBarAction.NewSession -> styles.newSession
    else -> styles.actionButton
}

internal fun defaultLabelRes(action: SessionBarAction): Int = when (action) {
    SessionBarAction.Collapse -> R.string.action_hide_sessions_bar
    SessionBarAction.NewSession -> R.string.action_new_session
    SessionBarAction.NewFloat -> R.string.action_new_float_session
    SessionBarAction.OpenPalette -> R.string.action_open_command_palette
    is SessionBarAction.SendText -> R.string.session_bar_action_send_text
    is SessionBarAction.RunCommand -> R.string.session_bar_action_run_command
    is SessionBarAction.InsertSnippet -> R.string.session_bar_action_insert_snippet
}

/**
 * One data-driven control. The touch box stays 48dp while the glyph takes the resolved control
 * size, and the resolved fill, corner shape and outline follow the user's customization.
 */
@Composable
internal fun SessionBarControlButton(
    control: SessionBarControl,
    style: ResolvedPartStyle,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    collapseIcon: ImageVector = SessionIcons.ChevronUp,
) {
    val defaultLabel = stringResource(defaultLabelRes(control.action))
    val label = control.label ?: defaultLabel
    val icon = SessionBarIcons.forControl(control, collapseIcon)
    SessionBarIconButton(
        icon = icon,
        label = label,
        style = style,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.testTag(SessionsBarTags.control(control.id)),
    )
}

/** The menu button holding session-bar controls that do not fit beside a usable tab strip. */
@Composable
internal fun SessionBarOverflowButton(
    style: ResolvedPartStyle,
    label: String,
    onClick: () -> Unit,
) {
    SessionBarIconButton(
        icon = SessionIcons.MoreVert,
        label = label,
        style = style,
        onClick = onClick,
        modifier = Modifier.testTag(SessionsBarTags.OVERFLOW),
    )
}

@Composable
private fun SessionBarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    style: ResolvedPartStyle,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = style.partShape()
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .partBackground(style, shape, style.fillColor())
            .then(clickModifier)
            .then(modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = style.partContentColor(),
            modifier = Modifier.size(style.size.dp),
        )
    }
}
