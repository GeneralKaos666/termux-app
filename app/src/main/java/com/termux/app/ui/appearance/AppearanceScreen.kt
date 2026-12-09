package com.termux.app.ui.appearance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.appearance.AppearanceStore
import com.termux.app.data.appearance.AppearanceWriteResult
import com.termux.app.data.decodeSampledBitmap
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.colorToHex
import java.io.File

/**
 * State holder behind the appearance screen.
 *
 * Edits live in [AppearanceState.draft] and a picked font is held as a candidate; nothing is written
 * to `colors.properties`, `font.ttf` or the preferences until [apply]. [previewFontFile] is the file
 * the preview should render with the staged font.
 */
class AppearanceController(
    private val store: AppearanceStore,
    displayPreferences: DisplayPreferences? = null,
) {

    val state: AppearanceState = AppearanceState(store.read(), displayPreferences)

    /** The picked (but not yet installed) font, if any. */
    var pendingFontSource: File? by mutableStateOf(null)
        private set

    /** Whether [apply] should delete the font currently installed. */
    var removeInstalledFont: Boolean by mutableStateOf(false)
        private set

    /** True when the screen holds edits the user has not applied or discarded. */
    val hasUnsavedChanges: Boolean
        get() = state.isDirty || pendingFontSource != null || removeInstalledFont

    /**
     * The font the preview should use: the picked candidate, otherwise the installed font, or `null`
     * for the monospace fallback (including while a removal is staged).
     */
    val previewFontFile: File?
        get() = pendingFontSource?.takeIf { it.isFile }
            ?: if (!removeInstalledFont) state.draft.fontPath?.let(::File)?.takeIf { it.isFile } else null

    /** Stages [source] as the font to install on the next [apply]. */
    fun chooseFont(source: File) {
        pendingFontSource = source
        removeInstalledFont = false
        state.setFontPath(source.path)
    }

    /** Stages the removal of the installed font (or cancels a pending font). */
    fun removeFont() {
        pendingFontSource = null
        removeInstalledFont = state.loaded.fontPath != null
        state.setFontPath(null)
    }

    /**
     * The cursor the preview should draw: the staged override, or the `termux.properties`/engine
     * default when the staged appearance follows the properties file.
     */
    val previewCursorStyle: CursorStyle
        get() = state.draft.cursorStyle ?: store.defaultCursorStyle()

    /** Stages the Termux default scheme. */
    fun resetToDefault() = state.resetToDefault()

    /** Throws away the staged edits, keeping the last applied appearance. */
    fun discard() {
        state.discard()
        pendingFontSource = null
        removeInstalledFont = false
    }

    /**
     * The disk half of [apply]: removes or installs the font, writes `colors.properties` and the
     * preferences, then reads the result back. It touches no Compose state, so a caller may run it
     * on an IO thread and hand the outcome to [completeApply] on the main thread.
     */
    internal fun applyStaged(
        removingFont: Boolean,
        fontSource: File?,
        draft: TerminalAppearance,
    ): StagedApply {
        if (removingFont && fontSource == null) store.removeFont()
        val result = store.write(draft, fontSource = fontSource)
        return StagedApply(result, store.read())
    }

    /** The main-thread half of [apply]: publishes [staged] and clears the pending font. */
    internal fun completeApply(staged: StagedApply, expectedDraft: TerminalAppearance = state.draft) {
        pendingFontSource = null
        removeInstalledFont = false
        state.publishApplied(staged.appearance, keepDraft = state.draft != expectedDraft)
    }

    /** Whether the staged draft removes the installed font; read before [applyStaged] runs on IO. */
    internal fun shouldRemoveInstalledFont(): Boolean = removeInstalledFont

    /** The staged font to install, if any; read before [applyStaged] runs on IO. */
    internal fun pendingFont(): File? = pendingFontSource

    /** Writes the staged appearance; a rejected font leaves the installed one in place. */
    fun apply(): AppearanceWriteResult {
        val staged = applyStaged(removeInstalledFont, pendingFontSource, state.draft)
        completeApply(staged)
        return staged.result
    }
}

