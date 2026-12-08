package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.FontValidator

import com.termux.app.data.appearance.AppearanceWriteResult

import com.termux.app.data.appearance.AppearanceStore

import com.termux.app.domain.appearance.ANSI_COLOR_COUNT
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.domain.appearance.parseColor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.decodeSampledBitmap
import com.termux.app.ui.keys.QuickActionIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** Builds the preview typeface, falling back to monospace for a missing or invalid font file. */
@Composable
private fun previewFontFamily(file: File?): FontFamily = remember(file) {
    if (file != null && FontValidator.validate(file) == null) {
        try {
            FontFamily(Font(file))
        } catch (t: Throwable) {
            FontFamily.Monospace
        }
    } else {
        FontFamily.Monospace
    }
}

/** Sample terminal output rendered with the staged colours, cursor and typeface. */
@Composable
private fun PreviewPane(
    appearance: TerminalAppearance,
    cursorStyle: CursorStyle,
    fontFamily: FontFamily,
    previewLines: List<String>,
) {
    val colors = appearance.colors
    val density = LocalDensity.current
    // The engine's font size is in physical pixels; convert so the preview matches the terminal.
    val textSize = with(density) { appearance.fontSize.toFloat().toSp() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(colors.background))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (previewLines.isEmpty()) {
            // No session handed us output (the screen was opened outside the terminal): keep the
            // fixed sample, which also exercises the ANSI accents.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.appearance_preview_command),
                    color = Color(colors.foreground),
                    fontFamily = fontFamily,
                    fontSize = textSize,
                )
                Cursor(style = cursorStyle, color = Color(colors.cursor), fontSize = appearance.fontSize)
            }
            Text(
                text = stringResource(R.string.appearance_preview_output),
                color = Color(colors.ansi[4]),
                fontFamily = fontFamily,
                fontSize = textSize,
            )
            Text(
                text = stringResource(R.string.appearance_preview_error),
                color = Color(colors.ansi[1]),
                fontFamily = fontFamily,
                fontSize = textSize,
            )
        } else {
            previewLines.forEach { line ->
                Text(
                    text = line,
                    color = Color(colors.foreground),
                    fontFamily = fontFamily,
                    fontSize = textSize,
                    maxLines = 1,
                    // A single line is all the pane has room for, so mark the truncation instead
                    // of silently hiding the rest of the session output.
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            colors.ansi.take(ANSI_COLOR_COUNT).forEach { ansi ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .background(Color(ansi)),
                )
            }
        }
    }
}

/** A cursor glyph matching the staged shape, sized in dp from the engine's pixel font size. */
@Composable
private fun Cursor(style: CursorStyle, color: Color, fontSize: Int) {
    val density = LocalDensity.current
    val lineHeight = with(density) { (fontSize + 4).toDp() }
    val halfWidth = with(density) { (fontSize / 2).toDp() }
    Spacer(Modifier.width(4.dp))
    val modifier = when (style) {
        CursorStyle.BLOCK -> Modifier.width(halfWidth).height(lineHeight)
        CursorStyle.UNDERLINE -> Modifier.width(halfWidth).height(2.dp)
        CursorStyle.BAR -> Modifier.width(2.dp).height(lineHeight)
    }
    Box(modifier.background(color))
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun ColorRow(label: String, color: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(colorToHex(color), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RectangleShape)
                .background(Color(color)),
        )
    }
}

