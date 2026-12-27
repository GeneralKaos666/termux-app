package com.termux.app.data.help

import com.termux.app.domain.help.HelpCompanion
import com.termux.shared.termux.TermuxConstants

/** Static metadata for one companion app; installed state is queried by the Activity. */
data class HelpCompanionApp(
    val id: HelpCompanion,
    val label: String,
    val packageName: String,
)

/** Package identities shared by the companion guide and local install checks. */
object HelpCompanions {

    val apps: List<HelpCompanionApp> = listOf(
        HelpCompanionApp(HelpCompanion.API, "Termux:API", TermuxConstants.TERMUX_API_PACKAGE_NAME),
        HelpCompanionApp(
            HelpCompanion.X11,
            "Termux:X11",
            TermuxConstants.TERMUX_PACKAGE_NAME + ".x11",
        ),
        HelpCompanionApp(HelpCompanion.WIDGET, "Termux:Widget", TermuxConstants.TERMUX_WIDGET_PACKAGE_NAME),
        HelpCompanionApp(HelpCompanion.BOOT, "Termux:Boot", TermuxConstants.TERMUX_BOOT_PACKAGE_NAME),
        HelpCompanionApp(HelpCompanion.STYLING, "Termux:Styling", TermuxConstants.TERMUX_STYLING_PACKAGE_NAME),
        HelpCompanionApp(HelpCompanion.FLOAT, "Termux:Float", TermuxConstants.TERMUX_FLOAT_PACKAGE_NAME),
        HelpCompanionApp(HelpCompanion.TASKER, "Termux:Tasker", TermuxConstants.TERMUX_TASKER_PACKAGE_NAME),
    )
}
