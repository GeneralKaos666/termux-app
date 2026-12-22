package com.termux.app.domain.customization.component

import com.termux.app.domain.customization.ChromePalette
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.sanitized
import kotlin.math.roundToInt

/** A part style with every token resolved to a concrete value. */
data class ResolvedPartStyle(
    val fill: Int,
    val content: Int,
    val outline: Int,
    val outlineWidthDp: Int,
    val transparencyPercent: Int,
    val cornerStyle: CornerStyle,
    val cornerRadiusDp: Int,
    val size: Float,
)

/** The part fill with [transparencyPercent] applied on top of the fill's own alpha. */
fun ResolvedPartStyle.backgroundArgb(): Int {
    val fillAlpha = (fill ushr 24) and 0xFF
    val alpha = (fillAlpha * (1f - transparencyPercent / 100f)).roundToInt().coerceIn(0, 255)
    return (fill and 0x00FFFFFF) or (alpha shl 24)
}

/** Resolved style for every session-bar part. */
data class ResolvedSessionBarStyle(
    val bar: ResolvedPartStyle,
    val tabActive: ResolvedPartStyle,
    val tabInactive: ResolvedPartStyle,
    val indicator: ResolvedPartStyle,
    val collapse: ResolvedPartStyle,
    val newSession: ResolvedPartStyle,
    val actionButton: ResolvedPartStyle,
)

/** Resolved style for every extra-keys part. */
data class ResolvedExtraKeysStyle(
    val bar: ResolvedPartStyle,
    val keyNormal: ResolvedPartStyle,
    val keyModifier: ResolvedPartStyle,
    val keyModifierActive: ResolvedPartStyle,
    val keyPressed: ResolvedPartStyle,
    val keyPopup: ResolvedPartStyle,
    val writingField: ResolvedPartStyle,
    val snippetChip: ResolvedPartStyle,
    val pageDots: ResolvedPartStyle,
)

/** Both component style trees resolved against the current palette and layout. */
data class ResolvedComponentStyles(
    val sessionBar: ResolvedSessionBarStyle,
    val extraKeys: ResolvedExtraKeysStyle,
)

private const val DEFAULT_OUTLINE_WIDTH_DP = 1
private const val TRANSPARENT_FILL = 0x00000000

private fun ResolvedPartStyle.merging(override: PartStyle, part: ComponentPart): ResolvedPartStyle {
    val tokens = override.sanitized(part)
    return copy(
        fill = tokens.fill ?: fill,
        content = tokens.content ?: content,
        outline = tokens.outline ?: outline,
        outlineWidthDp = tokens.outlineWidthDp ?: outlineWidthDp,
        transparencyPercent = tokens.transparencyPercent ?: transparencyPercent,
        cornerStyle = tokens.cornerStyle ?: cornerStyle,
        cornerRadiusDp = tokens.cornerRadiusDp ?: cornerRadiusDp,
        size = tokens.size ?: size,
    )
}

private fun resolvePart(
    part: ComponentPart,
    inherited: ResolvedPartStyle,
    override: PartStyle,
): ResolvedPartStyle = inherited.merging(override, part)

/** Layers a per-control override over the already-resolved base part style. */
fun resolveControlStyle(base: ResolvedPartStyle, override: PartStyle?): ResolvedPartStyle {
    if (override == null) return base
    return base.merging(override, ComponentPart.SESSION_CONTROL)
}

private fun inheritedBase(
    layout: LayoutSettings,
    chrome: ChromePalette,
    fill: Int,
    content: Int,
    size: Float,
): ResolvedPartStyle {
    val outline = layout.outlineColor ?: chrome.outlineVariant
    return ResolvedPartStyle(
        fill = fill,
        content = content,
        outline = outline,
        outlineWidthDp = DEFAULT_OUTLINE_WIDTH_DP,
        transparencyPercent = layout.cornerTransparencyPercent,
        cornerStyle = layout.cornerStyle,
        cornerRadiusDp = layout.cornerRadiusDp,
        size = size,
    )
}

