package com.termux.app.ui.appearance

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.WallpaperSource
import com.termux.app.domain.appearance.ANSI_COLOR_COUNT
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds the preview typeface, falling back to monospace for a missing or invalid font file.
 *
 * Validating the file and constructing the font reads it, so both run off the composition thread;
 * the pane draws monospace until the typeface is ready.
 */
@Composable
internal fun previewFontFamily(file: File?): FontFamily {
    val family by produceState<FontFamily>(FontFamily.Monospace, file) {
        value = if (file == null) {
            FontFamily.Monospace
        } else {
            withContext(Dispatchers.IO) {
                if (FontValidator.validate(file) != null) {
                    FontFamily.Monospace
                } else {
                    try {
                        FontFamily(Font(file))
                    } catch (t: Throwable) {
                        FontFamily.Monospace
                    }
                }
            }
        }
    }
    return family
}

/**
 * The picture layer of the terminal preview, independent of whether the picture came from a
 * wallpaper or a custom file. Opacity is the picture's own alpha over the terminal colour, matching
 * `ShellBackground`; tint and dim follow as separate overlays.
 */
internal data class PreviewBackdrop(
    val mode: String,
    val pictureAlpha: Float,
    val fit: WallpaperFit,
    val blurDp: Int,
    val tintColor: Int,
    val tintAlpha: Float,
    val dimAlpha: Float,
)

internal fun previewBackdrop(display: DisplaySettings?, backgroundMode: String): PreviewBackdrop =
    PreviewBackdrop(
        mode = backgroundMode,
        pictureAlpha = ((display?.opacity ?: 100) / 100f).coerceIn(0.1f, 1f),
        fit = display?.fit ?: WallpaperFit.CROP,
        blurDp = (display?.blur ?: 0).coerceIn(0, 25),
        tintColor = display?.tintColor ?: 0xFF000000.toInt(),
        tintAlpha = ((display?.tintAlpha ?: 0) / 100f).coerceIn(0f, 1f),
        dimAlpha = if (backgroundMode == TerminalBackgroundMode.SOLID) {
            0f
        } else {
            ((display?.dim ?: 0) / 100f).coerceIn(0f, 1f)
        },
    )

/** Maximum session lines drawn in the terminal preview; shorter screens keep more room for controls. */
internal fun previewLineCap(screenHeightDp: Int): Int = if (screenHeightDp < 600) 4 else 8

/**
 * Sample terminal output rendered with the staged colours, cursor, typeface, background and
 * margin settings.
 */