@Composable
private fun AnsiSwatches(colors: TerminalColorSet, onSelect: (Int) -> Unit) {
    Spacer(Modifier.height(8.dp))
    for (row in 0 until 2) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (column in 0 until 8) {
                val index = row * 8 + column
                val swatchColor = colors.ansi[index]
                val description = stringResource(R.string.appearance_color_ansi, index, colorToHex(swatchColor))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RectangleShape)
                        .background(Color(swatchColor))
                        .clickable { onSelect(index) }
                        .semantics {
                            contentDescription = description
                            role = Role.Button
                        },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * The collapsible 256-colour palette: 48dp swatches (0..255) that wrap to the screen width. Each
 * cell is just the swatch; the full verbose description of the last-tapped swatch is shown on the
 * line under the header, and the picker dialog repeats it. Tapping a swatch opens the colour
 * picker.
 *
 * A wrapping [FlowRow] replaces the old fixed 16-column lazy grid: at 16 columns a phone gave
 * ~18dp cells, below the minimum touch target, and a lazy grid nested in the screen's scroll
 * competed with it for the vertical gesture.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtendedPalette(
    colors: TerminalColorSet,
    expanded: Boolean,
    selectedIndex: Int?,
    onToggle: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    Spacer(Modifier.height(4.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.appearance_section_extended),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = if (expanded) QuickActionIcons.ChevronDown else QuickActionIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (expanded) {
        val description = selectedIndex
            ?.let { "${colorLabel(it)} · ${colorToHex(colors.ansi[it])}" }
            ?: stringResource(R.string.appearance_extended_hint)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(INDEXED_COLOR_COUNT) { index ->
                val swatchColor = colors.ansi[index]
                val description = "${colorLabel(index)} · ${colorToHex(swatchColor)}"
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RectangleShape)
                        .background(Color(swatchColor))
                        .clickable { onSelect(index) }
                        .semantics {
                            contentDescription = description
                            role = Role.Button
                        },
                )
            }
        }
    }
}

@Composable
private fun CursorStyleRow(style: CursorStyle?, onSelect: (CursorStyle?) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = style == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.appearance_cursor_style_default)) },
        )
        CursorStyle.entries.forEach { candidate ->
            FilterChip(
                selected = candidate == style,
                onClick = { onSelect(candidate) },
                label = { Text(stringResource(cursorStyleLabel(candidate))) },
            )
        }
    }
}

/**
 * Blink controls. The chips are the three states the override can hold — follow `termux.properties`,
 * steady, or blinking — and the rate slider only appears for the blinking state.
 */
@Composable
private fun BlinkRow(rate: Int?, onChange: (Int?) -> Unit) {
    val blinking = rate != null && rate != 0
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = rate == null,
            onClick = { onChange(null) },
            label = { Text(stringResource(R.string.appearance_cursor_blink_default)) },
        )
        FilterChip(
            selected = rate == 0,
            onClick = { onChange(0) },
            label = { Text(stringResource(R.string.appearance_cursor_blink_steady)) },
        )
        FilterChip(
            selected = blinking,
            onClick = { onChange(if (blinking) rate else DEFAULT_BLINK_RATE) },
            label = { Text(stringResource(R.string.appearance_cursor_blink)) },
        )
    }
    if (blinking) {
        Slider(
            value = rate.toFloat().coerceIn(CursorBlink.MIN_RATE.toFloat(), CursorBlink.MAX_RATE.toFloat()),
            onValueChange = { onChange(it.toInt()) },
            valueRange = CursorBlink.MIN_RATE.toFloat()..CursorBlink.MAX_RATE.toFloat(),
        )
    }
}

@Composable
private fun FontRow(
    fontFile: File?,
    onChooseFont: () -> Unit,
    onRemoveFont: () -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = fontFile?.name ?: stringResource(R.string.appearance_font_none),
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onChooseFont,
            enabled = enabled,
            modifier = Modifier.testTag(AppearanceTags.ACTION_CHOOSE_FONT),
        ) {
            Text(stringResource(R.string.appearance_action_choose_font))
        }
        TextButton(onClick = onRemoveFont, enabled = fontFile != null) {
            Text(stringResource(R.string.appearance_action_remove_font))
        }
    }
}

