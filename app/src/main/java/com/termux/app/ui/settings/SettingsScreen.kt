package com.termux.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.SettingsSection
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.ui.ScreenScaffold

/** Test tags for the single Settings screen. */
object SettingsTags {
    const val SEARCH = "settings_search"
    const val BACK = "settings_back"
    const val SEARCH_RESULTS_GROUP = "settings_group_search"

    fun row(key: String) = "settings_row_$key"

    fun group(index: Int) = "settings_group_$index"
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

    ScreenScaffold(
        title = stringResource(R.string.title_activity_termux_settings),
        onBack = onBack,
        backTestTag = SettingsTags.BACK,
    ) { bodyModifier ->
        Column(
            modifier = bodyModifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 16.dp)
                    .testTag(SettingsTags.SEARCH),
            )

            if (query.isNotBlank()) {
                val matches = state.matches(query)
                if (matches.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_no_results),
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    SettingsGroup(modifier = Modifier.testTag(SettingsTags.SEARCH_RESULTS_GROUP)) {
                        matches.forEachIndexed { index, entry ->
                            if (index > 0) SettingsDivider()
                            SettingsRow(
                                key = entry.key,
                                title = entry.title,
                                summary = entry.summary,
                                target = entry.target,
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
                                summary = stringResource(row.summaryRes),
                                target = row.target,
                                onNavigate = onNavigate,
                            )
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
) {
    if (target != null) {
        SettingsLinkRow(
            title = title,
            onClick = { onNavigate(target, key) },
            summary = summary,
            testTag = SettingsTags.row(key),
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(vertical = 12.dp)
                .testTag(SettingsTags.row(key)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
