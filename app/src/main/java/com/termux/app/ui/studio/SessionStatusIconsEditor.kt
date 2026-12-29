@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.appearance.colorToHex
import com.termux.app.domain.customization.component.SessionStatusAppearance
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.customization.component.appearanceFor
import com.termux.app.domain.customization.component.defaultSessionStatusGlyph
import com.termux.app.domain.customization.component.resolveSessionStatusIcon
import com.termux.app.domain.sessions.SessionStatus
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.sessions.SessionStateDot
import com.termux.app.ui.sessions.StatusGlyph
import com.termux.app.ui.sessions.defaultSessionStatusColor

private val STATUS_EDITOR_ROWS = listOf(
    SessionStatus.IDLE,
    SessionStatus.BUSY,
    SessionStatus.UNSEEN,
    SessionStatus.EXITED_SUCCESS,
    SessionStatus.EXITED_ERROR,
)

private fun statusLabelRes(status: SessionStatus): Int = when (status) {
    SessionStatus.IDLE -> R.string.studio_status_idle
    SessionStatus.BUSY -> R.string.studio_status_busy
    SessionStatus.UNSEEN -> R.string.studio_status_unseen
    SessionStatus.EXITED_SUCCESS -> R.string.studio_status_exited
    SessionStatus.EXITED_ERROR -> R.string.studio_status_error
}

private fun glyphLabelRes(glyph: SessionStatusGlyph): Int = when (glyph) {
    SessionStatusGlyph.DOT -> R.string.studio_status_glyph_dot
    SessionStatusGlyph.RING -> R.string.studio_status_glyph_ring
    SessionStatusGlyph.RING_DOT -> R.string.studio_status_glyph_ring_dot
    SessionStatusGlyph.SQUARE -> R.string.studio_status_glyph_square
    SessionStatusGlyph.DIAMOND -> R.string.studio_status_glyph_diamond
    SessionStatusGlyph.TERMINAL -> R.string.studio_status_glyph_terminal
    SessionStatusGlyph.PROMPT -> R.string.studio_status_glyph_prompt
    SessionStatusGlyph.PLAY -> R.string.studio_status_glyph_play
    SessionStatusGlyph.PAUSE -> R.string.studio_status_glyph_pause
    SessionStatusGlyph.BELL -> R.string.studio_status_glyph_bell
    SessionStatusGlyph.SPARKLE -> R.string.studio_status_glyph_sparkle
    SessionStatusGlyph.CHECK -> R.string.studio_status_glyph_check
    SessionStatusGlyph.CROSS -> R.string.studio_status_glyph_cross
}

private fun SessionStatusCustomization.withAppearance(
    status: SessionStatus,
    appearance: SessionStatusAppearance,
): SessionStatusCustomization = when (status) {
    SessionStatus.IDLE -> copy(idle = appearance)
    SessionStatus.BUSY -> copy(busy = appearance)
    SessionStatus.UNSEEN -> copy(unseen = appearance)
    SessionStatus.EXITED_SUCCESS -> copy(exited = appearance)
    SessionStatus.EXITED_ERROR -> copy(error = appearance)
}

