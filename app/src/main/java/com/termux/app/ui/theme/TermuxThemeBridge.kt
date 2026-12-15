package com.termux.app.ui.theme

import android.content.Context
import com.termux.app.data.customization.CustomizationRepository
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.shared.theme.TermuxThemeColors
import com.termux.shared.theme.TermuxThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Maps the resolved Compose scheme onto the palette the shared activities can read. */
fun ShellColors.toTermuxThemeColors(layout: LayoutSettings = LayoutSettings()): TermuxThemeColors =
    TermuxThemeColors(
        background,
        surface,
        surfaceVariant,
        onBackground,
        onSurface,
        onSurfaceVariant,
        primary,
        layout.cornerStyle == CornerStyle.CUT,
        layout.cornerRadiusDp,
        layout.outlineColor ?: 0,
    )

/**
 * Publishes the chrome palette to `:termux-shared` now and on every customization change.
 *
 * The first emission sets the colours before the first activity is created, so a report opened
 * from the launcher never sees the static fallback.
 */
fun installTermuxThemeBridge(
    context: Context,
    repository: CustomizationRepository,
    scope: CoroutineScope,
) {
    val appContext = context.applicationContext
    scope.launch {
        // Chrome changes come from `state`; a terminal colour apply only refreshes
        // `terminalColors`, so both flows must trigger a republish.
        combine(
            repository.state,
            repository.terminalColors,
            repository.terminalColorsAvailable,
        ) { customization, _, _ -> customization.layout }
            .collect { layout ->
                TermuxThemeProvider.setColors(
                    shellColors(appContext).toTermuxThemeColors(layout),
                )
            }
    }
}
