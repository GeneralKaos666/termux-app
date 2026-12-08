package com.termux.app.data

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
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeFile(path, options)
}
