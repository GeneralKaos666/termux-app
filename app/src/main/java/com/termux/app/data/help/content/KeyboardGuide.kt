package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val keyboardGuide = HelpTopic(
    id = HelpTopicId.KEYBOARD,
    title = "Keyboard and extra keys",
    summary = "Control the on-screen keyboard and customize the extra-keys bar with layouts, pages and presets.",
    keywords = listOf(
        "on-screen keyboard",
        "extra keys",
        "extra-keys",
        "second page",
        "swipe",
        "popups",
        "presets",
        "controls editor",
    ),
    blocks = listOf(
        HelpBlock.Heading("On-screen keyboard"),
        HelpBlock.Paragraph(
            "Settings → Input → Keyboard chooses when the on-screen keyboard appears in terminal " +
                "sessions: show it, keep it hidden, or show it only when no physical keyboard is " +
                "connected.",
        ),
        HelpBlock.Heading("Extra-keys bar"),
        HelpBlock.Paragraph(
            "The extra-keys bar sits below the terminal with one or two key grids plus a text-send " +
                "field. Swipe left and right to move between the first grid, an optional second " +
                "grid with its own layout, and the text-send field. A back arrow in the field " +
                "returns to the first grid.",
        ),
        HelpBlock.Heading("Key grids and controls"),
        HelpBlock.Bullets(
            listOf(
                "Both grids share ExtraKeysView: custom layouts, modifier keys, swipe-up popups " +
                    "and long-press repeat work unchanged.",
                "A draggable chevron on the bar collapses the keys and becomes the restore handle " +
                    "while collapsed.",
                "Edit both pages row by row in Settings → Appearance → Controls, including keys, " +
                    "labels, popups and macros.",
            ),
        ),
        HelpBlock.Heading("Saved layout precedence"),
        HelpBlock.Paragraph(
            "A saved app layout overrides extra-keys and extra-keys-page2 in the properties file " +
                "shown below. Those keys override presets and defaults.",
        ),
        HelpBlock.Code("~/.termux/termux.properties"),
        HelpBlock.Note(
            "The Controls editor also offers presets and live previews, so you can try a layout " +
                "before keeping it.",
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.APPEARANCE,
                HelpTopicId.TERMINAL_CONTROLS,
                HelpTopicId.SESSIONS_AND_FLOAT,
            ),
        ),
    ),
)
