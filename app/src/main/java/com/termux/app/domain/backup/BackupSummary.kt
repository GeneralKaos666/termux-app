package com.termux.app.domain.backup

/** One backup listed by termux-sync. */
data class BackupEntry(
    val name: String,
    val createdAt: String,
    val sizeBytes: Long,
    val packages: Int,
    val label: String = "",
    val version: String = "",
    val compression: String = "",
)

/** The backup list and the root it came from. */
data class BackupList(val root: String, val entries: List<BackupEntry>)

/**
 * Status of the configured backend. Local-only fields are null for remote storage.
 */
data class BackupStatus(
    val backend: String,
    val target: String,
    val writable: Boolean?,
    val storageAccess: Boolean?,
    val backups: Int,
    val compression: String,
    val keep: Int,
    val freeSpaceBytes: Long?,
)
