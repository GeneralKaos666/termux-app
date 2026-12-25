package com.termux.app.domain.customization.component

import com.termux.app.domain.snippets.isValidSnippetId

/** Aggregate customization for both component bars. */
data class ComponentCustomization(
    val sessionBar: SessionBarCustomization = SessionBarCustomization(),
    val extraKeys: ExtraKeysCustomization = ExtraKeysCustomization(),
)

/** Bounds shared by sanitization, validation and the editor UI. */
object ComponentLimits {
    const val MAX_TRANSPARENCY_PERCENT = 100
    const val MAX_OUTLINE_WIDTH_DP = 4
    const val MAX_CORNER_RADIUS_DP = 24

    const val MAX_LABEL_LENGTH = 32
    const val MAX_PAYLOAD_LENGTH = 4096
    const val MAX_ENABLED_CONTROLS_PER_SLOT = 3
    const val MAX_ENABLED_CONTROLS_TOTAL = 6

    const val MAX_KEY_VALUE_LENGTH = 64
    const val MAX_KEY_LABEL_LENGTH = 8
    const val MAX_KEY_ROWS = 4
    const val MAX_KEYS_PER_ROW = 8
}

val ComponentPart.sizeRange: ClosedFloatingPointRange<Float>?
    get() = when (this) {
        ComponentPart.SESSION_BAR -> 48f..72f
        ComponentPart.SESSION_TAB_ACTIVE,
        ComponentPart.SESSION_TAB_INACTIVE -> 4f..16f
        ComponentPart.SESSION_INDICATOR -> 1f..6f
        ComponentPart.SESSION_CONTROL -> 16f..32f
        ComponentPart.EXTRA_BAR,
        ComponentPart.EXTRA_KEY_POPUP -> null
        ComponentPart.EXTRA_KEY_NORMAL,
        ComponentPart.EXTRA_KEY_MODIFIER,
        ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE,
        ComponentPart.EXTRA_KEY_PRESSED -> 10f..20f
        ComponentPart.EXTRA_WRITING_FIELD -> 48f..72f
        ComponentPart.EXTRA_SNIPPET_CHIP -> 10f..18f
        ComponentPart.EXTRA_PAGE_DOTS -> 2f..8f
    }

private fun Int.opaque(): Int = this or 0xFF000000.toInt()

/** Clamps each set token, forces opaque colours and drops unsupported sizes/backgrounds. */
fun PartStyle.sanitized(part: ComponentPart): PartStyle {
    val clamped = copy(
        fill = fill?.opaque(),
        content = content?.opaque(),
        outline = outline?.opaque(),
        outlineWidthDp = outlineWidthDp?.coerceIn(0, ComponentLimits.MAX_OUTLINE_WIDTH_DP),
        transparencyPercent = transparencyPercent?.coerceIn(0, ComponentLimits.MAX_TRANSPARENCY_PERCENT),
        cornerRadiusDp = cornerRadiusDp?.coerceIn(0, ComponentLimits.MAX_CORNER_RADIUS_DP),
        size = part.sizeRange?.let { range ->
            size?.takeIf { it.isFinite() }?.coerceIn(range.start, range.endInclusive)
        },
    )
    return if (part == ComponentPart.EXTRA_PAGE_DOTS) {
        // Page dots are always transparent and have no background or corner treatment to customize.
        clamped.copy(
            fill = null,
            outlineWidthDp = null,
            transparencyPercent = null,
            cornerStyle = null,
            cornerRadiusDp = null,
        )
    } else {
        clamped
    }
}

private fun SessionBarStyle.sanitized(): SessionBarStyle = SessionBarStyle(
    bar = bar.sanitized(ComponentPart.SESSION_BAR),
    tabActive = tabActive.sanitized(ComponentPart.SESSION_TAB_ACTIVE),
    tabInactive = tabInactive.sanitized(ComponentPart.SESSION_TAB_INACTIVE),
    indicator = indicator.sanitized(ComponentPart.SESSION_INDICATOR),
    collapse = collapse.sanitized(ComponentPart.SESSION_CONTROL),
    newSession = newSession.sanitized(ComponentPart.SESSION_CONTROL),
    actionButton = actionButton.sanitized(ComponentPart.SESSION_CONTROL),
)

private fun String.trimmedOrNull(): String? = trim().takeIf { it.isNotEmpty() }

private fun sanitizeAction(action: SessionBarAction): SessionBarAction? = when (action) {
    SessionBarAction.Collapse,
    SessionBarAction.NewSession,
    SessionBarAction.NewFloat,
    SessionBarAction.OpenPalette -> action
    is SessionBarAction.SendText -> action.text.trim().takeIf { it.isNotEmpty() }
        ?.let { SessionBarAction.SendText(it.take(ComponentLimits.MAX_PAYLOAD_LENGTH), action.submit) }
    is SessionBarAction.RunCommand -> action.command.trim().takeIf { it.isNotEmpty() }
        ?.let { SessionBarAction.RunCommand(it.take(ComponentLimits.MAX_PAYLOAD_LENGTH)) }
    is SessionBarAction.InsertSnippet -> action.snippetId.trim().takeIf(::isValidSnippetId)
        ?.let { SessionBarAction.InsertSnippet(it, action.submit) }
}

