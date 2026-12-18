package com.termux.app.ui.appearance

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.ui.ShellChromeState

private enum class ChromeCategory { SOURCE, MODE, SCHEME, TRANSPARENCY }

private fun chromeCategoryFor(targetKey: String?): ChromeCategory? = when (targetKey) {
    "leaf.chrome.source" -> ChromeCategory.SOURCE
    "leaf.chrome.mode" -> ChromeCategory.MODE
    "leaf.chrome.theme", "leaf.chrome.accent" -> ChromeCategory.SCHEME
    "leaf.chrome.transparency" -> ChromeCategory.TRANSPARENCY
    else -> null
}

/**
 * App theme tab: the colour source, brightness mode, bundled gallery, accent override, contrast
 * warning, and the interface transparency control.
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
    val initialCategory = remember { chromeCategoryFor(targetKey) }
    var sourceExpanded by rememberSaveable { mutableStateOf(initialCategory == ChromeCategory.SOURCE) }
    var modeExpanded by rememberSaveable { mutableStateOf(initialCategory == ChromeCategory.MODE) }
    var schemeExpanded by rememberSaveable { mutableStateOf(initialCategory == ChromeCategory.SCHEME) }
    var transparencyExpanded by rememberSaveable {
        mutableStateOf(initialCategory == ChromeCategory.TRANSPARENCY)
    }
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
        CollapsibleSection(
            title = stringResource(R.string.appearance_chrome_source),
            summary = stringResource(sourceLabelRes(chrome.source)),
            expanded = sourceExpanded,
            onToggle = { sourceExpanded = !sourceExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.chrome.source")
            ChipRow {
                ChoiceChip(
                    label = R.string.appearance_chrome_source_follow,
                    selected = chrome.source == ChromeThemeSource.FOLLOW_TERMINAL,
                ) { onChange(chrome.copy(source = ChromeThemeSource.FOLLOW_TERMINAL)) }
                ChoiceChip(
                    label = R.string.appearance_chrome_source_bundled,
                    selected = chrome.source == ChromeThemeSource.BUNDLED,
                ) { onChange(chrome.copy(source = ChromeThemeSource.BUNDLED)) }
                ChoiceChip(
                    label = R.string.appearance_chrome_source_dynamic,
                    selected = chrome.source == ChromeThemeSource.SYSTEM_DYNAMIC,
                    enabled = dynamicAvailable,
                    onClick = {
                        if (dynamicAvailable) onChange(chrome.copy(source = ChromeThemeSource.SYSTEM_DYNAMIC))
                    },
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
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_chrome_mode),
            summary = stringResource(modeLabelRes(chrome.mode)),
            expanded = modeExpanded,
            onToggle = { modeExpanded = !modeExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.chrome.mode")
            EnumChipRow(
                entries = AppearanceMode.entries,
                selected = chrome.mode,
                onSelect = { onChange(chrome.copy(mode = it)) },
                labelRes = ::modeLabelRes,
            )
        }

        if (chrome.source == ChromeThemeSource.BUNDLED) {
            CollapsibleSection(
                title = stringResource(R.string.appearance_chrome_gallery),
                summary = preset.name,
                expanded = schemeExpanded,
                onToggle = { schemeExpanded = !schemeExpanded },
                swatches = previewColors.ansi.take(8),
            ) {
                TargetAnchor(targetKey, "leaf.chrome.theme")
                TargetAnchor(targetKey, "leaf.chrome.accent")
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
                ColorRow(
                    stringResource(R.string.appearance_chrome_accent),
                    accentColor(chrome, preset.colors),
                    chevronTag = "appearance_chrome_accent_chevron",
                ) {
                    accentPicker = true
                }
            }
        } else {
            // Anchors stay outside the source check: a search result must scroll to this section even
            // when the scheme gallery is hidden by the current source.
            TargetAnchor(targetKey, "leaf.chrome.theme")
            TargetAnchor(targetKey, "leaf.chrome.accent")
        }

        TargetAnchor(targetKey, "leaf.chrome.contrast")
        if (hasLowContrast(previewColors)) {
            Text(
                text = stringResource(R.string.appearance_chrome_contrast_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_chrome_transparency),
            summary = stringResource(
                R.string.appearance_summary_transparency,
                display.interfaceTransparency,
            ),
            expanded = transparencyExpanded,
            onToggle = { transparencyExpanded = !transparencyExpanded },
        ) {
            TargetAnchor(targetKey, "leaf.chrome.transparency")
            LabeledSlider(
                tag = AppearanceTags.DISPLAY_INTERFACE_TRANSPARENCY,
                title = R.string.termux_display_interface_transparency_title,
                summary = R.string.termux_display_interface_transparency_summary,
                value = display.interfaceTransparency,
                range = 0..ShellChromeState.MAX_TRANSPARENCY_PERCENT,
            ) { onDisplayChanged(display.copy(interfaceTransparency = it)) }
        }

        AppearanceResetButton(R.string.appearance_chrome_reset) { confirmReset = true }
    }

    if (confirmReset) {
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_title,
            message = R.string.appearance_reset_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onChange(ChromeThemeSettings())
                onDisplayChanged(display.copy(interfaceTransparency = ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT))
            },
            onDismiss = { confirmReset = false },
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

private fun sourceLabelRes(source: ChromeThemeSource): Int = when (source) {
    ChromeThemeSource.FOLLOW_TERMINAL -> R.string.appearance_chrome_source_follow
    ChromeThemeSource.BUNDLED -> R.string.appearance_chrome_source_bundled
    ChromeThemeSource.SYSTEM_DYNAMIC -> R.string.appearance_chrome_source_dynamic
}

private fun modeLabelRes(mode: AppearanceMode): Int = when (mode) {
    AppearanceMode.LIGHT -> R.string.appearance_chrome_mode_light
    AppearanceMode.DARK -> R.string.appearance_chrome_mode_dark
    AppearanceMode.SYSTEM -> R.string.appearance_chrome_mode_system
}

private fun accentColor(chrome: ChromeThemeSettings, fallback: TerminalColorSet): Int =
    chrome.accent ?: fallback.ansi[4]
