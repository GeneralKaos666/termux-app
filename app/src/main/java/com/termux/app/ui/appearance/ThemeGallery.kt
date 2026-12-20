package com.termux.app.ui.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.ANSI_COLOR_COUNT
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.ColorMath
import com.termux.app.ui.ShellIcons

/** Presets split by how light their background is, so a dark pick is not buried among light ones. */
data class PresetGroup(val light: Boolean, val presets: List<ColorSchemePreset>)

/** Relative luminance above this counts as a light theme. */
private const val LIGHT_BACKGROUND_LUMINANCE = 0.5

/** WCAG AA contrast floor for body text. */
private const val MIN_CONTRAST_RATIO = 4.5

/**
 * Splits [presets] into a Dark and a Light group by the relative luminance of each scheme's
 * background. Empty groups are omitted, and the order within each group is the input order.
 */
fun groupPresets(presets: List<ColorSchemePreset>): List<PresetGroup> {
    val dark = presets.filterNot { isLight(it.colors.background) }
    val light = presets.filter { isLight(it.colors.background) }
    return buildList {
        if (dark.isNotEmpty()) add(PresetGroup(light = false, presets = dark))
        if (light.isNotEmpty()) add(PresetGroup(light = true, presets = light))
    }
}

/** WCAG relative luminance of an opaque ARGB colour. */
internal fun relativeLuminance(argb: Int): Double = ColorMath.relativeLuminance(argb)

/** WCAG contrast ratio between two opaque colours, from 1 (identical) to 21 (black on white). */
fun contrastRatio(foreground: Int, background: Int): Double =
    ColorMath.contrastRatio(foreground, background)

private fun isLight(argb: Int): Boolean = relativeLuminance(argb) > LIGHT_BACKGROUND_LUMINANCE

/** True when a preset's foreground would fall below the WCAG AA body-text contrast floor. */
fun hasLowContrast(colors: TerminalColorSet): Boolean =
    contrastRatio(colors.foreground, colors.background) < MIN_CONTRAST_RATIO

/**
 * Bundled presets followed by the user's own schemes, split into the Dark and Light groups the
 * gallery renders.
 */
fun galleryGroups(customPresets: List<ColorSchemePreset>): List<PresetGroup> =
    groupPresets(ColorSchemes.presets + customPresets)

/**
 * The colour-scheme picker: cards grouped by brightness, each showing its name over a strip of its
 * first eight ANSI colours. Selecting a card stages its colours; the user still presses Apply.
 * A preset whose foreground fails the contrast floor carries a visible warning and says so to
 * accessibility services, so a low-contrast palette is not silently recommended.
 */
@Composable
fun ThemeGallery(
    selected: TerminalColorSet,
    onSelect: (TerminalColorSet) -> Unit,
    modifier: Modifier = Modifier,
    customPresets: List<ColorSchemePreset> = emptyList(),
) {
    Column(modifier = modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        galleryGroups(customPresets).forEach { group ->
            Text(
                text = stringResource(
                    if (group.light) R.string.appearance_group_light else R.string.appearance_group_dark,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            group.presets.chunked(PRESETS_PER_ROW).forEach { rowPresets ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowPresets.forEach { preset ->
                        PresetCard(
                            preset = preset,
                            selected = preset.colors == selected,
                            onClick = { onSelect(preset.colors) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // Keep three equal columns on the last row instead of stretching one card.
                    repeat(PRESETS_PER_ROW - rowPresets.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private const val PRESETS_PER_ROW = 3

@Composable
private fun PresetCard(
    preset: ColorSchemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    val lowContrast = hasLowContrast(preset.colors)
    val spoken = if (lowContrast) {
        stringResource(R.string.appearance_low_contrast_description, preset.name)
    } else {
        preset.name
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            // One node, like the session tab: the name, the low-contrast warning and the selected
            // state are read together instead of an unlabelled clickable plus a label.
            .semantics {
                contentDescription = spoken
                this.selected = selected
                role = Role.RadioButton
            },
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            val swatches = minOf(8, ANSI_COLOR_COUNT)
            repeat(swatches) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(16.dp)
                        .background(Color(preset.colors.ansi[index])),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(Color(preset.colors.background))
                .padding(horizontal = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.appearance_preview_sample),
                color = Color(preset.colors.foreground),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = ShellIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(16.dp)
                        .testTag("appearance_theme_selected_marker"),
                )
            }
        }
        if (lowContrast) {
            Text(
                text = stringResource(R.string.appearance_low_contrast),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}
