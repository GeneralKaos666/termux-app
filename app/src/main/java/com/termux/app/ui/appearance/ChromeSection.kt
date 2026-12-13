package com.termux.app.ui.appearance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.os.Build
import com.termux.R
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.ui.ShellChromeState

/**
 * Chrome tab: the colour source, brightness mode, bundled gallery, accent override, contrast
 * warning, and the interface transparency control that used to sit under the terminal layout.
 */
@Composable
internal fun ChromeSection(
    chrome: ChromeThemeSettings,
    display: DisplaySettings,
    terminalColors: TerminalColorSet,
    customPresets: List<ColorSchemePreset> = emptyList(),
    dynamicAvailable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    onChange: (ChromeThemeSettings) -> Unit,
    onDisplayChanged: (DisplaySettings) -> Unit,
    targetKey: String? = null,
) {
    var accentPicker by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val preset = ColorSchemes.byName(chrome.presetName)
        ?: customPresets.firstOrNull { it.name == chrome.presetName }
        ?: ColorSchemes.TERMUX_DEFAULT
    val previewColors = when (chrome.source) {
        ChromeThemeSource.FOLLOW_TERMINAL -> terminalColors
        ChromeThemeSource.BUNDLED -> preset.colors
        ChromeThemeSource.SYSTEM_DYNAMIC -> preset.colors
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        TargetAnchor(targetKey, "leaf.chrome.source")
        SectionTitle(stringResource(R.string.appearance_chrome_source))
        ChipRow {
            SourceChip(R.string.appearance_chrome_source_follow, chrome.source == ChromeThemeSource.FOLLOW_TERMINAL) {
                onChange(chrome.copy(source = ChromeThemeSource.FOLLOW_TERMINAL))
            }
            SourceChip(R.string.appearance_chrome_source_bundled, chrome.source == ChromeThemeSource.BUNDLED) {
                onChange(chrome.copy(source = ChromeThemeSource.BUNDLED))
            }
            FilterChip(
                selected = chrome.source == ChromeThemeSource.SYSTEM_DYNAMIC,
                onClick = { if (dynamicAvailable) onChange(chrome.copy(source = ChromeThemeSource.SYSTEM_DYNAMIC)) },
                enabled = dynamicAvailable,
                label = { Text(stringResource(R.string.appearance_chrome_source_dynamic)) },
            )
        }
        if (!dynamicAvailable) {
            Text(
                text = stringResource(R.string.appearance_chrome_source_dynamic_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        TargetAnchor(targetKey, "leaf.chrome.mode")
        SectionTitle(stringResource(R.string.appearance_chrome_mode))
        ChipRow {
            ModeChip(R.string.appearance_chrome_mode_light, AppearanceMode.LIGHT, chrome.mode) { onChange(chrome.copy(mode = it)) }
            ModeChip(R.string.appearance_chrome_mode_dark, AppearanceMode.DARK, chrome.mode) { onChange(chrome.copy(mode = it)) }
            ModeChip(R.string.appearance_chrome_mode_system, AppearanceMode.SYSTEM, chrome.mode) { onChange(chrome.copy(mode = it)) }
        }

        // Anchors stay outside the source check: a search result must scroll to this section even
        // when the gallery row itself is hidden by the current source.
        TargetAnchor(targetKey, "leaf.chrome.theme")
        TargetAnchor(targetKey, "leaf.chrome.accent")
        if (chrome.source == ChromeThemeSource.BUNDLED) {
            SectionTitle(stringResource(R.string.appearance_chrome_gallery))
            ThemeGallery(
                selected = previewColors,
                onSelect = { colors ->
                    val match = (ColorSchemes.presets + customPresets)
                        .firstOrNull { it.colors == colors }
                    onChange(
                        chrome.copy(
                            source = ChromeThemeSource.BUNDLED,
                            presetName = match?.name ?: chrome.presetName,
                        ),
                    )
                },
                customPresets = customPresets,
            )
            ColorRow(stringResource(R.string.appearance_chrome_accent), accentColor(chrome, preset.colors)) {
                accentPicker = true
            }
        }
        TargetAnchor(targetKey, "leaf.chrome.contrast")
        if (hasLowContrast(previewColors)) {
            Text(
                text = stringResource(R.string.appearance_chrome_contrast_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        TargetAnchor(targetKey, "leaf.chrome.transparency")
        SectionTitle(stringResource(R.string.termux_display_preferences_title))
        LabeledSlider(
            tag = AppearanceTags.DISPLAY_INTERFACE_TRANSPARENCY,
            title = R.string.termux_display_interface_transparency_title,
            summary = R.string.termux_display_interface_transparency_summary,
            value = display.interfaceTransparency,
            range = 0..ShellChromeState.MAX_TRANSPARENCY_PERCENT,
        ) { onDisplayChanged(display.copy(interfaceTransparency = it)) }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { confirmReset = true }) {
            Text(stringResource(R.string.appearance_chrome_reset))
        }
        Spacer(Modifier.height(16.dp))
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.appearance_reset_title)) },
            text = { Text(stringResource(R.string.appearance_reset_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onChange(ChromeThemeSettings())
                    onDisplayChanged(display.copy(interfaceTransparency = ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT))
                }) { Text(stringResource(R.string.appearance_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
        )
    }

    if (accentPicker) {
        ColorPickerDialog(
            initialColor = accentColor(chrome, preset.colors),
            title = stringResource(R.string.appearance_chrome_accent),
            onDismiss = { accentPicker = false },
            onConfirm = { picked ->
                accentPicker = false
                onChange(chrome.copy(accent = picked))
            },
        )
    }
}

private fun accentColor(chrome: ChromeThemeSettings, fallback: TerminalColorSet): Int =
    chrome.accent ?: fallback.ansi[4]

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun SourceChip(label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(stringResource(label)) })
}

@Composable
private fun ModeChip(
    label: Int,
    mode: AppearanceMode,
    current: AppearanceMode,
    onSelect: (AppearanceMode) -> Unit,
) {
    FilterChip(
        selected = current == mode,
        onClick = { onSelect(mode) },
        label = { Text(stringResource(label)) },
    )
}
