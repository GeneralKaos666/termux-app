package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val troubleshootingBackupGuide = HelpTopic(
    id = HelpTopicId.TROUBLESHOOTING_BACKUP,
    title = "Troubleshooting backup and restore",
    summary = "Check Python and rich dependencies, termux-sync status and restore gates.",
    keywords = listOf(
        "backup",
        "restore",
        "termux-sync",
        "python",
        "rich",
        "saf",
        "autorun",
        "diagnostics",
    ),
    blocks = listOf(
        HelpBlock.Heading("Dependencies and status"),
        HelpBlock.Paragraph(
            "Backup & restore uses the bundled termux-sync command through a hidden session. " +
                "Create, Delete and Restore require Python and rich; the screen shows a missing " +
                "dependency card and disables those actions until its Install dependencies button " +
                "completes. A disabled button or missing backup list usually means Python, rich or " +
                "the termux-sync script is missing.",
        ),
        HelpBlock.Heading("Restore gates and remote limits"),
        HelpBlock.Bullets(
            listOf(
                "A restore plan appears before files change; Cancel sends CANCEL and leaves files untouched.",
                "If a backup contains auto-running files, the AUTORUN dialog appears before extraction; Confirm is required to continue.",
                "Local backups support create, delete, restore, SAF export/import and Share; remote list uses the network backend and does not offer local SAF export, import or share.",
                "A corrupt termux-sync config file is reported as a status error; restoring valid defaults requires fixing or removing the file shown below outside Help.",
            ),
        ),
        HelpBlock.Code("~/.config/termux-sync/config.json"),
        HelpBlock.Action(
            label = "Copy diagnostics",
            summary = "Copies the fixed local app, device, path and tool summary to the clipboard.",
            action = HelpAction.CopyDiagnostics,
        ),
        HelpBlock.Action(
            label = "Open Backup & restore",
            summary = "Opens the Backup & restore screen.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.BACKUP_RESTORE),
        ),
        HelpBlock.Note(
            "Copy diagnostics does not include backup contents, tokens or command output.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.BACKUP_RESTORE,
                HelpTopicId.GETTING_STARTED,
            ),
        ),
    ),
)
