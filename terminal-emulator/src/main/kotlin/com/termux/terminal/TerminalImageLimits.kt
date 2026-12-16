package com.termux.terminal

import android.os.Build

/**
 * Inline-image byte allowance, matching upstream's TerminalBitmap.MAX_BITMAP_SIZE: 100 MiB before
 * Android 15 and 150 MiB from Android 15 (which mirrors RecordingCanvas's bitmap limit), unless a
 * positive ro.hwui.max_texture_allocation_size system property overrides the platform default.
 */
internal object TerminalImageLimits {

    private const val PROPERTY_NAME = "ro.hwui.max_texture_allocation_size"
    private const val PRE_ANDROID_15_BYTES = 100L * 1024 * 1024
    private const val ANDROID_15_BYTES = 150L * 1024 * 1024
    private const val LOG_TAG = "TerminalImageLimits"

    /** Resolved once so the getprop lookup does not run on every image decode or emulator creation. */
    val maxBytes: Long by lazy {
        resolve(Build.VERSION.SDK_INT, readSystemMaxTextureAllocationSize())
    }

    /**
     * Resolves the allowance from the SDK level and the raw system-property value. The property is
     * parsed as an int like upstream, so non-positive, malformed and out-of-range values fall back.
     */
    fun resolve(sdkInt: Int, systemProperty: String?): Long {
        val fallback = if (sdkInt >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ANDROID_15_BYTES
        } else {
            PRE_ANDROID_15_BYTES
        }
        val override = systemProperty?.toIntOrNull()
        return if (override != null && override > 0) override.toLong() else fallback
    }

    private fun readSystemMaxTextureAllocationSize(): String? = try {
        AndroidUtils.getSystemProperties(LOG_TAG).getProperty(PROPERTY_NAME)
    } catch (_: Throwable) {
        null
    }
}
