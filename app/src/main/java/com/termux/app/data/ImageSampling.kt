package com.termux.app.data

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.math.max

/**
 * The smallest power-of-two [BitmapFactory.Options.inSampleSize] that brings [sourceWidth] and
 * [sourceHeight] within twice [targetWidth] and [targetHeight]. Halving is the only sampling the
 * decoder can do cheaply, and stopping at twice the target keeps enough pixels for a scaled draw.
 *
 * Pure so the sizing can be tested without decoding a bitmap.
 */
internal fun calculateInSampleSize(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): Int {
    val limitWidth = max(targetWidth, 1) * 2
    // A non-positive height means "bound by width only": a preview that crops the source to a wide
    // strip must keep the width, because the height it discards is not visible.
    val limitHeight = if (targetHeight > 0) max(targetHeight, 1) * 2 else Int.MAX_VALUE
    var sampleSize = 1
    while (sourceWidth / sampleSize > limitWidth || sourceHeight / sampleSize > limitHeight) {
        sampleSize *= 2
    }
    return sampleSize
}

/**
 * Decodes [path] sampled down towards [targetWidth] x [targetHeight]. The bounds pass reads only the
 * header, so a huge file is never fully decoded just to learn its size.
 */
internal fun decodeSampledBitmap(
    path: String,
    targetWidth: Int,
    targetHeight: Int,
): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        null
    } else {
        var sampleSize =
            calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
        // A very tall screenshot can pass the per-axis limits yet still decode to hundreds of
        // megabytes. Cap the total pixel count as well; a sampled preview is better than a crash.
        while ((bounds.outWidth.toLong() / sampleSize) * (bounds.outHeight.toLong() / sampleSize) >
            MAX_DECODED_PIXELS
        ) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, options)?.let { applyExifOrientation(path, it) }
    }
} catch (_: OutOfMemoryError) {
    null
} catch (_: Exception) {
    null
}

/**
 * Applies the JPEG EXIF orientation so a camera photo is not shown sideways.
 *
 * The platform reader is enough here: it only reads one tag from a local file, and pulling in
 * androidx.exifinterface for that would add a dependency for nothing.
 */
@SuppressLint("ExifInterface")
private fun applyExifOrientation(path: String, bitmap: Bitmap): Bitmap {
    val orientation = runCatching {
        android.media.ExifInterface(path)
            .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
    if (orientation == android.media.ExifInterface.ORIENTATION_NORMAL) return bitmap

    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return runCatching {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            .also { if (it !== bitmap) bitmap.recycle() }
    }.getOrDefault(bitmap)
}

/** Upper bound for a preview decode: 4 MP ≈ 16 MiB at ARGB_8888. */
internal const val MAX_DECODED_PIXELS = 4_000_000L
