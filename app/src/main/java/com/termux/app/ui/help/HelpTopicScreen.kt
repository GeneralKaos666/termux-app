package com.termux.app.ui.help

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpCompanionState
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.presentationState
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.sessions.SessionBarIcons
import java.net.URI
import kotlinx.coroutines.delay

private enum class CopyStatus {
    IDLE,
    COPIED,
    FAILED,
}

/** One offline guide article rendered from its structured block model. */
@Composable
internal fun HelpTopicScreen(
    topic: HelpTopic,
    directEntry: Boolean,
    companionStatuses: List<HelpCompanionStatus>,
    onRelatedTopic: (HelpTopicId) -> Unit,
    onExternalLink: (String) -> Unit,
    onBrowseAllHelp: () -> Unit,
    onBack: () -> Unit,
    onAction: (HelpAction) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        title = topic.title,
        onBack = onBack,
        showTitle = false,
        modifier = modifier.testTag(HelpTags.TOPIC),
        backTestTag = HelpTags.TOPIC_BACK,
    ) { bodyModifier ->
        Column(
            modifier = bodyModifier
                .verticalScroll(rememberScrollState())
                .testTag(HelpTags.TOPIC_CONTENT)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = topic.title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .testTag(HelpTags.TOPIC_TITLE)
                    .semantics { heading() },
            )
            if (topic.summary.isNotBlank()) {
                Text(
                    text = topic.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (directEntry) {
                TextButton(
                    onClick = onBrowseAllHelp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(HelpTags.TOPIC_BROWSE_ALL),
                ) {
                    Text(stringResource(R.string.help_browse_all))
                }
            }
            val showsCompanionStatus = topic.id == HelpTopicId.COMPANION_APPS ||
                topic.id == HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE
            var companionStatusShown = false
            var index = 0
            while (index < topic.blocks.size) {
                val block = topic.blocks[index]
                if (block is HelpBlock.Action) {
                    val actions = ArrayList<Pair<Int, HelpBlock.Action>>()
                    while (index < topic.blocks.size && topic.blocks[index] is HelpBlock.Action) {
                        actions += index to (topic.blocks[index] as HelpBlock.Action)
                        index += 1
                    }
                    HelpActionsSection(actions = actions, onAction = onAction)
                    continue
                }
                HelpBlockView(
                    index = index,
                    block = block,
                    onRelatedTopic = onRelatedTopic,
                    onExternalLink = onExternalLink,
                    onAction = onAction,
                )
                if (showsCompanionStatus &&
                    companionStatuses.isNotEmpty() &&
                    !companionStatusShown &&
                    block is HelpBlock.Paragraph
                ) {
                    CompanionStatusSection(companionStatuses)
                    companionStatusShown = true
                }
                index += 1
            }
            if (showsCompanionStatus &&
                companionStatuses.isNotEmpty() &&
                !companionStatusShown
            ) {
                CompanionStatusSection(companionStatuses)
            }
        }
    }
}

