package com.termux.app.ui.appearance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.data.appearance.cursorColorForBackground
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.appearance.sanitizeFontWeight
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.ShellChromeState
import com.termux.app.ui.studio.StudioState
import java.io.File

/** Pending assets and cleared-page intent consumed by one Apply request. */
data class AppearanceConsumed(
    val fontSource: File? = null,
    val removeInstalledFont: Boolean = false,
    val backgroundImage: File? = null,
    val removeBackgroundImage: Boolean = false,
    val clearedExtraKeysPages: Set<Int> = emptySet(),
)

/** The last applied appearance values shared across all Appearance tabs. */
data class AppearanceSnapshot(
    val terminal: TerminalAppearance,
    val display: DisplaySettings,
    val chrome: ChromeThemeSettings,
    val layout: LayoutSettings,
    val components: ComponentCustomization,
    val showExtraKeysHandle: Boolean = true,
    val statusIndicator: StatusIndicatorSettings = StatusIndicatorSettings(),
)

/** Reads the stored display/background preferences into one settings snapshot. */
internal fun readDisplaySettings(preferences: DisplayPreferences?): DisplaySettings {
    val path = preferences?.getImagePath()
    return DisplaySettings(
        mode = preferences?.getMode() ?: TerminalBackgroundMode.SOLID,
        // File existence is verified off the main thread; the terminal read site also treats a
        // missing file as solid, so a stale path cannot blank the background.
        imagePresent = path != null,
        dim = preferences?.getDim() ?: 60,
        blur = preferences?.getBlur() ?: 0,
        opacity = preferences?.getOpacity() ?: 100,
        marginEnabled = preferences?.isMarginEnabled()
            ?: com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT,
        linkActionSheet = preferences?.isLinkActionSheetEnabled() ?: true,
        interfaceTransparency = preferences?.getInterfaceTransparency() ?: 30,
        imagePath = path,
        fit = preferences?.getFit() ?: WallpaperFit.CROP,
        tintColor = preferences?.getTintColor() ?: 0xFF000000.toInt(),
        tintAlpha = preferences?.getTintAlpha() ?: 0,
    )
}

/** The persisted outcome of the most recent Apply request. */
enum class ApplyPhase {
    IDLE,
    SAVING,
    FAILED,
}

/** One Apply validation failure request: where to scroll and how many issues to count. */
data class ComponentValidationAlert(
    val firstPath: String,
    val issueCount: Int,
    val requestId: Long,
)

/**
 * Compose-observable staged appearance edits shared by every tab.
 *
 * [applied] is the last persisted snapshot; the draft fields are what the screen shows and what
 * Apply writes. Pending font/background candidates are part of dirty state.
 */
