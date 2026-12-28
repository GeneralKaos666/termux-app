package com.termux.app.ui.help

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite

/** A section heading inside a Help screen. */
@Composable
internal fun HelpSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    liveRegion: Boolean = false,
) {
    val semanticsModifier = if (liveRegion) {
        Modifier
            .semantics { heading() }
            .liveRegionPolite()
    } else {
        Modifier.semantics { heading() }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(top = 16.dp, bottom = 8.dp, start = 4.dp)
            .then(semanticsModifier),
    )
}

/** A polite live-region status message used for loading, empty and error states. */
@Composable
internal fun HelpStatusMessage(
    text: String,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag(tag)
            .liveRegionPolite(),
    )
}

/** A tappable Help row with a title, optional summary and internal or external affordance. */
@Composable
internal fun HelpLinkRow(
    title: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    matchContext: String? = null,
    titleStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    external: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!matchContext.isNullOrBlank()) {
                Text(
                    text = matchContext,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Icon(
            imageVector = if (external) ShellIcons.OpenInNew else ShellIcons.ChevronRight,
            contentDescription = if (external) {
                stringResource(R.string.help_external_opens_in_browser)
            } else {
                null
            },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** A rounded tonal card that groups Help rows. */
@Composable
internal fun HelpCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

/** Shared Help search field. */
@Composable
internal fun HelpSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tag: String,
    modifier: Modifier = Modifier,
    clearTag: String? = null,
    clearDescription: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                imageVector = ShellIcons.Search,
                contentDescription = null,
            )
        },
        trailingIcon = if (clearTag != null && value.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.testTag(clearTag),
                ) {
                    Icon(
                        imageVector = ShellIcons.Close,
                        contentDescription = clearDescription,
                    )
                }
            }
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics { contentDescription = placeholder },
    )
}

/** A retry action with a 48 dp touch target. */
@Composable
internal fun HelpRetryButton(
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HelpActionButton(
        text = stringResource(R.string.help_retry_action),
        tag = tag,
        onClick = onClick,
        modifier = modifier,
    )
}

/** A text action with a 48 dp touch target. */
@Composable
internal fun HelpActionButton(
    text: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag),
    ) {
        Text(text)
    }
}

/** A typed Help action row with a leading action icon instead of a navigation chevron. */
@Composable
internal fun HelpActionRow(
    title: String,
    tag: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Neutral clipboard label shared by Help code and inline copy actions. */
internal const val HELP_CLIPBOARD_LABEL = "Termux Help"

/** Copies plain text to the device clipboard and reports whether it succeeded. */
internal fun copyPlainText(context: Context, label: String, text: String): Boolean {
    val clipboard = runCatching {
        context.getSystemService(ClipboardManager::class.java)
    }.getOrNull() ?: return false
    return runCatching {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    }.getOrDefault(false)
}

/** Resolved guide title for a typed internal topic link. */
@Composable
internal fun helpTopicTitle(id: HelpTopicId): String = stringResource(
    when (id) {
        HelpTopicId.GETTING_STARTED -> R.string.help_topic_getting_started
        HelpTopicId.SESSIONS_AND_FLOAT -> R.string.help_topic_sessions_and_float
        HelpTopicId.KEYBOARD -> R.string.help_topic_keyboard
        HelpTopicId.TERMINAL_CONTROLS -> R.string.help_topic_terminal_controls
        HelpTopicId.APPEARANCE -> R.string.help_topic_appearance
        HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE -> R.string.help_topic_snippets_and_command_palette
        HelpTopicId.BACKUP_RESTORE -> R.string.help_topic_backup_restore
        HelpTopicId.ADVANCED_NOTIFICATIONS -> R.string.help_topic_advanced_notifications
        HelpTopicId.COMPANION_APPS -> R.string.help_topic_companion_apps
        HelpTopicId.TROUBLESHOOTING_STARTUP -> R.string.help_topic_troubleshooting_startup
        HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY -> R.string.help_topic_troubleshooting_input_display
        HelpTopicId.TROUBLESHOOTING_BACKUP -> R.string.help_topic_troubleshooting_backup
        HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE ->
            R.string.help_topic_troubleshooting_companions_service
        HelpTopicId.TROUBLESHOOTING_MANPAGES -> R.string.help_topic_troubleshooting_manpages
    },
)

/** Resolved companion app label. */
@Composable
internal fun helpCompanionLabel(id: HelpCompanion): String = stringResource(
    when (id) {
        HelpCompanion.API -> R.string.help_companion_api
        HelpCompanion.X11 -> R.string.help_companion_x11
        HelpCompanion.WIDGET -> R.string.help_companion_widget
        HelpCompanion.BOOT -> R.string.help_companion_boot
        HelpCompanion.STYLING -> R.string.help_companion_styling
        HelpCompanion.FLOAT -> R.string.help_companion_float
        HelpCompanion.TASKER -> R.string.help_companion_tasker
    },
)
