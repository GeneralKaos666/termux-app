package com.termux.app.data.backup

import com.termux.shared.termux.TermuxConstants
import java.io.File

/**
 * Fixed locations shared by the backup runner, the provisioner and the transfer coordinator.
 * Everything hangs off [TermuxConstants] so a forked package name keeps working.
 */
object BackupDefaults {

    /** Termux home directory; `~` in termux-sync's `local_path` resolves here. */
    val homeDir: File = File(TermuxConstants.TERMUX_HOME_DIR_PATH)

    /** Directory holding app events, the run lock and transfer state. */
    val configDir: File = File(homeDir, ".config/termux-sync")

    /** termux-sync's default local backup root. */
    val rootDir: File = File(homeDir, "termux-backups")

    /** termux-sync's config file, shared with the CLI. */
    val configFile: File = File(configDir, "config.json")

    /** JSONL file termux-sync stdout is redirected into while a command runs. */
    val eventsFile: File = File(configDir, "events.jsonl")

    /** Lock that allows only one command or dependency install at a time. */
    val lockFile: File = File(configDir, "run.lock")

    /** State of an in-flight SAF export or import. */
    val transferStateFile: File = File(configDir, "transfer.json")

    /** Python interpreter installed by the `python` Termux package. */
    val pythonPath: File = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "python3")

    /** Where the provisioned termux-sync tree lives. */
    val scriptInstallDir: File = File(TermuxConstants.TERMUX_LIB_PREFIX_DIR_PATH, "termux-sync")

    /** The app-owned bash dispatcher installed beside the Python source. */
    val dispatcherPath: File = File(scriptInstallDir, "termux-sync")

    /** Upstream Python entry point. */
    val scriptPath: File = File(scriptInstallDir, "termux-sync.py")

    /** The `termux-sync` command as it is found on `$PATH`. */
    val scriptBinLink: File = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "termux-sync")

    /** How often the UI re-reads the events file while a run is in flight. */
    const val pollIntervalMs: Long = 500L
}
