package com.termux.app.ui.backup

import com.termux.app.domain.backup.BackupStage

/** User-visible text of the backup screen, so the view model owns no literals. */
interface BackupStrings {
    fun transferRunning(): String
    fun created(name: String?, size: String?, packages: Int?): String
    fun restored(name: String?): String
    fun restoredPartial(name: String?, packagesFailed: Int, archivesFailed: Int): String
    fun deleted(name: String?): String
    fun commandFailed(): String
    fun done(): String
    fun readFailed(): String
    fun unsupportedProtocol(version: Int): String
    fun phase(stage: BackupStage): String
}
