package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val troubleshootingManpagesGuide = HelpTopic(
    id = HelpTopicId.TROUBLESHOOTING_MANPAGES,
    title = "Troubleshooting Help and man pages",
    summary = "Fix missing man pages, mandoc, descriptions, rendering timeouts and reader errors.",
    keywords = listOf(
        "man",
        "manual",
        "man pages",
        "mandoc",
        "apropos",
        "render",
        "timeout",
        "service unavailable",
        "no browser",
        "diagnostics",
    ),
    blocks = listOf(
        HelpBlock.Heading("Missing pages and tools"),
        HelpBlock.Paragraph(
            "Help scans the local manual directories shown below. If the Man pages screen says " +
                "no local man pages were found, no package has installed pages there or the man " +
                "directory is missing. Help does not install pages or packages for you; install " +
                "manual pages from a terminal with your package manager, for example installing " +
                "mandoc when the reader reports it is missing:",
        ),
        HelpBlock.Code("\$PREFIX/share/man\npkg install mandoc"),
        HelpBlock.Paragraph(
            "When mandoc is missing the reader shows the package hint with Retry and Back. If " +
                "apropos or the local manpage database is missing, descriptions are simply omitted; " +
                "name search and rendering still work.",
        ),
        HelpBlock.Heading("Render failures and timeouts"),
        HelpBlock.Bullets(
            listOf(
                "A render failure, empty output or timeout shows a polite error state with Retry and Back.",
                "Leaving the reader cancels the active render and releases the hidden session; retry starts cleanly.",
                "If the terminal service is not connected, guides and scanned names stay usable and the reader shows the unavailable state with Retry.",
                "If no browser is installed, the explicit wiki action shows No browser is available. and Help stays open.",
            ),
        ),
        HelpBlock.Action(
            label = "Copy diagnostics",
            summary = "Copies the fixed local app, device, path, session and tool summary to the clipboard.",
            action = HelpAction.CopyDiagnostics,
        ),
        HelpBlock.Action(
            label = "Open advanced settings",
            summary = "Opens logging controls useful when reporting a render problem.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.ADVANCED),
        ),
        HelpBlock.Note(
            "Help never installs packages or runs commands automatically and never loads the wiki " +
                "inside the app.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.GETTING_STARTED,
                HelpTopicId.TERMINAL_CONTROLS,
                HelpTopicId.ADVANCED_NOTIFICATIONS,
            ),
        ),
    ),
)
