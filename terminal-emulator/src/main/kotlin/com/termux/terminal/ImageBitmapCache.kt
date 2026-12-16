package com.termux.terminal

/**
 * True when an image's extent can be decoded safely: positive dimensions, an integer pixel count,
 * within [maxBytes] (one ARGB bitmap), and backed by enough RGBA bytes.
 */
internal fun canDecodeImage(
    widthPx: Int,
    heightPx: Int,
    byteCount: Long,
    maxBytes: Long = TerminalImageLimits.maxBytes,
): Boolean {
    if (widthPx <= 0 || heightPx <= 0) return false
    val pixels = widthPx.toLong() * heightPx
    if (pixels > Int.MAX_VALUE) return false
    val bytes = pixels * 4
    if (bytes > maxBytes) return false
    return bytes <= byteCount
}

/**
 * Access-ordered bitmap cache with an entry cap and a byte budget. Entries carry their image id and
 * version so a new version drops all older frames while frames of the current version coexist.
 * The default budget matches the inline-image allowance so one maximum-size frame can be cached.
 */
internal class ImageBitmapCache<K, V>(
    private val maxEntries: Int = 8,
    private val maxBytes: Long = TerminalImageLimits.maxBytes,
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
