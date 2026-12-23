package com.termux.app.ui.sessions

import androidx.compose.ui.graphics.vector.ImageVector
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.materialIcon

/** Maps the bundled session-bar icon catalogue to vectors, falling back to [More]. */
internal object SessionBarIcons {

    val Play: ImageVector = materialIcon("Play", "M8 5v14l11-7z")

    val Stop: ImageVector = materialIcon("Stop", "M6 6h12v12H6z")

    val Folder: ImageVector = materialIcon(
        "Folder",
        "M10 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z",
    )

    val Keyboard: ImageVector = materialIcon(
        "Keyboard",
        "M20 5H4c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2z" +
            "m-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2z" +
            "m0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2z" +
            "m0-3h-2V8h2v2z",
    )

    val Settings: ImageVector = materialIcon(
        "Settings",
        "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61" +
            "l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54" +
            "c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94" +
            "l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58" +
            "c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32" +
            "c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84" +
            "c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22" +
            "l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6" +
            "s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
    )

    val Snippet: ImageVector = materialIcon(
        "Snippet",
        "M19 3h-4.18C14.4 1.84 13.3 1 12 1s-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14" +
            "c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1z" +
            "m6 14H6v-2h12v2zm0-4H6v-2h12v2zm0-4H6V7h12v2z",
    )

    val More: ImageVector = materialIcon(
        "More",
        "M6 10c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12 0c-1.1 0-2 .9-2 2s.9 2 2 2" +
            " 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z",
    )

    private val Copy: ImageVector = materialIcon(
        "Copy",
        "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11" +
            "c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z",
    )

    private val Paste: ImageVector = materialIcon(
        "Paste",
        "M19 2h-4.18C14.4.84 13.3 0 12 0c-1.3 0-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v16" +
            "c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1" +
            "-1-.45-1-1 .45-1 1-1zm7 18H5V4h2v3h10V4h2v16z",
    )

    private val Search: ImageVector = ShellIcons.Search

    private val Refresh: ImageVector = materialIcon(
        "Refresh",
        "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8" +
            "c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6" +
            "s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z",
    )

    private val Home: ImageVector = materialIcon("Home", "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z")

    private val Star: ImageVector = materialIcon(
        "Star",
        "M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z",
    )

    private val Bell: ImageVector = materialIcon(
        "Bell",
        "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4" +
            "c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    )

    private val Link: ImageVector = materialIcon(
        "Link",
        "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7" +
            "c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1" +
            "s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z",
    )

    private val Lock: ImageVector = materialIcon(
        "Lock",
        "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12" +
            "c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z" +
            "m3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
    )

    private val Download: ImageVector = materialIcon(
        "Download",
        "M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z",
    )

    private val Upload: ImageVector = materialIcon(
        "Upload",
        "M5 20h14v-2H5v2zM5 10h4v6h6v-6h4l-7-7-7 7z",
    )

    private val ArrowBack: ImageVector = materialIcon(
        "ArrowBack",
        "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
    )

    fun from(icon: SessionBarIcon?): ImageVector = when (icon) {
        SessionBarIcon.COLLAPSE -> actionIcon(SessionBarAction.Collapse)
        SessionBarIcon.PLUS -> actionIcon(SessionBarAction.NewSession)
        SessionBarIcon.TERMINAL -> actionIcon(SessionBarAction.NewFloat)
        SessionBarIcon.PROMPT -> actionIcon(SessionBarAction.OpenPalette)
        SessionBarIcon.PLAY -> Play
        SessionBarIcon.STOP -> Stop
        SessionBarIcon.FOLDER -> Folder
        SessionBarIcon.KEYBOARD -> Keyboard
        SessionBarIcon.SETTINGS -> Settings
        SessionBarIcon.SNIPPET -> Snippet
        SessionBarIcon.MORE -> More
        SessionBarIcon.COPY -> Copy
        SessionBarIcon.PASTE -> Paste
        SessionBarIcon.SEARCH -> Search
        SessionBarIcon.REFRESH -> Refresh
        SessionBarIcon.HOME -> Home
        SessionBarIcon.STAR -> Star
        SessionBarIcon.BELL -> Bell
        SessionBarIcon.LINK -> Link
        SessionBarIcon.LOCK -> Lock
        SessionBarIcon.DOWNLOAD -> Download
        SessionBarIcon.UPLOAD -> Upload
        SessionBarIcon.ARROW_BACK -> ArrowBack
        null -> More
    }

    /** The explicit icon when set, otherwise an action-appropriate default glyph. */
    fun forControl(
        control: SessionBarControl,
        collapseIcon: ImageVector = SessionIcons.ChevronUp,
    ): ImageVector = control.icon?.let(::from) ?: actionIcon(control.action, collapseIcon)

    private fun actionIcon(
        action: SessionBarAction,
        collapseIcon: ImageVector = SessionIcons.ChevronUp,
    ): ImageVector = when (action) {
        SessionBarAction.Collapse -> collapseIcon
        SessionBarAction.NewSession -> SessionIcons.Plus
        SessionBarAction.NewFloat -> SessionIcons.Float
        SessionBarAction.OpenPalette -> SessionIcons.Palette
        is SessionBarAction.SendText -> Keyboard
        is SessionBarAction.RunCommand -> Play
        is SessionBarAction.InsertSnippet -> Snippet
    }
}
