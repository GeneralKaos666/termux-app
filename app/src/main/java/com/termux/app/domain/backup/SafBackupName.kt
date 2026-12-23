package com.termux.app.domain.backup

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Backup names used by SAF export/import. termux-sync lists local directories whose `manifest.json`
 * carries a plain safe name, so imported names must stay plain and collision renames must be
 * written back into the staged manifest.
 */
object SafBackupName {

    private const val BACKUP_PREFIX = "termux_backup_"
    private const val FALLBACK = "backup"
    private const val MAX_LENGTH = 120

    private val STAMP: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC)

    private val UNSAFE = Regex("[^A-Za-z0-9._-]")
    private val REPEATED_DASH = Regex("-{2,}")
    private val EDGE = Regex("^[.-]+|[.-]+$")

    /** Reduces [displayName] to `[A-Za-z0-9._-]`, collapsing separators and trimming edges. */
    fun sanitize(displayName: String): String {
        val replaced = displayName.replace(UNSAFE, "-").replace(REPEATED_DASH, "-")
        val trimmed = replaced.replace(EDGE, "")
        val bounded = trimmed.take(MAX_LENGTH).replace(EDGE, "")
        return bounded.ifEmpty { FALLBACK }
    }

    /** True when [name] is a plain single path component safe for the CLI and manifest. */
    fun isSafePlainName(name: String?): Boolean =
        !name.isNullOrEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name

    /**
     * Returns a directory name safe for a backup: the manifest name when it is already safe,
     * otherwise a `termux_backup_` stamp synthesized from [manifestDate] or [now].
     */
    fun destination(manifestName: String?, manifestDate: String?, now: Instant): String {
        if (isSafePlainName(manifestName) && manifestName!!.length <= MAX_LENGTH) return manifestName
        val stamp = manifestDate?.let { parse(it) } ?: now
        return BACKUP_PREFIX + STAMP.format(stamp)
    }

    /** Returns [base], or the first free `base-N` starting at 2. */
    fun collision(base: String, taken: Set<String>): String {
        if (base !in taken) return base
        var suffix = 2
        while ("$base-$suffix" in taken) suffix++
        return "$base-$suffix"
    }

    private fun parse(value: String): Instant? = try {
        Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }
}
