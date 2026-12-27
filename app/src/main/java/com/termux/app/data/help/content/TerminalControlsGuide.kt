package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val terminalControlsGuide = HelpTopic(
    id = HelpTopicId.TERMINAL_CONTROLS,
    title = "Terminal controls",
    summary = "Select text, copy and paste, open the context menu, search output and manage terminal sessions.",
    keywords = listOf(
        "copy",
        "paste",
        "context menu",
        "selection",
        "select URL",
        "share transcript",
        "find in terminal",
        "reset",
        "kill process",
        "hyperlinks",
    ),
    blocks = listOf(
        HelpBlock.Heading("Select, copy and paste"),
        HelpBlock.Paragraph(
            "Touch and hold terminal text to select it. The selection toolbar offers Copy and Paste; " +
                "Paste is available when the clipboard has text. You can also drag the selection " +
                "handles to extend a selection before copying or sharing it.",
        ),
        HelpBlock.Heading("Context menu"),
        HelpBlock.Paragraph(
            "Touch and hold the terminal to open the context menu. It includes Select URL, Share " +
                "transcript, Share selected text when text is selected, Reset, Kill process, Style, " +
                "Keep screen on, Help, Settings and Report issue. Actions that do not apply to the " +
                "current session are disabled.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Copy puts selected text on the clipboard; Paste sends clipboard text to the session.",
                "Select URL scans the visible terminal for links so you can choose one.",
                "Reset clears the terminal screen state; Kill process ends the running session process.",
                "Style opens Appearance, and Keep screen on stops the display from sleeping.",
                "Help opens this offline Help home, and Settings opens the app settings.",
            ),
        ),
        HelpBlock.Heading("Find and links"),
        HelpBlock.Paragraph(
            "Find in terminal is available from the command palette. It supports case, regular " +
                "expression and whole-word toggles, highlights matches, and moves between previous " +
                "and next matches. Escape closes the find bar. Tap-to-open OSC 8 hyperlinks in " +
                "terminal output when present.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.GETTING_STARTED,
                HelpTopicId.SESSIONS_AND_FLOAT,
                HelpTopicId.APPEARANCE,
            ),
        ),
    ),
)
