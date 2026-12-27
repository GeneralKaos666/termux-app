package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val companionAppsGuide = HelpTopic(
    id = HelpTopicId.COMPANION_APPS,
    title = "Companion apps",
    summary = "Understand the Termux companion apps and see which ones are installed on this device.",
    keywords = listOf(
        "Termux:API",
        "Termux:X11",
        "Termux:Widget",
        "Termux:Boot",
        "Termux:Styling",
        "Termux:Float",
        "Termux:Tasker",
        "plugins",
        "installed",
    ),
    blocks = listOf(
        HelpBlock.Heading("Installed status"),
        HelpBlock.Paragraph(
            "This guide checks the companion package names locally on this device. The installed " +
                "status shown with the rows on this page comes from the device's package information, " +
                "with no network query.",
        ),
        HelpBlock.Heading("Companion apps"),
        HelpBlock.Bullets(
            listOf(
                "Termux:API adds Android features exposed through termux-* commands.",
                "Termux:X11 provides an X11 display for graphical apps and window managers.",
                "Termux:Widget adds home-screen shortcuts for running scripts and commands.",
                "Termux:Boot runs scripts when the device starts.",
                "Termux:Styling is the older styling companion; the built-in Appearance screen replaces it.",
                "Termux:Float is the floating terminal, now folded into this app; no separate APK is needed.",
                "Termux:Tasker integrates with Tasker to run Termux scripts and commands.",
            ),
        ),
        HelpBlock.Heading("Compatibility"),
        HelpBlock.Paragraph(
            "Companion apps use the standard com.termux package identity and shared user ID, so " +
                "they must be signed with the same key as this app. Install companion apps from the " +
                "same source as this app; plugins from another source will refuse to work alongside it.",
        ),
        HelpBlock.Note(
            "Termux:Styling is listed for compatibility and installed-state visibility, but normal " +
                "colour, font and layout changes live in Settings → Appearance.",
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