@Composable
internal fun PreviewPane(
    appearance: TerminalAppearance,
    cursorStyle: CursorStyle,
    fontFamily: FontFamily,
    previewLines: List<String>,
    display: DisplaySettings? = null,
    layout: LayoutSettings? = null,
    backgroundPreviewDecoder: BackgroundPreviewDecoder = DefaultBackgroundPreviewDecoder,
    backgroundMode: String? = null,
    wallpaperSource: WallpaperSource? = null,
    fileStatProvider: PreviewFileStatProvider = DefaultPreviewFileStatProvider,
) {
    val colors = appearance.colors
    val density = LocalDensity.current
    // The engine's font size is in physical pixels; convert so the preview matches the terminal.
    val textSize = with(density) { appearance.fontSize.toFloat().toSp() }
    val weight = FontWeight(appearance.fontWeight)
    val mode = backgroundMode ?: display?.mode ?: TerminalBackgroundMode.SOLID
    val backdrop = previewBackdrop(display, mode)
    val imagePath = display?.imagePath?.takeIf {
        display.imagePresent && mode == TerminalBackgroundMode.IMAGE
    }
    val horizontalPad = if (display?.marginEnabled == true) {
        12 + ((if (layout?.marginMode == MarginMode.OVERRIDE) layout.marginHorizontalDp ?: 0 else 8) / 2)
    } else {
        12
    }
    val verticalPad = if (display?.marginEnabled == true) {
        10 + ((if (layout?.marginMode == MarginMode.OVERRIDE) layout.marginVerticalDp ?: 0 else 6) / 2)
    } else {
        10
    }
    val description = stringResource(R.string.appearance_preview_terminal_label)
    val lineCap = previewLineCap(
        with(density) { LocalWindowInfo.current.containerSize.height.toDp().value.toInt() },
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AppearanceTags.PREVIEW_TERMINAL)
            .semantics { contentDescription = description },
    ) {
        val targetWidthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
        val targetHeightPx = with(density) { 96.dp.toPx() }.toInt().coerceAtLeast(1)
        val imageStat = rememberPreviewFileStat(imagePath, fileStatProvider)
        val bitmap by produceState<ImageBitmap?>(
            null,
            imagePath,
            imageStat,
            targetWidthPx,
            targetHeightPx,
            mode,
        ) {
            value = if (imagePath != null && mode == TerminalBackgroundMode.IMAGE && imageStat != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        backgroundPreviewDecoder.decode(imagePath, targetWidthPx, targetHeightPx)
                    }.getOrNull()
                }
            } else {
                null
            }
        }
        val wallpaper by produceState<ImageBitmap?>(
            null,
            mode,
            wallpaperSource,
            targetWidthPx,
            targetHeightPx,
        ) {
            value = if (mode == TerminalBackgroundMode.WALLPAPER && wallpaperSource != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        wallpaperSource.systemWallpaper()?.asImageBitmap()
                    }.getOrNull()
                }
            } else {
                null
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(colors.background)),
        ) {
            when (mode) {
                TerminalBackgroundMode.WALLPAPER -> {
                    val picture = wallpaper
                    if (picture != null) {
                        PreviewPicture(picture, backdrop)
                    } else {
                        PreviewGradient(colors, wallpaper = true, backdrop)
                    }
                }

                TerminalBackgroundMode.IMAGE -> {
                    val picture = bitmap
                    if (picture != null) {
                        PreviewPicture(picture, backdrop)
                    } else {
                        PreviewGradient(colors, wallpaper = false, backdrop)
                    }
                }

                else -> Unit
            }
            if (mode != TerminalBackgroundMode.SOLID && backdrop.tintAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(backdrop.tintColor).copy(alpha = backdrop.tintAlpha)),
                )
            }
            if (backdrop.dimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = backdrop.dimAlpha)),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad.dp, vertical = verticalPad.dp),
            ) {
                Column {
                    if (previewLines.isEmpty()) {
                        // No session handed us output (the screen was opened outside the terminal):
                        // keep the fixed sample, which also exercises the ANSI accents.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.appearance_preview_command),
                                color = Color(colors.foreground),
                                fontFamily = fontFamily,
                                fontSize = textSize,
                                fontWeight = weight,
                            )
                            Cursor(
                                style = cursorStyle,
                                color = Color(colors.cursor),
                                fontSize = appearance.fontSize,
                            )
                        }
                        Text(
                            text = stringResource(R.string.appearance_preview_output),
                            color = Color(colors.ansi[4]),
                            fontFamily = fontFamily,
                            fontSize = textSize,
                            fontWeight = weight,
                        )
                        Text(
                            text = stringResource(R.string.appearance_preview_error),
                            color = Color(colors.ansi[1]),
                            fontFamily = fontFamily,
                            fontSize = textSize,
                            fontWeight = weight,
                        )
                    } else {
                        previewLines.take(lineCap).forEach { line ->
                            Text(
                                text = line,
                                color = Color(colors.foreground),
                                fontFamily = fontFamily,
                                fontSize = textSize,
                                fontWeight = weight,
                                maxLines = 1,
                                // A single line is all the pane has room for, so mark the truncation
                                // instead of silently hiding the rest of the session output.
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
        }
    }
}

/** A decoded background picture drawn with the preview's opacity, fit and blur. */
@Composable
private fun BoxScope.PreviewPicture(
    bitmap: ImageBitmap,
    backdrop: PreviewBackdrop,
    modifier: Modifier = Modifier,
) {
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = when (backdrop.fit) {
            WallpaperFit.CROP -> ContentScale.Crop
            WallpaperFit.FIT -> ContentScale.Fit
            WallpaperFit.FILL -> ContentScale.FillBounds
        },
        modifier = modifier
            .matchParentSize()
            .alpha(backdrop.pictureAlpha)
            .then(
                if (backdrop.blurDp > 0) {
                    Modifier.blur((backdrop.blurDp / 2f).dp)
                } else {
                    Modifier
                },
            ),
    )
}