/** Per-state session-tab status icon editor: glyph chips, colour row and resets. */
@Composable
internal fun SessionStatusIconsEditor(
    status: SessionStatusCustomization,
    onStatusChange: (SessionStatusCustomization) -> Unit,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
) {
    var expandedName by rememberSaveable { mutableStateOf<String?>(null) }
    val expanded = expandedName?.let { name ->
        SessionStatus.entries.firstOrNull { it.name == name }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.studio_status_icons_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.studio_status_icons_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        STATUS_EDITOR_ROWS.forEach { sessionStatus ->
            val appearance = status.appearanceFor(sessionStatus)
            val resolved = resolveSessionStatusIcon(
                status = sessionStatus,
                customization = status,
                defaultColor = defaultSessionStatusColor(sessionStatus).toArgb(),
            )
            val isExpanded = expanded == sessionStatus
            val overridden = appearance.glyph != null || appearance.color != null
            val label = stringResource(statusLabelRes(sessionStatus))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(StudioEditorTags.statusRow(sessionStatus)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            expandedName = if (isExpanded) null else sessionStatus.name
                        }
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SessionStateDot(status = sessionStatus, customization = status)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            if (overridden) R.string.studio_status_custom else R.string.studio_status_default,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (isExpanded) {
                            QuickActionIcons.ChevronUp
                        } else {
                            QuickActionIcons.ChevronDown
                        },
                        contentDescription = stringResource(
                            if (isExpanded) R.string.studio_style_collapse else R.string.studio_style_expand,
                            label,
                        ),
                    )
                }
                if (isExpanded) {
                    Column(modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                        val defaultLabel = stringResource(R.string.studio_status_glyph_default)
                        FilterChip(
                            selected = appearance.glyph == null,
                            onClick = {
                                onStatusChange(
                                    status.withAppearance(
                                        sessionStatus,
                                        appearance.copy(glyph = null),
                                    ),
                                )
                            },
                            label = { Text(defaultLabel) },
                            leadingIcon = {
                                StatusGlyph(
                                    glyph = defaultSessionStatusGlyph(sessionStatus),
                                    color = LocalContentColor.current,
                                    modifier = Modifier.testTag(
                                        StudioEditorTags.statusGlyphPreview(sessionStatus, null),
                                    ),
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(StudioEditorTags.statusGlyph(sessionStatus, null)),
                        )
                        Spacer(Modifier.size(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SessionStatusGlyph.entries.forEach { glyph ->
                                val glyphLabel = stringResource(glyphLabelRes(glyph))
                                val selected = appearance.glyph == glyph
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = pickerCellBorderColor(selected, MaterialTheme.colorScheme),
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                onStatusChange(
                                                    status.withAppearance(
                                                        sessionStatus,
                                                        appearance.copy(glyph = glyph),
                                                    ),
                                                )
                                            },
                                        )
                                        .semantics { contentDescription = glyphLabel }
                                        .testTag(StudioEditorTags.statusGlyph(sessionStatus, glyph)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    StatusGlyph(
                                        glyph = glyph,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            LocalContentColor.current
                                        },
                                        modifier = Modifier.testTag(
                                            StudioEditorTags.statusGlyphPreview(sessionStatus, glyph),
                                        ),
                                    )
                                }
                            }
                        }
                        val selectedGlyphLabel = appearance.glyph?.let { stringResource(glyphLabelRes(it)) } ?: defaultLabel
                        Text(
                            text = "$label: $selectedGlyphLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        StatusColorRow(
                            label = stringResource(R.string.studio_status_colour),
                            color = resolved.color,
                            overridden = appearance.color != null,
                            tag = StudioEditorTags.statusColor(sessionStatus),
                            onClick = {
                                onPickColor(resolved.color) { picked ->
                                    onStatusChange(
                                        status.withAppearance(
                                            sessionStatus,
                                            appearance.copy(color = picked),
                                        ),
                                    )
                                }
                            },
                        )
                        TextButton(
                            onClick = {
                                onStatusChange(
                                    status.withAppearance(
                                        sessionStatus,
                                        appearance.copy(glyph = null, color = null),
                                    ),
                                )
                            },
                            enabled = overridden,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(StudioEditorTags.statusReset(sessionStatus)),
                        ) {
                            Text(stringResource(R.string.studio_status_reset))
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { onStatusChange(SessionStatusCustomization()) },
            enabled = status != SessionStatusCustomization(),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 4.dp)
                .testTag(StudioEditorTags.STATUS_RESET_ALL),
        ) {
            Text(stringResource(R.string.studio_status_reset_all))
        }
    }
}

@Composable
private fun StatusColorRow(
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
