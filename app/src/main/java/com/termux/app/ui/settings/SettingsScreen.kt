package com.termux.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

    fun row(key: String) = "settings_row_$key"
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(SettingsTags.SEARCH),
            )

            if (query.isNotBlank()) {
                val matches = state.matches(query)
                if (matches.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_no_results),
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                matches.forEach { entry ->
                    SettingsRow(
                        key = entry.key,
                        title = entry.title,
                        summary = entry.summary,
                        target = entry.target,
                        onNavigate = onNavigate,
                    )
                }
            } else {
                sections.forEach { section ->
                    val rows = state.visibleRows(section.rows)
                    if (rows.isEmpty()) return@forEach
                    SettingsSectionHeader(section.headerRes)
                    rows.forEach { row ->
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

@Composable
private fun SettingsRow(
    key: String,
    title: String,
    summary: String,
    target: SettingsTarget?,
    onNavigate: (SettingsTarget, String) -> Unit,
) {
    val clickable = if (target == null) {
        Modifier
    } else {
        Modifier.clickable(role = Role.Button) { onNavigate(target, key) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(clickable)
            .padding(vertical = 8.dp)
            .testTag(SettingsTags.row(key)),
    ) {
        Text(title)
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
