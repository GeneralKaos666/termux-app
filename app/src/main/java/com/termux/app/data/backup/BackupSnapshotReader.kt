package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupKind
import com.termux.app.domain.backup.BackupList
import com.termux.app.domain.backup.BackupStatus
import java.io.File

/**
 * Reads the backup root and its entries directly from disk.
 *
 * The screen used to ask the CLI for `status` and `list`, which meant a hidden terminal session had
 * to start before the screen could show anything; when that session failed the screen reported
 * "unknown" with no explanation even though the backups were on disk. Both commands are pure file
 * reads, so they run here instead and can never fail for a session reason.
 *
 * The rules mirror the script (`lib/storage.sh`, `lib/report.sh`) so the app and the CLI agree on
 * what a backup is.
 *
 * @param root the backup root directory.
 * @param configFile the CLI's config file, whose `root`, `compression` and `keep` keys are honoured.
 * @param freeSpace free bytes on the volume holding a path; production passes a `StatFs` read.
 */
open class BackupSnapshotReader(
    private val root: File,
    private val configFile: File,
    private val freeSpace: (File) -> Long,
) {

    /** The same shape `termux-backup status --json` reports. */
    open fun status(): BackupStatus {
        val config = config()
        val root = rootFrom(config)
        val writable = root.isDirectory && root.canWrite()
        val parent = root.parentFile
        val storageAccess = writable || (parent != null && parent.canWrite())
        val probe = if (root.isDirectory) root else parent ?: root

        return BackupStatus(
            root = root.path,
            writable = writable,
            storageAccess = storageAccess,
            backups = entries(root).size,
            compression = config["compression"]?.takeIf { it.isNotEmpty() } ?: DEFAULT_COMPRESSION,
            keep = config["keep"]?.toIntOrNull() ?: DEFAULT_KEEP,
            freeSpaceBytes = runCatching { freeSpace(probe) }.getOrDefault(0L),
        )
    }

    /** The same shape `termux-backup list --json` reports. */
    open fun list(): BackupList {
        val root = rootFrom(config())
        return BackupList(root.path, entries(root))
    }

    /** The `root` config key wins over [root]; a missing or blank value keeps the default. */
    private fun rootFrom(config: Map<String, String>): File {
        val configured = config["root"]?.trim()?.trimEnd('/')
        return if (configured.isNullOrEmpty()) root else File(configured)
    }

    /** `key=value` lines, last value wins, matching the script's `config_get`. */
    private fun config(): Map<String, String> {
        if (!configFile.isFile) return emptyMap()
        val values = LinkedHashMap<String, String>()
        configFile.forEachLine { line ->
            val separator = line.indexOf('=')
            if (separator <= 0) return@forEachLine
            val key = line.substring(0, separator)
            if (!key.all { it.isLetterOrDigit() || it == '_' }) return@forEachLine
            values[key] = line.substring(separator + 1)
        }
        return values
    }

    /**
     * The backups under [root], newest name last as the directory listing returns them.
     *
     * A directory counts only when it carries `SHA256SUMS` and a backup name prefix, which is what
     * the script's `backup_list` requires; anything else in the root is ignored.
     */
    private fun entries(root: File): List<BackupEntry> {
        val directories = root.listFiles { file -> file.isDirectory } ?: return emptyList()
        return directories
            .filter { it.name.startsWith(BACKUP_PREFIX) || it.name.startsWith(SAFETY_PREFIX) }
            .filter { File(it, SUMS_FILE).isFile }
            .sortedBy { it.name }
            .map { directory ->
                BackupEntry(
                    name = directory.name,
                    kind = if (directory.name.startsWith(SAFETY_PREFIX)) BackupKind.SAFETY else BackupKind.BACKUP,
                    createdAt = createdAt(directory.name),
                    sizeBytes = sizeOf(directory),
                    packages = packagesOf(directory),
                )
            }
    }

    /** The sum of the entry's archives, the same number `backup_size_bytes` prints. */
    private fun sizeOf(directory: File): Long =
        directory.listFiles { file -> file.isFile && ARCHIVE.matches(file.name) }
            ?.sumOf { it.length() } ?: 0L

    /** `wc -l` of `packages.txt`, or zero when the backup has none. */
    private fun packagesOf(directory: File): Int {
        val file = File(directory, PACKAGES_FILE)
        if (!file.isFile) return 0
        return runCatching { file.useLines { lines -> lines.count() } }.getOrDefault(0)
    }

    /** `YYYY-MM-DDTHH:MM:SSZ` from the name stamp, or `unknown` for a hand-made directory. */
    private fun createdAt(name: String): String {
        val match = NAME_STAMP.find(name) ?: return "unknown"
        val (year, month, day, hour, minute, second) = match.destructured
        return "${year}-${month}-${day}T${hour}:${minute}:${second}Z"
    }

    private companion object {
        const val BACKUP_PREFIX = "termux_backup_"
        const val SAFETY_PREFIX = "safety_pre_restore_"
        const val SUMS_FILE = "SHA256SUMS"
        const val PACKAGES_FILE = "packages.txt"
        const val DEFAULT_COMPRESSION = "gz"
        const val DEFAULT_KEEP = 5

        /** `*.tar.*`, the archives `backup_size_bytes` sums. */
        val ARCHIVE = Regex(""".*\.tar\..+""")

        /** The timestamp a backup name carries, in the same shape the script parses. */
        val NAME_STAMP = Regex("""^(?:termux_backup|safety_pre_restore)_(\d{4})(\d{2})(\d{2})_(\d{2})(\d{2})(\d{2})""")
    }
}
