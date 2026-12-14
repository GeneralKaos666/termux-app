package com.termux.app.ui.backup

import android.content.res.Resources
import com.termux.R
import com.termux.app.domain.backup.BackupPhase

/** [BackupStrings] backed by the app's string resources. */
class AndroidBackupStrings(private val resources: Resources) : BackupStrings {

    override fun transferRunning(): String = resources.getString(R.string.backup_transfer_running)

    override fun created(name: String?, size: String?, packages: Int?): String =
        if (name == null || size == null || packages == null) resources.getString(R.string.backup_created)
        else resources.getQuantityString(R.plurals.backup_created_detail, packages, name, size, packages)

    override fun restored(name: String?, safety: String?): String = when {
        name == null -> resources.getString(R.string.backup_restored)
        safety != null -> resources.getString(R.string.backup_restored_safety, name, safety)
        else -> resources.getString(R.string.backup_restored_detail, name)
    }

    override fun restoredSafety(safety: String): String =
        resources.getString(R.string.backup_restored_attached, safety)

    override fun deleted(name: String?): String =
        if (name == null) resources.getString(R.string.backup_deleted)
        else resources.getString(R.string.backup_deleted_detail, name)

    override fun pruned(removed: Int?, kept: Int?): String =
        if (removed == null || kept == null) resources.getString(R.string.backup_pruned)
        else resources.getString(R.string.backup_pruned_detail, removed, kept)

    override fun verified(name: String?, valid: Boolean?): String = when {
        name == null || valid == null -> resources.getString(R.string.backup_verified)
        valid -> resources.getString(R.string.backup_verified_detail, name)
        else -> resources.getString(R.string.backup_verification_failed, name)
    }

    override fun commandFailed(): String = resources.getString(R.string.backup_command_failed)

    override fun done(): String = resources.getString(R.string.backup_done)

    override fun readFailed(): String = resources.getString(R.string.backup_read_failed)

    override fun phase(phase: BackupPhase): String = resources.getString(
        when (phase) {
            BackupPhase.VERIFYING -> R.string.backup_phase_verifying
            BackupPhase.SCANNING -> R.string.backup_phase_scanning
            BackupPhase.SAFETY -> R.string.backup_phase_safety
            BackupPhase.COLLECT_PACKAGES -> R.string.backup_phase_collect_packages
            BackupPhase.ARCHIVING_HOME -> R.string.backup_phase_archiving_home
            BackupPhase.ARCHIVING_ETC -> R.string.backup_phase_archiving_etc
            BackupPhase.CHECKSUMS -> R.string.backup_phase_checksums
            BackupPhase.PRUNE -> R.string.backup_phase_prune
            BackupPhase.EXTRACTING_ETC -> R.string.backup_phase_extracting_etc
            BackupPhase.EXTRACTING_HOME -> R.string.backup_phase_extracting_home
            BackupPhase.PACKAGES -> R.string.backup_phase_packages
        },
    )
}
