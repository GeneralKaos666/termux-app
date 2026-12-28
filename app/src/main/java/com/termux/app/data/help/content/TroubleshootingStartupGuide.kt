package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val troubleshootingStartupGuide = HelpTopic(
    id = HelpTopicId.TROUBLESHOOTING_STARTUP,
    title = "Troubleshooting startup, packages and storage",
    summary = "Check bootstrap, package, storage and path problems with local diagnostics.",
    keywords = listOf(
        "bootstrap",
        "prefix",
        "storage",
        "permissions",
        "pkg install",
        "pkg update",
        "diagnostics",
    ),
    blocks = listOf(
        HelpBlock.Heading("Check the bootstrap and prefix"),
        HelpBlock.Paragraph(
            "A working install needs the bootstrap unpacked under the Termux prefix and a writable " +
                "HOME directory. If fresh sessions fail to start or pkg is missing, reopen the app " +
                "and check whether the first-run bootstrap completed. Moving the app data or " +
                "restricting shared storage can leave the prefix or storage links incomplete.",
        ),
        HelpBlock.Paragraph(
            "Run the update and install commands shown below in a terminal session with network " +
                "access; these are ordinary terminal commands, not automatic repairs from Help.",
        ),
        HelpBlock.Code("pkg update\npkg install python"),
        HelpBlock.Heading("Storage links and settings"),
        HelpBlock.Bullets(
            listOf(
                "The prefix and HOME paths are shown by Copy diagnostics below so you can compare them with your shell.",
                "If shared storage is denied, grant storage access in Android settings and recreate the shared storage links at the path shown below from a session.",
                "Settings search finds Keyboard, Appearance, Backup and Advanced screens; use Open Settings to return to the hub.",
                "Raise the log level in Advanced while reproducing a problem, then lower it again.",
            ),
        ),
        HelpBlock.Code("~/storage"),
        HelpBlock.Action(
            label = "Copy diagnostics",
            summary = "Copies the fixed local app, device, path and tool summary to the clipboard.",
            action = HelpAction.CopyDiagnostics,
        ),
        HelpBlock.Action(
            label = "Open Settings",
            summary = "Opens the main Settings hub.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS),
        ),
        HelpBlock.Action(
            label = "Open advanced settings",
            summary = "Opens logging, notifications and advanced app controls.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.ADVANCED),
        ),
        HelpBlock.Note(
            "Help only copies diagnostics to the clipboard; it does not upload reports, run " +
                "repairs or start commands automatically.",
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
