package com.termux.app.ui.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import com.termux.app.domain.help.HelpSearchMatch
import com.termux.app.domain.help.HelpSearchResults
import com.termux.app.domain.help.HelpTopic
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.sessions.SessionIcons

private const val HOME_MANPAGE_RESULT_LIMIT = 20

/** Pinned blank-Home sections, so troubleshooting is one tap from the search field. */
internal enum class HomeSection(val tag: String, val labelRes: Int) {
    GUIDES(HelpTags.HOME_SECTION_GUIDES, R.string.help_guides_heading),
    TROUBLESHOOTING(HelpTags.HOME_SECTION_TROUBLESHOOTING, R.string.help_troubleshooting_heading),
    MANPAGES(HelpTags.HOME_SECTION_MANPAGES, R.string.help_manpages_tab),
}

/** Offline Help home: guide cards, local search and the installed manpage entry. */
@Composable
internal fun HelpHomeScreen(
    topics: List<HelpTopic>,
    query: String,
    searchResults: HelpSearchResults,
    installedManPageCount: Int,
    manPageScanLoading: Boolean,
    scanFailed: Boolean = false,
    onQueryChange: (String) -> Unit,
    onTopicClick: (HelpTopicId) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
    onOpenManPages: () -> Unit,
    onOpenWiki: () -> Unit,
    onRetryScan: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenManPagesFromSearch: (String) -> Unit = { onOpenManPages() },
    selectedSection: HomeSection = HomeSection.GUIDES,
    onSectionChange: (HomeSection) -> Unit = {},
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
                clearTag = HelpTags.HOME_SEARCH_CLEAR,
                clearDescription = stringResource(R.string.help_search_clear),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (trimmedQuery.isEmpty()) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedSection.ordinal,
                    edgePadding = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(HelpTags.HOME_SECTIONS_ROW),
                ) {
                    HomeSection.entries.forEach { section ->
                        Tab(
                            selected = section == selectedSection,
                            onClick = { onSectionChange(section) },
                            modifier = Modifier.testTag(section.tag),
                            text = { Text(stringResource(section.labelRes)) },
                        )
                    }
                }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag(HelpTags.HOME_CONTENT),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    if (trimmedQuery.isEmpty()) {
                        HomeBlankContent(
                            topics = topics,
                            selectedSection = selectedSection,
                            installedManPageCount = installedManPageCount,
                            manPageScanLoading = manPageScanLoading,
                            scanFailed = scanFailed,
                            onTopicClick = onTopicClick,
                            onOpenManPages = onOpenManPages,
                            onRetryScan = onRetryScan,
                        )
                    } else {
                        HomeSearchContent(
                            searchResults = searchResults,
                            onTopicClick = onTopicClick,
                            onPageClick = onPageClick,
                            onQueryChange = onQueryChange,
                            onOpenManPagesFromSearch = onOpenManPagesFromSearch,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeBlankContent(
    topics: List<HelpTopic>,
    selectedSection: HomeSection,
    installedManPageCount: Int,
    manPageScanLoading: Boolean,
    scanFailed: Boolean,
    onTopicClick: (HelpTopicId) -> Unit,
    onOpenManPages: () -> Unit,
    onRetryScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val guides = topics.filterNot { it.id.isTroubleshooting }
    val troubleshooting = topics.filter { it.id.isTroubleshooting }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (selectedSection) {
            HomeSection.GUIDES -> if (guides.isNotEmpty()) {
                HomeTopicGroup(
                    heading = stringResource(R.string.help_guides_heading),
                    topics = guides,
                    tag = HelpTags.HOME_BLANK_GUIDES_GROUP,
                    onTopicClick = onTopicClick,
                )
            }

            HomeSection.TROUBLESHOOTING -> if (troubleshooting.isNotEmpty()) {
                HomeTopicGroup(
                    heading = stringResource(R.string.help_troubleshooting_heading),
                    topics = troubleshooting,
                    tag = HelpTags.HOME_BLANK_TROUBLESHOOTING_GROUP,
                    onTopicClick = onTopicClick,
                )
            }

            HomeSection.MANPAGES -> Column(
                modifier = Modifier.testTag(HelpTags.HOME_BLANK_MANPAGES_GROUP),
            ) {
                HomeManPagesEntry(
                    installedManPageCount = installedManPageCount,
                    manPageScanLoading = manPageScanLoading,
                    scanFailed = scanFailed,
                    onOpenManPages = onOpenManPages,
                    onRetryScan = onRetryScan,
                )
            }
        }
    }
}

@Composable
private fun HomeTopicGroup(
    heading: String,
    topics: List<HelpTopic>,
    tag: String,
    onTopicClick: (HelpTopicId) -> Unit,
) {
    Column(modifier = Modifier.testTag(tag)) {
        HelpSectionHeader(heading)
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
private fun HomeManPagesEntry(
    installedManPageCount: Int,
    manPageScanLoading: Boolean,
    scanFailed: Boolean,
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
        when {
            manPageScanLoading -> Text(
                text = stringResource(R.string.help_manpages_scanning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .testTag(HelpTags.HOME_MANPAGES_LOADING)
                    .liveRegionPolite(),
            )

            scanFailed -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.help_manpages_scan_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(HelpTags.HOME_MANPAGES_SCAN_FAILED)
                        .liveRegionPolite(),
                )
                HelpRetryButton(
                    tag = HelpTags.HOME_MANPAGES_RETRY,
                    onClick = onRetryScan,
                )
            }

            installedManPageCount == 0 -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.help_no_local_man_pages),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(HelpTags.HOME_MANPAGES_COUNT)
                        .liveRegionPolite(),
                )
                HelpRetryButton(
                    tag = HelpTags.HOME_MANPAGES_RETRY,
                    onClick = onRetryScan,
                )
            }

            else -> Text(
                text = stringResource(R.string.help_manpages_installed, installedManPageCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .testTag(HelpTags.HOME_MANPAGES_COUNT)
                    .liveRegionPolite(),
            )
        }
    }
}

