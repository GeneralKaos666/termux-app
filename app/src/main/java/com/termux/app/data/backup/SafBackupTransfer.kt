package com.termux.app.data.backup

import android.os.StatFs
import com.termux.app.domain.backup.InvalidBackupException
import com.termux.app.domain.backup.SafBackupManifest
import com.termux.app.domain.backup.SafBackupName
import com.termux.app.domain.backup.SafArchiveEntry
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import org.json.JSONObject

/** Progress of one file being copied, in bytes; [indeterminate] when the provider reports no size. */
data class CopyProgress(
    val fileName: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val indeterminate: Boolean,
)

/** Outcome of an export or an import. */
sealed interface TransferResult {

    /** Copied successfully; [name] is the backup directory name. */
    data class Success(val name: String) : TransferResult

    /** The user cancelled; partial output was removed. */
    data object Cancelled : TransferResult

    /** The transfer failed; partial output was removed. */
    data class Failed(val message: String) : TransferResult
}

private fun existingAncestor(file: File): File {
    var probe = file.absoluteFile
    while (!probe.exists() && probe.parentFile != null) probe = probe.parentFile!!
    return probe
}

private fun availableBytesAt(file: File): Long {
    val probe = existingAncestor(file)
    return runCatching { StatFs(probe.path).availableBytes }.getOrElse { probe.freeSpace }
}

/**
 * Copies a termux-sync backup directory to and from a SAF tree.
 *
 * `manifest.json` is authoritative: its archive names, sizes and SHA-256 checksums decide what is
 * copied and verified. Destinations that already exist are never overwritten, and any failure
 * deletes what this class created. Imported directories are renamed into safe plain names and the
 * staged manifest is rewritten when a collision suffix changes the directory name.
 */
