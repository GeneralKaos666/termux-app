package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val advancedNotificationsGuide = HelpTopic(
    id = HelpTopicId.ADVANCED_NOTIFICATIONS,
    title = "Advanced settings and notifications",
    summary = "Control log levels, terminal-view key logging, and plugin-error and crash-report notifications.",
    keywords = listOf(
        "advanced",
        "logging",
        "log level",
        "terminal-view",
        "key logging",
        "notification",
        "crash report",
        "plugin error",
    ),
    blocks = listOf(
        HelpBlock.Heading("Advanced settings"),
        HelpBlock.Paragraph(
            "Settings → System → Advanced holds the log level, terminal-view key logging, and " +
                "plugin-error and crash-report notifications. Main Settings shows live Keyboard and " +
                "Advanced summaries that refresh after you return from those screens.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Set the log level to control how much diagnostic detail the app records.",
                "Enable or disable terminal-view key logging when tracing keyboard input for " +
                    "diagnostics.",
                "Choose whether plugin errors and crash reports appear as notifications.",
                "Installed companion apps get their own log-level screens.",
            ),
        ),
        HelpBlock.Heading("Notifications and privacy"),
        HelpBlock.Paragraph(
            "These controls apply to the app's local diagnostic and error notifications. Opening " +
                "Help does not collect telemetry, upload diagnostics, or send data anywhere.",
        ),
        HelpBlock.Note(
            "Adjusting logging can produce verbose output; return to a lower log level after you " +
                "finish diagnosing a problem.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.GETTING_STARTED,
                HelpTopicId.COMPANION_APPS,
                HelpTopicId.TERMINAL_CONTROLS,
            ),
        ),
    ),
)
