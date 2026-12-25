package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.ResolvedExtraKeysStyle
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.ui.theme.LocalResolvedComponentStyles

private val PageDotsStyleLabels = PartStyleLabels(
    content = R.string.studio_extra_keys_page_dots_content,
    outline = R.string.studio_extra_keys_page_dots_outline,
    size = R.string.studio_extra_keys_page_dots_size,
)

@Composable
internal fun ExtraKeysStyleEditor(
    state: StudioState,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
) {
    val draft = state.draft
    val customization = draft.extraKeys
    val resolved = LocalResolvedComponentStyles.current
    var expandedPartNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val expandedParts = expandedPartNames.mapNotNull { name ->
        ExtraKeysStylePart.entries.firstOrNull { it.name == name }
    }.toSet()

    fun updateStyle(transform: (ExtraKeysStyle) -> ExtraKeysStyle) {
        state.update {
            it.copy(extraKeys = it.extraKeys.copy(style = transform(it.extraKeys.style)))
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        StudioStyleHeading()
        ExtraKeysStylePart.entries.forEach { part ->
            val expanded = part in expandedParts
            val overrideStyle = customization.style.partStyle(part)
            val resolvedStyle = resolved.extraKeys.partStyle(part)
            val isPageDots = part == ExtraKeysStylePart.PAGE_DOTS
            PartStyleSection(
                part = part.part,
                title = stringResource(part.labelRes),
                tagPrefix = part.name.lowercase(),
                labels = if (isPageDots) PageDotsStyleLabels else PartStyleLabels(),
                showOutlineWidth = !isPageDots,
                showBackgroundControls = !isPageDots,
                partTag = ExtraKeysEditorTags.stylePart(part),
                resetTag = ExtraKeysEditorTags.stylePartReset(part),
                contrastPrefix = part.name.lowercase(),
                override = overrideStyle,
                resolved = resolvedStyle,
                expanded = expanded,
                requiredContrast = TEXT_CONTRAST,
                onToggle = {
                    val next = if (expanded) expandedParts - part else expandedParts + part
                    expandedPartNames = next.map { it.name }
                },
                onPickColor = onPickColor,
                onStyleChange = { next ->
                    updateStyle { style -> style.withPart(part, next) }
                },
                onUseAccessible = { suggested ->
                    updateStyle { style ->
                        style.withPart(part, style.partStyle(part).copy(content = suggested))
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

internal fun ExtraKeysStyle.partStyle(part: ExtraKeysStylePart): PartStyle = when (part) {
    ExtraKeysStylePart.BAR -> bar
    ExtraKeysStylePart.KEY_NORMAL -> keyNormal
    ExtraKeysStylePart.KEY_MODIFIER -> keyModifier
    ExtraKeysStylePart.KEY_MODIFIER_ACTIVE -> keyModifierActive
    ExtraKeysStylePart.KEY_PRESSED -> keyPressed
    ExtraKeysStylePart.KEY_POPUP -> keyPopup
    ExtraKeysStylePart.WRITING_FIELD -> writingField
    ExtraKeysStylePart.PAGE_DOTS -> pageDots
}

internal fun ExtraKeysStyle.withPart(part: ExtraKeysStylePart, value: PartStyle): ExtraKeysStyle =
    when (part) {
        ExtraKeysStylePart.BAR -> copy(bar = value)
        ExtraKeysStylePart.KEY_NORMAL -> copy(keyNormal = value)
        ExtraKeysStylePart.KEY_MODIFIER -> copy(keyModifier = value)
        ExtraKeysStylePart.KEY_MODIFIER_ACTIVE -> copy(keyModifierActive = value)
        ExtraKeysStylePart.KEY_PRESSED -> copy(keyPressed = value)
        ExtraKeysStylePart.KEY_POPUP -> copy(keyPopup = value)
        ExtraKeysStylePart.WRITING_FIELD -> copy(writingField = value)
        ExtraKeysStylePart.PAGE_DOTS -> copy(pageDots = value)
    }

internal fun ResolvedExtraKeysStyle.partStyle(part: ExtraKeysStylePart): ResolvedPartStyle = when (part) {
    ExtraKeysStylePart.BAR -> bar
    ExtraKeysStylePart.KEY_NORMAL -> keyNormal
    ExtraKeysStylePart.KEY_MODIFIER -> keyModifier
    ExtraKeysStylePart.KEY_MODIFIER_ACTIVE -> keyModifierActive
    ExtraKeysStylePart.KEY_PRESSED -> keyPressed
    ExtraKeysStylePart.KEY_POPUP -> keyPopup
    ExtraKeysStylePart.WRITING_FIELD -> writingField
    ExtraKeysStylePart.PAGE_DOTS -> pageDots
}
