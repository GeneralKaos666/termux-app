package com.termux.app.ui.appearance

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.decodeSampledBitmap
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.LayoutLimits
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.snippets.Snippet
import com.termux.app.data.WallpaperSource
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.studio.DefaultExtraKeysSourceSnapshot
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion
import java.io.File

/** The five panes of the Appearance hub. */
internal enum class AppearanceTab {
    TERMINAL,
    INTERFACE,
    LAYOUT,
    STATUS_INDICATOR,
    BAR_KEYS,
}

/**
 * State holder behind the appearance screen.
 *
 * Edits live in [AppearanceState] drafts shared by all tabs; a picked font or background image is
 * held as a staged candidate. Nothing is written to `colors.properties`, `font.ttf`, display
 * preferences or customization stores until Apply. [previewFontFile] is the file the preview
 * should render with the staged font.
 */
class AppearanceController(
    private val store: AppearanceStore,
    displayPreferences: DisplayPreferences? = null,
    initialChrome: ChromeThemeSettings = ChromeThemeSettings(),
    initialLayout: LayoutSettings = LayoutSettings(),
    initialComponents: ComponentCustomization = ComponentCustomization(),
    initialShowExtraKeysHandle: Boolean = true,
    initialStatusIndicator: StatusIndicatorSettings = StatusIndicatorSettings(),
    val legacyStatusIndicatorMasterOff: Boolean = false,
) {

    val state: AppearanceState = AppearanceState(
        AppearanceSnapshot(
            terminal = store.read(),
            display = readDisplaySettings(displayPreferences),
            chrome = initialChrome,
            layout = initialLayout,
            components = initialComponents,
            showExtraKeysHandle = initialShowExtraKeysHandle,
            statusIndicator = initialStatusIndicator,
        ),
    )

    /** True when the screen holds edits the user has not applied or discarded. */
    val hasUnsavedChanges: Boolean
        get() = state.isDirty

    /**
     * The font the preview should use: the picked candidate, otherwise the installed font, or `null`
     * for the monospace fallback (including while a removal is staged).
     */
    val previewFontFile: File?
        get() = state.pendingFontSource?.takeIf { it.isFile }
            ?: if (!state.removeInstalledFont) {
                state.draft.fontPath?.let(::File)?.takeIf { it.isFile }
            } else {
                null
            }

    /**
     * The cursor the preview should draw: the staged override, or the `termux.properties`/engine
     * default when the staged appearance follows the properties file.
     */
    val previewCursorStyle: CursorStyle
        get() = state.draft.cursorStyle ?: defaultCursorStyle

    /** The shape shown by the Default cursor option when `termux.properties` governs. */
    val defaultCursorStyle: CursorStyle
        get() = store.defaultCursorStyle()

    /** Stages [source] as the font to install on the next Apply. */
    fun chooseFont(source: File) {
        state.pendingFontSource?.takeIf { it != source }?.delete()
        state.stagePendingFont(source)
        state.markRemoveInstalledFont(false)
        state.setFontPath(source.path)
    }

    /** Stages removal of the installed font (or cancels a pending font). */
    fun removeFont() {
        val pending = state.pendingFontSource
        pending?.delete()
        state.stagePendingFont(null)
        state.markRemoveInstalledFont(state.applied.terminal.fontPath != null)
        state.setFontPath(null)
    }

    /** Stages a background image candidate, replacing any previous candidate file. */
    fun stageBackgroundImage(candidate: File) {
        state.pendingBackgroundImage?.takeIf { it != candidate }?.delete()
        state.stagePendingBackgroundImage(candidate)
        state.markRemoveBackgroundImagePending(false)
        state.display = state.display.copy(
            mode = TerminalBackgroundMode.IMAGE,
            imagePath = candidate.absolutePath,
            imagePresent = true,
        )
    }

    /** Stages removal of the background image, deleting any unapplied candidate first. */
    fun removeBackgroundImage() {
        state.pendingBackgroundImage?.delete()
        state.stagePendingBackgroundImage(null)
        state.markRemoveBackgroundImagePending(state.applied.display.imagePath != null)
        state.display = state.display.copy(
            mode = TerminalBackgroundMode.SOLID,
            imagePath = null,
            imagePresent = false,
        )
    }

    /** Throws away every staged edit and deletes pending candidates. */
    fun discard() {
        state.pendingFontSource?.delete()
        state.pendingBackgroundImage?.delete()
        state.discard()
    }

    /** Publishes a committed snapshot and deletes only the candidate files Apply consumed. */
    fun publishApplied(
        applied: AppearanceSnapshot,
        keepDraft: Boolean,
        consumed: AppearanceConsumed,
    ) {
        state.publishApplied(applied, keepDraft, consumed)
        consumed.fontSource?.delete()
        consumed.backgroundImage?.delete()
    }
}

