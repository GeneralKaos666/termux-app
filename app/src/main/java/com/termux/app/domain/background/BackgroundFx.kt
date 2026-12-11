package com.termux.app.domain.background

/**
 * Pure math behind the acrylic terminal background: no Android types, so it is unit-testable on
 * any host. The bitmap work itself (blur, downscale, wallpaper sampling) lives in `TermuxActivity`
 * and `ShellHost` and is verified on device.
 */
object BackgroundFx {

    /**
     * The load-time downscale divisor for the API < 31 blur fallback: the bitmap is scaled down by
     * this factor and drawn back up with filtering, which reads as a soft blur without a
     * `RenderEffect`. Grows with the radius and is clamped to `[1, 8]`, so the divisor is always a
     * valid positive factor; the caller's own size floor keeps the result at least one pixel.
     */
    @JvmStatic
    fun blurDownscale(radiusPx: Float): Float = (1f + radiusPx / 8f).coerceIn(1f, 8f)

    /**
     * The live-wallpaper fallback colour: the wallpaper's primary colour when the platform could
     * sample one (API 27+), otherwise the terminal background colour. Replaces the black that a
     * null `WallpaperManager.getDrawable()` used to leave behind.
     */
    @JvmStatic
    fun wallpaperFallbackColor(
        colorsAvailable: Boolean,
        primaryColor: Int,
        terminalBackgroundColor: Int,
    ): Int = if (colorsAvailable) primaryColor else terminalBackgroundColor

    /**
     * The picture opacity as a fraction: the preference percentage clamped to `[10, 100]` and
     * divided by 100, so the picture can be lightened but never fully hidden.
     */
    @JvmStatic
    fun clampOpacity(percent: Int): Float = percent.coerceIn(10, 100) / 100f

    /**
     * The blur radius in pixels: the preference is an integer in `[0, 25]`, clamped here so a
     * corrupt preference can never blur with a negative or absurdly large radius.
     */
    @JvmStatic
    fun clampBlurRadius(radiusPx: Int): Float = radiusPx.coerceIn(0, 25).toFloat()

    /**
     * Whether the live-wallpaper fallback colour must be sampled instead of drawing a frame. A live
     * wallpaper's animation is never captured: some devices return no frame at all, others return a
     * stale snapshot through {@code getDrawable()}, so live is always sampled. A static wallpaper is
     * sampled only when its frame is unusable.
     */
    @JvmStatic
    fun useWallpaperFallbackColor(liveWallpaper: Boolean, hasUsableFrame: Boolean): Boolean =
        liveWallpaper || !hasUsableFrame

    /** A pixel frame the background picture is anchored to. */
    data class Frame(val width: Int, val height: Int)

    /**
     * The frame the picture is cropped and scaled into. Opening the soft keyboard shrinks the shell
     * (adjustResize), and re-cropping on every size change made the picture zoom and slide with the
     * keyboard. Keep the tallest frame seen for the current width, so the keyboard clips the bottom
     * of the picture instead of moving it; a width change (rotation) starts a new frame, and growing
     * back (keyboard closed) extends it.
     */
    @JvmStatic
    fun anchorFrame(width: Int, height: Int, previous: Frame?): Frame =
        if (previous == null || width != previous.width) {
            Frame(width, height)
        } else {
            Frame(width, maxOf(height, previous.height))
        }

    /** The source rectangle of a centre-crop, in source pixels. */
    data class Crop(val left: Int, val top: Int, val width: Int, val height: Int)

    /** A destination rectangle for fit-centre drawing, in view pixels. */
    data class Dest(val left: Int, val top: Int, val width: Int, val height: Int)

    /** The centred destination rect that fits the whole source into the frame without cropping. */
    @JvmStatic
    fun fitCenter(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Dest {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return Dest(0, 0, 0, 0)
        val scale = minOf(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
        val width = Math.round(srcW * scale).coerceIn(1, dstW)
        val height = Math.round(srcH * scale).coerceIn(1, dstH)
        return Dest((dstW - width) / 2, (dstH - height) / 2, width, height)
    }

    /** Tint alpha as a percentage clamped to 0–100. */
    @JvmStatic
    fun clampTintAlpha(percent: Int): Int = percent.coerceIn(0, 100)

    /**
     * The source rectangle that centre-crops a `srcW x srcH` picture into a `dstW x dstH` area. The
     * crop keeps the source aspect ratio, is centred, and is clamped to at least one pixel and at
     * most the source, so a degenerate picture (the 1x1 live-wallpaper fallback) is still drawn,
     * stretched to fill, instead of collapsing to a zero-size source rect that draws nothing.
     * Returns an empty crop for a non-positive size on either side.
     */
    @JvmStatic
    fun centerCrop(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Crop {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return Crop(0, 0, 0, 0)
        val scale = maxOf(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
        val cropW = Math.round(dstW / scale).coerceIn(1, srcW)
        val cropH = Math.round(dstH / scale).coerceIn(1, srcH)
        return Crop((srcW - cropW) / 2, (srcH - cropH) / 2, cropW, cropH)
    }
}