/**
 * Outcome of the disk half of an apply: the store's result and the appearance read back from the
 * written files. Produced by [AppearanceController.applyStaged] off the main thread.
 */
internal class StagedApply(
    val result: AppearanceWriteResult,
    val appearance: TerminalAppearance,
)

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
    const val DISPLAY_LINK_ACTION_SHEET = "display_link_action_sheet"
    const val DISPLAY_INTERFACE_TRANSPARENCY = "display_interface_transparency"
}

internal const val BACKGROUND_MODE_SOLID = TerminalBackgroundMode.SOLID
internal const val BACKGROUND_MODE_WALLPAPER = TerminalBackgroundMode.WALLPAPER
internal const val BACKGROUND_MODE_IMAGE = TerminalBackgroundMode.IMAGE

/**
 * The full-screen appearance editor: colour scheme presets, the managed colours, cursor style and
 * blink, the font family and size, and a live preview of the staged result. Apply commits, Reset
 * stages the Termux default scheme, and Back asks before discarding unsaved edits.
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
    onDisplayChanged: (DisplaySettings) -> Unit,
    onApply: () -> Unit,
    onDiscard: () -> Unit,
    backgroundPreviewDecoder: BackgroundPreviewDecoder = DefaultBackgroundPreviewDecoder,
) {
    val state = controller.state
    val draft = state.draft
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var extendedExpanded by remember { mutableStateOf(false) }
    var selectedColorIndex by remember { mutableStateOf<Int?>(null) }
    // A stored `image` mode with no file is shown as solid; choosing image mode explicitly still
    // has to reveal the picker, otherwise a fresh install could never select a picture.
    var imageModeRequested by remember { mutableStateOf(false) }
    val display = state.display
    val backgroundMode = when {
        imageModeRequested -> BACKGROUND_MODE_IMAGE
        display.mode == BACKGROUND_MODE_IMAGE && display.imagePresent -> BACKGROUND_MODE_IMAGE
        display.mode == BACKGROUND_MODE_IMAGE -> BACKGROUND_MODE_SOLID
        else -> display.mode
    }

    BackHandler(enabled = controller.hasUnsavedChanges) { confirmDiscard = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        PreviewPane(draft, controller.previewCursorStyle, previewFontFamily(controller.previewFontFile), previewLines)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SectionTitle(stringResource(R.string.appearance_section_scheme))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onImport) {
                    Text(stringResource(R.string.appearance_import))
                }
                OutlinedButton(onClick = onExport) {
                    Text(stringResource(R.string.appearance_export))
                }
            }
            Spacer(Modifier.height(8.dp))
            ThemeGallery(selected = draft.colors, onSelect = { state.setColors(it) })

            SectionTitle(stringResource(R.string.appearance_section_colors))
            ColorRow(stringResource(R.string.appearance_color_background), draft.colors.background) {
                colorTarget = BackgroundTarget
            }
            ColorRow(stringResource(R.string.appearance_color_foreground), draft.colors.foreground) {
                colorTarget = ForegroundTarget
            }
            ColorRow(stringResource(R.string.appearance_color_cursor), draft.colors.cursor) {
                colorTarget = CursorColorTarget
            }
            AnsiSwatches(draft.colors) { colorTarget = AnsiTarget(it) }
            ExtendedPalette(
                colors = draft.colors,
                expanded = extendedExpanded,
                selectedIndex = selectedColorIndex,
                onToggle = { extendedExpanded = !extendedExpanded },
                onSelect = { index ->
                    selectedColorIndex = index
                    colorTarget = AnsiTarget(index)
                },
            )

            SectionTitle(stringResource(R.string.appearance_section_cursor))
            CursorStyleRow(draft.cursorStyle) { state.setCursorStyle(it) }
            BlinkRow(draft.cursorBlinkRate) { state.setCursorBlinkRate(it) }

            SectionTitle(stringResource(R.string.appearance_section_font))
            FontRow(
                fontFile = draft.fontPath?.let(::File),
                onChooseFont = onPickFont,
                onRemoveFont = controller::removeFont,
                enabled = !state.busy,
            )
            FontSizeRow(draft.fontSize, fontSizeRange) { state.setFontSize(it) }
            LigaturesRow(draft.ligatures) { state.setLigatures(it) }

            SectionTitle(stringResource(R.string.termux_terminal_view_terminal_background_title))
            Text(
                text = stringResource(R.string.appearance_display_applies_immediately),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BackgroundModeRow(backgroundMode) { mode ->
                if (mode == BACKGROUND_MODE_IMAGE && !display.imagePresent) {
                    // Do not persist image mode before a picture exists: the terminal would read the
                    // stored mode, find no bitmap and draw no background at all. Reveal the picker;
                    // the successful pick writes the mode.
                    imageModeRequested = true
                } else {
                    imageModeRequested = false
                    onDisplayChanged(state.display.copy(mode = mode))
                }
            }
            if (backgroundMode == BACKGROUND_MODE_IMAGE) {
                if (display.imagePath != null) BackgroundImagePreview(display.imagePath, backgroundPreviewDecoder)
                BackgroundImageRow(
                    imagePresent = display.imagePresent,
                    onPick = onPickBackgroundImage,
                    onRemove = onRemoveBackgroundImage,
                )
            }
            LabeledSlider(
                tag = AppearanceTags.BACKGROUND_DIM,
                title = R.string.termux_terminal_view_terminal_background_dim_title,
                summary = R.string.termux_terminal_view_terminal_background_dim_summary,
                value = display.dim,
                range = DIM_RANGE,
            ) { onDisplayChanged(state.display.copy(dim = it)) }
            LabeledSlider(
                tag = AppearanceTags.BACKGROUND_BLUR,
                title = R.string.termux_terminal_view_terminal_background_blur_title,
                summary = R.string.termux_terminal_view_terminal_background_blur_summary,
                value = display.blur,
                range = BLUR_RANGE,
            ) { onDisplayChanged(state.display.copy(blur = it)) }
            LabeledSlider(
                tag = AppearanceTags.BACKGROUND_OPACITY,
                title = R.string.termux_terminal_view_terminal_background_opacity_title,
                summary = R.string.termux_terminal_view_terminal_background_opacity_summary,
                value = display.opacity,
                range = OPACITY_RANGE,
            ) { onDisplayChanged(state.display.copy(opacity = it)) }

            SectionTitle(stringResource(R.string.termux_display_preferences_title))
            MarginRow(display.marginEnabled) { onDisplayChanged(state.display.copy(marginEnabled = it)) }
            SectionTitle(stringResource(R.string.termux_display_layout_header))
            ToggleRow(
                title = R.string.termux_terminal_view_link_action_sheet_title,
                summary = R.string.termux_terminal_view_link_action_sheet_summary,
                checked = display.linkActionSheet,
                tag = AppearanceTags.DISPLAY_LINK_ACTION_SHEET,
            ) { onDisplayChanged(state.display.copy(linkActionSheet = it)) }
            LabeledSlider(
                tag = AppearanceTags.DISPLAY_INTERFACE_TRANSPARENCY,
                title = R.string.termux_display_interface_transparency_title,
                summary = R.string.termux_display_interface_transparency_summary,
                value = display.interfaceTransparency,
                range = TRANSPARENCY_RANGE,
            ) { onDisplayChanged(state.display.copy(interfaceTransparency = it)) }

            Spacer(Modifier.height(16.dp))
        }

        HorizontalDivider()
        ActionBar(
            onReset = controller::resetToDefault,
            onApply = onApply,
            enabled = !state.busy,
        )
    }

    colorTarget?.let { target ->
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

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.appearance_discard_title)) },
            text = { Text(stringResource(R.string.appearance_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    controller.discard()
                    onDiscard()
                }) {
                    Text(stringResource(R.string.appearance_action_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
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
private val TRANSPARENCY_RANGE = 0..70
