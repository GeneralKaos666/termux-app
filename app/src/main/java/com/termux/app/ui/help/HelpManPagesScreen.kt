package com.termux.app.ui.help

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.help.HelpSearch
import com.termux.app.domain.help.ManPageEntry
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite

/** Local manual-page browser with in-memory search and section filtering. */
@Composable
internal fun HelpManPagesScreen(
    pages: List<ManPageEntry>,
    query: String,
    section: Int?,
    loading: Boolean,
    scanFailed: Boolean,
    serviceAvailable: Boolean,
    serviceConnecting: Boolean = false,
    serviceConnectFailed: Boolean = false,
    onQueryChange: (String) -> Unit,
    onSectionChange: (Int?) -> Unit,
    onPageClick: (ManPageEntry) -> Unit,
    onRetryScan: () -> Unit,
    onBack: () -> Unit,
    onReconnectService: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val filtered = HelpSearch.searchManPages(query, section, pages)
    var sectionMenuExpanded by remember { mutableStateOf(false) }
    val sectionLabel = sectionLabelText(section)
    val countText = if (query.isNotBlank() || section != null) {
        stringResource(R.string.help_manpages_count_filtered, filtered.size, pages.size)
    } else {
        stringResource(R.string.help_manpages_installed, pages.size)
    }

    ScreenScaffold(
        title = stringResource(R.string.help_manpages_title),
        onBack = onBack,
        modifier = modifier.testTag(HelpTags.MANPAGES),
        backTestTag = HelpTags.MANPAGES_BACK,
    ) { bodyModifier ->
        Column(modifier = bodyModifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
            ) {
                HelpSearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(R.string.help_manpages_search_placeholder),
                    tag = HelpTags.MANPAGES_SEARCH,
                    clearTag = HelpTags.MANPAGES_SEARCH_CLEAR,
                    clearDescription = stringResource(R.string.help_search_clear),
                )

                Box(modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(
                        onClick = { sectionMenuExpanded = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(HelpTags.MANPAGES_SECTION_PICKER),
                    ) {
                        Text(
                            stringResource(R.string.help_manpages_section_summary, sectionLabel),
                        )
                        Icon(
                            imageVector = ShellIcons.ChevronDown,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sectionMenuExpanded,
                        onDismissRequest = { sectionMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.help_manpages_section_all)) },
                            onClick = {
                                sectionMenuExpanded = false
                                onSectionChange(null)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(HelpTags.MANPAGES_SECTION_ALL),
                        )
                        for (candidate in 1..8) {
                            DropdownMenuItem(
                                text = { Text(sectionTitle(candidate)) },
                                onClick = {
                                    sectionMenuExpanded = false
                                    onSectionChange(candidate)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(HelpTags.sectionFilter(candidate)),
                            )
                        }
                    }
                }

                if (!loading && !scanFailed) {
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .testTag(HelpTags.MANPAGES_COUNT)
                            .liveRegionPolite(),
                    )
                }

                if (!serviceAvailable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        val statusText = stringResource(
                            when {
                                serviceConnecting -> R.string.help_manpages_connecting
                                serviceConnectFailed -> R.string.help_manpages_connect_failed
                                else -> R.string.help_manpages_service_unavailable
                            },
                        )
                        val statusTag = when {
                            serviceConnecting -> HelpTags.MANPAGES_SERVICE_CONNECTING
                            serviceConnectFailed -> HelpTags.MANPAGES_SERVICE_CONNECT_FAILED
                            else -> HelpTags.MANPAGES_SERVICE_UNAVAILABLE
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(statusTag)
                                .liveRegionPolite(),
                        )
                        HelpActionButton(
                            text = stringResource(
                                if (serviceConnectFailed) {
                                    R.string.help_retry_action
                                } else {
                                    R.string.help_manpages_reconnect
                                },
                            ),
                            tag = HelpTags.MANPAGES_RECONNECT,
                            onClick = onReconnectService,
                            enabled = !serviceConnecting,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag(HelpTags.MANPAGES_CONTENT),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                when {
                    loading -> item {
                        HelpStatusMessage(
                            text = stringResource(R.string.help_manpages_scanning),
                            tag = HelpTags.MANPAGES_LOADING,
                        )
                    }

                    scanFailed -> item {
                        Column {
                            HelpStatusMessage(
                                text = stringResource(R.string.help_manpages_scan_failed),
                                tag = HelpTags.MANPAGES_SCAN_FAILED,
                            )
                            HelpRetryButton(
                                tag = HelpTags.MANPAGES_RETRY,
                                onClick = onRetryScan,
                            )
                        }
                    }

                    pages.isEmpty() -> item {
                        Column {
                            HelpStatusMessage(
                                text = stringResource(R.string.help_no_local_man_pages),
                                tag = HelpTags.MANPAGES_EMPTY,
                            )
                            HelpRetryButton(
                                tag = HelpTags.MANPAGES_RETRY,
                                onClick = onRetryScan,
                            )
                        }
                    }

                    filtered.isEmpty() -> item {
                        Column {
                            HelpStatusMessage(
                                text = stringResource(R.string.help_manpages_no_match),
                                tag = HelpTags.MANPAGES_NO_MATCH,
                            )
                            HelpActionButton(
                                text = stringResource(R.string.help_manpages_clear_filters),
                                tag = HelpTags.MANPAGES_NO_MATCH_CLEAR,
                                onClick = {
                                    onQueryChange("")
                                    onSectionChange(null)
                                },
                            )
                        }
                    }

                    else -> items(
                        items = filtered,
                        key = { "${it.key.name}:${it.key.section}" },
                    ) { entry ->
                        ManPageRow(
                            entry = entry,
                            enabled = serviceAvailable,
                            onClick = { onPageClick(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun sectionLabelText(section: Int?): String =
    if (section == null) {
        stringResource(R.string.help_manpages_section_all)
    } else {
        sectionTitle(section)
    }

@Composable
private fun sectionTitle(section: Int): String = stringResource(
    when (section) {
        1 -> R.string.help_manpages_section_1
        2 -> R.string.help_manpages_section_2
        3 -> R.string.help_manpages_section_3
        4 -> R.string.help_manpages_section_4
        5 -> R.string.help_manpages_section_5
        6 -> R.string.help_manpages_section_6
        7 -> R.string.help_manpages_section_7
        else -> R.string.help_manpages_section_8
    },
)

@Composable
private fun ManPageRow(
    entry: ManPageEntry,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.6f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(HelpTags.manPage(entry.key))
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
