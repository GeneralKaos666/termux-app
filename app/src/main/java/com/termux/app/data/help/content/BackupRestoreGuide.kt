package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val backupRestoreGuide = HelpTopic(
    id = HelpTopicId.BACKUP_RESTORE,
    title = "Backup and restore",
    summary = "Create, restore, export and import backups with the bundled termux-sync tool.",
    keywords = listOf(
        "termux-sync",
        "backup",
        "restore",
        "autorun",
        "local backup",
        "GitHub",
        "Google Drive",
        "dependencies",
        "export",
        "import",
        "share",
        "max_backups",
    ),
    blocks = listOf(
        HelpBlock.Heading("Backup & restore screen"),
        HelpBlock.Paragraph(
            "Open Settings → Data → Backup & restore to create, list, restore, delete, share, export " +
                "and import backups. It uses the externally maintained, unmodified djunekz/termux-sync " +
                "v1.4.0 CLI, packaged with the app and provisioned as the termux-sync command.",
        ),
        HelpBlock.Bullets(
            listOf(
                "The screen checks for Python 3 and the rich package and offers Install dependencies " +
                    "when either is missing.",
                "Create, list, restore and delete work with termux-sync's local, GitHub and Google " +
                    "Drive configurations.",
                "SAF export/import and share operate on local-backend backup directories and validate " +
                    "termux-sync's manifest.json checksums.",
                "Backups made by the old termux-backup tool are not migrated by this screen.",
            ),
        ),
        HelpBlock.Heading("Configure termux-sync"),
        HelpBlock.Paragraph(
            "Configure remote connection details, schedule, exclusions, compression and max_backups " +
                "in the terminal with the setup command shown below. The setup is stored in the " +
                "config file shown below.",
        ),
        HelpBlock.Code("termux-sync setup\n~/.config/termux-sync/config.json"),
        HelpBlock.Heading("Restoring safely"),
        HelpBlock.Paragraph(
            "A restore first shows the emitted plan and requires a RESTORE confirmation. It then " +
                "lists files that run automatically and requires a separate AUTORUN confirmation " +
                "before extracting. A restart is requested afterwards.",
        ),
        HelpBlock.Note(
            "Restores overwrite the backed-up home and config paths and reinstall packages from the " +
                "plan. There is no automatic pre-restore snapshot or undo, so check the plan carefully.",
        ),
        HelpBlock.Paragraph(
            "Each backup auto-prunes older backups to max_backups (default 5). Creating a new backup " +
                "can therefore remove the oldest one.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.GETTING_STARTED,
                HelpTopicId.ADVANCED_NOTIFICATIONS,
            ),
        ),
        HelpBlock.ExternalLink("termux-sync on GitHub", "https://github.com/djunekz/termux-sync"),
    ),
)