/** Stand-in picture while no wallpaper or image is decoded, using the same opacity/blur layer. */
@Composable
private fun BoxScope.PreviewGradient(
    colors: com.termux.app.domain.appearance.TerminalColorSet,
    wallpaper: Boolean,
    backdrop: PreviewBackdrop,
    modifier: Modifier = Modifier,
) {
    val stops = if (wallpaper) {
        listOf(
            Color(colors.ansi[4]).copy(alpha = 0.42f),
            Color(colors.ansi[5]).copy(alpha = 0.42f),
            Color(colors.ansi[2]).copy(alpha = 0.36f),
        )
    } else {
        listOf(
            Color(colors.ansi[6]).copy(alpha = 0.5f),
            Color(colors.ansi[4]).copy(alpha = 0.45f),
            Color(colors.ansi[1]).copy(alpha = 0.35f),
        )
    }
    Box(
        modifier = modifier
            .matchParentSize()
            .alpha(backdrop.pictureAlpha)
            .then(
                if (backdrop.blurDp > 0) {
                    Modifier.blur((backdrop.blurDp / 2f).dp)
                } else {
                    Modifier
                },
            )
            .background(Brush.linearGradient(stops)),
    )
}

/** A cursor glyph matching the staged shape, sized in dp from the engine's pixel font size. */
@Composable
internal fun Cursor(style: CursorStyle, color: Color, fontSize: Int) {
    val density = LocalDensity.current
    val lineHeight = with(density) { (fontSize + 4).toDp() }
    val halfWidth = with(density) { (fontSize / 2).toDp() }
    Spacer(Modifier.width(4.dp))
    when (style) {
        CursorStyle.BLOCK -> Box(Modifier.width(halfWidth).height(lineHeight).background(color))
        CursorStyle.UNDERLINE -> Box(Modifier.width(halfWidth).height(2.dp).background(color))
        CursorStyle.BAR -> Box(Modifier.width(2.dp).height(lineHeight).background(color))
        CursorStyle.HOLLOW_BLOCK -> Box(
            Modifier
                .width(halfWidth)
                .height(lineHeight)
                .border(1.dp, color, RectangleShape),
        )
        CursorStyle.DOUBLE_UNDERLINE -> Column(modifier = Modifier.width(halfWidth)) {
            Box(Modifier.width(halfWidth).height(2.dp).background(color))
            Spacer(Modifier.height(1.dp))
            Box(Modifier.width(halfWidth).height(2.dp).background(color))
        }
        CursorStyle.HOLLOW_BAR -> Box(
            Modifier
                .width(4.dp)
                .height(lineHeight)
                .border(1.dp, color, RectangleShape),
        )
    }
}

/** Compact cursor silhouette shown inside its style chip. */
@Composable
private fun CursorStyleGlyph(
    style: CursorStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(width = 12.dp, height = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (style) {
            CursorStyle.BLOCK -> Box(
                Modifier
                    .width(8.dp)
                    .height(16.dp)
                    .background(color),
            )
            CursorStyle.UNDERLINE -> Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(8.dp)
                    .height(2.dp)
                    .background(color),
            )
            CursorStyle.BAR -> Box(
                Modifier
                    .width(2.dp)
                    .height(16.dp)
                    .background(color),
            )
            CursorStyle.HOLLOW_BLOCK -> Box(
                Modifier
                    .width(8.dp)
                    .height(16.dp)
                    .border(1.dp, color, RectangleShape),
            )
            CursorStyle.DOUBLE_UNDERLINE -> Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(color),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(color),
                )
            }
            CursorStyle.HOLLOW_BAR -> Box(
                Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .border(1.dp, color, RectangleShape),
            )
        }
    }
}

internal fun cursorStylePreviewTag(option: CursorStyle?): String =
    "cursor_style_preview_${option?.name?.lowercase() ?: "default"}"

@Composable
internal fun CursorStyleRow(
    style: CursorStyle?,
    defaultStyle: CursorStyle = CursorStyle.BLOCK,
    onSelect: (CursorStyle?) -> Unit,
) {
    ChipRow {
        FilterChip(
            selected = style == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.appearance_cursor_style_default)) },
            leadingIcon = {
                CursorStyleGlyph(
                    style = defaultStyle,
                    color = LocalContentColor.current,
                    modifier = Modifier.testTag(cursorStylePreviewTag(null)),
                )
            },
        )
        CursorStyle.entries.forEach { candidate ->
            FilterChip(
                selected = candidate == style,
                onClick = { onSelect(candidate) },
                label = { Text(stringResource(cursorStyleLabel(candidate))) },
                leadingIcon = {
                    CursorStyleGlyph(
                        style = candidate,
                        color = LocalContentColor.current,
                        modifier = Modifier.testTag(cursorStylePreviewTag(candidate)),
                    )
                },
            )
        }
    }
}

