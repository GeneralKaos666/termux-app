package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val appearanceGuide = HelpTopic(
    id = HelpTopicId.APPEARANCE,
    title = "Appearance",
    summary = "Customize terminal colours, app theme, layout, status cards and controls in one staged editor.",
    keywords = listOf(
        "appearance",
        "theme",
        "font",
        "colour scheme",
        "color scheme",
        "wallpaper",
        "cursor",
        "layout",
        "status indicator",
        "controls editor",
        "apply",
        "discard",
        "Termux:Styling",
    ),
    blocks = listOf(
        HelpBlock.Heading("Staged editing"),
        HelpBlock.Paragraph(
            "Settings → Appearance opens one staged editor across five tabs with a shared Apply and " +
                "Discard bar, collapsible sections and a live terminal preview. Changes stay staged " +
                "until you tap Apply; Discard drops the pending changes. Appearance replaces the " +
                "separate Termux:Styling app.",
        ),
        HelpBlock.Heading("The five tabs"),
        HelpBlock.Bullets(
            listOf(
                "Terminal: choose from fifteen bundled colour schemes, import or export schemes, and " +
                    "use schemes from ~/.termux/colors. Edit background, foreground, cursor colours and " +
                    "the 256-colour palette; set font, size, weight and ligatures; choose cursor style " +
                    "and blink; pick a solid colour, system wallpaper or image background with fit, " +
                    "tint, dim, blur and opacity; and adjust terminal margins and link handling.",
                "App theme: choose the theme source (follow terminal, bundled or system dynamic), " +
                    "light/dark/system brightness, an app colour scheme, accent colour and interface " +
                    "transparency up to 100%.",
                "Layout: set session-bar placement and density; extra-key height, keycap style, page " +
                    "count and chevron switch; the command-palette trigger; floating-bubble size; and " +
                    "corner style, radius, outline colour and transparency.",
                "Status indicator: customize the temporary card that replaces session-change toasts, " +
                    "with per-event triggers for tab switch, new session, closed session, exited " +
                    "session, title change and bell, plus template tokens, icon and event glyphs, " +
                    "placement, size, colours, shadow and animation.",
                "Controls: edit both extra-key pages row by row and add session-bar buttons for " +
                    "collapsing the bar, new sessions, the floating terminal, the command palette, " +
                    "sending text, running commands or inserting snippets.",
            ),
        ),
        HelpBlock.Heading("Backgrounds and cursor defaults"),
        HelpBlock.Paragraph(
            "Wallpaper backgrounds follow the system wallpaper or use an image of your own. Only a " +
                "static image is read, so a live wallpaper does not work. Both cursor settings can be " +
                "left at Default to follow termux.properties.",
        ),
        HelpBlock.Code("~/.termux/colors\n~/.termux/termux.properties"),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.KEYBOARD,
                HelpTopicId.TERMINAL_CONTROLS,
                HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE,
            ),
        ),
    ),
)