/** Isolates the draft dirty read so Appearance edits do not recompose the screen body. */
@Composable
private fun AppearanceBackHandler(
    controller: AppearanceController,
    onBackRequest: () -> Unit,
) {
    val state = controller.state
    val hasChanges by remember { derivedStateOf { controller.hasUnsavedChanges } }
    BackHandler(enabled = hasChanges || state.busy) { onBackRequest() }
}

/** Reads the derived section count in its own scope so only the apply bar recomposes per edit. */
@Composable
private fun AppearanceApplyBarScope(
    controller: AppearanceController,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    val state = controller.state
    val hasChanges by remember { derivedStateOf { controller.hasUnsavedChanges } }
    val changedSections by remember { derivedStateOf { state.changedSectionCount() } }
    AppearanceApplyBar(
        hasChanges = hasChanges,
        changedSections = changedSections,
        busy = state.busy,
        applyPhase = state.applyPhase,
        onDiscard = onDiscard,
        onApply = onApply,
    )
}

/** Which colour the picker is currently editing. */
private sealed interface ColorTarget {
    fun current(colors: TerminalColorSet): Int

    fun stage(state: AppearanceState, color: Int)
}

private data object BackgroundTarget : ColorTarget {
    override fun current(colors: TerminalColorSet) = colors.background
    override fun stage(state: AppearanceState, color: Int) = state.setBackground(color)
}

private data object ForegroundTarget : ColorTarget {
    override fun current(colors: TerminalColorSet) = colors.foreground
    override fun stage(state: AppearanceState, color: Int) = state.setForeground(color)
}

private data object CursorColorTarget : ColorTarget {
    override fun current(colors: TerminalColorSet) = colors.cursor
    override fun stage(state: AppearanceState, color: Int) = state.setCursorColor(color)
}

private data class AnsiTarget(val index: Int) : ColorTarget {
    override fun current(colors: TerminalColorSet) = colors.ansi[index]
    override fun stage(state: AppearanceState, color: Int) = state.setAnsiColor(index, color)
}

/** Test tags for the display controls; the XML screen this replaces exposed the same ranges. */
object AppearanceTags {
    const val BACKGROUND_MODE_SOLID = "background_mode_solid"
    const val BACKGROUND_MODE_WALLPAPER = "background_mode_wallpaper"
    const val BACKGROUND_MODE_IMAGE = "background_mode_image"
    const val BACKGROUND_CHOOSE_IMAGE = "background_choose_image"
    const val BACKGROUND_REMOVE_IMAGE = "background_remove_image"
    const val BACKGROUND_PREVIEW = "background_preview"
    const val BACKGROUND_DIM = "background_dim"
    const val BACKGROUND_BLUR = "background_blur"
    const val BACKGROUND_OPACITY = "background_opacity"
    const val DISPLAY_MARGIN = "display_margin"
    const val ACTION_CHOOSE_FONT = "appearance_action_choose_font"
    const val ACTION_APPLY = "appearance_action_apply"
    const val ACTION_DISCARD = "appearance_action_discard"
    const val APPLY_PROGRESS = "appearance_apply_progress"
    const val APPLY_ERROR = "appearance_apply_error"
    const val SWATCH_STRIP = "appearance_swatch_strip"
    const val UNSAVED_CHANGES = "appearance_unsaved_changes"
    const val BACK = "appearance_back"
    const val CONFIRM_DISCARD = "appearance_confirm_discard"
    const val CANCEL_DISCARD = "appearance_cancel_discard"
    const val DISPLAY_LINK_ACTION_SHEET = "display_link_action_sheet"
    const val DISPLAY_INTERFACE_TRANSPARENCY = "display_interface_transparency"
    const val DISPLAY_LIGATURES = "display_ligatures"
    const val PREVIEW_TERMINAL = "appearance_preview_terminal"
    const val PREVIEW_CHROME = "appearance_preview_chrome"
    const val PREVIEW_LAYOUT = "appearance_preview_layout"
    const val PALETTE_OPEN = "appearance_palette_open"
    const val PALETTE_DIALOG = "appearance_palette_dialog"
    const val VALUE_EDIT_FIELD = "appearance_value_edit_field"
    const val VALUE_EDIT_CONFIRM = "appearance_value_edit_confirm"
    const val VALUE_EDIT_CANCEL = "appearance_value_edit_cancel"
}

internal const val BACKGROUND_MODE_SOLID = TerminalBackgroundMode.SOLID
internal const val BACKGROUND_MODE_WALLPAPER = TerminalBackgroundMode.WALLPAPER
internal const val BACKGROUND_MODE_IMAGE = TerminalBackgroundMode.IMAGE

/**
 * The background mode the shell actually renders. A stored image mode with no image falls back to
 * solid; tapping Image before an image is picked keeps the requested image controls visible.
 */
