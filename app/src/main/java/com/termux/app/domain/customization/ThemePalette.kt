package com.termux.app.domain.customization

import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet

/**
 * Builds the chrome palette from a terminal scheme or a bundled preset.
 *
 * [dark] is the already-resolved brightness: [ChromeThemeSettings.mode] is resolved by the caller
 * (Compose's `isSystemInDarkTheme()` or the activity's configuration), so this builder is pure.
 * When the requested brightness does not match the source scheme, neutrals are rebuilt from the
 * source hue instead of reusing a background from the wrong side of the scale.
 */
object ThemePalette {

    private const val BODY_CONTRAST = 4.5
    private const val UI_CONTRAST = 3.0

    fun build(
        settings: ChromeThemeSettings,
        terminalColors: TerminalColorSet,
        dark: Boolean,
        customPresets: List<ColorSchemePreset> = emptyList(),
    ): ChromePalette {
        val source = sourceColors(settings, terminalColors, customPresets)
        val sourceIsDark = ColorMath.relativeLuminance(source.background) <= 0.5
        val background: Int
        val foreground: Int
        if (dark == sourceIsDark) {
            background = source.background
            foreground = source.foreground
        } else {
            background = ColorMath.withLightness(source.background, if (dark) 0.06f else 0.96f)
            foreground = ColorMath.withLightness(source.foreground, if (dark) 0.94f else 0.10f)
        }

        val onBackground = ColorMath.ensureContrast(foreground, background, BODY_CONTRAST)
        val surface = ColorMath.blend(background, onBackground, 0.04f)
        val surfaceContainerLowest = background
        val surfaceContainerLow = ColorMath.blend(background, onBackground, 0.03f)
        val surfaceContainer = ColorMath.blend(background, onBackground, 0.06f)
        val surfaceContainerHigh = ColorMath.blend(background, onBackground, 0.08f)
        val surfaceContainerHighest = ColorMath.blend(background, onBackground, 0.12f)
        val onSurface = ColorMath.ensureContrast(foreground, surfaceContainerHighest, BODY_CONTRAST)
        val surfaceVariant = ColorMath.blend(background, onBackground, 0.10f)
        val onSurfaceVariant = ColorMath.ensureContrast(
            ColorMath.blend(foreground, background, 0.20f),
            surfaceVariant,
            BODY_CONTRAST,
        )

        val accent = settings.accent
        val primaryBase = when {
            settings.source == ChromeThemeSource.BUNDLED && accent != null -> accent
            else -> source.ansi[4]
        }
        val primary = ColorMath.ensureContrast(primaryBase, surfaceVariant, BODY_CONTRAST)
        val primaryContainer = ColorMath.blend(background, primary, 0.28f)
        val onPrimaryContainer = ColorMath.ensureContrast(
            ColorMath.onColor(primaryContainer),
            primaryContainer,
            BODY_CONTRAST,
        )

        val secondary = ColorMath.ensureContrast(source.ansi[5], background, UI_CONTRAST)
        val secondaryContainer = ColorMath.blend(background, secondary, 0.24f)
        val onSecondaryContainer = ColorMath.ensureContrast(
            ColorMath.onColor(secondaryContainer),
            secondaryContainer,
            BODY_CONTRAST,
        )
        val tertiary = ColorMath.ensureContrast(source.ansi[6], background, UI_CONTRAST)
        val error = ColorMath.ensureContrast(source.ansi[1], surfaceVariant, BODY_CONTRAST)
        val outline = ColorMath.ensureContrast(
            ColorMath.blend(background, onBackground, 0.45f),
            surface,
            UI_CONTRAST,
        )
        val outlineVariant = ColorMath.blend(background, onBackground, 0.16f)

        return ChromePalette(
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            outlineVariant = outlineVariant,
            primary = primary,
            onPrimary = ColorMath.ensureContrast(ColorMath.onColor(primary), primary, BODY_CONTRAST),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = ColorMath.ensureContrast(ColorMath.onColor(secondary), secondary, BODY_CONTRAST),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = ColorMath.ensureContrast(ColorMath.onColor(tertiary), tertiary, BODY_CONTRAST),
            error = error,
            onError = ColorMath.ensureContrast(ColorMath.onColor(error), error, BODY_CONTRAST),
            outline = outline,
        )
    }

    private fun sourceColors(
        settings: ChromeThemeSettings,
        terminalColors: TerminalColorSet,
        customPresets: List<ColorSchemePreset>,
    ): TerminalColorSet {
        if (settings.source == ChromeThemeSource.FOLLOW_TERMINAL) return terminalColors
        val preset: ColorSchemePreset = if (settings.source == ChromeThemeSource.BUNDLED) {
            ColorSchemes.byName(settings.presetName)
                ?: customPresets.firstOrNull { it.name == settings.presetName }
                ?: ColorSchemes.TERMUX_DEFAULT
        } else {
            // System dynamic is handled by the UI adapter on API 31+; the domain fallback is the
            // bundled Termux scheme so the palette is always defined.
            ColorSchemes.TERMUX_DEFAULT
        }
        return preset.colors
    }
}
