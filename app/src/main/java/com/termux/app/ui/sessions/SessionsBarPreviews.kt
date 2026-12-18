package com.termux.app.ui.sessions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.ui.theme.TermuxShellTheme

@Composable
internal fun SessionsBarPreviewContent(
    sessions: List<SessionItem>,
    modifier: Modifier = Modifier,
    onSessionBarAction: (SessionBarAction) -> Unit = {},
) {
    SessionsBar(
        sessions = sessions,
        onSelect = {},
        onRename = {},
        onClose = {},
        onMove = { _, _ -> },
        onNewSession = {},
        onNewFloatSession = {},
        onCollapse = {},
        modifier = modifier,
        onSessionBarAction = onSessionBarAction,
    )
}

@Preview(name = "Sessions bar with sessions", showBackground = true, widthDp = 360)
@Composable
private fun SessionsBarPreview() {
    TermuxShellTheme {
        SessionsBarPreviewContent(
            sessions = listOf(
                SessionItem(1, "shell", true, 0, true),
                SessionItem(4, "htop", true, 0, false),
                SessionItem(7, "npm run build", false, 0, false),
                SessionItem(9, "vim", false, 1, false),
            ),
        )
    }
}

@Preview(name = "Sessions bar empty", showBackground = true, widthDp = 360)
@Composable
private fun SessionsBarEmptyPreview() {
    TermuxShellTheme {
        SessionsBarPreviewContent(sessions = emptyList())
    }
}

/** A background (non-active) tab's menu, at the head of the row so move-left is disabled. */
@Preview(name = "Menu on a background tab", showBackground = true, widthDp = 360)
@Composable
private fun SessionActionsMenuPreview() {
    TermuxShellTheme {
        SessionActionsMenu(
            expanded = true,
            onDismiss = {},
            sessionId = 4,
            fromIndex = 0,
            sessionCount = 4,
            onRename = {},
            onClose = {},
            onMove = { _, _ -> },
        )
    }
}
