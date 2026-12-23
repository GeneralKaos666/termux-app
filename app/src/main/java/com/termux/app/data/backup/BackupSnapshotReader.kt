package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupList
import com.termux.app.domain.backup.BackupStatus
import java.io.File
import org.json.JSONException
import org.json.JSONObject

/** The subset of termux-sync's `config.json` the app reads. */
data class BackupSyncConfig(
    val storage: String,
    val localPath: File,
    val gdriveFolderId: String,
    val githubRepo: String,
    val githubBranch: String,
    val compression: String,
    val maxBackups: Int,
)

/**
 * Reads termux-sync's configuration, local manifests and derived status directly from disk.
 *
 * Remote backends have no local root to scan; their entries are fetched with `list --json-events`.
 */
open class BackupSnapshotReader(
    private val defaultRoot: File,
    private val configFile: File,
    private val homeDir: File,
    private val freeSpace: (File) -> Long,
) {

    /** Parses `config.json`, falling back to upstream defaults for missing/invalid fields. */
    open fun config(): BackupSyncConfig {
        val json = readConfig()
        val storage = json.optString("storage").takeIf { it.isNotEmpty() } ?: DEFAULT_STORAGE
        val localPath = resolveLocalPath(json.optString("local_path").takeIf { it.isNotBlank() })
        val compression = json.optString("compression").takeIf { it.isNotEmpty() } ?: DEFAULT_COMPRESSION
        val maxBackups = (json.opt("max_backups") as? Number)?.toInt()?.takeIf { it >= 0 } ?: DEFAULT_MAX_BACKUPS
        return BackupSyncConfig(
            storage = storage,
            localPath = localPath,
            gdriveFolderId = json.optString("gdrive_folder_id"),
            githubRepo = json.optString("github_repo"),
            githubBranch = json.optString("github_branch").takeIf { it.isNotEmpty() } ?: DEFAULT_BRANCH,
            compression = compression,
            maxBackups = maxBackups,
        )
    }

    /** Local backup list, or null when the configured backend is remote. */
    open fun list(): BackupList? {
        val config = config()
        if (config.storage != LOCAL) return null
        return BackupList(config.localPath.path, entries(config.localPath))
    }

    /** Status for the configured backend; local-only fields are null for remote backends. */
    open fun status(backups: Int): BackupStatus {
        val config = config()
        if (config.storage != LOCAL) {
            val target = when (config.storage) {
                "github" -> if (config.githubRepo.isEmpty()) "GitHub" else "${config.githubRepo} (${config.githubBranch})"
                "gdrive" -> config.gdriveFolderId.ifEmpty { "(root)" }
                else -> config.storage
            }
            return BackupStatus(
                backend = config.storage,
                target = target,
                writable = null,
                storageAccess = null,
                backups = backups,
                compression = config.compression,
                keep = config.maxBackups,
                freeSpaceBytes = null,
            )
        }
        val root = config.localPath
        val writable = root.isDirectory && root.canWrite()
        val parent = root.parentFile
        val storageAccess = writable || (parent != null && parent.canWrite())
        val probe = if (root.isDirectory) root else parent ?: root
        return BackupStatus(
            backend = LOCAL,
            target = root.path,
            writable = writable,
            storageAccess = storageAccess,
            backups = backups,
            compression = config.compression,
            keep = config.maxBackups,
            freeSpaceBytes = runCatching { freeSpace(probe) }.getOrDefault(0L),
        )
    }

    private fun readConfig(): JSONObject {
        if (!configFile.isFile) return JSONObject()
        return runCatching { JSONObject(configFile.readText()) }.getOrElse { JSONObject() }
    }

    private fun resolveLocalPath(raw: String?): File {
        if (raw == null) return defaultRoot
        return when {
            raw == "~" -> homeDir
            raw.startsWith("~/") -> File(homeDir, raw.removePrefix("~/"))
            File(raw).isAbsolute -> File(raw)
            else -> File(homeDir, raw)
        }
    }

    private fun entries(root: File): List<BackupEntry> {
        val directories = root.listFiles { file -> file.isDirectory } ?: return emptyList()
        return directories
            .sortedByDescending { it.name }
            .mapNotNull { directory -> entryOf(directory) }
    }

    private fun entryOf(directory: File): BackupEntry? {
        val manifest = runCatching {
            JSONObject(File(directory, MANIFEST_FILE).readText())
        }.getOrNull() ?: return null
        val files = manifest.optJSONObject("files") ?: return null
        val packages = manifest.optJSONArray("packages") ?: return null
        val name = manifest.optString("name")
        if (!SafBackupNameCheck.isSafePlainName(name) || name != directory.name) return null

        var size = 0L
        val keys = files.keys()
        while (keys.hasNext()) {
            val info = files.optJSONObject(keys.next()) ?: continue
            val raw = info.opt("size")
            if (raw is Boolean) continue
            val value = (raw as? Number)?.toLong() ?: continue
            if (value > 0) size += value
        }
        return BackupEntry(
            name = name,
            createdAt = manifest.optString("date").takeIf { it.isNotEmpty() } ?: "unknown",
            sizeBytes = size,
            packages = packages.length(),
            label = manifest.optString("label"),
            version = manifest.optString("version"),
            compression = manifest.optString("compression"),
        )
    }

    private companion object {
        const val LOCAL = "local"
        const val DEFAULT_STORAGE = "local"
        const val DEFAULT_COMPRESSION = "gz"
        const val DEFAULT_BRANCH = "main"
        const val DEFAULT_MAX_BACKUPS = 5
        const val MANIFEST_FILE = "manifest.json"
    }
}

private object SafBackupNameCheck {
    fun isSafePlainName(name: String): Boolean =
        name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name
}
