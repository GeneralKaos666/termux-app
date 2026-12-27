package com.termux.app.ui.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.help.HelpSearchResults
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.sessions.SessionIcons

/** Offline Help home: guide cards, local search and the installed manpage entry. */
@Composable
internal fun HelpHomeScreen(
    topics: List<HelpTopic>,
    query: String,
    searchResults: HelpSearchResults,
    installedManPageCount: Int,
    manPageScanLoading: Boolean,
    onQueryChange: (String) -> Unit,
    onTopicClick: (HelpTopicId) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
    onOpenManPages: () -> Unit,
    onOpenWiki: () -> Unit,
    onRetryScan: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    val trimmedQuery = query.trim()

    ScreenScaffold(
        title = stringResource(R.string.settings_help_title),
        onBack = onBack,
        modifier = modifier.testTag(HelpTags.HOME),
        backTestTag = HelpTags.HOME_BACK,
        actions = {
            Box {
                IconButton(
                    onClick = { overflowExpanded = true },
                    modifier = Modifier.testTag(HelpTags.HOME_OVERFLOW),
                ) {
                    Icon(
                        imageVector = SessionIcons.MoreVert,
                        contentDescription = stringResource(R.string.help_more_options),
                    )
                }
                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = { overflowExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.help_open_wiki)) },
                        onClick = {
                            overflowExpanded = false
                            onOpenWiki()
                        },
                        modifier = Modifier.testTag(HelpTags.HOME_OVERFLOW_WIKI),
                    )
                }
            }
        },
    ) { bodyModifier ->
        Column(modifier = bodyModifier) {
            HelpSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.help_search_placeholder),
                tag = HelpTags.HOME_SEARCH,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag(HelpTags.HOME_CONTENT)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (trimmedQuery.isEmpty()) {
                    HomeBlankContent(
                        topics = topics,
                        installedManPageCount = installedManPageCount,
                        manPageScanLoading = manPageScanLoading,
                        onTopicClick = onTopicClick,
                        onOpenManPages = onOpenManPages,
                        onRetryScan = onRetryScan,
                    )
                } else {
                    HomeSearchContent(
                        searchResults = searchResults,
                        onTopicClick = onTopicClick,
                        onPageClick = onPageClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeBlankContent(
    topics: List<HelpTopic>,
    installedManPageCount: Int,
    manPageScanLoading: Boolean,
    onTopicClick: (HelpTopicId) -> Unit,
    onOpenManPages: () -> Unit,
    onRetryScan: () -> Unit,
) {
    HelpCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onOpenManPages)
                .testTag(HelpTags.HOME_MANPAGES_ENTRY)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.help_manpages_title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = ShellIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        if (manPageScanLoading) {
            Text(
                text = stringResource(R.string.help_manpages_scanning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .testTag(HelpTags.HOME_MANPAGES_LOADING)
                    .liveRegionPolite(),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.help_manpages_installed, installedManPageCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(HelpTags.HOME_MANPAGES_COUNT),
                )
                if (installedManPageCount == 0) {
                    HelpRetryButton(
                        tag = HelpTags.HOME_MANPAGES_RETRY,
                        onClick = onRetryScan,
                    )
                }
            }
        }
    }

    if (topics.isNotEmpty()) {
        HelpCard {
            topics.forEachIndexed { index, topic ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                HelpLinkRow(
                    title = topic.title,
                    summary = topic.summary,
                    tag = HelpTags.guideCard(topic.id),
                    onClick = { onTopicClick(topic.id) },
                )
            }
        }
    }
}

@Composable
private fun HomeSearchContent(
    searchResults: HelpSearchResults,
    onTopicClick: (HelpTopicId) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
) {
    val guides = searchResults.guides
    val manPages = searchResults.manPages
    if (guides.isEmpty() && manPages.isEmpty()) {
        HelpStatusMessage(
            text = stringResource(R.string.help_no_results),
            tag = HelpTags.HOME_NO_RESULTS,
        )
        return
    }

    if (guides.isNotEmpty()) {
        Column(modifier = Modifier.testTag(HelpTags.HOME_GUIDES_GROUP)) {
            HelpSectionHeader(stringResource(R.string.help_guides_group, guides.size))
            HelpCard {
                guides.forEachIndexed { index, topic ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    HelpLinkRow(
                        title = topic.title,
                        summary = topic.summary,
                        tag = HelpTags.guideResult(topic.id),
                        onClick = { onTopicClick(topic.id) },
                    )
                }
            }
        }
    }

    if (manPages.isNotEmpty()) {
        Column(modifier = Modifier.testTag(HelpTags.HOME_MANPAGES_GROUP)) {
            HelpSectionHeader(stringResource(R.string.help_manpages_group, manPages.size))
            HelpCard {
                manPages.forEachIndexed { index, entry ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    HelpLinkRow(
                        title = "${entry.key.name}(${entry.key.section})",
                        summary = entry.description,
                        tag = HelpTags.manPageResult(entry.key),
                        onClick = { onPageClick(entry) },
                    )
                }
            }
        }
    }
}
