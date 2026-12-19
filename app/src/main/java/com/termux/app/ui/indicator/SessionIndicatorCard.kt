package com.termux.app.ui.indicator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.termux.app.domain.customization.indicator.IndicatorEvent
import com.termux.app.domain.customization.indicator.IndicatorLimits
import com.termux.app.domain.customization.indicator.IndicatorPayload
import com.termux.app.domain.customization.indicator.IndicatorSettings
import com.termux.app.domain.customization.indicator.renderIndicatorTemplate
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.materialIcon

/** Localized label for the event token and for screen readers. */
@Composable
internal fun indicatorEventLabel(event: IndicatorEvent): String = stringResource(
    when (event) {
        IndicatorEvent.SWITCH -> R.string.indicator_event_switch
        IndicatorEvent.CREATED -> R.string.indicator_event_created
        IndicatorEvent.CLOSED -> R.string.indicator_event_closed
        IndicatorEvent.EXITED -> R.string.indicator_event_exited
        IndicatorEvent.TITLE_CHANGED -> R.string.indicator_event_title_changed
        IndicatorEvent.BELL -> R.string.indicator_event_bell
    },
)

/** Small event glyphs, mapped onto the bundled icon set with a terminal fallback. */
private object IndicatorEventIcons {
    val Bell: ImageVector = materialIcon(
        "Bell",
        "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.9 2 2 2zm6-6v-5c0-3.07-1.63-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5" +
            "s-1.5.67-1.5 1.5v.68C7.64 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
    )

    fun forEvent(event: IndicatorEvent): ImageVector = when (event) {
        IndicatorEvent.BELL -> Bell
        IndicatorEvent.CLOSED -> ShellIcons.Close
        IndicatorEvent.CREATED -> ShellIcons.Add
        IndicatorEvent.SWITCH -> ShellIcons.SwapHoriz
        IndicatorEvent.TITLE_CHANGED -> ShellIcons.Edit
        IndicatorEvent.EXITED -> ShellIcons.TerminalWindow
    }
}

/**
 * The session indicator card: optional session icon and event glyph around the rendered template.
 *
 * The card is a polite live region for TalkBack but takes no pointer input, so touches pass
 * through to the terminal underneath.
 */
@Composable
internal fun SessionIndicatorCard(
    payload: IndicatorPayload,
    settings: IndicatorSettings,
    modifier: Modifier = Modifier,
) {
    val colors = resolveIndicatorColors(
        settings = settings,
        themeSurface = MaterialTheme.colorScheme.surfaceContainerHigh,
        themeOnSurface = MaterialTheme.colorScheme.onSurface,
        themeBorder = MaterialTheme.colorScheme.outlineVariant,
    )
    val eventLabel = indicatorEventLabel(payload.event)
    val text = remember(settings.template, payload, eventLabel, settings.multiline) {
        renderIndicatorTemplate(
            template = settings.template,
            payload = payload,
            eventLabel = eventLabel,
            multiline = settings.multiline,
        )
    }
    val shape = RoundedCornerShape(settings.cornerRadiusDp.dp)
    var cardModifier = modifier
        .testTag(SessionIndicatorTags.CARD)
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
                imageVector = ShellIcons.TerminalWindow,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier
                    .size(16.dp)
                    .testTag(SessionIndicatorTags.ICON),
            )
        }
        if (settings.showEventGlyph) {
            Icon(
                imageVector = IndicatorEventIcons.forEvent(payload.event),
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier
                    .size(14.dp)
                    .testTag(SessionIndicatorTags.EVENT_GLYPH),
            )
        }
        Text(
            text = text,
            color = colors.text,
            fontSize = settings.textSizeSp.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = if (settings.multiline) IndicatorLimits.OUTPUT_MAX_LINES else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
