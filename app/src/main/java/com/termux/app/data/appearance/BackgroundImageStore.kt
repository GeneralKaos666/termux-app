package com.termux.app.data.appearance

import java.io.File
import java.io.InputStream

/**
 * Owns the copied terminal background picture. A copy goes through a temp file, so a failed or
 * oversized read leaves the previous picture in place; the old XML screen wrote straight over it.
 */
class BackgroundImageStore(
    private val directory: File,
    private val fileName: String = DEFAULT_FILE_NAME,
    private val maxBytes: Long = MAX_BYTES,
) {

    /** Copies [input] into the background file, returning its path or `null` when the copy failed. */
    fun copyFrom(input: InputStream?, isValid: (File) -> Boolean = { true }): String? =
        stageFrom(input, isValid)?.let(::install)

    /**
     * Copies [input] into a unique temporary file without touching the active picture. Call
     * [install] only after every other commit step can succeed, or [discard] on abort.
     */
    fun stageFrom(input: InputStream?, isValid: (File) -> Boolean = { true }): File? {
        if (input == null) return null
        if (!directory.exists() && !directory.mkdirs()) return null
        // A unique temp per copy: two picks must not unlink or rename each other's partial file.
        val temporary = runCatching {
            File.createTempFile("$fileName.", ".tmp", directory)
        }.getOrNull() ?: return null
        val written = try {
            temporary.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        temporary.delete()
                        return null
                    }
                    output.write(buffer, 0, read)
                }
            }
            true
        } catch (t: Throwable) {
            false
        }
        return if (written && runCatching { isValid(temporary) }.getOrDefault(false)) {
            temporary
        } else {
            temporary.delete()
            null
        }
    }

    /** Moves a staged copy into the active picture path, returning its absolute path. */
    fun install(staged: File): String? {
        val target = File(directory, fileName)
        val temporary = if (staged.isFile && staged.parentFile == directory) {
            staged
        } else {
            null
        }
        if (temporary == null) {
            staged.delete()
            return null
        }
        if (!directory.exists() && !directory.mkdirs()) {
            temporary.delete()
            return null
        }
        return if (temporary.renameTo(target)) {
            target.absolutePath
        } else {
            temporary.delete()
            null
        }
    }

    /** The absolute path the next installed copy will occupy. */
    fun targetPath(): String = File(directory, fileName).absolutePath

    /** Deletes a staged copy that will not be installed. */
    fun discard(staged: File?) {
        staged?.delete()
    }

    /** Deletes the stored picture, returning whether a file was removed. */
    fun remove(path: String?): Boolean {
        if (path == null) return false
        // Only a direct child of the store directory may be deleted; never an arbitrary path.
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return false
        val parent = runCatching { directory.canonicalFile }.getOrNull() ?: return false
        if (file.parentFile != parent) return false
        return file.delete()
    }

    companion object {
        const val DEFAULT_FILE_NAME = "terminal_background.jpg"

        /** 32 MiB is far above a phone screenshot and keeps a hostile provider from filling storage. */
        const val MAX_BYTES = 32L * 1024 * 1024
    }
}
