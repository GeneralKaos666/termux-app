package com.termux.app.ui.sessions

import androidx.compose.ui.graphics.vector.ImageVector
import com.termux.app.ui.materialIcon

/**
 * Vector icons for the sessions bar, drawn from 24x24 Material Design icon path data (Apache 2.0,
 * material-design-icons) like the extra-keys bar chrome.
 */
object SessionIcons {

    /** The Material "add" glyph used by the new-session button. */
    val Plus: ImageVector = com.termux.app.ui.ShellIcons.Add

    /** The Material "more_vert" glyph used for the active tab's overflow menu. */
    val MoreVert: ImageVector = materialIcon(
        "MoreVert",
        "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z",
    )

    /** The Material "expand_less" glyph used by the bar's collapse button. */
    val ChevronUp: ImageVector = com.termux.app.ui.ShellIcons.ChevronUp

    /** The terminal-window glyph used by the floating-session action. */
    val Float: ImageVector = com.termux.app.ui.ShellIcons.TerminalWindow

    /** A shell prompt: chevron and cursor, matching the terminal's `>_` mark. */
    val Palette: ImageVector = materialIcon(
        "Prompt",
        "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6zM13 16h8v2h-8z",
    )

    /** The Material "expand_more" glyph used by the floating handle that restores the bar. */
    val ChevronDown: ImageVector = com.termux.app.ui.ShellIcons.ChevronDown
}