class AppearanceState(
    initial: AppearanceSnapshot,
    studioState: StudioState = StudioState(initial.components),
) {

    var applied: AppearanceSnapshot by mutableStateOf(initial)
        private set

    var draft: TerminalAppearance by mutableStateOf(initial.terminal)
        private set

    /** Draft display values, including a staged background image candidate path. */
    var display: DisplaySettings by mutableStateOf(initial.display)

    var chrome: ChromeThemeSettings by mutableStateOf(initial.chrome)

    var layout: LayoutSettings by mutableStateOf(initial.layout)

    /** Whether the floating extra-keys chevron and its outline are shown. */
    var showExtraKeysHandle: Boolean by mutableStateOf(initial.showExtraKeysHandle)

    /** Staged session status indicator settings shared with the Status indicator tab. */
    var statusIndicator: StatusIndicatorSettings by mutableStateOf(initial.statusIndicator)

    /** Staged session-bar and extra-keys component customization shared with the Controls tab. */
    val studio: StudioState = studioState

    var pendingFontSource: File? by mutableStateOf(null)
        private set

    var removeInstalledFont: Boolean by mutableStateOf(false)
        private set

    var pendingBackgroundImage: File? by mutableStateOf(null)
        private set

    var removeBackgroundImagePending: Boolean by mutableStateOf(false)
        private set

    val isDirty: Boolean
        get() = draft != applied.terminal ||
            display != applied.display ||
            chrome != applied.chrome ||
            layout != applied.layout ||
            showExtraKeysHandle != applied.showExtraKeysHandle ||
            statusIndicator != applied.statusIndicator ||
            studio.isDirty ||
            pendingFontSource != null ||
            removeInstalledFont ||
            pendingBackgroundImage != null ||
            removeBackgroundImagePending

    /**
     * True while a disk operation (copying or validating a picked font, or writing the appearance)
     * is in flight; the screen disables the controls that would start a second one.
     */
    var busy: Boolean by mutableStateOf(false)
        private set

    /** Tracks saving progress and the inline failure state shown by the apply bar. */
    var applyPhase: ApplyPhase by mutableStateOf(ApplyPhase.IDLE)
        private set

    /** Set when Apply is blocked by invalid Controls components, so the screen can jump to them. */
    var componentValidationAlert: ComponentValidationAlert? by mutableStateOf(null)
        private set

    private var validationRequestId = 0L

    fun markBusy(value: Boolean) {
        busy = value
    }

    fun markApplySaving() {
        applyPhase = ApplyPhase.SAVING
    }

    fun markApplyFailed() {
        applyPhase = ApplyPhase.FAILED
    }

    fun markComponentValidationIssues(issues: List<ValidationIssue>) {
        val first = issues.firstOrNull() ?: return
        validationRequestId += 1
        componentValidationAlert = ComponentValidationAlert(
            firstPath = first.path,
            issueCount = issues.size,
            requestId = validationRequestId,
        )
    }

    fun stagePendingFont(source: File?) {
        pendingFontSource = source
    }

    fun markRemoveInstalledFont(value: Boolean) {
        removeInstalledFont = value
    }

    fun stagePendingBackgroundImage(candidate: File?) {
        pendingBackgroundImage = candidate
    }

    fun markRemoveBackgroundImagePending(value: Boolean) {
        removeBackgroundImagePending = value
    }

    /** Records the result of the off-main-thread file check for the stored picture. */
    fun setImagePresent(present: Boolean) {
        if (applied.display.imagePath != null && applied.display.imagePresent != present) {
            applied = applied.copy(display = applied.display.copy(imagePresent = present))
            if (display.imagePath == applied.display.imagePath) {
                display = display.copy(imagePresent = present)
            }
        }
    }

    /** Restores the default colour scheme and clears cursor style/blink overrides. */
    fun resetColoursAndCursor() {
        draft = draft.copy(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            cursorStyle = null,
            cursorBlinkRate = null,
            cursorIsDerived = false,
        )
    }

    /** Restores the default app theme and interface transparency. */
    fun resetAppTheme() {
        chrome = ChromeThemeSettings()
        display = display.copy(
            interfaceTransparency = ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT,
        )
    }

    /** Restores layout values, including terminal padding and the extra-keys chevron. */
    fun resetLayout() {
        layout = LayoutSettings()
        showExtraKeysHandle = true
    }

    /** Restores default status indicator settings in the draft. */
    fun resetStatusIndicator() {
        statusIndicator = StatusIndicatorSettings()
    }

    /** Restores default session-bar controls and style in the draft. */
    fun resetSessionBar() = studio.resetSessionBar()

    /** Clears custom extra-key pages and style in the draft. */
    fun resetExtraKeys() = studio.resetExtraKeys()

    fun clearExtraKeysPage(page: Int) = studio.clearExtraKeysPage(page)

    fun markExtraKeysPageEdited(page: Int) = studio.markExtraKeysPageEdited(page)

    fun restoreClearedExtraKeysPages(pages: Set<Int>) =
        studio.restoreExplicitlyClearedExtraKeysPages(pages)

    /** The current staged values ready for Apply. */
    fun snapshot(): AppearanceSnapshot = AppearanceSnapshot(
        terminal = draft,
        display = display,
        chrome = chrome,
        layout = layout,
        components = studio.draft,
        showExtraKeysHandle = showExtraKeysHandle,
        statusIndicator = statusIndicator,
    )

    /** Restores a saved-instance draft after Activity recreation. */
    internal fun restoreSaved(saved: SavedAppearanceDraft) {
        val pendingFont = saved.pendingFontPath?.let(::File)?.takeIf { it.isFile }
        val pendingBackground = saved.pendingBackgroundPath?.let(::File)?.takeIf { it.isFile }
        draft = if (saved.pendingFontPath != null && pendingFont == null) {
            saved.draft.copy(fontPath = applied.terminal.fontPath)
        } else {
            saved.draft
        }
        display = if (saved.pendingBackgroundPath != null && pendingBackground == null) {
            saved.display.copy(
                mode = applied.display.mode,
                imagePath = applied.display.imagePath,
                imagePresent = applied.display.imagePresent,
            )
        } else {
            saved.display
        }
        chrome = saved.chrome
        layout = saved.layout
        showExtraKeysHandle = saved.showExtraKeysHandle
        statusIndicator = saved.statusIndicator
        pendingFontSource = pendingFont
        removeInstalledFont = saved.removeInstalledFont
        pendingBackgroundImage = pendingBackground
        removeBackgroundImagePending = saved.removeBackgroundImagePending
    }

    /** Throws every draft and pending asset flag away, restoring the applied snapshot. */
    fun discard() {
        draft = applied.terminal
        display = applied.display
        chrome = applied.chrome
        layout = applied.layout
        showExtraKeysHandle = applied.showExtraKeysHandle
        statusIndicator = applied.statusIndicator
        studio.discard()
        pendingFontSource = null
        removeInstalledFont = false
        pendingBackgroundImage = null
        removeBackgroundImagePending = false
        applyPhase = ApplyPhase.IDLE
        componentValidationAlert = null
    }

    /** True when the draft or pending flags changed since [captured] and [consumed] were snapshotted. */
    fun hasDraftChangedSince(captured: AppearanceSnapshot, consumed: AppearanceConsumed): Boolean =
        snapshot() != captured ||
            pendingFontSource != consumed.fontSource ||
            removeInstalledFont != consumed.removeInstalledFont ||
            pendingBackgroundImage != consumed.backgroundImage ||
            removeBackgroundImagePending != consumed.removeBackgroundImage ||
            studio.explicitlyClearedExtraKeysPages != consumed.clearedExtraKeysPages

    /**
     * Publishes a committed snapshot. Only pending values equal to [consumed] are cleared, so a
     * candidate or flag staged while Apply was in flight survives; when [keepDraft] is true any
     * retained draft path still pointing at a consumed candidate is rewritten to the installed
     * path returned in [applied].
     */
    fun publishApplied(
        applied: AppearanceSnapshot,
        keepDraft: Boolean,
        consumed: AppearanceConsumed = AppearanceConsumed(),
    ) {
        this.applied = applied
        applyPhase = ApplyPhase.IDLE
        componentValidationAlert = null
        if (pendingFontSource == consumed.fontSource) pendingFontSource = null
        if (removeInstalledFont == consumed.removeInstalledFont) removeInstalledFont = false
        if (pendingBackgroundImage == consumed.backgroundImage) pendingBackgroundImage = null
        if (removeBackgroundImagePending == consumed.removeBackgroundImage) {
            removeBackgroundImagePending = false
        }
        studio.markApplied(applied.components, keepDraft, consumed.clearedExtraKeysPages)
        if (!keepDraft) {
            draft = applied.terminal
            display = applied.display
            chrome = applied.chrome
            layout = applied.layout
            showExtraKeysHandle = applied.showExtraKeysHandle
            statusIndicator = applied.statusIndicator
        } else {
            val consumedFont = consumed.fontSource
            if (consumedFont != null && draft.fontPath == consumedFont.absolutePath) {
                draft = draft.copy(fontPath = applied.terminal.fontPath)
            }
            val consumedImage = consumed.backgroundImage
            if (consumedImage != null && display.imagePath == consumedImage.absolutePath) {
                display = display.copy(
                    imagePath = applied.display.imagePath,
                    imagePresent = applied.display.imagePresent,
                )
            }
        }
    }

    fun setForeground(color: Int) {
        draft = draft.copy(colors = draft.colors.copy(foreground = color))
    }

    fun setBackground(color: Int) {
        val colors = draft.colors
        draft = draft.copy(
            colors = colors.copy(
                background = color,
                cursor = if (draft.cursorIsDerived) cursorColorForBackground(color) else colors.cursor,
            ),
        )
    }

    fun setCursorColor(color: Int) {
        draft = draft.copy(
            colors = draft.colors.copy(cursor = color),
            cursorIsDerived = false,
        )
    }

    fun setAnsiColor(index: Int, color: Int) {
        require(index in 0 until INDEXED_COLOR_COUNT) { "indexed color index out of range: $index" }
        val ansi = draft.colors.ansi.toMutableList()
        ansi[index] = color
        draft = draft.copy(colors = draft.colors.copy(ansi = ansi))
    }

    fun setColors(colors: TerminalColorSet) {
        draft = draft.copy(colors = colors, cursorIsDerived = false)
    }

    fun setFontPath(path: String?) {
        draft = draft.copy(fontPath = path)
    }

    fun setFontSize(size: Int) {
        draft = draft.copy(fontSize = size)
    }

    /** Stages a cursor shape, or `null` to clear the override and follow `termux.properties`. */
    fun setCursorStyle(style: CursorStyle?) {
        draft = draft.copy(cursorStyle = style)
    }

    /** Stages a blink rate, or `null` to clear the override and follow `termux.properties`. */
    fun setCursorBlinkRate(rate: Int?) {
        draft = draft.copy(cursorBlinkRate = rate?.let(CursorBlink::sanitize))
    }

    fun setLigatures(enabled: Boolean) {
        draft = draft.copy(ligatures = enabled)
    }

    fun setFontWeight(weight: Int) {
        draft = draft.copy(fontWeight = sanitizeFontWeight(weight))
    }

    /** Number of Appearance sections whose draft differs from the applied snapshot. */
    fun changedSectionCount(): Int {
        val appliedDisplay = applied.display
        val terminal = applied.terminal
        val colorsChanged = draft.colors != terminal.colors
        val count = listOf(
            colorsChanged,
            colorsChanged || draft.cursorIsDerived != terminal.cursorIsDerived,
            draft.fontPath != terminal.fontPath ||
                draft.fontSize != terminal.fontSize ||
                draft.fontWeight != terminal.fontWeight ||
                draft.ligatures != terminal.ligatures ||
                pendingFontSource != null || removeInstalledFont,
            draft.cursorStyle != terminal.cursorStyle || draft.cursorBlinkRate != terminal.cursorBlinkRate,
            display.mode != appliedDisplay.mode ||
                display.imagePath != appliedDisplay.imagePath ||
                display.imagePresent != appliedDisplay.imagePresent ||
                display.fit != appliedDisplay.fit ||
                display.tintColor != appliedDisplay.tintColor ||
                display.tintAlpha != appliedDisplay.tintAlpha ||
                display.dim != appliedDisplay.dim ||
                display.blur != appliedDisplay.blur ||
                display.opacity != appliedDisplay.opacity ||
                pendingBackgroundImage != null || removeBackgroundImagePending,
            display.marginEnabled != appliedDisplay.marginEnabled ||
                layout.marginMode != applied.layout.marginMode ||
                layout.marginHorizontalDp != applied.layout.marginHorizontalDp ||
                layout.marginVerticalDp != applied.layout.marginVerticalDp,
            display.linkActionSheet != appliedDisplay.linkActionSheet,
            chrome.source != applied.chrome.source,
            chrome.mode != applied.chrome.mode,
            chrome.presetName != applied.chrome.presetName || chrome.accent != applied.chrome.accent,
            display.interfaceTransparency != appliedDisplay.interfaceTransparency,
            layout.sessionBarPlacement != applied.layout.sessionBarPlacement ||
                layout.sessionBarDensity != applied.layout.sessionBarDensity ||
                layout.visibleSessionActions != applied.layout.visibleSessionActions,
            layout.extraKeysScalePercent != applied.layout.extraKeysScalePercent ||
                layout.keycapStyle != applied.layout.keycapStyle ||
                layout.extraKeysPages != applied.layout.extraKeysPages ||
                showExtraKeysHandle != applied.showExtraKeysHandle,
            layout.paletteTrigger != applied.layout.paletteTrigger,
            layout.bubbleSize != applied.layout.bubbleSize,
            layout.cornerStyle != applied.layout.cornerStyle ||
                layout.cornerRadiusDp != applied.layout.cornerRadiusDp ||
                layout.outlineColor != applied.layout.outlineColor ||
                layout.cornerTransparencyPercent != applied.layout.cornerTransparencyPercent,
            statusIndicator.enabled != applied.statusIndicator.enabled ||
                statusIndicator.triggers != applied.statusIndicator.triggers,
            statusIndicator.template != applied.statusIndicator.template ||
                statusIndicator.showIcon != applied.statusIndicator.showIcon ||
                statusIndicator.showEventGlyph != applied.statusIndicator.showEventGlyph ||
                statusIndicator.iconGlyph != applied.statusIndicator.iconGlyph ||
                statusIndicator.eventGlyphSet != applied.statusIndicator.eventGlyphSet ||
                statusIndicator.multiline != applied.statusIndicator.multiline,
            statusIndicator.anchor != applied.statusIndicator.anchor ||
                statusIndicator.offsetXdp != applied.statusIndicator.offsetXdp ||
                statusIndicator.offsetYdp != applied.statusIndicator.offsetYdp,
            statusIndicator.maxWidthPercent != applied.statusIndicator.maxWidthPercent ||
                statusIndicator.textSizeSp != applied.statusIndicator.textSizeSp ||
                statusIndicator.paddingHorizontalDp != applied.statusIndicator.paddingHorizontalDp ||
                statusIndicator.paddingVerticalDp != applied.statusIndicator.paddingVerticalDp ||
                statusIndicator.opacityPercent != applied.statusIndicator.opacityPercent ||
                statusIndicator.cornerRadiusDp != applied.statusIndicator.cornerRadiusDp ||
                statusIndicator.borderWidthDp != applied.statusIndicator.borderWidthDp ||
                statusIndicator.durationMs != applied.statusIndicator.durationMs ||
                statusIndicator.backgroundArgb != applied.statusIndicator.backgroundArgb ||
                statusIndicator.textArgb != applied.statusIndicator.textArgb ||
                statusIndicator.borderArgb != applied.statusIndicator.borderArgb ||
                statusIndicator.shadow != applied.statusIndicator.shadow ||
                statusIndicator.animate != applied.statusIndicator.animate,
            studio.draft.sessionBar != applied.components.sessionBar,
            studio.draft.extraKeys != applied.components.extraKeys,
        ).count { it }
        return count.coerceAtLeast(if (isDirty) 1 else 0)
    }
}
