package com.termux.app.domain.backup

import org.json.JSONException
import org.json.JSONObject

/** One archive entry in a termux-sync `manifest.json`. */
data class SafArchiveEntry(val name: String, val sha256: String, val size: Long)

/** The essentials of an imported/exported termux-sync manifest. */
data class SafManifest(val name: String, val createdAt: String?, val archives: List<SafArchiveEntry>)

/** A manifest/directory that is not a usable backup. */
class InvalidBackupException(message: String) : Exception(message)

/**
 * Parses termux-sync's `manifest.json`. Foreign directories are untrusted: shapes, archive names,
 * checksums and sizes are validated before any file is copied.
 */
object SafBackupManifest {

    private val SHA256 = Regex("^[0-9a-f]{64}$")

    fun parse(text: String): SafManifest {
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw InvalidBackupException("manifest is not valid JSON")
        }
        val files = json.optJSONObject("files")
            ?: throw InvalidBackupException("manifest has no files object")
        val packages = json.optJSONArray("packages")
            ?: throw InvalidBackupException("manifest has no packages list")
        for (index in 0 until packages.length()) {
            if (packages.opt(index) !is String) {
                throw InvalidBackupException("manifest packages must be strings")
            }
        }
        if (files.length() == 0) throw InvalidBackupException("manifest has no archives")

        val archives = mutableListOf<SafArchiveEntry>()
        val names = mutableSetOf<String>()
        val keys = files.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val info = files.optJSONObject(key)
                ?: throw InvalidBackupException("manifest entry $key is not an object")
            val archive = info.optString("archive")
            if (!isSafeName(archive)) throw InvalidBackupException("illegal archive name: $archive")
            if (!names.add(archive)) throw InvalidBackupException("duplicate archive name: $archive")
            val checksum = info.optString("checksum")
            if (!SHA256.matches(checksum)) throw InvalidBackupException("invalid checksum for $archive")
            val rawSize = info.opt("size")
            val size = (rawSize as? Number)?.toLong()
            if (rawSize is Boolean || size == null || size < 0) {
                throw InvalidBackupException("invalid size for $archive")
            }
            archives += SafArchiveEntry(archive, checksum, size)
        }
        val name = if (json.has("name") && !json.isNull("name")) json.optString("name") else ""
        val date = if (json.has("date") && !json.isNull("date")) json.optString("date").takeIf { it.isNotEmpty() } else null
        return SafManifest(name, date, archives)
    }

    private fun isSafeName(name: String): Boolean =
        name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name
}
