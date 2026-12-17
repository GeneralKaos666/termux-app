package com.termux.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromePalette

/** Resolves [AppearanceMode] against the device's current night setting. */
fun resolveDarkMode(mode: AppearanceMode, systemDark: Boolean): Boolean = when (mode) {
    AppearanceMode.LIGHT -> false
    AppearanceMode.DARK -> true
    AppearanceMode.SYSTEM -> systemDark
}

/** Converts the pure palette into the Material 3 scheme every Compose surface consumes. */
fun ChromePalette.toColorScheme(dark: Boolean): ColorScheme {
    fun color(argb: Int) = Color(argb)
    val primaryColor = color(primary)
    val surfaceColor = color(surface)
    val surfaceVariantColor = color(surfaceVariant)
    return if (dark) {
        darkColorScheme(
            primary = primaryColor,
            onPrimary = color(onPrimary),
            primaryContainer = color(primaryContainer),
            onPrimaryContainer = color(onPrimaryContainer),
            secondary = color(secondary),
            onSecondary = color(onSecondary),
            secondaryContainer = color(secondaryContainer),
            onSecondaryContainer = color(onSecondaryContainer),
            tertiary = color(tertiary),
            onTertiary = color(onTertiary),
            background = color(background),
            onBackground = color(onBackground),
            surface = surfaceColor,
            onSurface = color(onSurface),
            surfaceVariant = surfaceVariantColor,
            onSurfaceVariant = color(onSurfaceVariant),
            surfaceTint = primaryColor,
            inverseSurface = color(onBackground),
            inverseOnSurface = color(background),
            inversePrimary = primaryColor,
            error = color(error),
            onError = color(onError),
            outline = color(outline),
            outlineVariant = color(outlineVariant),
            surfaceDim = color(background),
            surfaceBright = color(surfaceContainerHighest),
            surfaceContainerLowest = color(surfaceContainerLowest),
            surfaceContainerLow = color(surfaceContainerLow),
            surfaceContainer = color(surfaceContainer),
            surfaceContainerHigh = color(surfaceContainerHigh),
            surfaceContainerHighest = color(surfaceContainerHighest),
        )
    } else {
        lightColorScheme(
            primary = primaryColor,
            onPrimary = color(onPrimary),
            primaryContainer = color(primaryContainer),
            onPrimaryContainer = color(onPrimaryContainer),
            secondary = color(secondary),
            onSecondary = color(onSecondary),
            secondaryContainer = color(secondaryContainer),
            onSecondaryContainer = color(onSecondaryContainer),
            tertiary = color(tertiary),
            onTertiary = color(onTertiary),
            background = color(background),
            onBackground = color(onBackground),
            surface = surfaceColor,
            onSurface = color(onSurface),
            surfaceVariant = surfaceVariantColor,
            onSurfaceVariant = color(onSurfaceVariant),
            surfaceTint = primaryColor,
            inverseSurface = color(onBackground),
            inverseOnSurface = color(background),
            inversePrimary = primaryColor,
            error = color(error),
            onError = color(onError),
            outline = color(outline),
            outlineVariant = color(outlineVariant),
            surfaceDim = color(background),
            surfaceBright = color(surfaceContainerHighest),
            surfaceContainerLowest = color(surfaceContainerLowest),
            surfaceContainerLow = color(surfaceContainerLow),
            surfaceContainer = color(surfaceContainer),
            surfaceContainerHigh = color(surfaceContainerHigh),
            surfaceContainerHighest = color(surfaceContainerHighest),
        )
    }
}

/** Maps the Material scheme back into the pure chrome palette. */
fun ColorScheme.toChromePalette(): ChromePalette = ChromePalette(
    background = background.toArgb(),
    onBackground = onBackground.toArgb(),
    surface = surface.toArgb(),
    onSurface = onSurface.toArgb(),
    surfaceVariant = surfaceVariant.toArgb(),
    onSurfaceVariant = onSurfaceVariant.toArgb(),
    surfaceContainerLowest = surfaceContainerLowest.toArgb(),
    surfaceContainerLow = surfaceContainerLow.toArgb(),
    surfaceContainer = surfaceContainer.toArgb(),
    surfaceContainerHigh = surfaceContainerHigh.toArgb(),
    surfaceContainerHighest = surfaceContainerHighest.toArgb(),
    outlineVariant = outlineVariant.toArgb(),
    primary = primary.toArgb(),
    onPrimary = onPrimary.toArgb(),
    primaryContainer = primaryContainer.toArgb(),
    onPrimaryContainer = onPrimaryContainer.toArgb(),
    secondary = secondary.toArgb(),
    onSecondary = onSecondary.toArgb(),
    secondaryContainer = secondaryContainer.toArgb(),
    onSecondaryContainer = onSecondaryContainer.toArgb(),
    tertiary = tertiary.toArgb(),
    onTertiary = onTertiary.toArgb(),
    error = error.toArgb(),
    onError = onError.toArgb(),
    outline = outline.toArgb(),
)
