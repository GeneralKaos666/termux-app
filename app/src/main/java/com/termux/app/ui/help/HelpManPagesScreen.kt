package com.termux.app.ui.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.ui.ScreenScaffold

/** Local manual-page browser with in-memory search and section filtering. */
@Composable
internal fun HelpManPagesScreen(
    pages: List<ManPageEntry>,
    query: String,
    section: Int?,
    loading: Boolean,
    scanFailed: Boolean,
    serviceAvailable: Boolean,
    onQueryChange: (String) -> Unit,
    onSectionChange: (Int?) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
    onRetryScan: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = HelpSearch.searchManPages(query, section, pages)

    ScreenScaffold(
        title = stringResource(R.string.help_manpages_title),
        onBack = onBack,
        modifier = modifier.testTag(HelpTags.MANPAGES),
        backTestTag = HelpTags.MANPAGES_BACK,
    ) { bodyModifier ->
        Column(
            modifier = bodyModifier
                .verticalScroll(rememberScrollState())
                .testTag(HelpTags.MANPAGES_CONTENT)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HelpSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.help_manpages_search_placeholder),
                tag = HelpTags.MANPAGES_SEARCH,
                clearTag = HelpTags.MANPAGES_SEARCH_CLEAR,
                clearDescription = stringResource(R.string.help_search_clear),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = section == null,
                    onClick = { onSectionChange(null) },
                    label = { Text(stringResource(R.string.help_manpages_section_all)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(HelpTags.MANPAGES_SECTION_ALL),
                )
                for (candidate in 1..8) {
                    FilterChip(
                        selected = section == candidate,
                        onClick = { onSectionChange(candidate) },
                        label = { Text(candidate.toString()) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(HelpTags.sectionFilter(candidate)),
                    )
                }
            }

            if (!loading && !scanFailed) {
                Text(
                    text = stringResource(R.string.help_manpages_installed, pages.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(HelpTags.MANPAGES_COUNT),
                )
            }

            if (!serviceAvailable) {
                Text(
                    text = stringResource(R.string.help_manpages_service_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag(HelpTags.MANPAGES_SERVICE_UNAVAILABLE),
                )
            }

            when {
                loading -> {
                    HelpStatusMessage(
                        text = stringResource(R.string.help_manpages_scanning),
                        tag = HelpTags.MANPAGES_LOADING,
                    )
                }

                scanFailed -> {
                    HelpStatusMessage(
                        text = stringResource(R.string.help_manpages_scan_failed),
                        tag = HelpTags.MANPAGES_SCAN_FAILED,
                    )
                    HelpRetryButton(
                        tag = HelpTags.MANPAGES_RETRY,
                        onClick = onRetryScan,
                    )
                }

                pages.isEmpty() -> {
                    HelpStatusMessage(
                        text = stringResource(R.string.help_no_local_man_pages),
                        tag = HelpTags.MANPAGES_EMPTY,
                    )
                }

                filtered.isEmpty() -> {
                    HelpStatusMessage(
                        text = stringResource(R.string.help_manpages_no_match),
                        tag = HelpTags.MANPAGES_NO_MATCH,
                    )
                }

                else -> {
                    filtered.forEach { entry ->
                        ManPageRow(
                            entry = entry,
                            onClick = { onPageClick(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManPageRow(
    entry: ManPageEntry,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(HelpTags.manPage(entry.key))
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(
            text = "${entry.key.name}(${entry.key.section})",
            style = MaterialTheme.typography.bodyLarge,
        )
        entry.description?.takeIf { it.isNotBlank() }?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
