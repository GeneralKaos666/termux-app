package com.termux.app.ui.backup

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPOutputStream

/**
 * Packs one backup directory into a single `.tar.gz` file.
 *
 * The directory on disk stays the source of truth: the archive is written beside it (in the app
 * cache) so a backup can be sent through a share sheet, which cannot carry a directory tree.
 * The tar is written here rather than by a shell tool so the export does not need a terminal
 * session and works while the screen is open.
 */
object BackupArchive {

    /**
     * The archive name for [entryName]. The backup name already carries the timestamp, so the
     * archive name only adds the format.
     */
    fun archiveName(entryName: String): String = "$entryName.tar.gz"

    /**
     * Write [entryDir] to [target] as a gzip-compressed tar.
     *
     * Entries are stored under their path relative to [entryDir]'s parent, so the archive unpacks
     * into the same `<name>/…` layout the backup root uses.
     */
    @Synchronized
    fun write(entryDir: File, target: File) {
        val root = entryDir.parentFile ?: entryDir
        GZIPOutputStream(FileOutputStream(target).buffered()).use { gzip ->
            entryDir.walkTopDown().sortedBy { it.path }.forEach { file ->
                val relative = file.relativeTo(root).invariantSeparatorsPath
                if (file.isDirectory) {
                    if (relative.isNotEmpty() && relative != ".") writeHeader(gzip, "$relative/", 0)
                } else {
                    writeHeader(gzip, relative, file.length())
                    FileInputStream(file).use { input -> input.copyTo(gzip) }
                    padToBlock(gzip, file.length())
                }
            }
            // Two zero blocks mark the end of a tar archive.
            repeat(2) { gzip.write(ByteArray(BLOCK_SIZE)) }
        }
    }

    private fun writeHeader(out: java.io.OutputStream, name: String, size: Long) {
        val header = ByteArray(BLOCK_SIZE)
        putName(header, name)        // 0755 for a directory, 0644 for a regular file.
        putOctal(header, 100, 8, if (name.endsWith("/")) 493 else 420)
        putOctal(header, 108, 8, 0)
        putOctal(header, 116, 8, 0)
        putSize(header, 124, size)
        putOctal(header, 136, 12, 0)
        header.fill(' '.code.toByte(), 148, 156)
        header[156] = '0'.code.toByte()
        "ustar\u0000".forEachIndexed { index, char -> header[257 + index] = char.code.toByte() }
        header[263] = '0'.code.toByte()
        header[264] = '0'.code.toByte()
        var checksum = 0L
        header.forEach { checksum += (it.toInt() and 0xFF) }
        putOctal(header, 148, 8, checksum)
        out.write(header)
    }

    /**
     * Writes the member path. The ustar `name` field holds 100 bytes and the `prefix` field 155
     * more; a backup name of up to 120 characters plus a member path overflows the first on its
     * own, so long paths are split at a `/` boundary instead of failing the export.
     */
    private fun putName(header: ByteArray, name: String) {
        val bytes = name.toByteArray(Charsets.UTF_8)
        require(bytes.size <= NAME_FIELD_LENGTH + 1 + PREFIX_FIELD_LENGTH) { "tar name too long: $name" }
        if (bytes.size <= NAME_FIELD_LENGTH) {
            bytes.copyInto(header, 0)
            return
        }

        // Keep the longest directory prefix that fits both fields; the last component stays in name.
        var split = -1
        for (index in bytes.indices) {
            if (bytes[index] != SLASH) continue
            val prefixLength = index
            val nameLength = bytes.size - index - 1
            if (prefixLength <= PREFIX_FIELD_LENGTH && nameLength <= NAME_FIELD_LENGTH) split = index
        }
        require(split > 0) { "tar name has no valid prefix split: $name" }
        bytes.copyInto(header, 0, split + 1, bytes.size)
        bytes.copyInto(header, PREFIX_OFFSET, 0, split)
    }

    private fun putOctal(header: ByteArray, offset: Int, length: Int, value: Long) {
        val text = value.toString(8).padStart(length - 1, '0')
        text.forEachIndexed { index, char -> header[offset + index] = char.code.toByte() }
        header[offset + length - 1] = 0
    }

    /**
     * Tar stores sizes as 11 octal digits. Larger values use the GNU base-256 form: the top bit
     * of the first byte marks it, and the remaining bytes hold the big-endian value. Writing
     * octal for 8 GiB+ would silently overwrite the terminator and corrupt the member size.
     */
    private fun putSize(header: ByteArray, offset: Int, value: Long) {
        val fieldLength = 12
        val maxOctal = (1L shl 33) - 1 // 11 octal digits
        if (value in 0..maxOctal) {
            putOctal(header, offset, fieldLength, value)
            return
        }
        for (index in 0 until fieldLength) {
            header[offset + index] = ((value ushr (8 * (fieldLength - 1 - index))) and 0xFF).toByte()
        }
        header[offset] = (header[offset].toInt() or 0x80).toByte()
    }

    private fun padToBlock(out: java.io.OutputStream, size: Long) {
        val remainder = (size % BLOCK_SIZE).toInt()
        if (remainder != 0) out.write(ByteArray(BLOCK_SIZE - remainder))
    }

    /** The cache directory the shared archives live in; it is the only exported provider path. */
    fun cacheDir(context: Context): File =
        File(context.cacheDir, "backup-archives").apply {
            mkdirs()
            // Archives are transient share artifacts; drop copies old enough that no share sheet
            // can still be reading them.
            listFiles()?.forEach { file ->
                if (System.currentTimeMillis() - file.lastModified() > CACHE_TTL_MS) file.delete()
            }
        }

    /** A chooser intent that shares [target] and grants the reader access to just that URI. */
    fun shareIntent(context: Context, target: File): Intent {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", target,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/gzip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(com.termux.R.string.backup_share_action))
    }

    private const val BLOCK_SIZE = 512
    private const val NAME_FIELD_LENGTH = 100
    private const val PREFIX_OFFSET = 345
    private const val PREFIX_FIELD_LENGTH = 155
    private const val SLASH = '/'.code.toByte()
    private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
}
