package com.termux.app.data.help

import com.termux.app.domain.help.ManPageEntry
import com.termux.app.domain.help.ManPageFileName
import com.termux.app.domain.help.ManPageKey
import com.termux.app.domain.help.ManPagePathPolicy
import java.io.File
import java.io.IOException

/** Scans installed manual pages under `share/man/man1` through `man8` in a prefix root. */
class HelpManPageScanner(prefixDir: File) {

    private val manRoot = File(prefixDir, "share/man")

    fun scan(): List<ManPageEntry> {
        val rootPath = canonicalPathOrNull(manRoot) ?: return emptyList()
        val seenKeys = HashSet<ManPageKey>()
        val seenCanonicalPaths = HashSet<String>()
        val entries = ArrayList<ManPageEntry>()

        for (section in 1..8) {
            val sectionDir = File(manRoot, "man$section")
            if (!sectionDir.isDirectory) continue
            val sectionPath = canonicalPathOrNull(sectionDir) ?: continue
            if (!ManPagePathPolicy.isInside(rootPath, sectionPath)) continue
            val files = sectionDir.listFiles() ?: continue
            for (file in files.sortedBy { it.name }) {
                if (file.isDirectory) continue
                val key = ManPageFileName.parse(file.name) ?: continue
                if (!seenKeys.add(key)) continue
                val canonicalPath = canonicalPathOrNull(file) ?: continue
                if (!ManPagePathPolicy.isInside(rootPath, canonicalPath)) continue
                if (!File(canonicalPath).isFile) continue
                if (!seenCanonicalPaths.add(canonicalPath)) continue
                entries.add(ManPageEntry(key = key, path = canonicalPath))
            }
        }

        return entries.sortedWith(
            compareBy<ManPageEntry> { it.key.section }
                .thenBy { it.key.name.lowercase() }
                .thenBy { it.key.name },
        )
    }

    private fun canonicalPathOrNull(file: File): String? = try {
        file.canonicalPath
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
