@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.customization.component.ResolvedSessionBarStyle
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.sanitized
import com.termux.app.domain.customization.component.sizeRange
import com.termux.app.ui.hasOverrideToken
import com.termux.app.ui.keys.QuickActionIcons
import kotlin.math.roundToInt

internal const val TEXT_CONTRAST = 4.5
internal const val ICON_CONTRAST = 3.0

/** Labels for the token controls shared by every component style section. */
internal data class PartStyleLabels(
    val fill: Int = R.string.studio_style_fill,
    val content: Int = R.string.studio_style_content,
    val outline: Int = R.string.studio_style_outline,
    val size: Int = R.string.studio_style_size,
)

@Composable
internal fun StylePartSection(
    part: SessionBarStylePart,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onStyleChange: (PartStyle) -> Unit,
    onUseAccessible: (Int) -> Unit,
) {
    PartStyleSection(
        part = part.part,
        title = stringResource(part.labelRes),
        tagPrefix = part.name.lowercase(),
        partTag = StudioEditorTags.part(part),
        resetTag = StudioEditorTags.partReset(part),
        contrastPrefix = part.name.lowercase(),
        override = override,
        resolved = resolved,
        expanded = expanded,
        requiredContrast = if (requiresTextContrast(part.part)) TEXT_CONTRAST else ICON_CONTRAST,
        onToggle = onToggle,
        onPickColor = onPickColor,
        onStyleChange = onStyleChange,
        onUseAccessible = onUseAccessible,
    )
}

/** Shared style accordion used by the session-bar and extra-keys editors. */
@Composable
internal fun PartStyleSection(
    part: ComponentPart,
    title: String,
    tagPrefix: String,
    partTag: String,
    resetTag: String,
    contrastPrefix: String,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    expanded: Boolean,
    requiredContrast: Double,
    onToggle: () -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onStyleChange: (PartStyle) -> Unit,
    onUseAccessible: (Int) -> Unit,
    labels: PartStyleLabels = PartStyleLabels(),
    showOutlineWidth: Boolean = true,
    showBackgroundControls: Boolean = true,
) {
    val tokenCount = override.sanitized(part).tokenCount()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .testTag(partTag)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (tokenCount > 0) {
                    stringResource(R.string.studio_style_overridden, tokenCount)
                } else {
                    stringResource(R.string.studio_style_inherited)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (expanded) {
                    QuickActionIcons.ChevronUp
                } else {
                    QuickActionIcons.ChevronDown
                },
                contentDescription = stringResource(
                    if (expanded) R.string.studio_style_collapse else R.string.studio_style_expand,
                    title,
                ),
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                PartStyleControls(
                    part = part,
                    override = override,
                    resolved = resolved,
                    tagPrefix = tagPrefix,
                    onPickColor = onPickColor,
                    onStyleChange = onStyleChange,
                    labels = labels,
                    showOutlineWidth = showOutlineWidth,
                    showBackgroundControls = showBackgroundControls,
                )
                ContrastWarning(
                    prefix = contrastPrefix,
                    override = override,
                    resolved = resolved,
                    required = requiredContrast,
                    onUseAccessible = onUseAccessible,
                )
                OutlinedButton(
                    onClick = { onStyleChange(PartStyle()) },
                    enabled = override.hasOverrideToken(part),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(resetTag),
                ) {
                    Text(stringResource(R.string.studio_style_reset_part))
                }
            }
        }
    }
}

