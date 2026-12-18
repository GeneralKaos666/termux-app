package com.termux.app.ui.studio

import com.termux.app.data.customization.ComponentCustomizationRepository
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.ui.appearance.AppearanceSnapshot
import com.termux.app.ui.appearance.AppearanceState

/** Builds an AppearanceState backed by [studio] and [layout] for editor tests. */
internal fun studioAppearanceState(
    studio: StudioState,
    layout: LayoutSettings = LayoutSettings(),
): AppearanceState = AppearanceState(
    AppearanceSnapshot(
        terminal = TerminalAppearance(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            fontPath = null,
            fontSize = 14,
            cursorStyle = null,
            cursorBlinkRate = null,
            ligatures = true,
        ),
        display = DisplaySettings(
            mode = "solid",
            imagePresent = false,
            dim = 60,
            blur = 0,
            opacity = 100,
            marginEnabled = false,
            linkActionSheet = true,
            interfaceTransparency = 30,
        ),
        chrome = ChromeThemeSettings(),
        layout = layout,
        components = studio.saved,
    ),
    studioState = studio,
)

/**
 * Test stand-in for Appearance's Apply validation/persist path on a StudioState. Production uses
 * AppearanceActivity + AppearanceCommitter.
 */
internal fun StudioState.commitForTest(
    repository: ComponentCustomizationRepository,
    layout: LayoutSettings = LayoutSettings(),
    sourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot,
): Boolean {
    val resolved = materialize(layout, sourceSnapshot)
    if (validateComponentCustomization(resolved).isNotEmpty()) return false
    val clean = resolved.sanitized()
    if (!repository.replace(clean)) return false
    markApplied(clean)
    return true
}
