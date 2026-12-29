package com.termux.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons

/** Test tags for the single Settings screen. */
object SettingsTags {
    const val SEARCH = "settings_search"
    const val SEARCH_CLEAR = "settings_search_clear"
    const val SEARCH_RESULT_COUNT = "settings_search_result_count"
    const val SEARCH_NO_RESULTS_HINT = "settings_search_no_results_hint"
    const val BACK = "settings_back"
    const val SEARCH_RESULTS_GROUP = "settings_group_search"

    fun row(key: String) = "settings_row_$key"

    fun group(index: Int) = "settings_group_$index"
}

/**
 * Switches between the Settings hub and a companion app screen while retaining each screen's
 * saveable state, so returning from a companion keeps the search query and scroll position.
 */
@Composable
internal fun SettingsScreenHost(
    state: SettingsState,
    sections: List<SettingsSection>,
    pluginScreen: PluginKind?,
    onNavigate: (SettingsTarget, String) -> Unit,
    onBack: () -> Unit,
    pluginContent: @Composable (PluginKind) -> Unit,
) {
    val saveableStateHolder = rememberSaveableStateHolder()
    if (pluginScreen == null) {
        saveableStateHolder.SaveableStateProvider("settings") {
            SettingsScreen(
                state = state,
                sections = sections,
                onNavigate = onNavigate,
                onBack = onBack,
            )
        }
    } else {
        saveableStateHolder.SaveableStateProvider("plugin_${pluginScreen.name}") {
            pluginContent(pluginScreen)
        }
    }
}

/**
 * The single Settings screen: one search field, then the sectioned catalog.
 *
 * While a query is present the sections collapse into one result list, so a leaf setting found by
 * search sits beside the screen rows it belongs to.
 */
@Composable
internal fun SettingsScreen(
    state: SettingsState,
    sections: List<SettingsSection>,
    onNavigate: (SettingsTarget, String) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    val matches = if (query.isNotBlank()) state.matches(query) else emptyList()
    // Reset to the top only when the query changes, not when the screen re-enters composition
    // after a companion screen restored the same query and scroll position.
    val lastResetQuery = remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (lastResetQuery.value != query) {
            lastResetQuery.value = query
            scrollState.scrollTo(0)
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.title_activity_termux_settings),
        onBack = onBack,
        backTestTag = SettingsTags.BACK,
    ) { bodyModifier ->
        Column(modifier = bodyModifier) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(stringResource(R.string.settings_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = ShellIcons.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = {
                                query = ""
                                focusRequester.requestFocus()
                            },
                            modifier = Modifier.testTag(SettingsTags.SEARCH_CLEAR),
                        ) {
                            Icon(
                                imageVector = ShellIcons.Close,
                                contentDescription = stringResource(R.string.settings_search_clear),
                            )
                        }
                    }
                } else {
                    null
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
                    .focusRequester(focusRequester)
                    .testTag(SettingsTags.SEARCH),
            )
            if (query.isNotBlank()) {
                Text(
                    text = pluralStringResource(
                        R.plurals.settings_search_results,
                        matches.size,
                        matches.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 20.dp, end = 12.dp, bottom = 4.dp)
                        .testTag(SettingsTags.SEARCH_RESULT_COUNT),
                )
            }

            SettingsScrollColumn(
                modifier = Modifier.weight(1f),
                scrollState = scrollState,
            ) {
                if (query.isNotBlank()) {
                    if (matches.isEmpty()) {
                        SettingsGroup(modifier = Modifier.testTag(SettingsTags.SEARCH_RESULTS_GROUP)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_search_no_results),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.settings_search_no_results_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .testTag(SettingsTags.SEARCH_NO_RESULTS_HINT),
                                )
                            }
                        }
                    } else {
                        SettingsGroup(modifier = Modifier.testTag(SettingsTags.SEARCH_RESULTS_GROUP)) {
                            matches.forEachIndexed { index, entry ->
                                if (index > 0) SettingsDivider()
                                SettingsRow(
                                    key = entry.key,
                                    title = entry.title,
                                    summary = state.displaySummary(entry.key, entry.summary),
                                    target = entry.target,
                                    floatAction = state.floatAction,
                                    onNavigate = onNavigate,
                                )
                            }
                        }
                    }
                } else {
                    sections.forEachIndexed { index, section ->
                        val rows = state.visibleRows(section.rows)
                        if (rows.isEmpty()) return@forEachIndexed
                        SettingsSectionHeader(section.headerRes)
                        SettingsGroup(modifier = Modifier.testTag(SettingsTags.group(index))) {
                            rows.forEachIndexed { rowIndex, row ->
                                if (rowIndex > 0) SettingsDivider()
                                SettingsRow(
                                    key = row.key,
                                    title = stringResource(row.titleRes),
                                    summary = state.displaySummary(
                                        row.key,
                                        stringResource(row.summaryRes),
                                    ),
                                    target = row.target,
                                    floatAction = state.floatAction,
                                    onNavigate = onNavigate,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    key: String,
    title: String,
    summary: String,
    target: SettingsTarget?,
    onNavigate: (SettingsTarget, String) -> Unit,
    floatAction: String? = null,
) {
    if (target != null) {
        val trailingAction = if (
            target is SettingsTarget.Destination &&
            target.kind == SettingsDestination.FLOAT
        ) {
            floatAction ?: stringResource(R.string.settings_action_toggle)
        } else {
            null
        }
        SettingsLinkRow(
            title = title,
            onClick = { onNavigate(target, key) },
            summary = summary,
            testTag = SettingsTags.row(key),
            trailingAction = trailingAction,
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag(SettingsTags.row(key)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsRowText(title = title, summary = summary, modifier = Modifier.weight(1f))
        }
    }
}