@Composable
private fun HomeSearchContent(
    searchResults: HelpSearchResults,
    onTopicClick: (HelpTopicId) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenManPagesFromSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val guides = searchResults.guides
    val manPages = searchResults.manPages
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (guides.isEmpty() && manPages.isEmpty()) {
            HelpStatusMessage(
                text = stringResource(R.string.help_no_results),
                tag = HelpTags.HOME_NO_RESULTS,
            )
            HelpActionButton(
                text = stringResource(R.string.help_search_clear),
                tag = HelpTags.HOME_NO_RESULTS_CLEAR,
                onClick = { onQueryChange("") },
            )
            return@Column
        }

        if (guides.isNotEmpty()) {
            Column(modifier = Modifier.testTag(HelpTags.HOME_GUIDES_GROUP)) {
                HelpSectionHeader(
                    text = stringResource(R.string.help_guides_group, guides.size),
                    liveRegion = true,
                )
                HelpCard {
                    guides.forEachIndexed { index, guide ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        val topic = guide.topic
                        HelpLinkRow(
                            title = topic.title,
                            summary = topic.summary,
                            matchContext = searchMatchContext(guide.match),
                            tag = HelpTags.guideResult(topic.id),
                            onClick = { onTopicClick(topic.id) },
                        )
                    }
                }
            }
        }

        if (manPages.isNotEmpty()) {
            val visibleManPages = manPages.take(HOME_MANPAGE_RESULT_LIMIT)
            Column(modifier = Modifier.testTag(HelpTags.HOME_MANPAGES_GROUP)) {
                HelpSectionHeader(
                    text = stringResource(R.string.help_manpages_group, manPages.size),
                    liveRegion = true,
                )
                HelpCard {
                    visibleManPages.forEachIndexed { index, entry ->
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
                if (manPages.size > visibleManPages.size) {
                    Text(
                        text = stringResource(
                            R.string.help_manpages_preview_more,
                            visibleManPages.size,
                            manPages.size,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                HelpActionButton(
                    text = stringResource(R.string.help_manpages_open_all),
                    tag = HelpTags.HOME_MANPAGES_MORE,
                    onClick = { onOpenManPagesFromSearch(searchResults.query) },
                )
            }
        }
    }
}

@Composable
private fun searchMatchContext(match: HelpSearchMatch?): String? = when (match) {
    null -> null
    is HelpSearchMatch.Action -> stringResource(R.string.help_search_match_action, match.label)
    is HelpSearchMatch.Keyword -> stringResource(R.string.help_search_match_keyword, match.keyword)
    is HelpSearchMatch.Section -> stringResource(R.string.help_search_match_section, match.heading)
    is HelpSearchMatch.Text -> stringResource(R.string.help_search_match_text, match.snippet)
    is HelpSearchMatch.Code -> stringResource(R.string.help_search_match_code, match.snippet)
    is HelpSearchMatch.Link -> stringResource(R.string.help_search_match_link, match.label)
}
