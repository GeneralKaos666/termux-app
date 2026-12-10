package com.termux.app.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext

/**
 * Fallback shell palette, seeded from the always-dark terminal: black surfaces, light content and
 * the app's grey accent. Used below API 31 and whenever dynamic color is unavailable.
 */
internal val TermuxFallbackColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFE0E0E0),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF3A3A3A),
    onPrimaryContainer = Color(0xFFECECEC),
    secondary = Color(0xFF9E9E9E),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFE0E0E0),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE0E0E0),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFE0E0E0),
    surfaceVariant = Color(0xFF202020),
    onSurfaceVariant = Color(0xFFBDBDBD),
    error = Color(0xFFCF6679),
    onError = Color(0xFF000000),
    outline = Color(0xFF8A8A8A),
)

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
 * The shell theme: Material You dynamic color (dark variant, so the shell stays dark next to the
 * always-dark terminal) guarded to API 31+, falling back to the Termux palette. The terminal's own
 * theme (terminal colours, key grid) is untouched.
 */
/**
 * The shell's primary colour for [context], resolved outside composition.
 *
 * The Java activity needs the same accent the Compose chrome uses (for the text-selection handle
 * tint), and it cannot call [TermuxShellTheme]. This mirrors the palette choice above, including the
 * OEM-parsing fallback, so both paths agree.
 */
fun shellAccentColor(context: Context): Int {
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            dynamicDarkColorScheme(context)
        } catch (t: Throwable) {
            TermuxFallbackColors
        }
    } else {
        TermuxFallbackColors
    }
    return scheme.primary.toArgb()
}

@Composable
fun TermuxShellTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colorScheme = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                dynamicDarkColorScheme(context)
            } catch (t: Throwable) {
                // Some OEMs throw when parsing the system palette; fall back gracefully.
                TermuxFallbackColors
            }
        } else {
            TermuxFallbackColors
        }
    }
    MaterialTheme(colorScheme = colorScheme) {
        // MaterialTheme sets the palette but not the default text colour: Text falls back to
        // LocalContentColor, which is black at the root. Every shell screen that does not sit in a
        // Surface or Card would then draw black text on the black background. Provide the
        // background's content colour once here; Surface and Card still override it locally.
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
            content()
        }
    }
}
