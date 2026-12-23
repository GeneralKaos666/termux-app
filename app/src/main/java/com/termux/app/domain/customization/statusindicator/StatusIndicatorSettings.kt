package com.termux.app.domain.customization.statusindicator

/** Where the status indicator card rests inside the safe area. */
enum class StatusIndicatorAnchor {
    TOP_START,
    TOP_CENTER,
    TOP_END,
    CENTER_START,
    CENTER,
    CENTER_END,
    BOTTOM_START,
    BOTTOM_CENTER,
    BOTTOM_END,
}

/** Leading session icon glyph choices. */
enum class StatusIndicatorIconGlyph {
    TERMINAL,
    PROMPT,
    HASH,
    BELL,
    SPARKLE,
}

/** Bundled glyph families for the per-event indicator icon. */
enum class StatusIndicatorEventGlyphSet {
    STANDARD,
    ALTERNATE,
}

/** Terminal session life-cycle events that can show the status indicator. */
enum class StatusIndicatorEvent {
    SWITCH,
    CREATED,
    CLOSED,
    EXITED,
    TITLE_CHANGED,
    BELL,
}

/** Per-event switches for the status indicator. */
data class StatusIndicatorTriggers(
    val switch: Boolean = true,
    val created: Boolean = false,
    val closed: Boolean = false,
    val exited: Boolean = true,
    val titleChanged: Boolean = true,
    val bell: Boolean = false,
)

/** User-tunable appearance and behavior of the session status indicator. */
data class StatusIndicatorSettings(
    val enabled: Boolean = true,
    val template: String = "[{index}] {name}",
    val triggers: StatusIndicatorTriggers = StatusIndicatorTriggers(),
    val anchor: StatusIndicatorAnchor = StatusIndicatorAnchor.TOP_CENTER,
    val offsetXdp: Int = 0,
    val offsetYdp: Int = 0,
    val maxWidthPercent: Int = 90,
    val textSizeSp: Int = 14,
    val paddingHorizontalDp: Int = 16,
    val paddingVerticalDp: Int = 8,
    val backgroundArgb: Int? = null,
    val textArgb: Int? = null,
    val opacityPercent: Int = 100,
    val cornerRadiusDp: Int = 24,
    val borderWidthDp: Int = 0,
    val borderArgb: Int? = null,
    val shadow: Boolean = true,
    val durationMs: Int = 2000,
    val animate: Boolean = true,
    val showIcon: Boolean = true,
    val showEventGlyph: Boolean = true,
    val iconGlyph: StatusIndicatorIconGlyph = StatusIndicatorIconGlyph.TERMINAL,
    val eventGlyphSet: StatusIndicatorEventGlyphSet = StatusIndicatorEventGlyphSet.STANDARD,
    val multiline: Boolean = true,
)

/** One session event captured for rendering. */
data class StatusIndicatorPayload(
    val index: Int,
    val id: Int,
    val count: Int,
    val name: String?,
    val title: String?,
    val cwd: String?,
    val event: StatusIndicatorEvent,
    val timestampMs: Long,
)

/** Bounds shared by the status indicator settings UI, store, and overlay. */
object StatusIndicatorLimits {
    const val MAX_TEMPLATE_LENGTH = 256
    const val MIN_OFFSET_DP = -64
    const val MAX_OFFSET_DP = 64
    const val MIN_MAX_WIDTH_PERCENT = 50
    const val MAX_MAX_WIDTH_PERCENT = 100
    const val MIN_TEXT_SIZE_SP = 11
    const val MAX_TEXT_SIZE_SP = 24
    const val MIN_PADDING_DP = 4
    const val MAX_PADDING_DP = 32
    const val MIN_OPACITY_PERCENT = 20
    const val MAX_OPACITY_PERCENT = 100
    const val MIN_CORNER_RADIUS_DP = 0
    const val MAX_CORNER_RADIUS_DP = 32
    const val MIN_BORDER_WIDTH_DP = 0
    const val MAX_BORDER_WIDTH_DP = 4
    const val MIN_DURATION_MS = 500
    const val MAX_DURATION_MS = 8000
    const val OUTPUT_MAX_LINES = 4
    const val OUTPUT_MAX_CHARS = 256
    const val RESTING_INSET_DP = 12
}

/** Whether the trigger flags allow [event] to show the status indicator. */
fun StatusIndicatorTriggers.allows(event: StatusIndicatorEvent): Boolean = when (event) {
    StatusIndicatorEvent.SWITCH -> switch
    StatusIndicatorEvent.CREATED -> created
    StatusIndicatorEvent.CLOSED -> closed
    StatusIndicatorEvent.EXITED -> exited
    StatusIndicatorEvent.TITLE_CHANGED -> titleChanged
    StatusIndicatorEvent.BELL -> bell
}

/** Clamps every status indicator value to a range the store and overlay support. */
fun StatusIndicatorSettings.sanitized(): StatusIndicatorSettings = copy(
    template = template.take(StatusIndicatorLimits.MAX_TEMPLATE_LENGTH),
    offsetXdp = offsetXdp.coerceIn(StatusIndicatorLimits.MIN_OFFSET_DP, StatusIndicatorLimits.MAX_OFFSET_DP),
    offsetYdp = offsetYdp.coerceIn(StatusIndicatorLimits.MIN_OFFSET_DP, StatusIndicatorLimits.MAX_OFFSET_DP),
    maxWidthPercent = maxWidthPercent.coerceIn(
        StatusIndicatorLimits.MIN_MAX_WIDTH_PERCENT,
        StatusIndicatorLimits.MAX_MAX_WIDTH_PERCENT,
    ),
    textSizeSp = textSizeSp.coerceIn(
        StatusIndicatorLimits.MIN_TEXT_SIZE_SP,
        StatusIndicatorLimits.MAX_TEXT_SIZE_SP,
    ),
    paddingHorizontalDp = paddingHorizontalDp.coerceIn(
        StatusIndicatorLimits.MIN_PADDING_DP,
        StatusIndicatorLimits.MAX_PADDING_DP,
    ),
    paddingVerticalDp = paddingVerticalDp.coerceIn(
        StatusIndicatorLimits.MIN_PADDING_DP,
        StatusIndicatorLimits.MAX_PADDING_DP,
    ),
    backgroundArgb = backgroundArgb?.let { it or 0xFF000000.toInt() },
    textArgb = textArgb?.let { it or 0xFF000000.toInt() },
    opacityPercent = opacityPercent.coerceIn(
        StatusIndicatorLimits.MIN_OPACITY_PERCENT,
        StatusIndicatorLimits.MAX_OPACITY_PERCENT,
    ),
    cornerRadiusDp = cornerRadiusDp.coerceIn(
        StatusIndicatorLimits.MIN_CORNER_RADIUS_DP,
        StatusIndicatorLimits.MAX_CORNER_RADIUS_DP,
    ),
    borderWidthDp = borderWidthDp.coerceIn(
        StatusIndicatorLimits.MIN_BORDER_WIDTH_DP,
        StatusIndicatorLimits.MAX_BORDER_WIDTH_DP,
    ),
    borderArgb = borderArgb?.let { it or 0xFF000000.toInt() },
    durationMs = durationMs.coerceIn(StatusIndicatorLimits.MIN_DURATION_MS, StatusIndicatorLimits.MAX_DURATION_MS),
)

/** Event gate: legacy master off, then settings enable, then the event trigger. */
fun shouldShowStatusIndicator(event: StatusIndicatorEvent, settings: StatusIndicatorSettings, legacyDisabled: Boolean): Boolean =
    !legacyDisabled && settings.enabled && settings.triggers.allows(event)
