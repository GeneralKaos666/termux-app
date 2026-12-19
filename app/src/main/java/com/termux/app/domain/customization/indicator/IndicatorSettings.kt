package com.termux.app.domain.customization.indicator

/** Where the indicator card rests inside the safe area. */
enum class IndicatorAnchor {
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

/** Terminal session life-cycle events that can show the indicator. */
enum class IndicatorEvent {
    SWITCH,
    CREATED,
    CLOSED,
    EXITED,
    TITLE_CHANGED,
    BELL,
}

/** Per-event switches for the indicator. */
data class IndicatorTriggers(
    val switch: Boolean = true,
    val created: Boolean = false,
    val closed: Boolean = false,
    val exited: Boolean = true,
    val titleChanged: Boolean = true,
    val bell: Boolean = false,
)

/** User-tunable appearance and behavior of the session indicator. */
data class IndicatorSettings(
    val enabled: Boolean = true,
    val template: String = "[{index}] {name}",
    val triggers: IndicatorTriggers = IndicatorTriggers(),
    val anchor: IndicatorAnchor = IndicatorAnchor.TOP_CENTER,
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
    val multiline: Boolean = true,
)

/** One session event captured for rendering. */
data class IndicatorPayload(
    val index: Int,
    val id: Int,
    val count: Int,
    val name: String?,
    val title: String?,
    val cwd: String?,
    val event: IndicatorEvent,
    val timestampMs: Long,
)

/** Bounds shared by the indicator settings UI, store, and overlay. */
object IndicatorLimits {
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

/** Whether the trigger flags allow [event] to show the indicator. */
fun IndicatorTriggers.allows(event: IndicatorEvent): Boolean = when (event) {
    IndicatorEvent.SWITCH -> switch
    IndicatorEvent.CREATED -> created
    IndicatorEvent.CLOSED -> closed
    IndicatorEvent.EXITED -> exited
    IndicatorEvent.TITLE_CHANGED -> titleChanged
    IndicatorEvent.BELL -> bell
}

/** Clamps every indicator value to a range the store and overlay support. */
fun IndicatorSettings.sanitized(): IndicatorSettings = copy(
    template = template.take(IndicatorLimits.MAX_TEMPLATE_LENGTH),
    offsetXdp = offsetXdp.coerceIn(IndicatorLimits.MIN_OFFSET_DP, IndicatorLimits.MAX_OFFSET_DP),
    offsetYdp = offsetYdp.coerceIn(IndicatorLimits.MIN_OFFSET_DP, IndicatorLimits.MAX_OFFSET_DP),
    maxWidthPercent = maxWidthPercent.coerceIn(
        IndicatorLimits.MIN_MAX_WIDTH_PERCENT,
        IndicatorLimits.MAX_MAX_WIDTH_PERCENT,
    ),
    textSizeSp = textSizeSp.coerceIn(
        IndicatorLimits.MIN_TEXT_SIZE_SP,
        IndicatorLimits.MAX_TEXT_SIZE_SP,
    ),
    paddingHorizontalDp = paddingHorizontalDp.coerceIn(
        IndicatorLimits.MIN_PADDING_DP,
        IndicatorLimits.MAX_PADDING_DP,
    ),
    paddingVerticalDp = paddingVerticalDp.coerceIn(
        IndicatorLimits.MIN_PADDING_DP,
        IndicatorLimits.MAX_PADDING_DP,
    ),
    backgroundArgb = backgroundArgb?.let { it or 0xFF000000.toInt() },
    textArgb = textArgb?.let { it or 0xFF000000.toInt() },
    opacityPercent = opacityPercent.coerceIn(
        IndicatorLimits.MIN_OPACITY_PERCENT,
        IndicatorLimits.MAX_OPACITY_PERCENT,
    ),
    cornerRadiusDp = cornerRadiusDp.coerceIn(
        IndicatorLimits.MIN_CORNER_RADIUS_DP,
        IndicatorLimits.MAX_CORNER_RADIUS_DP,
    ),
    borderWidthDp = borderWidthDp.coerceIn(
        IndicatorLimits.MIN_BORDER_WIDTH_DP,
        IndicatorLimits.MAX_BORDER_WIDTH_DP,
    ),
    borderArgb = borderArgb?.let { it or 0xFF000000.toInt() },
    durationMs = durationMs.coerceIn(IndicatorLimits.MIN_DURATION_MS, IndicatorLimits.MAX_DURATION_MS),
)

/** Event gate: legacy master off, then settings enable, then the event trigger. */
fun shouldShowIndicator(event: IndicatorEvent, settings: IndicatorSettings, legacyDisabled: Boolean): Boolean =
    !legacyDisabled && settings.enabled && settings.triggers.allows(event)
