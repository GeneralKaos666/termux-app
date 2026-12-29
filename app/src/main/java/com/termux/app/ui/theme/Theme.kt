package com.termux.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.termux.R
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppCustomization
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.ui.ShellChromeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The current app-wide customization; defaults keep previews and plain tests dark. */
val LocalAppCustomization = staticCompositionLocalOf { AppCustomization() }

/**
 * Maps a chrome transparency percentage to the background alpha used by full-screen Compose
 * surfaces: 0% is opaque and 100% makes the background transparent.
 */
fun chromeSurfaceAlpha(transparencyPercent: Int): Float =
    1f - transparencyPercent.coerceIn(0, ShellChromeState.MAX_TRANSPARENCY_PERCENT) / 100f


/** The chrome transparency, 0–100, provided to Compose app surfaces. */
val LocalChromeTransparency = staticCompositionLocalOf { ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT }

/** True when shell motion should animate; resolved once by [TermuxShellTheme]. */
val LocalShellAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * True when system animations are enabled (i.e. the "remove animations" setting is off and the
 * animator duration scale is non-zero). Shell motion should be instant when this is false.
 *
 * The value follows the setting while the app runs: a [ContentObserver] on the animator scale
 * re-reads it, so toggling "remove animations" flips every Compose spec without a restart.
 */