@Composable
internal fun PartStyleControls(
    part: ComponentPart,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    tagPrefix: String,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    onStyleChange: (PartStyle) -> Unit,
    labels: PartStyleLabels = PartStyleLabels(),
    showOutlineWidth: Boolean = true,
    showBackgroundControls: Boolean = true,
) {
    if (showBackgroundControls) {
        PartColorRow(
            label = stringResource(labels.fill),
            color = resolved.fill,
            overridden = override.fill != null,
            tag = StudioEditorTags.color(tagPrefix, "fill"),
            onClick = { onPickColor(resolved.fill) { picked -> onStyleChange(override.copy(fill = picked)) } },
        )
    }
    PartColorRow(
        label = stringResource(labels.content),
        color = resolved.content,
        overridden = override.content != null,
        tag = StudioEditorTags.color(tagPrefix, "content"),
        onClick = {
            onPickColor(resolved.content) { picked -> onStyleChange(override.copy(content = picked)) }
        },
    )
    PartColorRow(
        label = stringResource(labels.outline),
        color = resolved.outline,
        overridden = override.outline != null,
        tag = StudioEditorTags.color(tagPrefix, "outline"),
        onClick = {
            onPickColor(resolved.outline) { picked -> onStyleChange(override.copy(outline = picked)) }
        },
    )
    if (showOutlineWidth) {
        EditorSlider(
            tag = StudioEditorTags.styleSlider(tagPrefix, "outline_width"),
            title = stringResource(R.string.studio_style_outline_width),
            stateLabel = tokenStatus(override.outlineWidthDp != null),
            value = resolved.outlineWidthDp,
            range = 0..ComponentLimits.MAX_OUTLINE_WIDTH_DP,
            unit = stringResource(R.string.appearance_unit_dp),
            onChange = { onStyleChange(override.copy(outlineWidthDp = it)) },
        )
    }
    if (showBackgroundControls) {
        EditorSlider(
            tag = StudioEditorTags.styleSlider(tagPrefix, "transparency"),
            title = stringResource(R.string.studio_style_transparency),
            stateLabel = tokenStatus(override.transparencyPercent != null),
            value = resolved.transparencyPercent,
            range = 0..ComponentLimits.MAX_TRANSPARENCY_PERCENT,
            unit = stringResource(R.string.studio_unit_percent),
            onChange = { onStyleChange(override.copy(transparencyPercent = it)) },
        )
        Text(
            text = stringResource(R.string.studio_style_corner_style) + " · " +
                tokenStatus(override.cornerStyle != null),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = resolved.cornerStyle == CornerStyle.ROUNDED,
                onClick = { onStyleChange(override.copy(cornerStyle = CornerStyle.ROUNDED)) },
                label = { Text(stringResource(R.string.studio_style_corner_rounded)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(StudioEditorTags.cornerStyle(tagPrefix, cut = false)),
            )
            FilterChip(
                selected = resolved.cornerStyle == CornerStyle.CUT,
                onClick = { onStyleChange(override.copy(cornerStyle = CornerStyle.CUT)) },
                label = { Text(stringResource(R.string.studio_style_corner_cut)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(StudioEditorTags.cornerStyle(tagPrefix, cut = true)),
            )
        }
        EditorSlider(
            tag = StudioEditorTags.styleSlider(tagPrefix, "corner_radius"),
            title = stringResource(R.string.studio_style_corner_radius),
            stateLabel = tokenStatus(override.cornerRadiusDp != null),
            value = resolved.cornerRadiusDp,
            range = 0..ComponentLimits.MAX_CORNER_RADIUS_DP,
            unit = stringResource(R.string.appearance_unit_dp),
            onChange = { onStyleChange(override.copy(cornerRadiusDp = it)) },
        )
    }
    val sizeRange = part.sizeRange
    if (sizeRange != null) {
        EditorSlider(
            tag = StudioEditorTags.styleSlider(tagPrefix, "size"),
            title = stringResource(labels.size),
            stateLabel = tokenStatus(override.size != null),
            value = resolved.size.roundToInt(),
            range = sizeRange.start.roundToInt()..sizeRange.endInclusive.roundToInt(),
            unit = stringResource(part.sizeUnitRes()),
            onChange = { onStyleChange(override.copy(size = it.toFloat())) },
        )
    }
}

@Composable
private fun PartColorRow(
    label: String,
    color: Int,
    overridden: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            Text(
                text = tokenStatus(overridden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = colorToHex(color),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(color)),
        )
    }
}

@Composable
private fun EditorSlider(
    tag: String,
    title: String,
    stateLabel: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChange: (Int) -> Unit,
) {
    val minValue = range.first.toFloat()
    val maxValue = range.last.toFloat()
    val shownValue = value.coerceIn(range.first, range.last)
    val sliderState = rememberSliderState(shownValue.toFloat(), trackRange = minValue..maxValue)
    LaunchedEffect(shownValue) {
        val target = shownValue.toFloat()
        if (sliderState.value != target) sliderState.value = target
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f))
        Text(
            text = "$shownValue$unit · $stateLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Slider(
        state = sliderState,
        onValueChange = { raw ->
            val chosen = raw.roundToInt()
            if (chosen != value) onChange(chosen)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics { contentDescription = title },
    )
}

@Composable
internal fun ContrastWarning(
    prefix: String,
    override: PartStyle,
    resolved: ResolvedPartStyle,
    required: Double,
    onUseAccessible: (Int) -> Unit,
) {
    val overridden = override.content != null || override.fill != null
    val ratio = ColorMath.contrastRatio(resolved.content, resolved.fill)
    if (overridden && ratio < required) {
        val suggestion = remember(resolved.content, resolved.fill, required) {
            ColorMath.ensureContrast(resolved.content, resolved.fill, required)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag(StudioEditorTags.contrastWarning(prefix)),
        ) {
            Text(
                text = stringResource(R.string.studio_contrast_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(
                onClick = { onUseAccessible(suggestion) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(StudioEditorTags.contrastFix(prefix)),
            ) {
                Text(stringResource(R.string.studio_contrast_fix))
            }
        }
    }
}

internal fun SessionBarStyle.partStyle(part: SessionBarStylePart): PartStyle = when (part) {
    SessionBarStylePart.BAR -> bar
    SessionBarStylePart.TAB_ACTIVE -> tabActive
    SessionBarStylePart.TAB_INACTIVE -> tabInactive
    SessionBarStylePart.INDICATOR -> indicator
    SessionBarStylePart.COLLAPSE -> collapse
    SessionBarStylePart.NEW_SESSION -> newSession
    SessionBarStylePart.ACTION_BUTTON -> actionButton
}

internal fun SessionBarStyle.withPart(part: SessionBarStylePart, value: PartStyle): SessionBarStyle =
    when (part) {
        SessionBarStylePart.BAR -> copy(bar = value)
        SessionBarStylePart.TAB_ACTIVE -> copy(tabActive = value)
        SessionBarStylePart.TAB_INACTIVE -> copy(tabInactive = value)
        SessionBarStylePart.INDICATOR -> copy(indicator = value)
        SessionBarStylePart.COLLAPSE -> copy(collapse = value)
        SessionBarStylePart.NEW_SESSION -> copy(newSession = value)
        SessionBarStylePart.ACTION_BUTTON -> copy(actionButton = value)
    }

internal fun ResolvedSessionBarStyle.partStyle(part: SessionBarStylePart): ResolvedPartStyle =
    when (part) {
        SessionBarStylePart.BAR -> bar
        SessionBarStylePart.TAB_ACTIVE -> tabActive
        SessionBarStylePart.TAB_INACTIVE -> tabInactive
        SessionBarStylePart.INDICATOR -> indicator
        SessionBarStylePart.COLLAPSE -> collapse
        SessionBarStylePart.NEW_SESSION -> newSession
        SessionBarStylePart.ACTION_BUTTON -> actionButton
    }

private fun PartStyle.tokenCount(): Int = listOf(
    fill,
    content,
    outline,
    outlineWidthDp,
    transparencyPercent,
    cornerStyle,
    cornerRadiusDp,
    size,
).count { it != null }

@Composable
internal fun tokenStatus(overridden: Boolean): String = stringResource(
    if (overridden) R.string.studio_style_token_overridden else R.string.studio_style_token_inherited,
)

private fun ComponentPart.sizeUnitRes(): Int = when (this) {
    ComponentPart.EXTRA_KEY_NORMAL,
    ComponentPart.EXTRA_KEY_MODIFIER,
    ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE,
    ComponentPart.EXTRA_KEY_PRESSED,
    -> R.string.studio_unit_sp
    else -> R.string.appearance_unit_dp
}

private fun requiresTextContrast(part: ComponentPart): Boolean = when (part) {
    ComponentPart.SESSION_BAR,
    ComponentPart.SESSION_TAB_ACTIVE,
    ComponentPart.SESSION_TAB_INACTIVE,
    -> true
    else -> false
}
