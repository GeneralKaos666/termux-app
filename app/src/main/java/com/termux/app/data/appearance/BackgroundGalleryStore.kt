package com.termux.app.data.appearance

import java.io.File

/**
 * Recent background pictures. Files live beside the active background; a small `list.txt` records
 * their order so the gallery survives process death without touching the shared-preference stack.
 * Reads prune entries whose file disappeared.
 */
class BackgroundGalleryStore(
    private val directory: File,
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxBytes: Long = MAX_BYTES,
) {

    private val listFile = File(directory, LIST_FILE_NAME)

    /** Recent pictures, newest first; missing files are removed from the list. */
    fun list(): List<File> {
        val paths = readPaths()
        val entries = paths.map(::File).filter { it.isFile }
        if (entries.size != paths.size) writePaths(entries)
        return entries
    }

    /** Copies [source] into the gallery, evicting the oldest entry when full. */
    fun add(source: File): File? {
        if (!source.isFile || source.length() > maxBytes) return null
        if (!directory.exists() && !directory.mkdirs()) return null
        val target = File(directory, "background-${System.nanoTime()}-${source.name}")
        return try {
            source.copyTo(target, overwrite = false)
            val entries = (listOf(target) + list()).distinctBy { it.absolutePath }
            // Only evict after the list write succeeded; otherwise list.txt would still point at
            // files that were just deleted.
            if (writePaths(entries.take(maxEntries))) {
                entries.drop(maxEntries).forEach { it.delete() }
            }
            target
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    /** Deletes [file] and drops it from the list. */
    fun remove(file: File): Boolean {
        val remaining = list().filterNot { it.absolutePath == file.absolutePath }
        writePaths(remaining)
        return file.delete()
    }

    private fun readPaths(): List<String> {
        if (!listFile.isFile) return emptyList()
        return runCatching { listFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    }

    private fun writePaths(entries: List<File>): Boolean {
        directory.mkdirs()
        return runCatching {
            listFile.writeText(entries.joinToString("\n") { it.absolutePath })
            true
        }.getOrDefault(false)
    }

    companion object {
        const val MAX_ENTRIES = 8

        /** Must match [BackgroundImageStore.MAX_BYTES], or an applied pick vanishes from recents. */
        const val MAX_BYTES = 32L * 1024 * 1024

        private const val LIST_FILE_NAME = "list.txt"
    }
}
