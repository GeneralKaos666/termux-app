package com.termux.app.domain.customization

import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.sanitized

/** Where the chrome palette comes from. */
enum class ChromeThemeSource {
    FOLLOW_TERMINAL,
    BUNDLED,
    SYSTEM_DYNAMIC,
}

/** The resolved brightness of the app chrome. [SYSTEM] follows the device setting. */
enum class AppearanceMode {
    LIGHT,
    DARK,
    SYSTEM,
}

/** Whether the sessions bar sits above or below the terminal. */
enum class SessionBarPlacement {
    TOP,
    BOTTOM,
}

/** How much room each session tab takes. */
enum class SessionBarDensity {
    COMPACT,
    REGULAR,
}

/** Visual treatment of the extra-keys keycaps. */
enum class KeycapStyle {
    FLAT,
    OUTLINED,
    ELEVATED,
    DIVIDED,
}

/** Whether terminal margins follow `termux.properties` or the app override. */
enum class MarginMode {
    FOLLOW_PROPERTIES,
    OVERRIDE,
}

/** Which input opens the command palette. */
enum class PaletteTrigger {
    SESSION_BAR,
    HARDWARE_SHORTCUT,
    BOTH,
}

/** Size of the collapsed floating-terminal bubble. */
enum class BubbleSize {
    SMALL,
    MEDIUM,
    LARGE,
}

/** Corner treatment shared by the floating handles and the sessions-bar controls. */
enum class CornerStyle {
    ROUNDED,
    CUT,
}

/** Session-bar actions the user may show, hide, or reorder. */
enum class SessionAction {
    FLOAT,
    PALETTE,
}

/** Chrome theme choices; [presetName] only applies to [ChromeThemeSource.BUNDLED]. */
data class ChromeThemeSettings(
    val source: ChromeThemeSource = ChromeThemeSource.FOLLOW_TERMINAL,
    val mode: AppearanceMode = AppearanceMode.DARK,
    val presetName: String = ColorSchemes.TERMUX_DEFAULT.name,
    val accent: Int? = null,
)

/** Chrome-independent layout choices. */
data class LayoutSettings(
    val sessionBarPlacement: SessionBarPlacement = SessionBarPlacement.TOP,
    val sessionBarDensity: SessionBarDensity = SessionBarDensity.REGULAR,
    val visibleSessionActions: List<SessionAction> =
        listOf(SessionAction.FLOAT, SessionAction.PALETTE),
    val extraKeysScalePercent: Int = 100,
    val keycapStyle: KeycapStyle = KeycapStyle.FLAT,
    val extraKeysPages: Int = 2,
    val marginMode: MarginMode = MarginMode.FOLLOW_PROPERTIES,
    val marginHorizontalDp: Int? = null,
    val marginVerticalDp: Int? = null,
    val paletteTrigger: PaletteTrigger = PaletteTrigger.BOTH,
    val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val cornerRadiusDp: Int = LayoutLimits.MAX_CORNER_RADIUS_DP,
    val outlineColor: Int? = null,
    val cornerTransparencyPercent: Int = 0,
)

/** Everything the app-wide customization layer needs at once. */
data class AppCustomization(
    val chrome: ChromeThemeSettings = ChromeThemeSettings(),
    val layout: LayoutSettings = LayoutSettings(),
    val statusIndicator: StatusIndicatorSettings = StatusIndicatorSettings(),
)

/** Bounds shared by the store, the UI, and the shell. */
object LayoutLimits {
    const val MIN_EXTRA_KEYS_SCALE = 80
    const val MAX_EXTRA_KEYS_SCALE = 140
    const val MAX_MARGIN_DP = 64

    /** Highest background transparency the corner controls accept; icons and labels stay solid. */
    const val MAX_CORNER_TRANSPARENCY_PERCENT = 100

    /** Largest corner radius that still changes a 48dp control; above half the side it is wasted. */
    const val MAX_CORNER_RADIUS_DP = 24
}

/** Clamps every layout value to a range the UI can render. */
fun LayoutSettings.sanitized(): LayoutSettings = copy(
    visibleSessionActions = visibleSessionActions.distinct(),
    extraKeysScalePercent = extraKeysScalePercent.coerceIn(
        LayoutLimits.MIN_EXTRA_KEYS_SCALE,
        LayoutLimits.MAX_EXTRA_KEYS_SCALE,
    ),
    extraKeysPages = extraKeysPages.coerceIn(1, 2),
    marginHorizontalDp = marginHorizontalDp?.coerceIn(0, LayoutLimits.MAX_MARGIN_DP),
    marginVerticalDp = marginVerticalDp?.coerceIn(0, LayoutLimits.MAX_MARGIN_DP),
    cornerRadiusDp = cornerRadiusDp.coerceIn(0, LayoutLimits.MAX_CORNER_RADIUS_DP),
    outlineColor = outlineColor?.let { it or 0xFF000000.toInt() },
    cornerTransparencyPercent = cornerTransparencyPercent.coerceIn(
        0,
        LayoutLimits.MAX_CORNER_TRANSPARENCY_PERCENT,
    ),
)

/** Forces the accent to opaque ARGB so the palette math never sees a translucent color. */
fun ChromeThemeSettings.sanitized(): ChromeThemeSettings = copy(
    accent = accent?.let { it or 0xFF000000.toInt() },
)

/** Clamps both halves without dropping a value. */
fun AppCustomization.sanitized(): AppCustomization = copy(
    chrome = chrome.sanitized(),
    layout = layout.sanitized(),
    statusIndicator = statusIndicator.sanitized(),
)

/** The `night-mode` property spelling of a resolved mode. */
fun AppearanceMode.nightModeName(): String = when (this) {
    AppearanceMode.LIGHT -> "false"
    AppearanceMode.DARK -> "true"
    AppearanceMode.SYSTEM -> "system"
}

/** Readable mode label used in the copied Help diagnostics summary. */
fun AppearanceMode.diagnosticsLabel(): String = when (this) {
    AppearanceMode.LIGHT -> "light"
    AppearanceMode.DARK -> "dark"
    AppearanceMode.SYSTEM -> "system"
}