private fun SessionBarControl.sanitized(): SessionBarControl? {
    val cleanId = id.trim()
    if (cleanId.isEmpty()) return null
    val cleanAction = sanitizeAction(action) ?: return null
    return copy(
        id = cleanId,
        action = cleanAction,
        label = label?.trimmedOrNull()?.take(ComponentLimits.MAX_LABEL_LENGTH),
        style = style?.sanitized(ComponentPart.SESSION_CONTROL),
    )
}

private fun List<SessionBarControl>.capEnabled(): List<SessionBarControl> {
    val perSlot = mutableMapOf<SessionBarSlot, Int>()
    var total = 0
    return map { control ->
        if (!control.enabled) return@map control
        val slotCount = perSlot[control.slot] ?: 0
        if (slotCount >= ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT ||
            total >= ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
        ) {
            control.copy(enabled = false)
        } else {
            perSlot[control.slot] = slotCount + 1
            total += 1
            control
        }
    }
}

/** Sanitizes a control list, dropping invalid entries and applying the enable caps. */
internal fun List<SessionBarControl>.sanitizedControls(): List<SessionBarControl> =
    mapNotNull { it.sanitized() }.capEnabled()

private fun SessionStatusAppearance.sanitized(): SessionStatusAppearance = copy(
    color = color?.opaque(),
)

private fun SessionStatusCustomization.sanitized(): SessionStatusCustomization = SessionStatusCustomization(
    idle = idle.sanitized(),
    busy = busy.sanitized(),
    unseen = unseen.sanitized(),
    exited = exited.sanitized(),
    error = error.sanitized(),
)

/** Sanitizes session-bar styles, controls and status icons; null controls stay null. */
fun SessionBarCustomization.sanitized(): SessionBarCustomization = copy(
    style = style.sanitized(),
    controls = controls?.sanitizedControls(),
    status = status.sanitized(),
)

private fun ExtraKeysStyle.sanitized(): ExtraKeysStyle = ExtraKeysStyle(
    bar = bar.sanitized(ComponentPart.EXTRA_BAR),
    keyNormal = keyNormal.sanitized(ComponentPart.EXTRA_KEY_NORMAL),
    keyModifier = keyModifier.sanitized(ComponentPart.EXTRA_KEY_MODIFIER),
    keyModifierActive = keyModifierActive.sanitized(ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE),
    keyPressed = keyPressed.sanitized(ComponentPart.EXTRA_KEY_PRESSED),
    keyPopup = keyPopup.sanitized(ComponentPart.EXTRA_KEY_POPUP),
    writingField = writingField.sanitized(ComponentPart.EXTRA_WRITING_FIELD),
    snippetChip = snippetChip.sanitized(ComponentPart.EXTRA_SNIPPET_CHIP),
    pageDots = pageDots.sanitized(ComponentPart.EXTRA_PAGE_DOTS),
)

private fun ExtraKeySpec.sanitized(allowPopup: Boolean): ExtraKeySpec? {
    val cleanValue = value.trim().take(ComponentLimits.MAX_KEY_VALUE_LENGTH)
    if (cleanValue.isEmpty()) return null
    return ExtraKeySpec(
        value = cleanValue,
        label = label?.trimmedOrNull()?.take(ComponentLimits.MAX_KEY_LABEL_LENGTH),
        popup = if (allowPopup) popup?.sanitizedPopup() else null,
        isMacro = isMacro,
    )
}

private fun ExtraKeySpec.sanitized(): ExtraKeySpec? = sanitized(allowPopup = true)

private fun ExtraKeySpec.sanitizedPopup(): ExtraKeySpec? = sanitized(allowPopup = false)

private fun ExtraKeysPage.sanitized(): ExtraKeysPage? {
    val cleanRows = rows
        .map { row ->
            row.mapNotNull { it.sanitized() }.take(ComponentLimits.MAX_KEYS_PER_ROW)
        }
        .filter { row -> row.isNotEmpty() }
        .take(ComponentLimits.MAX_KEY_ROWS)
    return if (cleanRows.isEmpty()) null else ExtraKeysPage(cleanRows)
}

/** Sanitizes extra-keys styles and pages; empty pages become null. */
fun ExtraKeysCustomization.sanitized(): ExtraKeysCustomization = copy(
    style = style.sanitized(),
    page1 = page1?.sanitized(),
    page2 = page2?.sanitized(),
)

/** Sanitizes both component bars. */
fun ComponentCustomization.sanitized(): ComponentCustomization = copy(
    sessionBar = sessionBar.sanitized(),
    extraKeys = extraKeys.sanitized(),
)