@Composable
fun shellAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(animatorScaleEnabled(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = animatorScaleEnabled(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return enabled
}

/** Reads the system animator duration scale; `0` means "remove animations" is on. */
private fun animatorScaleEnabled(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) > 0f

/**
 * The shell scheme for [context], resolved outside composition.
 *
 * Activities that cannot call [TermuxShellTheme] (the Java terminal client and the non-Compose
 * report/text/dialog surfaces) use this so their colours agree with the Compose chrome.
 */
internal fun shellColorScheme(context: Context): ColorScheme {
    val repository = CustomizationProvider.repository
    val customization = repository?.state?.value ?: AppCustomization()
    val terminalColors = repository?.terminalColors?.value ?: ColorSchemes.TERMUX_DEFAULT.colors
    val terminalAvailable = repository?.terminalColorsAvailable?.value ?: true
    val customPresets = repository?.colorSchemes?.value ?: emptyList()
    return resolveChromeScheme(
        context,
        customization.chrome,
        terminalColors,
        terminalAvailable,
        isSystemNight(context),
        customPresets,
    )
}

/** ARGB colours the non-Compose surfaces need to mirror the shell scheme. */
data class ShellColors(
    val background: Int,
    val onBackground: Int,
    val surface: Int,
    val surfaceVariant: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val primary: Int,
    val onPrimary: Int,
)

/** Resolves the current shell colours for [context] outside composition. */
fun shellColors(context: Context): ShellColors {
    val scheme = shellColorScheme(context)
    return ShellColors(
        background = scheme.background.toArgb(),
        onBackground = scheme.onBackground.toArgb(),
        surface = scheme.surface.toArgb(),
        surfaceVariant = scheme.surfaceVariant.toArgb(),
        onSurface = scheme.onSurface.toArgb(),
        onSurfaceVariant = scheme.onSurfaceVariant.toArgb(),
        primary = scheme.primary.toArgb(),
        onPrimary = scheme.onPrimary.toArgb(),
    )
}

/** Resolves the current layout customization for non-Compose surfaces. */
fun shellLayout(): LayoutSettings =
    CustomizationProvider.repository?.state?.value?.layout ?: LayoutSettings()

/** The shell's primary colour for [context], used for the text-selection handle tint. */
fun shellAccentColor(context: Context): Int = shellColors(context).primary

/**
 * Whether system-bar icons must be dark on [barColor].
 *
 * [barColor] is the window's status/navigation colour. A translucent bar reports a transparent
 * colour: its icons then sit on [contentBackground], the Compose content that shows through.
 */
internal fun barIconsShouldBeLight(barColor: Int, contentBackground: Int): Boolean {
    val effective = if (barColor ushr 24 == 0) contentBackground else barColor
    // WCAG relative luminance, the same rule the selection overlay uses below: the two surfaces sit
    // next to each other, so a weighted average over gamma-encoded channels would call a mid grey
    // light in one place and dark in the other.
    return lightIconsForLuminance(ColorMath.relativeLuminance(effective))
}

/**
 * The colour actually behind a system bar.
 *
 * An opaque bar draws its own colour. A transparent bar shows the decor background when that is a
 * solid colour (the terminal session's background is painted there), otherwise the terminal
 * palette background instead of the chrome background, which is not what sits behind the bar.
 */
internal fun barBackingColor(
    barColor: Int,
    chromeBackground: Int,
    decorBackground: Int?,
    terminalBackground: Int,
): Int = when {
    barColor ushr 24 != 0 -> barColor
    decorBackground != null && decorBackground ushr 24 == 0xFF -> decorBackground
    terminalBackground ushr 24 == 0xFF -> terminalBackground
    else -> chromeBackground
}

internal fun lightIconsForLuminance(luminance: Double): Boolean =
    1.05 / (luminance + 0.05) >= (luminance + 0.05) / 0.05

/**
 * Secondary Compose activities draw an opaque bar through the static theme, so recolor it to the
 * resolved scheme background. Translucent terminal bars report a transparent alpha and are left
 * untouched so the terminal still shows through them.
 */
internal fun secondaryBarColor(currentBar: Int, background: Int): Int =
    if (currentBar ushr 24 == 0xFF) background else currentBar

/**
 * The theme overlay for a resolved shell background: it points `android:actionModeStyle` at the
 * dark or light selection toolbar.
 */
fun selectionToolbarStyleRes(shellBackground: Int): Int =
    if (lightIconsForLuminance(ColorMath.relativeLuminance(shellBackground))) {
        R.style.TermuxSelectionToolbarOverlayDark
    } else {
        R.style.TermuxSelectionToolbarOverlayLight
    }

/** Whether the device is currently in night mode, for non-Compose call sites. */
private fun isSystemNight(context: Context): Boolean =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES

/**
 * Resolves the runtime chrome scheme for [settings] against the current system brightness.
 *
 * Shared by the shell theme and the App theme preview so a staged preview shows the palette Apply
 * will actually produce, including Material You dynamic colours and System brightness.
 */
internal fun resolveChromeScheme(
    context: Context,
    settings: ChromeThemeSettings,
    terminalColors: TerminalColorSet,
    terminalAvailable: Boolean,
    systemDark: Boolean,
    customPresets: List<ColorSchemePreset> = emptyList(),
): ColorScheme {
    val dark = resolveDarkMode(settings.mode, systemDark)
    return buildChromeScheme(context, settings, terminalColors, terminalAvailable, dark, customPresets)
}

/** Picks the dynamic palette when requested and available, otherwise the derived palette. */
private fun buildChromeScheme(
    context: Context,
    settings: ChromeThemeSettings,
    terminalColors: TerminalColorSet,
    terminalAvailable: Boolean,
    dark: Boolean,
    customPresets: List<ColorSchemePreset> = emptyList(),
): ColorScheme {
    val needsDynamic = settings.source == ChromeThemeSource.SYSTEM_DYNAMIC ||
        (settings.source == ChromeThemeSource.FOLLOW_TERMINAL && !terminalAvailable)
    if (needsDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } catch (e: RuntimeException) {
            // Some OEMs throw while parsing the system palette; fall through to the derived one.
            // Do not swallow OOM/StackOverflow.
        }
    }
    return ThemePalette.build(settings, terminalColors, dark, customPresets).toColorScheme(dark)
}

@Composable
private fun <T> collectRepositoryFlow(flow: StateFlow<T>?, fallback: T): T {
    val fallbackFlow: StateFlow<T> = remember(fallback) { MutableStateFlow(fallback) }
    return (flow ?: fallbackFlow).collectAsState().value
}

/** Collects the component customization, falling back to defaults when no repository exists. */
@Composable
private fun currentComponentCustomizationState(): ComponentCustomization =
    collectRepositoryFlow(CustomizationProvider.componentRepository?.state, ComponentCustomization())

/** Collects the app customization, falling back to defaults when no repository exists. */
@Composable
private fun currentCustomization(): AppCustomization =
    collectRepositoryFlow(CustomizationProvider.repository?.state, AppCustomization())

/** Whether the applied terminal palette could be read; false falls back to dynamic or bundled. */
@Composable
private fun currentTerminalColorsAvailable(): Boolean =
    collectRepositoryFlow(CustomizationProvider.repository?.terminalColorsAvailable, true)

/** Collects interface transparency; defaults match the historical 30 percent. */
@Composable
private fun currentTransparency(): Int =
    collectRepositoryFlow(
        CustomizationProvider.repository?.transparency,
        ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT,
    )

/** Collects the applied terminal colors with the bundled default as the fallback. */
@Composable
private fun currentTerminalColors(): TerminalColorSet =
    collectRepositoryFlow(CustomizationProvider.repository?.terminalColors, ColorSchemes.TERMUX_DEFAULT.colors)

/** Collects the user's own colour schemes, empty until loaded or when none exist. */
@Composable
private fun currentColorSchemes(): List<ColorSchemePreset> =
    collectRepositoryFlow(CustomizationProvider.repository?.colorSchemes, emptyList())

@Composable
fun TermuxShellTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val customization = currentCustomization()
    val componentCustomization = currentComponentCustomizationState()
    val terminalColors = currentTerminalColors()
    val terminalAvailable = currentTerminalColorsAvailable()
    val customPresets = currentColorSchemes()
    val transparency = currentTransparency()
    val animationsEnabled = shellAnimationsEnabled()
    val systemDark = isSystemInDarkTheme()
    val view = LocalView.current
    val colorScheme = remember(context, customization.chrome, terminalColors, terminalAvailable, systemDark, customPresets) {
        resolveChromeScheme(
            context,
            customization.chrome,
            terminalColors,
            terminalAvailable,
            systemDark,
            customPresets,
        )
    }
    val shapes = remember(customization.layout.cornerStyle, customization.layout.cornerRadiusDp) {
        termuxShapes(customization.layout.cornerStyle, customization.layout.cornerRadiusDp)
    }
    val chromePalette = remember(colorScheme) { colorScheme.toChromePalette() }
    val resolvedComponentStyles = remember(chromePalette, customization.layout, componentCustomization) {
        resolveComponentStyles(chromePalette, customization.layout, componentCustomization)
    }
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        // Secondary screens force an opaque bar in the static theme; recolor it from the resolved
        // scheme so light mode never keeps a black bar. TermuxActivity keeps translucent bars:
        // they report a transparent alpha and stay untouched. Icon appearance then follows the bar
        // that is actually drawn.
        val background = colorScheme.background.toArgb()
        // targetSdk 28 still draws platform bars from these theme colours; the getters are deprecated
        // only for edge-to-edge targets (API 35+).
        @Suppress("DEPRECATION")
        val currentStatusBarColor = window.statusBarColor
        @Suppress("DEPRECATION")
        val currentNavigationBarColor = window.navigationBarColor
        val statusBarColor = secondaryBarColor(currentStatusBarColor, background)
        val navigationBarColor = secondaryBarColor(currentNavigationBarColor, background)
        @Suppress("DEPRECATION")
        if (statusBarColor != currentStatusBarColor) window.statusBarColor = statusBarColor
        @Suppress("DEPRECATION")
        if (navigationBarColor != currentNavigationBarColor) window.navigationBarColor = navigationBarColor
        val decorBackground = (window.decorView.background as? ColorDrawable)?.color
        val statusBacking = barBackingColor(statusBarColor, background, decorBackground, terminalColors.background)
        val navigationBacking = barBackingColor(navigationBarColor, background, decorBackground, terminalColors.background)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !barIconsShouldBeLight(statusBarColor, statusBacking)
            isAppearanceLightNavigationBars = !barIconsShouldBeLight(navigationBarColor, navigationBacking)
        }
    }
    MaterialTheme(colorScheme = colorScheme, typography = TermuxTypography, shapes = shapes) {
        // MaterialTheme sets the palette but not the default text colour: Text falls back to
        // LocalContentColor, which is black at the root. Every shell screen that does not sit in a
        // Surface or Card would then draw black text on the black background. Provide the
        // background's content colour once here; Surface and Card still override it locally.
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalAppCustomization provides customization,
            LocalChromePalette provides chromePalette,
            LocalComponentCustomization provides componentCustomization,
            LocalResolvedComponentStyles provides resolvedComponentStyles,
            LocalChromeTransparency provides transparency,
            LocalShellAnimationsEnabled provides animationsEnabled,
        ) {
            content()
        }
    }
}