@Composable
private fun FontSizeRow(size: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.appearance_font_size), modifier = Modifier.weight(1f))
        Text(size.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(
        value = size.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
        onValueChange = { onChange(it.toInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first - 1).coerceAtLeast(0),
    )
}

@Composable
private fun LigaturesRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.appearance_ligatures))
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun BackgroundModeRow(mode: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackgroundModeChip(
            label = R.string.termux_terminal_view_terminal_background_entry_solid,
            tag = AppearanceTags.BACKGROUND_MODE_SOLID,
            value = BACKGROUND_MODE_SOLID,
            selected = mode,
            onSelect = onSelect,
        )
        BackgroundModeChip(
            label = R.string.termux_terminal_view_terminal_background_entry_wallpaper,
            tag = AppearanceTags.BACKGROUND_MODE_WALLPAPER,
            value = BACKGROUND_MODE_WALLPAPER,
            selected = mode,
            onSelect = onSelect,
        )
        BackgroundModeChip(
            label = R.string.termux_terminal_view_terminal_background_entry_image,
            tag = AppearanceTags.BACKGROUND_MODE_IMAGE,
            value = BACKGROUND_MODE_IMAGE,
            selected = mode,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun BackgroundModeChip(
    label: Int,
    tag: String,
    value: String,
    selected: String,
    onSelect: (String) -> Unit,
) {
    FilterChip(
        selected = selected == value,
        onClick = { onSelect(value) },
        label = { Text(stringResource(label)) },
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun BackgroundImagePreview(path: String, decoder: BackgroundPreviewDecoder) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .testTag(AppearanceTags.BACKGROUND_PREVIEW),
    ) {
        val density = LocalDensity.current
        // The strip is cropped to fill its width, so the width axis must survive sampling too;
        // otherwise a 32 MiB source is decoded small, then upscaled and visibly soft.
        val targetWidthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
        val targetHeightPx = with(density) { BACKGROUND_PREVIEW_EDGE.toPx() }.toInt().coerceAtLeast(1)
        val bitmap by produceState<ImageBitmap?>(null, path, targetWidthPx, targetHeightPx) {
            value = withContext(Dispatchers.IO) { decoder.decode(path, targetWidthPx, targetHeightPx) }
        }
        bitmap?.let { loaded ->
            Image(
                bitmap = loaded,
                contentDescription = stringResource(R.string.termux_terminal_view_terminal_background_choose_image_title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun BackgroundImageRow(imagePresent: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.termux_terminal_view_terminal_background_choose_image_summary),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onPick, modifier = Modifier.testTag(AppearanceTags.BACKGROUND_CHOOSE_IMAGE)) {
            Text(stringResource(R.string.termux_terminal_view_terminal_background_choose_image_title))
        }
        TextButton(
            onClick = onRemove,
            enabled = imagePresent,
            modifier = Modifier.testTag(AppearanceTags.BACKGROUND_REMOVE_IMAGE),
        ) {
            Text(stringResource(R.string.appearance_action_remove_font))
        }
    }
}

@Composable
private fun LabeledSlider(
    tag: String,
    title: Int,
    summary: Int? = null,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    val titleText = stringResource(title)
    var sliderValue by remember(value) { mutableStateOf(value.toFloat()) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titleText, modifier = Modifier.weight(1f))
        Text(sliderValue.toInt().toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (summary != null) {
        val summaryText = stringResource(summary)
        Text(
            text = if (summaryText.contains("%1\$s")) {
                stringResource(summary, value.toString())
            } else {
                summaryText
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Slider(
        value = sliderValue.coerceIn(range.first.toFloat(), range.last.toFloat()),
        onValueChange = { sliderValue = it },
        onValueChangeFinished = {
            val chosen = sliderValue.toInt()
            if (chosen != value) onChange(chosen)
        },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        modifier = Modifier
            .testTag(tag)
            .semantics { contentDescription = titleText },
    )
}

@Composable
private fun ToggleRow(title: Int, summary: Int, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title))
            Text(
                text = stringResource(summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun MarginRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(AppearanceTags.DISPLAY_MARGIN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.termux_terminal_view_terminal_margin_adjustment_title))
            Text(
                text = stringResource(
                    if (enabled) {
                        R.string.termux_terminal_view_terminal_margin_adjustment_on
                    } else {
                        R.string.termux_terminal_view_terminal_margin_adjustment_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun ActionBar(enabled: Boolean, onReset: () -> Unit, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onReset, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.appearance_action_reset))
        }
        Button(
            onClick = onApply,
            enabled = enabled,
            modifier = Modifier.testTag(AppearanceTags.ACTION_APPLY),
        ) { Text(stringResource(R.string.appearance_action_apply)) }
    }
}

private fun cursorStyleLabel(style: CursorStyle): Int = when (style) {
    CursorStyle.BLOCK -> R.string.appearance_cursor_style_block
    CursorStyle.UNDERLINE -> R.string.appearance_cursor_style_underline
    CursorStyle.BAR -> R.string.appearance_cursor_style_bar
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

/** Height of the background strip; the width comes from the layout constraints. */
private val BACKGROUND_PREVIEW_EDGE = 120.dp

private const val DEFAULT_BLINK_RATE = 500
private val DIM_RANGE = 0..90
private val BLUR_RANGE = 0..25
private val OPACITY_RANGE = 10..100
private val TRANSPARENCY_RANGE = 0..70