@Composable
private fun HelpBlockView(
    index: Int,
    block: HelpBlock,
    onRelatedTopic: (HelpTopicId) -> Unit,
    onExternalLink: (String) -> Unit,
    onAction: (HelpAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(HelpTags.block(index)),
    ) {
        when (block) {
            is HelpBlock.Heading -> Text(
                text = block.text,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(top = if (index == 0) 0.dp else 12.dp)
                    .semantics { heading() },
            )

            is HelpBlock.Paragraph -> SelectionContainer {
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            is HelpBlock.Bullets -> SelectionContainer {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    block.items.forEach { item ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            is HelpBlock.Code -> CodeBlock(index = index, text = block.text)

            is HelpBlock.Note -> Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            is HelpBlock.RelatedTopics -> HelpCard {
                block.topics.forEachIndexed { relatedIndex, id ->
                    if (relatedIndex > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    HelpLinkRow(
                        title = helpTopicTitle(id),
                        tag = HelpTags.related(id),
                        onClick = { onRelatedTopic(id) },
                    )
                }
            }

            is HelpBlock.ExternalLink -> HelpLinkRow(
                title = block.label,
                summary = compactExternalDestination(block.url),
                tag = HelpTags.externalLink(index),
                external = true,
                onClick = { onExternalLink(block.url) },
            )

            is HelpBlock.Action -> HelpActionRow(
                title = block.label,
                summary = block.summary,
                icon = actionIcon(block.action),
                tag = HelpTags.action(index),
                onClick = { onAction(block.action) },
            )
        }
    }
}

@Composable
private fun HelpActionsSection(
    actions: List<Pair<Int, HelpBlock.Action>>,
    onAction: (HelpAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(HelpTags.ACTIONS_GROUP),
    ) {
        HelpSectionHeader(stringResource(R.string.help_actions_heading))
        HelpCard {
            actions.forEachIndexed { position, (blockIndex, block) ->
                if (position > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(HelpTags.block(blockIndex)),
                ) {
                    HelpActionRow(
                        title = block.label,
                        summary = block.summary,
                        icon = actionIcon(block.action),
                        tag = HelpTags.action(blockIndex),
                        onClick = { onAction(block.action) },
                    )
                }
            }
        }
    }
}

private fun actionIcon(action: HelpAction): ImageVector = when (action) {
    HelpAction.CopyDiagnostics -> ShellIcons.Copy
    is HelpAction.OpenSettings -> SessionBarIcons.Settings
}

@Composable
private fun CodeBlock(
    index: Int,
    text: String,
) {
    val context = LocalContext.current
    var copyStatus by remember(text) { mutableStateOf(CopyStatus.IDLE) }
    val copyTarget = remember(text) {
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }
    val idleDescription = if (copyTarget.isEmpty()) {
        stringResource(R.string.help_copy_action)
    } else {
        stringResource(R.string.help_copy_action_command, copyTarget)
    }
    LaunchedEffect(copyStatus) {
        if (copyStatus != CopyStatus.IDLE) {
            delay(COPY_FEEDBACK_MS)
            copyStatus = CopyStatus.IDLE
        }
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
            )
            IconButton(
                onClick = {
                    copyStatus = if (
                        copyPlainText(context, HELP_CLIPBOARD_LABEL, text)
                    ) {
                        CopyStatus.COPIED
                    } else {
                        CopyStatus.FAILED
                    }
                },
                modifier = Modifier
                    .testTag(HelpTags.codeCopy(index))
                    .liveRegionPolite(),
            ) {
                Icon(
                    imageVector = when (copyStatus) {
                        CopyStatus.COPIED -> ShellIcons.Check
                        CopyStatus.FAILED -> ShellIcons.Close
                        CopyStatus.IDLE -> ShellIcons.Copy
                    },
                    contentDescription = when (copyStatus) {
                        CopyStatus.COPIED -> stringResource(R.string.help_copied)
                        CopyStatus.FAILED -> stringResource(R.string.help_copy_failed)
                        CopyStatus.IDLE -> idleDescription
                    },
                    tint = if (copyStatus == CopyStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        LocalContentColor.current
                    },
                )
            }
        }
    }
}

private const val COPY_FEEDBACK_MS = 2_000L

private fun compactExternalDestination(url: String): String = runCatching {
    val uri = URI(url)
    val host = uri.host ?: return@runCatching url
    val path = uri.path?.takeIf { it.isNotBlank() && it != "/" }.orEmpty()
    host + path
}.getOrDefault(url)

@Composable
private fun CompanionStatusSection(statuses: List<HelpCompanionStatus>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HelpSectionHeader(stringResource(R.string.help_companion_status_heading))
        HelpCard {
            statuses.forEachIndexed { index, status ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                val state = status.presentationState()
                val statusText = stringResource(
                    when (state) {
                        HelpCompanionState.INSTALLED -> R.string.help_companion_installed
                        HelpCompanionState.BUILT_IN -> R.string.help_companion_built_in
                        HelpCompanionState.REPLACED -> R.string.help_companion_replaced
                        HelpCompanionState.NOT_INSTALLED -> R.string.help_companion_not_installed
                    },
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag(HelpTags.companion(status.companion))
                        .semantics(mergeDescendants = true) {}
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = helpCompanionLabel(status.companion),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state == HelpCompanionState.INSTALLED) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
