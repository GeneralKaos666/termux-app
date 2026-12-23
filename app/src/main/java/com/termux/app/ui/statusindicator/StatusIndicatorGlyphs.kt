package com.termux.app.ui.statusindicator

import androidx.compose.ui.graphics.vector.ImageVector
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.materialIcon

/** Bundled vector glyphs for the status indicator card. */
internal object StatusIndicatorGlyphs {

    private val Bell: ImageVector = materialIcon(
        "Bell",
        "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4" +
            "c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    )

    private val Hash: ImageVector = materialIcon(
        "Hash",
        "M20 10V8h-4V4h-2v4h-4V4H8v4H4v2h4v4H4v2h4v4h2v-4h4v4h2v-4h4v-2h-4v-4h4zm-6 4h-4v-4h4v4z",
    )

    private val Sparkle: ImageVector = materialIcon(
        "Sparkle",
        "M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4" +
            " 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25" +
            "L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z",
    )

    private val AddCircle: ImageVector = materialIcon(
        "AddCircle",
        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm5 11h-4v4h-2v-4H7v-2h4V7h2v4h4v2z",
    )

    private val Cancel: ImageVector = materialIcon(
        "Cancel",
        "M12 2C6.47 2 2 6.47 2 12s4.47 10 10 10 10-4.47 10-10S17.53 2 12 2zm5 13.59L15.59 17" +
            " 12 13.41 8.41 17 7 15.59 10.59 12 7 8.41 8.41 7 12 10.59 15.59 7 17 8.41 13.41 12" +
            " 17 15.59z",
    )

    private val Sync: ImageVector = materialIcon(
        "Sync",
        "M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46" +
            "C19.54 15.03 20 13.57 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6" +
            " 0-1.01.25-1.97.7-2.8L5.24 7.74C4.46 8.97 4 10.43 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z",
    )

    private val Label: ImageVector = materialIcon(
        "Label",
        "M17.63 5.84C17.27 5.33 16.67 5 16 5L5 5.01C3.9 5.01 3 5.9 3 7v10" +
            "c0 1.1.9 1.99 2 1.99L16 19c.67 0 1.27-.33 1.63-.84L22 12l-4.37-6.16z",
    )

    private val Logout: ImageVector = materialIcon(
        "Logout",
        "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4" +
            "c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z",
    )

    private val NotificationsActive: ImageVector = materialIcon(
        "NotificationsActive",
        "M7.58 4.08L6.15 2.65C3.75 4.48 2.17 7.3 2.03 10.5h2c.15-2.65 1.51-4.97 3.55-6.42z" +
            "m12.39 6.42h2c-.15-3.2-1.73-6.02-4.12-7.85l-1.42 1.43c2.02 1.45 3.39 3.77 3.54 6.42z" +
            "M18 11c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68" +
            "C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2v-5zm-6 11c.14 0 .27-.01.4-.04" +
            ".65-.14 1.18-.58 1.44-1.18.1-.24.15-.5.15-.78h-4c.01 1.1.9 2 2.01 2z",
    )

    fun forIcon(glyph: StatusIndicatorIconGlyph): ImageVector = when (glyph) {
        StatusIndicatorIconGlyph.TERMINAL -> ShellIcons.TerminalWindow
        StatusIndicatorIconGlyph.PROMPT -> ShellIcons.ChevronRight
        StatusIndicatorIconGlyph.HASH -> Hash
        StatusIndicatorIconGlyph.BELL -> Bell
        StatusIndicatorIconGlyph.SPARKLE -> Sparkle
    }

    fun forEvent(
        event: StatusIndicatorEvent,
        glyphSet: StatusIndicatorEventGlyphSet,
    ): ImageVector = when (glyphSet) {
        StatusIndicatorEventGlyphSet.STANDARD -> standardEvent(event)
        StatusIndicatorEventGlyphSet.ALTERNATE -> alternateEvent(event)
    }

    private fun standardEvent(event: StatusIndicatorEvent): ImageVector = when (event) {
        StatusIndicatorEvent.BELL -> Bell
        StatusIndicatorEvent.CLOSED -> ShellIcons.Close
        StatusIndicatorEvent.CREATED -> ShellIcons.Add
        StatusIndicatorEvent.SWITCH -> ShellIcons.SwapHoriz
        StatusIndicatorEvent.TITLE_CHANGED -> ShellIcons.Edit
        StatusIndicatorEvent.EXITED -> ShellIcons.TerminalWindow
    }

    private fun alternateEvent(event: StatusIndicatorEvent): ImageVector = when (event) {
        StatusIndicatorEvent.BELL -> NotificationsActive
        StatusIndicatorEvent.CLOSED -> Cancel
        StatusIndicatorEvent.CREATED -> AddCircle
        StatusIndicatorEvent.SWITCH -> Sync
        StatusIndicatorEvent.TITLE_CHANGED -> Label
        StatusIndicatorEvent.EXITED -> Logout
    }
}
