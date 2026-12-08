package com.termux.app.api.file

import java.io.File
import java.io.IOException

/**
 * Returns [raw] only when it names one file directly inside a directory. The name arrives from the
 * sharing app, so separators, `.`, `..` and control characters are refused rather than sanitised:
 * a silently rewritten name is worse than an error dialog.
 */
internal fun safeReceivedFileName(raw: String?): String? {
    val name = raw?.trim() ?: return null
    if (name.isEmpty() || name == "." || name == "..") return null
    if (name.any { it == '/' || it == '\\' || it.code < 0x20 || it.code == 0x7f }) return null
    return name
}

/** True when [candidate] is a direct child of [directory] after canonicalisation. */
internal fun isDirectChildOf(directory: File, candidate: File): Boolean =
    try {
        candidate.canonicalFile.parentFile == directory.canonicalFile
    } catch (e: IOException) {
        false
    }

/**
 * Returns [name] inside [directory], suffixed `-1`, `-2`, … before the extension while a file of
 * that name already exists, so a received share never overwrites an earlier one.
 */
internal fun uniqueReceivedFile(directory: File, name: String): File {
    val candidate = File(directory, name)
    if (!candidate.exists()) return candidate

    val dot = name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val extension = if (dot > 0) name.substring(dot) else ""
    var index = 1
    while (true) {
        val unique = File(directory, "$base-$index$extension")
        if (!unique.exists()) return unique
        index++
    }
}
