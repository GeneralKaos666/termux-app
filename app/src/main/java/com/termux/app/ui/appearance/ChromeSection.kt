package com.termux.app.ui.appearance

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.termux.app.ui.chromeBackgroundAlpha
import com.termux.app.ui.chromeTransparencyNeedsContrastWarning
import com.termux.app.ui.theme.resolveChromeScheme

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
    onReset: () -> Unit,
    targetKey: String? = null,
    appliedChrome: ChromeThemeSettings? = null,
    appliedTransparency: Int? = null,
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
    // A preset's low-contrast warning is about the chosen palette; System colours has no preset
    // and is corrected by Material You, so it is not checked against the bundled fallback.
    val contrastCheckedColors = when (chrome.source) {
        ChromeThemeSource.FOLLOW_TERMINAL -> terminalColors
        ChromeThemeSource.BUNDLED -> preset.colors
        ChromeThemeSource.SYSTEM_DYNAMIC -> null
    }
    val sourceChanged = appliedChrome?.let { chrome.source != it.source } == true
    val modeChanged = appliedChrome?.let { chrome.mode != it.mode } == true
    val schemeChanged = appliedChrome?.let {
        chrome.presetName != it.presetName || chrome.accent != it.accent
    } == true
    val transparencyChanged = appliedTransparency?.let {
        display.interfaceTransparency != it
    } == true
    val transparencyLowContrast = chromeTransparencyNeedsContrastWarning(display.interfaceTransparency)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        CollapsibleSection(
            title = stringResource(R.string.appearance_chrome_source),
            summary = stringResource(sourceLabelRes(chrome.source)),
            expanded = sourceExpanded,
            onToggle = { sourceExpanded = !sourceExpanded },
            changed = sourceChanged,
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
            changed = modeChanged,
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
                swatches = preset.colors.ansi.take(8),
                changed = schemeChanged,
            ) {
                TargetAnchor(targetKey, "leaf.chrome.theme")
                ThemeGallery(
                    selected = preset.colors,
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
                TargetAnchor(targetKey, "leaf.chrome.accent")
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
        if (contrastCheckedColors != null && hasLowContrast(contrastCheckedColors)) {
            Text(
                text = stringResource(R.string.appearance_chrome_contrast_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        CollapsibleSection(
            title = stringResource(R.string.appearance_chrome_transparency),
            summary = stringResource(
                if (transparencyLowContrast) {
                    R.string.appearance_summary_transparency_low_contrast
                } else {
                    R.string.appearance_summary_transparency
                },
                display.interfaceTransparency,
            ),
            expanded = transparencyExpanded,
            onToggle = { transparencyExpanded = !transparencyExpanded },
            changed = transparencyChanged,
        ) {
            TargetAnchor(targetKey, "leaf.chrome.transparency")
            LabeledSlider(
                tag = AppearanceTags.DISPLAY_INTERFACE_TRANSPARENCY,
                title = R.string.termux_display_interface_transparency_title,
                summary = R.string.termux_display_interface_transparency_summary,
                value = display.interfaceTransparency,
                range = 0..ShellChromeState.MAX_TRANSPARENCY_PERCENT,
            ) { onDisplayChanged(display.copy(interfaceTransparency = it)) }
            if (transparencyLowContrast) {
                Text(
                    text = stringResource(
                        R.string.appearance_chrome_transparency_warning,
                        ShellChromeState.CONTRAST_SAFE_TRANSPARENCY_PERCENT,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("appearance_chrome_transparency_warning"),
                )
            }
        }

        AppearanceResetButton(R.string.appearance_chrome_reset) { confirmReset = true }
    }

    if (confirmReset) {
        AppearanceConfirmDialog(
            title = R.string.appearance_reset_theme_title,
            message = R.string.appearance_reset_theme_message,
            confirmLabel = R.string.appearance_reset_confirm,
            onConfirm = {
                confirmReset = false
                onReset()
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

/** Background alpha the app-theme preview draws; exactly matches runtime chrome fade. */
internal fun appThemePreviewAlpha(transparencyPercent: Int): Float =
    chromeBackgroundAlpha(transparencyPercent)

/** Colours the App theme preview draws, resolved from the same runtime scheme Apply produces. */
internal data class AppThemePreviewColors(
    val terminalBackground: Color,
    val backdrop: Color,
    val onBackdrop: Color,
    val accent: Color,
    val alpha: Float,
)

/**
 * Resolves the preview's colours through the runtime chrome-scheme builder so System brightness
 * and Material You System colours render exactly as the applied shell will.
 */
internal fun appThemePreviewColors(
    context: Context,
    chrome: ChromeThemeSettings,
    display: DisplaySettings,
    terminalColors: TerminalColorSet,
    customPresets: List<ColorSchemePreset> = emptyList(),
    systemDark: Boolean = false,
): AppThemePreviewColors {
    val scheme = resolveChromeScheme(
        context = context,
        settings = chrome,
        terminalColors = terminalColors,
        terminalAvailable = true,
        systemDark = systemDark,
        customPresets = customPresets,
    )
    return AppThemePreviewColors(
        terminalBackground = Color(terminalColors.background),
        backdrop = scheme.background,
        onBackdrop = scheme.onBackground,
        accent = scheme.primary,
        alpha = appThemePreviewAlpha(display.interfaceTransparency),
    )
}

/** A small chrome sample using the staged source, brightness, scheme, accent and transparency. */
@Composable
internal fun AppThemePreview(
    chrome: ChromeThemeSettings,
    display: DisplaySettings,
    terminalColors: TerminalColorSet,
    modifier: Modifier = Modifier,
    customPresets: List<ColorSchemePreset> = emptyList(),
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val colors = remember(context, chrome, display, terminalColors, customPresets, systemDark) {
        appThemePreviewColors(context, chrome, display, terminalColors, customPresets, systemDark)
    }
    val accent = colors.accent
    val terminalBackground = colors.terminalBackground
    val backdrop = colors.backdrop
    val onBackdrop = colors.onBackdrop
    val alpha = colors.alpha
    val shape = RoundedCornerShape(14.dp)
    val description = stringResource(R.string.appearance_preview_chrome_label)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(156.dp)
            .clip(shape)
            .background(terminalBackground)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .testTag(AppearanceTags.PREVIEW_CHROME)
            .semantics { contentDescription = description }
            .padding(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(backdrop.copy(alpha = alpha))
                .border(1.dp, onBackdrop.copy(alpha = 0.22f), RoundedCornerShape(10.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(onBackdrop.copy(alpha = 0.72f)),
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(onBackdrop.copy(alpha = 0.4f)),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    PreviewChromeLine(0.9f, onBackdrop.copy(alpha = 0.7f))
                    PreviewChromeLine(0.7f, onBackdrop.copy(alpha = 0.45f))
                    PreviewChromeLine(0.82f, onBackdrop.copy(alpha = 0.45f))
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(50))
                                .background(accent),
                        )
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(50))
                                .background(onBackdrop.copy(alpha = 0.16f)),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(backdrop.copy(alpha = (alpha + 0.08f).coerceAtMost(1f)))
                        .border(1.dp, onBackdrop.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.82f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewChromeLine(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(5.dp)
            .clip(RoundedCornerShape(50))
            .background(color),
    )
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
