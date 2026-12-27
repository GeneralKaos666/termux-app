package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val sessionsAndFloatGuide = HelpTopic(
    id = HelpTopicId.SESSIONS_AND_FLOAT,
    title = "Sessions and floating terminal",
    summary = "Switch, reorder and rename sessions from the session bar, or open a floating terminal window.",
    keywords = listOf(
        "session bar",
        "tabs",
        "reorder",
        "rename",
        "floating terminal",
        "bubble",
        "Termux:Float",
    ),
    blocks = listOf(
        HelpBlock.Heading("Session bar"),
        HelpBlock.Paragraph(
            "The session bar runs across the top of the terminal by default and is one 48dp touch " +
                "target tall. Tap a tab to switch sessions. Touch and hold a tab and drag to reorder it. " +
                "Use the tab menu (⋮) to rename, close or move the session left or right.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Tap a tab to make that session active.",
                "Touch and hold a tab, then drag to change its position.",
                "Open the tab menu to rename, close or move the session.",
                "A chevron collapses the bar to a small restore handle; drag the handle over the " +
                    "terminal or tap it to bring the bar back.",
            ),
        ),
        HelpBlock.Heading("Floating terminal"),
        HelpBlock.Paragraph(
            "Floating terminal (Termux:Float folded into this app, with no separate APK needed) starts " +
                "as a draggable bubble. Expand the bubble into a movable, resizable window over " +
                "TerminalView that runs its own session.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Choose New floating session in the command palette.",
                "Use a session-bar button configured in Appearance → Controls.",
                "Open Settings → System → Floating terminal.",
                "Tap the Float action in the foreground notification.",
            ),
        ),
        HelpBlock.Note(
            "The floating bubble size can be adjusted in Appearance → Layout.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.KEYBOARD,
                HelpTopicId.TERMINAL_CONTROLS,
                HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE,
                HelpTopicId.APPEARANCE,
            ),
        ),
    ),
)