class SafBackupTransfer(
    private val progress: (CopyProgress) -> Unit,
    private val cancellation: () -> Boolean,
    private val freeSpace: (File) -> Long = ::availableBytesAt,
) : BackupTransfer {

    /** Copies [sourceDir]'s manifest, optional packages.txt and archives into [tree]. */
    override fun export(sourceDir: File, tree: SafDocumentTree): TransferResult {
        val manifestText = runCatching { File(sourceDir, MANIFEST_FILE).readText() }.getOrNull()
            ?: return TransferResult.Failed("${sourceDir.path}: $MANIFEST_FILE is missing")
        val manifest = try {
            SafBackupManifest.parse(manifestText)
        } catch (e: InvalidBackupException) {
            return TransferResult.Failed("${sourceDir.path}: $MANIFEST_FILE is invalid: ${e.message}")
        }
        val localFiles = sourceDir.listFiles()?.filter { it.isFile }.orEmpty().associateBy { it.name }
        for (entry in manifest.archives) {
            if (entry.name !in localFiles) return TransferResult.Failed("missing file: ${entry.name}")
        }

        val name = SafBackupName.sanitize(sourceDir.name)
        if (tree.children(null).any { it.name == name }) {
            return TransferResult.Failed("$name already exists in ${tree.displayName()}")
        }
        val directory = try {
            tree.createDirectory(name)
        } catch (e: Exception) {
            return TransferResult.Failed("could not create $name: ${e.message}")
        }

        val archiveNames = manifest.archives.map { it.name }.toSet()
        val metadata = localFiles.values
            .filter { it.name in METADATA_FILES && it.name !in archiveNames }
            .sortedBy { it.name }
            .map { null to it }
        val copies = manifest.archives.map { it to localFiles.getValue(it.name) } + metadata
        try {
            for ((entry, file) in copies) {
                if (cancellation()) return abort(tree, directory)
                val document = tree.createFile(directory, file.name)
                if (document.name != file.name) {
                    return abort(tree, directory, "provider renamed ${file.name} to ${document.name}")
                }
                val digest = file.inputStream().use { input ->
                    tree.openOutput(document).use { output ->
                        copy(input, output, file.name, document.size)
                    }
                } ?: return abort(tree, directory)
                if (entry != null && digest != entry.sha256) {
                    return abort(tree, directory, "checksum mismatch: ${file.name}")
                }
            }
        } catch (e: Exception) {
            return abort(tree, directory, "export failed: ${e.message}")
        }
        val assigned = tree.children(null).firstOrNull { it.id == directory.id }?.name ?: directory.name
        return TransferResult.Success(assigned)
    }

    /** Copies the termux-sync backup directory in [tree] into [destinationRoot]. */
    override fun importInto(
        tree: SafDocumentTree,
        destinationRoot: File,
        takenNames: Set<String>,
    ): TransferResult {
        val rootChildren = tree.children(null)
        for (child in rootChildren) {
            if (!isSafeName(child.name)) return TransferResult.Failed("illegal file name: ${child.name}")
        }
        val byName = rootChildren.associateBy { it.name }
        val manifestDocument = byName[MANIFEST_FILE]
            ?: return TransferResult.Failed("$MANIFEST_FILE is missing in ${tree.displayName()}")
        val manifestText = try {
            readText(tree, manifestDocument)
        } catch (e: InvalidBackupException) {
            return TransferResult.Failed(e.message ?: "invalid manifest")
        }
        val manifest = try {
            SafBackupManifest.parse(manifestText)
        } catch (e: InvalidBackupException) {
            return TransferResult.Failed(e.message ?: "invalid manifest")
        }
        for (entry in manifest.archives) {
            if (entry.name !in byName) return TransferResult.Failed("missing file: ${entry.name}")
        }

        val needed = manifest.archives.sumOf { it.size }
        val required = needed + needed / 20 + FREE_SPACE_MARGIN
        val available = freeSpace(existingAncestor(destinationRoot))
        if (available in 0 until required) {
            return TransferResult.Failed(
                "not enough free space in ${destinationRoot.path}: $available bytes, $required needed",
            )
        }

        val taken = takenNames + rootChildren.map { it.name } + destinationRoot.list().orEmpty().toSet()
        val finalName = SafBackupName.collision(
            SafBackupName.destination(manifest.name, manifest.createdAt, Instant.now()),
            taken,
        )
        val stagedManifest = if (finalName != manifest.name) {
            val rewritten = runCatching { JSONObject(manifestText).put("name", finalName).toString() }
                .getOrElse { return TransferResult.Failed("could not rewrite manifest: ${it.message}") }
            try {
                SafBackupManifest.parse(rewritten)
            } catch (e: InvalidBackupException) {
                return TransferResult.Failed(e.message ?: "invalid rewritten manifest")
            }
            rewritten.toByteArray(Charsets.UTF_8)
        } else {
            manifestText.toByteArray(Charsets.UTF_8)
        }

        val staging = File(destinationRoot, "$TEMP_PREFIX${UUID.randomUUID()}")
        if (!staging.mkdirs()) return TransferResult.Failed("could not create ${staging.path}")

        try {
            for (entry in manifest.archives) {
                if (cancellation()) return abortDirectory(staging)
                val document = byName.getValue(entry.name)
                val digest = tree.openInput(document).use { input ->
                    File(staging, entry.name).outputStream().use { output ->
                        copy(input, output, entry.name, document.size)
                    }
                } ?: return abortDirectory(staging)
                if (digest != entry.sha256) {
                    return abortDirectory(staging, "checksum mismatch: ${entry.name}")
                }
            }
            val packages = byName[PACKAGES_FILE]
            if (packages != null) {
                if (cancellation()) return abortDirectory(staging)
                tree.openInput(packages).use { input ->
                    File(staging, PACKAGES_FILE).outputStream().use { output ->
                        copy(input, output, PACKAGES_FILE, packages.size)
                    }
                } ?: return abortDirectory(staging)
            }
            File(staging, MANIFEST_FILE).writeBytes(stagedManifest)
        } catch (e: Exception) {
            return abortDirectory(staging, "import failed: ${e.message}")
        }

        val destination = File(destinationRoot, finalName)
        if (destination.exists()) return abortDirectory(staging, "${destination.path} already exists")
        if (!staging.renameTo(destination)) {
            return abortDirectory(staging, "could not move the import into ${destination.path}")
        }
        return TransferResult.Success(finalName)
    }

    private fun readText(tree: SafDocumentTree, document: SafDocumentTree.Document): String {
        return tree.openInput(document).use { input ->
            val buffer = ByteArray(8 * 1024)
            val output = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_TEXT_BYTES) {
                    throw InvalidBackupException("${document.name} is too large")
                }
                output.write(buffer, 0, read)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    private fun copy(input: InputStream, output: OutputStream, name: String, size: Long?): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var done = 0L
        val total = size ?: 0L
        val indeterminate = size == null
        progress(CopyProgress(name, done, total, indeterminate))
        while (true) {
            if (cancellation()) return null
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            done += read
            progress(CopyProgress(name, done, total, indeterminate))
        }
        output.flush()
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun abort(
        tree: SafDocumentTree,
        directory: SafDocumentTree.Document,
        message: String? = null,
    ): TransferResult {
        runCatching { tree.delete(directory) }
        return if (message == null) TransferResult.Cancelled else TransferResult.Failed(message)
    }

    private fun abortDirectory(staging: File, message: String? = null): TransferResult {
        staging.deleteRecursively()
        return if (message == null) TransferResult.Cancelled else TransferResult.Failed(message)
    }

    private fun isSafeName(name: String): Boolean =
        SafBackupName.isSafePlainName(name)

    private companion object {
        const val MANIFEST_FILE = "manifest.json"
        const val PACKAGES_FILE = "packages.txt"
        val METADATA_FILES = setOf(MANIFEST_FILE, PACKAGES_FILE)
        const val TEMP_PREFIX = ".tmp-import-"
        const val BUFFER_SIZE = 8 * 1024
        const val FREE_SPACE_MARGIN = 16L * 1024 * 1024
        const val MAX_TEXT_BYTES = 1 * 1024 * 1024
    }
}
