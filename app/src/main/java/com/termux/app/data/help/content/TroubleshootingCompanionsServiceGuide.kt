package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val troubleshootingCompanionsServiceGuide = HelpTopic(
    id = HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
    title = "Troubleshooting companion apps and service",
    summary = "Check companion install state, service binding, notifications and bar controls.",
    keywords = listOf(
        "companion",
        "termux:api",
        "termux:x11",
        "service",
        "notifications",
        "wake lock",
        "logging",
        "session bar",
        "extra keys",
        "diagnostics",
    ),
    blocks = listOf(
        HelpBlock.Heading("Companion apps"),
        HelpBlock.Paragraph(
            "Local install status for Termux:API, Termux:X11, " +
                "Termux:Widget, Termux:Boot, Termux:Styling, Termux:Float and Termux:Tasker. " +
                "Termux:Float is built into this fork and Termux:Styling is replaced by Appearance. " +
                "If a companion is missing or a Settings row is absent, confirm the local package " +
                "is installed and reopen Settings; Help does not install or download companions.",
        ),
        HelpBlock.Heading("Service, notifications and logging"),
        HelpBlock.Paragraph(
            "Manpage rendering and description loading need the Terminal service binding. If the " +
                "service is not connected, guides, search and scanned manpage names still work; " +
                "the Man pages screen shows an unavailable note and the reader shows Retry. Check " +
                "notifications, wake lock and log level in Advanced settings when the service or " +
                "background work stops unexpectedly.",
        ),
        HelpBlock.Paragraph(
            "Session bar controls, extra keys and extra-key presets live in Appearance → " +
                "Controls (Session bar and Extra keys sub-tabs). Use the session bar or extra keys " +
                "settings actions to jump there, and tap Apply to save staged changes.",
        ),
        HelpBlock.Action(
            label = "Copy diagnostics",
            summary = "Copies the fixed local app, device, path and tool summary to the clipboard.",
            action = HelpAction.CopyDiagnostics,
        ),
        HelpBlock.Action(
            label = "Open Settings",
            summary = "Opens the main Settings hub and companion rows.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS),
        ),
        HelpBlock.Action(
            label = "Open advanced settings",
            summary = "Opens notifications, logging and wake-lock controls.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.ADVANCED),
        ),
        HelpBlock.Action(
            label = "Open Controls settings",
            summary = "Opens Appearance on the Controls tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_BAR_KEYS),
        ),
        HelpBlock.Action(
            label = "Open session bar settings",
            summary = "Opens Appearance → Controls on the Session bar sub-tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_SESSION_BAR),
        ),
        HelpBlock.Action(
            label = "Open extra keys settings",
            summary = "Opens Appearance → Controls on the Extra keys sub-tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_EXTRA_KEYS),
        ),
        HelpBlock.Note(
            "Diagnostics list local companion install state only; nothing is sent anywhere.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.COMPANION_APPS,
                HelpTopicId.ADVANCED_NOTIFICATIONS,
                HelpTopicId.SESSIONS_AND_FLOAT,
                HelpTopicId.KEYBOARD,
            ),
        ),
    ),
)
