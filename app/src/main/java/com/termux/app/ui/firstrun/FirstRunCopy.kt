package com.termux.app.ui.firstrun

import com.termux.R

/**
 * Boot-log lines shown by the first-run terminal panel, as string resources.
 *
 * The lines are fixed per stage: there is no percentage to fake, and a stable line per stage reads
 * as a boot log instead of a progress guess.
 */
fun logLineResources(stage: BootstrapStage?): List<Int> = when (stage) {
    null -> emptyList()
    BootstrapStage.DOWNLOADING -> listOf(R.string.first_run_log_fetching)
    BootstrapStage.EXTRACTING -> listOf(
        R.string.first_run_log_fetching,
        R.string.first_run_log_unpacking,
    )
    BootstrapStage.FINISHING -> listOf(
        R.string.first_run_log_fetching,
        R.string.first_run_log_unpacking,
        R.string.first_run_log_ready,
    )
}

/** Commands offered after the install finishes; tapping one starts a session and runs it. */
fun tipCommands(): List<String> = listOf(
    "pkg upgrade",
    "pkg install neofetch",
    "ls",
)
