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

    /** The Material "add" glyph, used by creation actions. */
    val Add: ImageVector = materialIcon(
        "Add",
        "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    )

    /** The Material "delete" glyph, used by destructive row actions. */
    val Delete: ImageVector = materialIcon(
        "Delete",
        "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
    )

    /** The Material "edit" glyph, used by editor row actions. */
    val Edit: ImageVector = materialIcon(
        "Edit",
        "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41" +
            "l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
    )

    /** The Material "swap_horiz" glyph, used to move a control to its opposite slot. */
    val SwapHoriz: ImageVector = materialIcon(
        "SwapHoriz",
        "M6.99 11L3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z",
    )

    /** The Material "search" glyph, used by settings search. */
    val Search: ImageVector = materialIcon(
        "Search",
        "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
    )

    /** The Material "close" glyph, used by dismiss actions. */
    val Close: ImageVector = materialIcon(
        "Close",
        "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
    )

    /** The Material "expand_less" glyph. */
    val ChevronUp: ImageVector = materialIcon(
        "ChevronUp",
        "M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z",
    )

    /** The Material "expand_more" glyph. */
    val ChevronDown: ImageVector = materialIcon(
        "ChevronDown",
        "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z",
    )

    /** The Material "notifications" bell glyph shared by the status indicator and session bar. */
    val Bell: ImageVector = materialIcon(
        "Bell",
        "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4" +
            "c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    )

    /** The Material "keyboard" glyph shared by the session bar and floating window header. */
    val Keyboard: ImageVector = materialIcon(
        "Keyboard",
        "M20 5H4c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2z" +
            "m-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2z" +
            "m0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2z" +
            "m0-3h-2V8h2v2z",
    )

    /** The Material "chevron_right" glyph. */
    val ChevronRight: ImageVector = materialIcon(
        "ChevronRight",
        "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z",
    )

    /** The Material "copy" glyph, used by Help code blocks. */
    val Copy: ImageVector = materialIcon(
        "Copy",
        "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11" +
            "c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
    )

    /** The Material "open_in_new" glyph, used by external Help links. */
    val OpenInNew: ImageVector = materialIcon(
        "OpenInNew",
        "M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7z" +
            "M14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z",
    )

    /** The Material "help" glyph, used for contextual help actions. */
    val Help: ImageVector = materialIcon(
        "Help",
        "M11 18h2v-2h-2v2zm1-16C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2z" +
            "m0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zm0-14c-2.21 0-4 1.79-4 4h2" +
            "c0-1.1.9-2 2-2s2 .9 2 2c0 2-3 1.75-3 5h2c0-2.25 3-2.5 3-5 0-2.21-1.79-4-4-4z",
    )
}
