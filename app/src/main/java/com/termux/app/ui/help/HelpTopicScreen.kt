package com.termux.app.ui.help

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.termux.app.domain.help.HelpCompanion
import com.termux.app.domain.help.HelpCompanionStatus
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import java.net.URI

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
        modifier = modifier.testTag(HelpTags.TOPIC),
        backTestTag = HelpTags.TOPIC_BACK,
    ) { bodyModifier ->
        Column(
            modifier = bodyModifier
                .verticalScroll(rememberScrollState())
                .testTag(HelpTags.TOPIC_CONTENT)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
            topic.blocks.forEachIndexed { index, block ->
                if (showsCompanionStatus &&
                    block is HelpBlock.RelatedTopics &&
                    companionStatuses.isNotEmpty() &&
                    !companionStatusShown
                ) {
                    CompanionStatusSection(companionStatuses)
                    companionStatusShown = true
                }
                HelpBlockView(
                    index = index,
                    block = block,
                    onRelatedTopic = onRelatedTopic,
                    onExternalLink = onExternalLink,
                    onAction = onAction,
                )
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

            is HelpBlock.Paragraph -> Text(
                text = block.text,
                style = MaterialTheme.typography.bodyMedium,
            )

            is HelpBlock.Bullets -> Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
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

            is HelpBlock.Code -> CodeBlock(index = index, text = block.text)

            is HelpBlock.Note -> Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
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

            is HelpBlock.Action -> HelpLinkRow(
                title = block.label,
                summary = block.summary,
                tag = HelpTags.action(index),
                onClick = { onAction(block.action) },
            )
        }
    }
}

@Composable
private fun CodeBlock(
    index: Int,
    text: String,
) {
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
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
                        copyPlainText(context, "termux command", text)
                        copied = true
                    },
                    modifier = Modifier.testTag(HelpTags.codeCopy(index)),
                ) {
                    Icon(
                        imageVector = if (copied) ShellIcons.Check else ShellIcons.Copy,
                        contentDescription = stringResource(
                            if (copied) R.string.help_copied else R.string.help_copy_action,
                        ),
                    )
                }
            }
            if (copied) {
                Text(
                    text = stringResource(R.string.help_copied),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .testTag(HelpTags.codeCopied(index))
                        .liveRegionPolite(),
                )
            }
        }
    }
}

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
                val statusText = stringResource(
                    when {
                        status.installed -> R.string.help_companion_installed
                        status.companion == HelpCompanion.FLOAT -> R.string.help_companion_built_in
                        status.companion == HelpCompanion.STYLING -> R.string.help_companion_replaced
                        else -> R.string.help_companion_not_installed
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
                        color = if (status.installed) {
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