/** Resolves both bars, applying each non-null override token over the inherited default. */
fun resolveComponentStyles(
    chrome: ChromePalette,
    layout: LayoutSettings,
    customization: ComponentCustomization,
): ResolvedComponentStyles {
    val cleanLayout = layout.sanitized()
    val cleanCustom = customization.sanitized()

    val sessionBase = { fill: Int, content: Int, size: Float ->
        inheritedBase(cleanLayout, chrome, fill, content, size)
    }
    val sessionStyle = cleanCustom.sessionBar.style
    val sessionBar = ResolvedSessionBarStyle(
        bar = resolvePart(
            ComponentPart.SESSION_BAR,
            sessionBase(chrome.surface, chrome.onSurfaceVariant, 48f),
            sessionStyle.bar,
        ),
        tabActive = resolvePart(
            ComponentPart.SESSION_TAB_ACTIVE,
            sessionBase(chrome.secondaryContainer, chrome.onSecondaryContainer, 12f),
            sessionStyle.tabActive,
        ),
        tabInactive = resolvePart(
            ComponentPart.SESSION_TAB_INACTIVE,
            sessionBase(TRANSPARENT_FILL, chrome.onSurfaceVariant, 12f),
            sessionStyle.tabInactive,
        ),
        indicator = resolvePart(
            ComponentPart.SESSION_INDICATOR,
            sessionBase(chrome.onSurfaceVariant, chrome.onSurfaceVariant, 1f),
            sessionStyle.indicator,
        ),
        collapse = resolvePart(
            ComponentPart.SESSION_CONTROL,
            sessionBase(chrome.surfaceVariant, chrome.onSurfaceVariant, 24f),
            sessionStyle.collapse,
        ),
        newSession = resolvePart(
            ComponentPart.SESSION_CONTROL,
            sessionBase(chrome.surfaceVariant, chrome.onSurfaceVariant, 24f),
            sessionStyle.newSession,
        ),
        actionButton = resolvePart(
            ComponentPart.SESSION_CONTROL,
            sessionBase(chrome.surfaceVariant, chrome.onSurfaceVariant, 24f),
            sessionStyle.actionButton,
        ),
    )

    val extraBase = { size: Float ->
        inheritedBase(cleanLayout, chrome, chrome.surface, chrome.onSurface, size)
    }
    val extraStyle = cleanCustom.extraKeys.style
    // Key roles inherit from the more general role so a normal-key change carries to modifier caps
    // unless that role overrides the token; every role still falls back to the layout and palette.
    val keyNormal = resolvePart(ComponentPart.EXTRA_KEY_NORMAL, extraBase(14f), extraStyle.keyNormal)
    val keyModifier = resolvePart(ComponentPart.EXTRA_KEY_MODIFIER, keyNormal, extraStyle.keyModifier)
    val keyModifierActive = resolvePart(
        ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE,
        keyModifier,
        extraStyle.keyModifierActive,
    )
    val keyPressed = resolvePart(ComponentPart.EXTRA_KEY_PRESSED, keyNormal, extraStyle.keyPressed)
    val keyPopup = resolvePart(ComponentPart.EXTRA_KEY_POPUP, keyNormal, extraStyle.keyPopup)
    val extraKeys = ResolvedExtraKeysStyle(
        bar = resolvePart(ComponentPart.EXTRA_BAR, extraBase(0f), extraStyle.bar),
        keyNormal = keyNormal,
        keyModifier = keyModifier,
        keyModifierActive = keyModifierActive,
        keyPressed = keyPressed,
        keyPopup = keyPopup,
        writingField = resolvePart(ComponentPart.EXTRA_WRITING_FIELD, extraBase(56f), extraStyle.writingField),
        snippetChip = resolvePart(ComponentPart.EXTRA_SNIPPET_CHIP, extraBase(14f), extraStyle.snippetChip),
        pageDots = resolvePart(
            ComponentPart.EXTRA_PAGE_DOTS,
            ResolvedPartStyle(
                fill = chrome.surfaceVariant,
                content = chrome.primary,
                outline = chrome.onSurfaceVariant,
                outlineWidthDp = 0,
                transparencyPercent = 8,
                cornerStyle = CornerStyle.ROUNDED,
                cornerRadiusDp = 24,
                size = 5f,
            ),
            extraStyle.pageDots,
        ),
    )

    return ResolvedComponentStyles(sessionBar, extraKeys)
}
