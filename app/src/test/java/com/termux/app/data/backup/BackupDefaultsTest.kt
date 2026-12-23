package com.termux.app.data.backup

import com.termux.shared.termux.TermuxConstants
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupDefaultsTest {

    @Test
    fun `paths follow the termux-sync layout under the Termux prefix and home`() {
        val home = File(TermuxConstants.TERMUX_HOME_DIR_PATH)
        assertEquals(home, BackupDefaults.homeDir)
        assertEquals(File(home, ".config/termux-sync"), BackupDefaults.configDir)
        assertEquals(File(home, "termux-backups"), BackupDefaults.rootDir)
        assertEquals(File(BackupDefaults.configDir, "config.json"), BackupDefaults.configFile)
        assertEquals(File(BackupDefaults.configDir, "events.jsonl"), BackupDefaults.eventsFile)
        assertEquals(File(BackupDefaults.configDir, "run.lock"), BackupDefaults.lockFile)
        assertEquals(File(BackupDefaults.configDir, "transfer.json"), BackupDefaults.transferStateFile)
        assertEquals(File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "python3"), BackupDefaults.pythonPath)
        assertEquals(File(TermuxConstants.TERMUX_LIB_PREFIX_DIR_PATH, "termux-sync"), BackupDefaults.scriptInstallDir)
        assertEquals(File(BackupDefaults.scriptInstallDir, "termux-sync"), BackupDefaults.dispatcherPath)
        assertEquals(File(BackupDefaults.scriptInstallDir, "termux-sync.py"), BackupDefaults.scriptPath)
        assertEquals(File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "termux-sync"), BackupDefaults.scriptBinLink)
    }
}
