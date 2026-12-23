package com.termux.app.ui.backup

import android.content.res.Resources
import com.termux.R
import com.termux.app.domain.backup.BackupStage

/** [BackupStrings] backed by the app's string resources. */
class AndroidBackupStrings(private val resources: Resources) : BackupStrings {

    override fun transferRunning(): String = resources.getString(R.string.backup_transfer_running)

    override fun created(name: String?, size: String?, packages: Int?): String =
        if (name == null || size == null || packages == null) resources.getString(R.string.backup_created)
        else resources.getQuantityString(R.plurals.backup_created_detail, packages, name, size, packages)

    override fun restored(name: String?): String =
        if (name == null) resources.getString(R.string.backup_restored)
        else resources.getString(R.string.backup_restored_detail, name)

    override fun restoredPartial(name: String?, packagesFailed: Int, archivesFailed: Int): String =
        if (name == null) resources.getString(R.string.backup_restored_partial_generic)
        else resources.getString(R.string.backup_restored_partial, name, packagesFailed, archivesFailed)

    override fun deleted(name: String?): String =
        if (name == null) resources.getString(R.string.backup_deleted)
        else resources.getString(R.string.backup_deleted_detail, name)

    override fun commandFailed(): String = resources.getString(R.string.backup_command_failed)

    override fun done(): String = resources.getString(R.string.backup_done)

    override fun readFailed(): String = resources.getString(R.string.backup_read_failed)

    override fun unsupportedProtocol(version: Int): String =
        resources.getString(R.string.backup_unsupported_protocol, version)

    override fun phase(stage: BackupStage): String = resources.getString(
        when (stage) {
            BackupStage.PACKAGES -> R.string.backup_phase_packages
            BackupStage.ARCHIVE -> R.string.backup_phase_archive
            BackupStage.MANIFEST -> R.string.backup_phase_manifest
            BackupStage.UPLOAD -> R.string.backup_phase_upload
            BackupStage.METADATA -> R.string.backup_phase_metadata
            BackupStage.DOWNLOAD -> R.string.backup_phase_download
            BackupStage.VERIFY -> R.string.backup_phase_verify
            BackupStage.EXTRACT_HOME -> R.string.backup_phase_extract_home
            BackupStage.EXTRACT_ETC -> R.string.backup_phase_extract_etc
            BackupStage.CLEANUP -> R.string.backup_phase_cleanup
        },
    )
}