/**
 * Blink controls. The chips are the three states the override can hold — follow `termux.properties`,
 * steady, or blinking — and the rate slider only appears for the blinking state.
 */
@Composable
internal fun BlinkRow(rate: Int?, onChange: (Int?) -> Unit) {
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
        val blinkLabel = stringResource(R.string.appearance_cursor_blink_rate)
        val minRate = CursorBlink.MIN_RATE.toFloat()
        val maxRate = CursorBlink.MAX_RATE.toFloat()
        val shownRate = rate.toFloat().coerceIn(minRate, maxRate)
        val rateState = rememberSliderState(shownRate, trackRange = minRate..maxRate)
        rateState.value = shownRate
        Slider(
            state = rateState,
            onValueChange = { onChange(it.toInt()) },
            modifier = Modifier.semantics { contentDescription = blinkLabel },
        )
    }
}

@Composable
internal fun FontRow(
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
        TextButton(onClick = onRemoveFont, enabled = enabled && fontFile != null) {
            Text(stringResource(R.string.appearance_action_remove_font))
        }
    }
}

@Composable
internal fun FontSizeRow(size: Int, range: IntRange, onChange: (Int) -> Unit) {
    val fontSizeLabel = stringResource(R.string.appearance_font_size)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.appearance_font_size), modifier = Modifier.weight(1f))
        Text(
            size.toString() + stringResource(R.string.appearance_unit_px),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val minSize = range.first.toFloat()
    val maxSize = range.last.toFloat()
    val shownSize = size.toFloat().coerceIn(minSize, maxSize)
    val sizeState = rememberSliderState(
        value = shownSize,
        steps = (range.last - range.first - 1).coerceAtLeast(0),
        trackRange = minSize..maxSize,
    )
    sizeState.value = shownSize
    Slider(
        state = sizeState,
        onValueChange = { onChange(it.toInt()) },
        modifier = Modifier.semantics { contentDescription = fontSizeLabel },
    )
}

@Composable
internal fun FontWeightRow(weight: Int, onChange: (Int) -> Unit) {
    Text(
        text = stringResource(R.string.appearance_font_weight),
        style = MaterialTheme.typography.bodyMedium,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FONT_WEIGHTS.forEach { value ->
            FilterChip(
                selected = weight == value,
                onClick = { onChange(value) },
                label = { Text(stringResource(fontWeightLabelRes(value))) },
            )
        }
    }
}

@Composable
internal fun LigaturesRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(AppearanceTags.DISPLAY_LIGATURES),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.appearance_ligatures))
        Switch(checked = enabled, onCheckedChange = null)
    }
}

internal fun cursorStyleLabel(style: CursorStyle?): Int = when (style) {
    null -> R.string.appearance_cursor_style_default
    CursorStyle.BLOCK -> R.string.appearance_cursor_style_block
    CursorStyle.UNDERLINE -> R.string.appearance_cursor_style_underline
    CursorStyle.BAR -> R.string.appearance_cursor_style_bar
    CursorStyle.HOLLOW_BLOCK -> R.string.appearance_cursor_style_hollow_block
    CursorStyle.DOUBLE_UNDERLINE -> R.string.appearance_cursor_style_double_underline
    CursorStyle.HOLLOW_BAR -> R.string.appearance_cursor_style_hollow_bar
}

/** The Android font weights the UI offers, in increasing weight order. */
internal val FONT_WEIGHTS = listOf(300, 400, 500, 600, 700)

internal fun fontWeightLabelRes(weight: Int): Int = when (weight) {
    300 -> R.string.appearance_font_weight_light
    500 -> R.string.appearance_font_weight_medium
    600 -> R.string.appearance_font_weight_semibold
    700 -> R.string.appearance_font_weight_bold
    else -> R.string.appearance_font_weight_regular
}

private const val DEFAULT_BLINK_RATE = 500