internal fun effectiveBackgroundMode(display: DisplaySettings, imageModeRequested: Boolean): String = when {
    imageModeRequested -> BACKGROUND_MODE_IMAGE
    display.mode == BACKGROUND_MODE_IMAGE && display.imagePresent -> BACKGROUND_MODE_IMAGE
    display.mode == BACKGROUND_MODE_IMAGE -> BACKGROUND_MODE_SOLID
    else -> display.mode
}

/** Which action confirms leaving or clearing the staged draft. */
private enum class DiscardRequest {
    LEAVE_SCREEN,
    DISCARD_ONLY,
}

/**
 * The full-screen appearance editor: Terminal, App theme, Layout, Status indicator and Controls tabs.
 *
 * Every tab edits one shared staged draft; nothing writes until the shared Apply bar commits,
 * and Discard restores every tab from the applied snapshot.
 */
@Composable
internal fun AppearanceScreen(
    controller: AppearanceController,
    fontSizeRange: IntRange,
    previewLines: List<String> = emptyList(),
    onPickFont: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onPickBackgroundImage: () -> Unit,
    onRemoveBackgroundImage: () -> Unit,
    gallery: List<File> = emptyList(),
    onGallerySelect: (File) -> Unit = {},
    onGalleryRemove: (File) -> Unit = {},
    customPresets: List<ColorSchemePreset> = emptyList(),
    onApply: () -> Unit,
    onBack: () -> Unit = {},
    onHelp: (() -> Unit)? = null,
    initialTab: AppearanceTab = AppearanceTab.TERMINAL,
    initialTargetKey: String? = null,
    initialStudioTab: StudioTab = StudioTab.SESSION_BAR,
    studioSnippets: List<Snippet> = emptyList(),
    extraKeysSourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot,
    backgroundPreviewDecoder: BackgroundPreviewDecoder = DefaultBackgroundPreviewDecoder,
    wallpaperSource: WallpaperSource? = null,
    extraKeysToolbarHeightScale: Float = 1f,
    onScreenComposition: () -> Unit = {},
) {
    onScreenComposition()
    val state = controller.state
    val context = LocalContext.current
    var tabIndex by rememberSaveable { mutableIntStateOf(initialTab.ordinal) }
    var studioTabIndex by rememberSaveable { mutableIntStateOf(initialStudioTab.ordinal) }
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    var discardRequest by remember { mutableStateOf<DiscardRequest?>(null) }
    // Kept above the tab switch: tapping Image launches the picker, and the request must survive a
    // look at another tab while the picker is open.
    var imageModeRequested by rememberSaveable { mutableStateOf(false) }
    val tab = AppearanceTab.entries[tabIndex.coerceIn(AppearanceTab.entries.indices)]
    val validationAlert = state.componentValidationAlert
    LaunchedEffect(validationAlert) {
        if (validationAlert != null) {
            val targetStudioTab = if (validationAlert.firstPath.startsWith("sessionBar.")) {
                StudioTab.SESSION_BAR
            } else {
                StudioTab.EXTRA_KEYS
            }
            tabIndex = AppearanceTab.BAR_KEYS.ordinal
            studioTabIndex = targetStudioTab.ordinal
        }
    }

    val onBackRequest: () -> Unit = {
        when {
            state.busy -> Toast.makeText(
                context,
                R.string.appearance_busy_back_blocked,
                Toast.LENGTH_SHORT,
            ).show()

            controller.hasUnsavedChanges -> discardRequest = DiscardRequest.LEAVE_SCREEN
            else -> onBack()
        }
    }
    AppearanceBackHandler(controller, onBackRequest)

    ScreenScaffold(
        title = stringResource(R.string.title_activity_appearance),
        onBack = onBackRequest,
        backTestTag = AppearanceTags.BACK,
        onHelp = onHelp,
    ) { bodyModifier ->
    Column(modifier = bodyModifier) {
        val tabs: @Composable () -> Unit = {
            AppearanceTab.entries.forEach { entry ->
                Tab(
                    selected = entry == tab,
                    onClick = { tabIndex = entry.ordinal },
                    text = {
                        Text(
                            text = stringResource(entry.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                        )
                    },
                )
            }
        }
        if (LocalDensity.current.fontScale > 1.3f) {
            ScrollableTabRow(
                selectedTabIndex = tab.ordinal,
                edgePadding = 0.dp,
            ) { tabs() }
        } else {
            SecondaryTabRow(selectedTabIndex = tab.ordinal) { tabs() }
        }

        val saveableStateHolder = rememberSaveableStateHolder()
        val animationsEnabled = LocalShellAnimationsEnabled.current
        AnimatedContent(
            targetState = tab,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                if (!animationsEnabled) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = fadeIn(tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut)) +
                        slideInHorizontally(
                            animationSpec = tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut),
                        ) { width -> if (forward) width / 12 else -width / 12 }
                    val exit = fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut)) +
                        slideOutHorizontally(
                            animationSpec = tween(ShellMotion.SHORT_MS, easing = ShellEaseOut),
                        ) { width -> if (forward) -width / 12 else width / 12 }
                    enter togetherWith exit
                }
            },
            label = "appearanceTab",
        ) { target ->
        saveableStateHolder.SaveableStateProvider(target) {
        when (target) {
            AppearanceTab.TERMINAL -> TerminalTab(
                modifier = Modifier.fillMaxSize(),
                controller = controller,
                fontSizeRange = fontSizeRange,
                previewLines = previewLines,
                onPickFont = onPickFont,
                onImport = onImport,
                onExport = onExport,
                onPickBackgroundImage = onPickBackgroundImage,
                onRemoveBackgroundImage = onRemoveBackgroundImage,
                gallery = gallery,
                onGallerySelect = onGallerySelect,
                onGalleryRemove = onGalleryRemove,
                customPresets = customPresets,
                onColorTarget = { colorTarget = it },
                backgroundPreviewDecoder = backgroundPreviewDecoder,
                wallpaperSource = wallpaperSource,
                imageModeRequested = imageModeRequested,
                onImageModeRequestedChange = { imageModeRequested = it },
                targetKey = initialTargetKey,
            )

            AppearanceTab.INTERFACE -> AppearanceScrollableTab {
                AppThemePreview(
                    chrome = state.chrome,
                    display = state.display,
                    terminalColors = state.draft.colors,
                    customPresets = customPresets,
                )
                AppearanceTabIntro(R.string.appearance_tab_chrome_intro)
                ChromeSection(
                    chrome = state.chrome,
                    display = state.display,
                    terminalColors = state.draft.colors,
                    customPresets = customPresets,
                    onChange = { state.chrome = it },
                    onDisplayChanged = { state.display = it },
                    onReset = state::resetAppTheme,
                    targetKey = initialTargetKey,
                    appliedChrome = state.applied.chrome,
                    appliedTransparency = state.applied.display.interfaceTransparency,
                )
            }

            AppearanceTab.LAYOUT -> AppearanceScrollableTab {
                LayoutPreview(
                    layout = state.layout,
                    showExtraKeysHandle = state.showExtraKeysHandle,
                )
                AppearanceTabIntro(R.string.appearance_tab_layout_intro)
                LayoutSection(
                    layout = state.layout,
                    onChange = { state.layout = it },
                    targetKey = initialTargetKey,
                    onReset = state::resetLayout,
                    showExtraKeysHandle = state.showExtraKeysHandle,
                    onShowExtraKeysHandleChange = { state.showExtraKeysHandle = it },
                    applied = state.applied.layout,
                    appliedShowExtraKeysHandle = state.applied.showExtraKeysHandle,
                )
            }

            AppearanceTab.STATUS_INDICATOR -> StatusIndicatorTab(
                settings = state.statusIndicator,
                onChange = { state.statusIndicator = it },
                legacyMasterOff = controller.legacyStatusIndicatorMasterOff,
                applied = state.applied.statusIndicator,
                cornerStyle = state.layout.cornerStyle,
                cornerRadiusDp = state.layout.cornerRadiusDp,
                modifier = Modifier.fillMaxSize(),
            )

            AppearanceTab.BAR_KEYS -> BarKeysTab(
                state = state,
                tab = StudioTab.entries[studioTabIndex.coerceIn(StudioTab.entries.indices)],
                onTabChange = { studioTabIndex = it.ordinal },
                snippets = studioSnippets,
                sourceSnapshot = extraKeysSourceSnapshot,
                extraKeysToolbarHeightScale = extraKeysToolbarHeightScale,
                validationAlert = validationAlert,
            )
        }
        }
        }
        AppearanceApplyBarScope(
            controller = controller,
            onDiscard = {
                if (!state.busy && controller.hasUnsavedChanges) {
                    discardRequest = DiscardRequest.DISCARD_ONLY
                }
            },
            onApply = onApply,
        )
    }
    }

    colorTarget?.let { target ->
        val draft = state.draft
        val color = target.current(draft.colors)
        val label = when (target) {
            is BackgroundTarget -> stringResource(R.string.appearance_color_background)
            is ForegroundTarget -> stringResource(R.string.appearance_color_foreground)
            is CursorColorTarget -> stringResource(R.string.appearance_color_cursor)
            is AnsiTarget -> colorLabel(target.index)
        }
        ColorPickerDialog(
            initialColor = color,
            title = "$label · ${colorToHex(color)}",
            onDismiss = { colorTarget = null },
            onConfirm = { picked ->
                target.stage(state, picked)
                colorTarget = null
            },
        )
    }

    discardRequest?.let { request ->
        AppearanceConfirmDialog(
            title = R.string.appearance_discard_title,
            message = R.string.appearance_discard_message,
            confirmLabel = R.string.appearance_action_discard,
            onConfirm = {
                discardRequest = null
                controller.discard()
                if (request == DiscardRequest.LEAVE_SCREEN) onBack()
            },
            onDismiss = { discardRequest = null },
            modifier = Modifier.testTag(AppearanceTags.CONFIRM_DISCARD),
            dismissModifier = Modifier.testTag(AppearanceTags.CANCEL_DISCARD),
        )
    }
}

