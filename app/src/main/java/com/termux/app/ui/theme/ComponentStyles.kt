package com.termux.app.ui.theme

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.termux.app.data.customization.CustomizationProvider
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.ChromePalette
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.ThemePalette
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedComponentStyles
import com.termux.app.domain.customization.component.ResolvedExtraKeysStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.backgroundArgb
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.ui.hasOverrideToken

/** The default chrome palette for previews and plain tests: the bundled dark palette. */
private val DEFAULT_CHROME_PALETTE: ChromePalette by lazy {
    ThemePalette.build(ChromeThemeSettings(), ColorSchemes.TERMUX_DEFAULT.colors, dark = true)
}

private val DEFAULT_RESOLVED_COMPONENT_STYLES: ResolvedComponentStyles by lazy {
    resolveComponentStyles(DEFAULT_CHROME_PALETTE, LayoutSettings(), ComponentCustomization())
}

/** The resolved chrome palette provided by [TermuxShellTheme]. */
val LocalChromePalette = staticCompositionLocalOf { DEFAULT_CHROME_PALETTE }

/** The current session-bar and extra-keys customization provided by [TermuxShellTheme]. */
val LocalComponentCustomization = staticCompositionLocalOf { ComponentCustomization() }

/** The resolved session-bar and extra-keys styles provided by [TermuxShellTheme]. */
val LocalResolvedComponentStyles = staticCompositionLocalOf { DEFAULT_RESOLVED_COMPONENT_STYLES }

private fun nativeKeyStyle(
    resolved: ResolvedPartStyle,
    override: PartStyle,
    part: ComponentPart,
    force: Boolean = false,
): com.termux.shared.termux.extrakeys.ExtraKeysStyle.KeyStyle? {
    if (!force && !override.hasOverrideToken(part)) return null
    return com.termux.shared.termux.extrakeys.ExtraKeysStyle.KeyStyle(
        resolved.backgroundArgb(),
        resolved.content or 0xFF000000.toInt(),
        resolved.outline or 0xFF000000.toInt(),
        resolved.outlineWidthDp.toFloat(),
        resolved.cornerStyle == CornerStyle.CUT,
        resolved.cornerRadiusDp.toFloat(),
        resolved.size,
    )
}

/**
 * Converts the resolved extra-keys style into the native view DTO.
 *
 * A key role is mapped once any key role carries an explicit override; the remaining roles then
 * take their resolved inherited style instead of falling back to legacy Material colors. Bar,
 * writing-field and snippet-only overrides keep the native keys legacy and return null when no
 * key role is overridden.
 */
fun ResolvedExtraKeysStyle.toNativeExtraKeysStyle(
    overrides: ExtraKeysStyle = ExtraKeysStyle(),
): com.termux.shared.termux.extrakeys.ExtraKeysStyle? {
    val mapAllRoles = overrides.keyNormal.hasOverrideToken(ComponentPart.EXTRA_KEY_NORMAL) ||
        overrides.keyModifier.hasOverrideToken(ComponentPart.EXTRA_KEY_MODIFIER) ||
        overrides.keyModifierActive.hasOverrideToken(ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE) ||
        overrides.keyPressed.hasOverrideToken(ComponentPart.EXTRA_KEY_PRESSED) ||
        overrides.keyPopup.hasOverrideToken(ComponentPart.EXTRA_KEY_POPUP)
    val normal = nativeKeyStyle(keyNormal, overrides.keyNormal, ComponentPart.EXTRA_KEY_NORMAL, mapAllRoles)
    val modifier = nativeKeyStyle(keyModifier, overrides.keyModifier, ComponentPart.EXTRA_KEY_MODIFIER, mapAllRoles)
    val modifierActive = nativeKeyStyle(
        keyModifierActive,
        overrides.keyModifierActive,
        ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE,
        mapAllRoles,
    )
    val pressed = nativeKeyStyle(keyPressed, overrides.keyPressed, ComponentPart.EXTRA_KEY_PRESSED, mapAllRoles)
    val popup = nativeKeyStyle(keyPopup, overrides.keyPopup, ComponentPart.EXTRA_KEY_POPUP, mapAllRoles)
    if (normal == null && modifier == null && modifierActive == null &&
        pressed == null && popup == null
    ) {
        return null
    }
    return com.termux.shared.termux.extrakeys.ExtraKeysStyle(
        normal,
        modifier,
        modifierActive,
        pressed,
        popup,
    )
}

/** The current component customization, falling back to defaults outside the app process. */
fun currentComponentCustomization(): ComponentCustomization =
    CustomizationProvider.componentRepository?.state?.value ?: ComponentCustomization()

/** Resolves both component styles against the current shell palette and layout outside Compose. */
fun currentResolvedComponentStyles(context: Context): ResolvedComponentStyles = resolveComponentStyles(
    shellColorScheme(context).toChromePalette(),
    shellLayout(),
    currentComponentCustomization(),
)
