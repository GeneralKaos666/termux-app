package com.termux.app.data.help.content

import com.termux.app.data.help.HelpDefaults
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val gettingStartedGuide = HelpTopic(
    id = HelpTopicId.GETTING_STARTED,
    title = "Getting started",
    summary = "Install the bootstrap once, run packages with pkg, and find your way around the terminal.",
    keywords = listOf(
        "bootstrap",
        "first launch",
        "pkg install",
        "pkg update",
        "packages",
        "settings search",
        "offline",
    ),
    blocks = listOf(
        HelpBlock.Heading("First launch"),
        HelpBlock.Paragraph(
            "A fresh install needs its bootstrap packages before pkg and shell tools can run. " +
                "The first-run flow downloads the bootstrap, then unpacks it; this is a one-time " +
                "download of about 180 MB and needs a network connection. It stays on the first-run " +
                "walkthrough until the bootstrap is installed.",
        ),
        HelpBlock.Note(
            "This help library works offline. The Termux wiki link below opens in your device " +
                "browser only when you choose it.",
        ),
        HelpBlock.Heading("Install and update packages"),
        HelpBlock.Paragraph(
            "Run pkg install to add a package and pkg update to upgrade the installed package lists. " +
                "Package names are passed as arguments, not typed into a shell string from Help.",
        ),
        HelpBlock.Code("pkg update\npkg install python\npkg install git"),
        HelpBlock.Heading("Find a setting quickly"),
        HelpBlock.Paragraph(
            "Main Settings has a search field pinned at the top. It searches every row and leaf " +
                "setting across Settings, with a result count and a no-match hint; choosing a result " +
                "opens its screen, tab or section.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Settings → Input → Keyboard controls when the on-screen keyboard appears.",
                "Settings → Appearance opens the staged Appearance editor.",
                "Settings → Data → Backup & restore manages local backups.",
                "Settings → Help opens this offline library and the installed manual pages.",
            ),
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.KEYBOARD,
                HelpTopicId.TERMINAL_CONTROLS,
                HelpTopicId.APPEARANCE,
            ),
        ),
        HelpBlock.ExternalLink("Termux wiki", HelpDefaults.wikiUrl),
    ),
)
