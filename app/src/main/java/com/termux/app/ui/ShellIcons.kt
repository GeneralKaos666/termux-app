package com.termux.app.ui

import androidx.compose.ui.graphics.vector.ImageVector

/** Icons shared by more than one shell surface. */
internal object ShellIcons {

    /** Terminal window with a prompt: used by the bar's floating action and the collapsed bubble. */
    val TerminalWindow: ImageVector = materialIcon(
        "TerminalWindow",
        "M20 4H4c-1.11 0-2 .9-2 2v12c0 1.1.89 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.89-2-2-2zm0 14H4V8h16v10zm-2-1h-6v-2h6v2zM7.5 17l-1.41-1.41L8.67 13l-2.59-2.59L7.5 9l4 4-4 4z",
    )

    /** The Material "check" glyph, used for checked menu items. */
    val Check: ImageVector = materialIcon(
        "Check",
        "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z",
    )
}
