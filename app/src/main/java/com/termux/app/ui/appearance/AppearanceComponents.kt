package com.termux.app.ui.appearance

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellConfirmDialog
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
internal fun ChoiceChip(
    label: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        modifier = modifier,
    )
}

@Composable
internal fun <T> EnumChipRow(
    entries: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelRes: (T) -> Int,
) {
    ChipRow {
        entries.forEach { entry ->
            ChoiceChip(
                label = labelRes(entry),
                selected = entry == selected,
                onClick = { onSelect(entry) },
            )
        }
    }
}

@Composable
internal fun AppearanceTabIntro(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
internal fun AppearanceConfirmDialog(
    title: Int,
    message: Int,
    confirmLabel: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissModifier: Modifier = Modifier,
) {
    ShellConfirmDialog(
        title = stringResource(title),
        message = stringResource(message),
        confirmLabel = stringResource(confirmLabel),
        dismissLabel = stringResource(R.string.appearance_action_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmModifier = modifier,
        dismissModifier = dismissModifier,
    )
}

@Composable
internal fun AppearanceResetButton(
    label: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(stringResource(label))
    }
    Spacer(Modifier.height(16.dp))
}

/** The shared Discard/Apply bar pinned below every Appearance tab while edits are staged. */
@Composable
internal fun AppearanceApplyBar(
    hasChanges: Boolean,
    changedSections: Int,
    busy: Boolean,
    applyPhase: ApplyPhase,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    val animationsEnabled = LocalShellAnimationsEnabled.current
    AnimatedVisibility(
        visible = hasChanges || applyPhase != ApplyPhase.IDLE,
        enter = if (animationsEnabled) {
            slideInVertically(tween(ShellMotion.MEDIUM_MS, easing = ShellEaseOut)) { it } +
                fadeIn(tween(ShellMotion.SHORT_MS))
        } else {
            EnterTransition.None
        },
        exit = if (animationsEnabled) {
            slideOutVertically(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut)) { it } +
                fadeOut(tween(ShellMotion.SHORT_MS))
        } else {
            ExitTransition.None
        },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (applyPhase) {
                        ApplyPhase.SAVING -> Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                                .testTag(AppearanceTags.APPLY_PROGRESS),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.appearance_apply_saving),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        ApplyPhase.FAILED -> Text(
                            text = stringResource(R.string.appearance_apply_error),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                                .testTag(AppearanceTags.APPLY_ERROR),
                        )

                        ApplyPhase.IDLE -> Text(
                            text = pluralStringResource(
                                R.plurals.appearance_unsaved_sections,
                                changedSections.coerceAtLeast(1),
                                changedSections.coerceAtLeast(1),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                                .testTag(AppearanceTags.UNSAVED_CHANGES),
                        )
                    }
                    TextButton(
                        onClick = onDiscard,
                        enabled = !busy,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag(AppearanceTags.ACTION_DISCARD),
                    ) {
                        Text(stringResource(R.string.appearance_action_discard))
                    }
                    Button(
                        onClick = onApply,
                        enabled = !busy,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag(AppearanceTags.ACTION_APPLY),
                    ) {
                        Text(
                            stringResource(
                                if (applyPhase == ApplyPhase.FAILED) {
                                    R.string.appearance_action_retry
                                } else {
                                    R.string.appearance_action_apply
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppearanceScrollableTab(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }),
        content = content,
    )
}

/**
 * An expandable Appearance category: title and current-value summary in the header, controls in
 * the body. Swatches, when supplied, preview the active colour scheme next to the summary. The
 * [changed] badge marks a section whose draft differs from the applied snapshot.
 */
@Composable
internal fun CollapsibleSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    swatches: List<Int> = emptyList(),
    changed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stateText = stringResource(
        if (expanded) R.string.appearance_section_expanded else R.string.appearance_section_collapsed,
    )
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val shape = MaterialTheme.shapes.medium
    // Draw the shape with background/border instead of clipping the container. A clip layer on a
    // tall collapsible body (the theme gallery is > 8000 px with many user presets) hits Compose's
    // generic-outline path-op precision limit: taps below 8192 px from the top would stop working.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(shape)
                    .clickable(onClick = onToggle)
                    .semantics {
                        role = Role.Button
                        stateDescription = stateText
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (changed) {
                            Text(
                                text = stringResource(R.string.appearance_section_changed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (swatches.isNotEmpty()) {
                            AnsiSwatchStrip(
                                colors = swatches.take(8),
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) QuickActionIcons.ChevronDown else QuickActionIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = if (animationsEnabled) {
                    expandVertically(
                        animationSpec = tween(ShellMotion.SHORT_MS, easing = ShellEaseOut),
                    ) + fadeIn(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
                } else {
                    EnterTransition.None
                },
                exit = if (animationsEnabled) {
                    shrinkVertically(
                        animationSpec = tween(ShellMotion.SHORT_MS, easing = ShellEaseOut),
                    ) + fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
                } else {
                    ExitTransition.None
                },
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

/**
 * A row of ANSI colour swatches with a neutral frame and 1dp inset, so near-black colours remain
 * visible against dark surfaces. Use [fillWidth] for equal-width strips in preset cards.
 */
@Composable
internal fun AnsiSwatchStrip(
    colors: List<Int>,
    modifier: Modifier = Modifier,
    swatchHeight: Dp = 8.dp,
    swatchWidth: Dp = swatchHeight,
    fillWidth: Boolean = false,
) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(1.dp)
            .testTag(AppearanceTags.SWATCH_STRIP),
    ) {
        colors.forEach { color ->
            Box(
                modifier = if (fillWidth) {
                    Modifier
                        .weight(1f)
                        .height(swatchHeight)
                        .background(Color(color))
                } else {
                    Modifier
                        .size(width = swatchWidth, height = swatchHeight)
                        .background(Color(color))
                },
            )
        }
    }
}
