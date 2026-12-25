package com.termux.app.ui.statusindicator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.R
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorLimits
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.renderStatusIndicatorTemplate
import com.termux.app.ui.cornerShape
import com.termux.app.ui.theme.LocalAppCustomization

/** Localized label for the event token and for screen readers. */
@Composable
internal fun statusIndicatorEventLabel(event: StatusIndicatorEvent): String = stringResource(
    when (event) {
        StatusIndicatorEvent.SWITCH -> R.string.status_indicator_event_switch
        StatusIndicatorEvent.CREATED -> R.string.status_indicator_event_created
        StatusIndicatorEvent.CLOSED -> R.string.status_indicator_event_closed
        StatusIndicatorEvent.EXITED -> R.string.status_indicator_event_exited
        StatusIndicatorEvent.TITLE_CHANGED -> R.string.status_indicator_event_title_changed
        StatusIndicatorEvent.BELL -> R.string.status_indicator_event_bell
    },
)

/** The card outline follows the shell corner style while keeping the indicator's own radius. */
internal fun statusIndicatorShape(
    settings: StatusIndicatorSettings,
    cornerStyle: CornerStyle,
): CornerBasedShape = cornerShape(cornerStyle, settings.cornerRadiusDp)

/**
 * The session status indicator card: optional session icon and event glyph around the rendered template.
 *
 * The card is a polite live region for TalkBack but takes no pointer input, so touches pass
 * through to the terminal underneath.
 */
@Composable
internal fun StatusIndicatorCard(
    payload: StatusIndicatorPayload,
    settings: StatusIndicatorSettings,
    modifier: Modifier = Modifier,
    cornerStyle: CornerStyle = LocalAppCustomization.current.layout.cornerStyle,
) {
    val colors = resolveStatusIndicatorColors(
        settings = settings,
        themeSurface = MaterialTheme.colorScheme.surfaceContainerHigh,
        themeOnSurface = MaterialTheme.colorScheme.onSurface,
        themeBorder = MaterialTheme.colorScheme.outlineVariant,
    )
    val eventLabel = statusIndicatorEventLabel(payload.event)
    val text = remember(settings.template, payload, eventLabel, settings.multiline) {
        renderStatusIndicatorTemplate(
            template = settings.template,
            payload = payload,
            eventLabel = eventLabel,
            multiline = settings.multiline,
        )
    }
    val shape = statusIndicatorShape(settings, cornerStyle)
    var cardModifier = modifier
        .testTag(StatusIndicatorTags.CARD)
        .semantics { liveRegion = LiveRegionMode.Polite }
    if (settings.shadow) {
        cardModifier = cardModifier.shadow(elevation = 4.dp, shape = shape)
    }
    cardModifier = cardModifier.background(color = colors.background, shape = shape)
    val borderColor = colors.border
    if (borderColor != null && settings.borderWidthDp > 0) {
        cardModifier = cardModifier.border(
            width = settings.borderWidthDp.dp,
            color = borderColor,
            shape = shape,
        )
    }
    cardModifier = cardModifier.padding(
        horizontal = settings.paddingHorizontalDp.dp,
        vertical = settings.paddingVerticalDp.dp,
    )

    Row(
        modifier = cardModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (settings.showIcon) {
            Icon(
                imageVector = StatusIndicatorGlyphs.forIcon(settings.iconGlyph),
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier
                    .size(16.dp)
                    .testTag(StatusIndicatorTags.ICON),
            )
        }
        if (settings.showEventGlyph) {
            Icon(
                imageVector = StatusIndicatorGlyphs.forEvent(payload.event, settings.eventGlyphSet),
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier
                    .size(14.dp)
                    .testTag(StatusIndicatorTags.EVENT_GLYPH),
            )
        }
        Text(
            text = text,
            color = colors.text,
            fontSize = settings.textSizeSp.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = if (settings.multiline) StatusIndicatorLimits.OUTPUT_MAX_LINES else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
