package com.termux.app.domain.customization

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure color math for the chrome palette: ARGB in, ARGB out, no Android types.
 *
 * The luminance and contrast formulas are WCAG 2.x. Alpha is ignored; every color the palette
 * handles is opaque, and [ChromeThemeSettings.sanitized] forces the accent opaque.
 */
object ColorMath {

    /** WCAG relative luminance of an opaque ARGB color, 0 (black) to 1 (white). */
    @JvmStatic
    fun relativeLuminance(argb: Int): Double {
        fun channel(value: Int): Double {
            val srgb = (value and 0xff) / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
        }

        val red = channel(argb ushr 16)
        val green = channel(argb ushr 8)
        val blue = channel(argb)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    /** WCAG contrast ratio between two opaque colors, 1 (identical) to 21 (black on white). */
    @JvmStatic
    fun contrastRatio(first: Int, second: Int): Double {
        val a = relativeLuminance(first)
        val b = relativeLuminance(second)
        val lighter = max(a, b)
        val darker = min(a, b)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Linear mix of two opaque colors; [ratio] 0 returns [from], 1 returns [to]. */
    @JvmStatic
    fun blend(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (from ushr shift) and 0xff
            val b = (to ushr shift) and 0xff
            return (a + (b - a) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Black or white, whichever has more contrast on [background]. */
    @JvmStatic
    fun onColor(background: Int): Int =
        if (contrastRatio(0xFF000000.toInt(), background) >= contrastRatio(0xFFFFFFFF.toInt(), background)) {
            0xFF000000.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }

    /** Returns [foreground] with its HSL lightness set to [lightness] (0..1). */
    @JvmStatic
    fun withLightness(foreground: Int, lightness: Float): Int {
        val hsl = toHsl(foreground)
        return fromHsl(hsl[0], hsl[1], lightness.coerceIn(0f, 1f))
    }

    /**
     * The nearest color to [foreground] that reaches [minimum] contrast against [background].
     *
     * The hue is preserved while stepping lightness in 2% increments in both directions. If no
     * stepped color passes, black or white is returned; one of them always passes 4.5:1 on any
     * background below 21:1.
     */
    @JvmStatic
    fun ensureContrast(foreground: Int, background: Int, minimum: Double): Int {
        if (contrastRatio(foreground, background) >= minimum) return foreground
        var best = foreground
        var bestRatio = contrastRatio(foreground, background)
        for (step in 1..50) {
            val delta = step * 0.02f
            val upward = withLightness(foreground, delta)
            val downward = withLightness(foreground, 1f - delta)
            for (candidate in listOf(upward, downward)) {
                val ratio = contrastRatio(candidate, background)
                if (ratio > bestRatio) {
                    best = candidate
                    bestRatio = ratio
                }
                if (ratio >= minimum) return candidate
            }
        }
        return onColor(background)
    }

    /** HSL conversion: returns hue in degrees (0..360), saturation and lightness in 0..1. */
    private fun toHsl(argb: Int): FloatArray {
        val red = ((argb ushr 16) and 0xff) / 255f
        val green = ((argb ushr 8) and 0xff) / 255f
        val blue = (argb and 0xff) / 255f
        val maximum = max(red, max(green, blue))
        val minimum = min(red, min(green, blue))
        val lightness = (maximum + minimum) / 2f
        if (abs(maximum - minimum) < 1e-6f) return floatArrayOf(0f, 0f, lightness)

        val delta = maximum - minimum
        val saturation = if (lightness > 0.5f) delta / (2f - maximum - minimum) else delta / (maximum + minimum)
        val hue = when (maximum) {
            red -> ((green - blue) / delta + if (green < blue) 6f else 0f) / 6f
            green -> ((blue - red) / delta + 2f) / 6f
            else -> ((red - green) / delta + 4f) / 6f
        }
        return floatArrayOf(hue * 360f, saturation, lightness)
    }

    private fun fromHsl(hue: Float, saturation: Float, lightness: Float): Int {
        if (saturation == 0f) {
            val gray = (lightness * 255f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }
        val q = if (lightness < 0.5f) {
            lightness * (1f + saturation)
        } else {
            lightness + saturation - lightness * saturation
        }
        val p = 2f * lightness - q
        fun channel(t: Float): Int {
            var value = t
            if (value < 0f) value += 1f
            if (value > 1f) value -= 1f
            val result = when {
                value < 1f / 6f -> p + (q - p) * 6f * value
                value < 1f / 2f -> q
                value < 2f / 3f -> p + (q - p) * (2f / 3f - value) * 6f
                else -> p
            }
            return (result * 255f).toInt().coerceIn(0, 255)
        }
        val h = ((hue % 360f) + 360f) % 360f / 360f
        return (0xFF shl 24) or (channel(h + 1f / 3f) shl 16) or (channel(h) shl 8) or channel(h - 1f / 3f)
    }
}
