package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val snippetsPaletteGuide = HelpTopic(
    id = HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE,
    title = "Snippets and command palette",
    summary = "Save reusable commands as snippets and run common actions from the command palette.",
    keywords = listOf(
        "snippet",
        "snippets",
        "command palette",
        "Ctrl+Shift+K",
        "trigger",
        "paste",
        "find",
        "jump session",
        "session bar",
    ),
    blocks = listOf(
        HelpBlock.Heading("Snippets"),
        HelpBlock.Paragraph(
            "Snippets are saved in Settings → Input → Snippets. Add a snippet with a label and a " +
                "command, then tap Apply to keep it. Snippets appear in the command palette and can " +
                "also be bound to session-bar controls configured in Appearance → Controls.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Each snippet has a label and a command so you can recognize it in the palette.",
                "Add, edit or delete snippets from Settings → Input → Snippets; unsaved edits prompt " +
                    "before they are discarded.",
                "Selecting a snippet inserts its command for the active version of the action you " +
                    "chose; a missing snippet reports that it was not found.",
                "Configure session-bar buttons for inserting snippets, sending text or running " +
                    "commands from Appearance → Controls.",
            ),
        ),
        HelpBlock.Heading("Command palette"),
        HelpBlock.Paragraph(
            "The command palette searches actions and sessions in one place. Open it from the " +
                "session bar, its overflow menu, or with Ctrl+Shift+K when enabled. Choose the " +
                "trigger in Appearance → Layout.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Start a new session or a new floating session.",
                "Open Appearance or Settings.",
                "Toggle extra keys, paste the clipboard, or find in the terminal.",
                "Jump to an existing session or run a saved snippet.",
            ),
        ),
        HelpBlock.Note(
            "The palette lists actions locally and runs only the item you choose.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.SESSIONS_AND_FLOAT,
                HelpTopicId.KEYBOARD,
                HelpTopicId.APPEARANCE,
            ),
        ),
    ),
)
