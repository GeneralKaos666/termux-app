package com.termux.app.data.help.content

import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId

internal val troubleshootingInputDisplayGuide = HelpTopic(
    id = HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
    title = "Troubleshooting keyboard and display",
    summary = "Fix keyboard, extra-key, appearance layout and command-palette problems.",
    keywords = listOf(
        "keyboard",
        "extra keys",
        "extra-keys",
        "appearance",
        "theme",
        "font",
        "layout",
        "status indicator",
        "snippets",
        "command palette",
    ),
    blocks = listOf(
        HelpBlock.Heading("Keyboard and extra keys"),
        HelpBlock.Paragraph(
            "If the soft keyboard does not appear, check the two keyboard switches in Keyboard " +
                "settings. Extra keys, their preset pages and the swipe-up popup are configured " +
                "from Appearance → Bar & keys and Extra keys; stage any edit and tap Apply to " +
                "save it, or Discard to revert it.",
        ),
        HelpBlock.Bullets(
            listOf(
                "Keyboard settings control the on-screen keyboard and the only-without-hardware option.",
                "Appearance interface settings control theme, night mode and chrome colors.",
                "Appearance terminal settings control terminal colors, font, cursor and background.",
                "Appearance layout settings control margins, corner style and spacing.",
                "Status indicator settings control its visibility, text template and triggers.",
            ),
        ),
        HelpBlock.Heading("Snippets and command palette"),
        HelpBlock.Paragraph(
            "Snippets and the command palette are opened from the terminal controls. If no palette " +
                "entries appear, check that snippets were saved with Apply and that the palette " +
                "trigger is enabled in Appearance → Layout.",
        ),
        HelpBlock.Action(
            label = "Copy diagnostics",
            summary = "Copies the fixed local app, device, path and tool summary to the clipboard.",
            action = HelpAction.CopyDiagnostics,
        ),
        HelpBlock.Action(
            label = "Open keyboard settings",
            summary = "Opens soft-keyboard and hardware-keyboard options.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD),
        ),
        HelpBlock.Action(
            label = "Open Appearance",
            summary = "Opens the staged Appearance editor.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE),
        ),
        HelpBlock.Action(
            label = "Open interface settings",
            summary = "Opens Appearance on the interface and theme tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_INTERFACE),
        ),
        HelpBlock.Action(
            label = "Open terminal settings",
            summary = "Opens Appearance on the terminal colors and font tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_TERMINAL),
        ),
        HelpBlock.Action(
            label = "Open layout settings",
            summary = "Opens Appearance on the layout and margins tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_LAYOUT),
        ),
        HelpBlock.Action(
            label = "Open status indicator settings",
            summary = "Opens Appearance on the status indicator tab.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR),
        ),
        HelpBlock.Action(
            label = "Open snippets settings",
            summary = "Opens the saved snippets editor.",
            action = HelpAction.OpenSettings(HelpSettingsTarget.SNIPPETS),
        ),
        HelpBlock.RelatedTopics(
            listOf(
                HelpTopicId.KEYBOARD,
                HelpTopicId.APPEARANCE,
                HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE,
            ),
        ),
    ),
)