@Composable
private fun TerminalTab(
    modifier: Modifier,
    controller: AppearanceController,
    fontSizeRange: IntRange,
    previewLines: List<String>,
    onPickFont: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onPickBackgroundImage: () -> Unit,
    onRemoveBackgroundImage: () -> Unit,
    gallery: List<File> = emptyList(),
    onGallerySelect: (File) -> Unit = {},
    onGalleryRemove: (File) -> Unit = {},
    customPresets: List<ColorSchemePreset> = emptyList(),
    onColorTarget: (ColorTarget?) -> Unit,
    backgroundPreviewDecoder: BackgroundPreviewDecoder,
    wallpaperSource: WallpaperSource? = null,
    imageModeRequested: Boolean,
    onImageModeRequestedChange: (Boolean) -> Unit,
    targetKey: String? = null,
) {
    val state = controller.state
    val draft = state.draft
    val initialCategory = remember { terminalCategoryFor(targetKey) }
    var schemeExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.SCHEME) }
    var coloursExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.COLOURS) }
    var textExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.TEXT) }
    var cursorExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.CURSOR) }
    var backgroundExpanded by rememberSaveable {
        mutableStateOf(initialCategory == TerminalCategory.BACKGROUND)
    }
    var spacingExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.SPACING) }
    var linksExpanded by rememberSaveable { mutableStateOf(initialCategory == TerminalCategory.LINKS) }
    var selectedColorIndex by remember { mutableStateOf<Int?>(null) }
    var paletteDialog by remember { mutableStateOf(false) }
    var tintPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    val display = state.display
    val layout = state.layout
    // A completed image pick speaks for itself: once the image is present the request is spent.
    // Leaving it set while the user switches tabs keeps the pending Image mode alive.
    LaunchedEffect(display.mode, display.imagePresent) {
        if (display.mode == BACKGROUND_MODE_IMAGE && display.imagePresent) {
            onImageModeRequestedChange(false)
        }
    }
    val backgroundMode = effectiveBackgroundMode(display, imageModeRequested)
    val activePreset = galleryGroups(customPresets)
        .asSequence()
        .flatMap { it.presets.asSequence() }
        .firstOrNull { it.colors == draft.colors }
    val schemeSummary = activePreset?.name ?: stringResource(R.string.appearance_scheme_custom)
    val coloursSummary = stringResource(
        R.string.appearance_summary_custom_colours,
        colorToHex(draft.colors.background),
        colorToHex(draft.colors.foreground),
    )
    val fontName = draft.fontPath?.let(::File)?.name ?: stringResource(R.string.appearance_font_none)
    val fontSizeText = "${draft.fontSize}${stringResource(R.string.appearance_unit_px)}"
    val textSummary = stringResource(
        R.string.appearance_summary_text,
        fontSizeText,
        stringResource(fontWeightLabelRes(draft.fontWeight)),
        fontName,
    )
    val blinkSummary = when {
        draft.cursorBlinkRate == null -> stringResource(R.string.appearance_cursor_blink_default)
        draft.cursorBlinkRate == 0 -> stringResource(R.string.appearance_cursor_blink_steady)
        else -> stringResource(R.string.appearance_cursor_blink)
    }
    val cursorSummary = stringResource(
        R.string.appearance_summary_cursor,
        stringResource(cursorStyleLabel(draft.cursorStyle)),
        blinkSummary,
    )
    val backgroundModeLabel = stringResource(
        when (backgroundMode) {
            BACKGROUND_MODE_WALLPAPER -> R.string.termux_terminal_view_terminal_background_entry_wallpaper
            BACKGROUND_MODE_IMAGE -> R.string.termux_terminal_view_terminal_background_entry_image
            else -> R.string.termux_terminal_view_terminal_background_entry_solid
        },
    )
    val backgroundSummary = if (backgroundMode == BACKGROUND_MODE_SOLID) {
        stringResource(R.string.appearance_summary_background_solid, backgroundModeLabel)
    } else {
        stringResource(
            R.string.appearance_summary_background,
            backgroundModeLabel,
            display.opacity,
        )
    }
    val paddingLabel = stringResource(
        if (layout.marginMode == MarginMode.FOLLOW_PROPERTIES) {
            R.string.appearance_layout_follow_properties
        } else {
            R.string.appearance_layout_override
        },
    )
    val spacingSummary = stringResource(
        if (display.marginEnabled) {
            R.string.appearance_summary_spacing_on
        } else {
            R.string.appearance_summary_spacing_off
        },
        paddingLabel,
    )
    val applied = state.applied
    val appliedDisplay = applied.display
    val schemeChanged = draft.colors != applied.terminal.colors
    val colorsChanged = draft.colors != applied.terminal.colors
    val textChanged = draft.fontPath != applied.terminal.fontPath ||
        draft.fontSize != applied.terminal.fontSize ||
        draft.fontWeight != applied.terminal.fontWeight ||
        draft.ligatures != applied.terminal.ligatures ||
        state.pendingFontSource != null ||
        state.removeInstalledFont
    val cursorChanged = draft.cursorStyle != applied.terminal.cursorStyle ||
        draft.cursorBlinkRate != applied.terminal.cursorBlinkRate
    val backgroundChanged = display.mode != appliedDisplay.mode ||
        display.imagePath != appliedDisplay.imagePath ||
        display.imagePresent != appliedDisplay.imagePresent ||
        display.fit != appliedDisplay.fit ||
        display.tintColor != appliedDisplay.tintColor ||
        display.tintAlpha != appliedDisplay.tintAlpha ||
        display.dim != appliedDisplay.dim ||
        display.blur != appliedDisplay.blur ||
        display.opacity != appliedDisplay.opacity ||
        state.pendingBackgroundImage != null ||
        state.removeBackgroundImagePending
    val spacingChanged = display.marginEnabled != appliedDisplay.marginEnabled ||
        layout.marginMode != applied.layout.marginMode ||
        layout.marginHorizontalDp != applied.layout.marginHorizontalDp ||
        layout.marginVerticalDp != applied.layout.marginVerticalDp
    val linksSummary = stringResource(
        if (display.linkActionSheet) {
            R.string.appearance_links_summary_on
        } else {
            R.string.appearance_links_summary_off
        },
    )
    val linksChanged = display.linkActionSheet != appliedDisplay.linkActionSheet

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        PreviewPane(
            appearance = draft,
            cursorStyle = controller.previewCursorStyle,
            fontFamily = previewFontFamily(controller.previewFontFile),
            previewLines = previewLines,
            display = display,
            layout = layout,
            backgroundPreviewDecoder = backgroundPreviewDecoder,
            backgroundMode = backgroundMode,
            wallpaperSource = wallpaperSource,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            AppearanceTabIntro(R.string.appearance_tab_terminal_intro)
            CollapsibleSection(
                title = stringResource(R.string.appearance_section_scheme),
                summary = schemeSummary,
                expanded = schemeExpanded,
                onToggle = { schemeExpanded = !schemeExpanded },
                swatches = draft.colors.ansi.take(8),
                changed = schemeChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.scheme")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onImport,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(stringResource(R.string.appearance_import))
                    }
                    OutlinedButton(
                        onClick = onExport,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(stringResource(R.string.appearance_export))
                    }
                }
                Spacer(Modifier.height(8.dp))
                ThemeGallery(
                    selected = draft.colors,
                    onSelect = { state.setColors(it) },
                    customPresets = customPresets,
                )
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_section_colors),
                summary = coloursSummary,
                expanded = coloursExpanded,
                onToggle = { coloursExpanded = !coloursExpanded },
                changed = colorsChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.colors")
                ColorRow(
                    stringResource(R.string.appearance_color_background),
                    draft.colors.background,
                    chevronTag = "appearance_color_background_chevron",
                ) {
                    onColorTarget(BackgroundTarget)
                }
                ColorRow(
                    stringResource(R.string.appearance_color_foreground),
                    draft.colors.foreground,
                    chevronTag = "appearance_color_foreground_chevron",
                ) {
                    onColorTarget(ForegroundTarget)
                }
                ColorRow(
                    stringResource(R.string.appearance_color_cursor),
                    draft.colors.cursor,
                    chevronTag = "appearance_color_cursor_chevron",
                ) {
                    onColorTarget(CursorColorTarget)
                }
                AnsiSwatches(draft.colors, selectedIndex = selectedColorIndex) { index ->
                    selectedColorIndex = index
                    onColorTarget(AnsiTarget(index))
                }
                TargetAnchor(targetKey, "leaf.display.palette")
                PaletteEntryRow(onClick = { paletteDialog = true })
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_section_font),
                summary = textSummary,
                expanded = textExpanded,
                onToggle = { textExpanded = !textExpanded },
                changed = textChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.font")
                FontRow(
                    fontFile = draft.fontPath?.let(::File),
                    onChooseFont = onPickFont,
                    onRemoveFont = controller::removeFont,
                    enabled = !state.busy,
                )
                TargetAnchor(targetKey, "leaf.display.font_size")
                FontSizeRow(draft.fontSize, fontSizeRange) { state.setFontSize(it) }
                TargetAnchor(targetKey, "leaf.display.font_weight")
                FontWeightRow(draft.fontWeight) { state.setFontWeight(it) }
                LigaturesRow(draft.ligatures) { state.setLigatures(it) }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_section_cursor),
                summary = cursorSummary,
                expanded = cursorExpanded,
                onToggle = { cursorExpanded = !cursorExpanded },
                changed = cursorChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.cursor")
                CursorStyleRow(
                    style = draft.cursorStyle,
                    defaultStyle = controller.defaultCursorStyle,
                ) { state.setCursorStyle(it) }
                BlinkRow(draft.cursorBlinkRate) { state.setCursorBlinkRate(it) }
            }

            CollapsibleSection(
                title = stringResource(R.string.termux_terminal_view_terminal_background_title),
                summary = backgroundSummary,
                expanded = backgroundExpanded,
                onToggle = { backgroundExpanded = !backgroundExpanded },
                changed = backgroundChanged,
            ) {
                BackgroundModeRow(backgroundMode, enabled = !state.busy) { mode ->
                    if (mode == BACKGROUND_MODE_IMAGE && !display.imagePresent) {
                        onImageModeRequestedChange(true)
                    } else {
                        onImageModeRequestedChange(false)
                        state.display = state.display.copy(mode = mode)
                    }
                }
                if (backgroundMode == BACKGROUND_MODE_IMAGE) {
                    if (display.imagePath != null) BackgroundImagePreview(
                        display.imagePath,
                        backgroundPreviewDecoder,
                        display.fit,
                        display.tintColor,
                        display.tintAlpha,
                    )
                    BackgroundImageRow(
                        imagePresent = display.imagePresent,
                        enabled = !state.busy,
                        onPick = {
                            onImageModeRequestedChange(false)
                            onPickBackgroundImage()
                        },
                        onRemove = onRemoveBackgroundImage,
                    )
                    BackgroundGalleryRow(
                        entries = gallery,
                        enabled = !state.busy,
                        onSelect = onGallerySelect,
                        onRemove = onGalleryRemove,
                    )
                }

                if (backgroundMode != BACKGROUND_MODE_SOLID) {
                    TargetAnchor(targetKey, "leaf.terminal.fit")
                    Text(
                        text = stringResource(R.string.appearance_background_fit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = display.fit == WallpaperFit.CROP,
                            onClick = { state.display = state.display.copy(fit = WallpaperFit.CROP) },
                            label = { Text(stringResource(R.string.appearance_background_fit_crop)) },
                        )
                        FilterChip(
                            selected = display.fit == WallpaperFit.FIT,
                            onClick = { state.display = state.display.copy(fit = WallpaperFit.FIT) },
                            label = { Text(stringResource(R.string.appearance_background_fit_fit)) },
                        )
                        FilterChip(
                            selected = display.fit == WallpaperFit.FILL,
                            onClick = { state.display = state.display.copy(fit = WallpaperFit.FILL) },
                            label = { Text(stringResource(R.string.appearance_background_fit_fill)) },
                        )
                    }
                    TargetAnchor(targetKey, "leaf.terminal.tint")
                    ColorRow(
                        stringResource(R.string.appearance_background_tint),
                        display.tintColor,
                        chevronTag = "appearance_background_tint_chevron",
                    ) {
                        tintPicker = true
                    }
                    LabeledSlider(
                        tag = "background_tint_alpha",
                        title = R.string.appearance_background_tint_alpha,
                        summary = R.string.appearance_background_tint_alpha_summary,
                        value = display.tintAlpha,
                        range = 0..100,
                    ) { state.display = state.display.copy(tintAlpha = it) }
                    LabeledSlider(
                        tag = AppearanceTags.BACKGROUND_DIM,
                        title = R.string.termux_terminal_view_terminal_background_dim_title,
                        summary = R.string.termux_terminal_view_terminal_background_dim_summary,
                        value = display.dim,
                        range = DIM_RANGE,
                    ) { state.display = state.display.copy(dim = it) }
                    LabeledSlider(
                        tag = AppearanceTags.BACKGROUND_BLUR,
                        title = R.string.termux_terminal_view_terminal_background_blur_title,
                        summary = R.string.termux_terminal_view_terminal_background_blur_summary,
                        value = display.blur,
                        range = BLUR_RANGE,
                    ) { state.display = state.display.copy(blur = it) }
                    LabeledSlider(
                        tag = AppearanceTags.BACKGROUND_OPACITY,
                        title = R.string.termux_terminal_view_terminal_background_opacity_title,
                        summary = R.string.termux_terminal_view_terminal_background_opacity_summary,
                        value = display.opacity,
                        range = OPACITY_RANGE,
                    ) { state.display = state.display.copy(opacity = it) }
                }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_terminal_spacing),
                summary = spacingSummary,
                expanded = spacingExpanded,
                onToggle = { spacingExpanded = !spacingExpanded },
                changed = spacingChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.margin")
                TargetAnchor(targetKey, "leaf.layout.margins")
                MarginRow(display.marginEnabled) { state.display = state.display.copy(marginEnabled = it) }
                Text(
                    text = stringResource(R.string.appearance_layout_padding_source),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                EnumChipRow(
                    entries = MarginMode.entries,
                    selected = layout.marginMode,
                    onSelect = { state.layout = layout.copy(marginMode = it) },
                    labelRes = { mode ->
                        if (mode == MarginMode.FOLLOW_PROPERTIES) {
                            R.string.appearance_layout_follow_properties
                        } else {
                            R.string.appearance_layout_override
                        }
                    },
                )
                if (layout.marginMode == MarginMode.OVERRIDE) {
                    LabeledSlider(
                        tag = "layout_margin_horizontal",
                        title = R.string.appearance_layout_margin_horizontal,
                        summary = R.string.appearance_layout_margin_horizontal_summary,
                        value = layout.marginHorizontalDp ?: 0,
                        range = 0..LayoutLimits.MAX_MARGIN_DP,
                    ) { state.layout = layout.copy(marginHorizontalDp = it) }
                    LabeledSlider(
                        tag = "layout_margin_vertical",
                        title = R.string.appearance_layout_margin_vertical,
                        summary = R.string.appearance_layout_margin_vertical_summary,
                        value = layout.marginVerticalDp ?: 0,
                        range = 0..LayoutLimits.MAX_MARGIN_DP,
                    ) { state.layout = layout.copy(marginVerticalDp = it) }
                }
            }

            CollapsibleSection(
                title = stringResource(R.string.appearance_links),
                summary = linksSummary,
                expanded = linksExpanded,
                onToggle = { linksExpanded = !linksExpanded },
                changed = linksChanged,
            ) {
                TargetAnchor(targetKey, "leaf.display.links")
                ToggleRow(
                    title = R.string.termux_terminal_view_link_action_sheet_title,
                    summary = R.string.termux_terminal_view_link_action_sheet_summary,
                    checked = display.linkActionSheet,
                    tag = AppearanceTags.DISPLAY_LINK_ACTION_SHEET,
                ) { state.display = state.display.copy(linkActionSheet = it) }
            }

            AppearanceResetButton(R.string.appearance_reset_terminal_button) { confirmReset = true }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (paletteDialog) {
        Palette256Dialog(
            colors = draft.colors,
            selectedIndex = selectedColorIndex,
            onDismiss = { paletteDialog = false },
            onSelect = { index ->
                paletteDialog = false
                selectedColorIndex = index
                onColorTarget(AnsiTarget(index))
            },
        )
    }

    if (tintPicker) {
        ColorPickerDialog(
            initialColor = display.tintColor,
            title = stringResource(R.string.appearance_background_tint),
            onDismiss = { tintPicker = false },
            onConfirm = { picked ->
                tintPicker = false
                state.display = state.display.copy(tintColor = picked)
            },
        )
    }

    if (confirmReset) {
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_terminal_title,
            message = R.string.appearance_reset_terminal_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                state.resetColoursAndCursor()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

private enum class TerminalCategory { SCHEME, COLOURS, TEXT, CURSOR, BACKGROUND, SPACING, LINKS }

private fun terminalCategoryFor(targetKey: String?): TerminalCategory? = when (targetKey) {
    "leaf.display.scheme" -> TerminalCategory.SCHEME
    "leaf.display.colors", "leaf.display.palette" -> TerminalCategory.COLOURS
    "leaf.display.font", "leaf.display.font_size", "leaf.display.font_weight" -> TerminalCategory.TEXT
    "leaf.display.cursor" -> TerminalCategory.CURSOR
    "leaf.terminal.fit", "leaf.terminal.tint" -> TerminalCategory.BACKGROUND
    "leaf.display.margin", "leaf.layout.margins" -> TerminalCategory.SPACING
    "leaf.display.links" -> TerminalCategory.LINKS
    else -> null
}

private fun AppearanceTab.labelRes(): Int = when (this) {
    AppearanceTab.TERMINAL -> R.string.appearance_tab_terminal
    AppearanceTab.INTERFACE -> R.string.appearance_tab_chrome
    AppearanceTab.LAYOUT -> R.string.appearance_tab_layout
    AppearanceTab.STATUS_INDICATOR -> R.string.appearance_tab_status_indicator
    AppearanceTab.BAR_KEYS -> R.string.appearance_tab_bar_keys
}

/**
 * Decodes the background strip. A seam so a test can record the thread and target size the preview
 * hands to the decoder; production uses [DefaultBackgroundPreviewDecoder].
 */
internal fun interface BackgroundPreviewDecoder {
    fun decode(path: String, targetWidthPx: Int, targetHeightPx: Int): ImageBitmap?
}

/** Samples the picture down to the preview size before allocating it, from an IO thread. */
internal val DefaultBackgroundPreviewDecoder = BackgroundPreviewDecoder { path, targetWidthPx, _ ->
    // Crop discards the source height, so only the visible width may bound the sample size.
    decodeSampledBitmap(path, targetWidthPx, 0)?.asImageBitmap()
}

private val DIM_RANGE = 0..90
private val BLUR_RANGE = 0..25
private val OPACITY_RANGE = 10..100
