package com.termux.terminal

/** Decoded-image budget; the engine caps source data at 32 MB, this caps one ARGB bitmap. */
internal const val MAX_DECODED_IMAGE_BYTES = 32L * 1024 * 1024

/**
 * True when an image's extent can be decoded safely: positive dimensions, an integer pixel count,
 * within the decoded-byte budget, and backed by enough RGBA bytes.
 */
internal fun canDecodeImage(widthPx: Int, heightPx: Int, byteCount: Long): Boolean {
    if (widthPx <= 0 || heightPx <= 0) return false
    val pixels = widthPx.toLong() * heightPx
    if (pixels > Int.MAX_VALUE) return false
    val bytes = pixels * 4
    if (bytes > MAX_DECODED_IMAGE_BYTES) return false
    return bytes <= byteCount
}

/**
 * Access-ordered bitmap cache with an entry cap and a byte budget. Entries carry their image id and
 * version so a new version drops all older frames while frames of the current version coexist.
 */
internal class ImageBitmapCache<K, V>(
    private val maxEntries: Int = 8,
    private val maxBytes: Long = 64L * 1024 * 1024,
) {
    private class Entry<V>(val imageId: Int, val version: Long, val bytes: Long, val value: V)

    private val entries = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private var totalBytes = 0L

    val size: Int get() = entries.size

    fun get(key: K): V? = entries[key]?.value

    fun put(imageId: Int, version: Long, key: K, bytes: Long, value: V) {
        entries.remove(key)?.let { totalBytes -= it.bytes }

        val stale = entries.entries.iterator()
        while (stale.hasNext()) {
            val entry = stale.next()
            if (entry.value.imageId == imageId && entry.value.version != version) {
                totalBytes -= entry.value.bytes
                stale.remove()
            }
        }

        entries[key] = Entry(imageId, version, bytes, value)
        totalBytes += bytes
        while (entries.isNotEmpty() && (entries.size > maxEntries || totalBytes > maxBytes)) {
            val eldest = entries.entries.iterator()
            val entry = eldest.next()
            totalBytes -= entry.value.bytes
            eldest.remove()
        }
    }
}
