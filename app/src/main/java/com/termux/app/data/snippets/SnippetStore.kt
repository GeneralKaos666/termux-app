package com.termux.app.data.snippets

import com.termux.app.data.ui.UiPreferenceKeys
import com.termux.app.data.ui.UiPreferences
import com.termux.app.domain.snippets.MAX_SNIPPETS
import com.termux.app.domain.snippets.Snippet
import com.termux.app.domain.snippets.normalizeSnippetIds
import com.termux.app.domain.snippets.parseSnippets
import com.termux.app.domain.snippets.serializeSnippets

/**
 * Persists the user's snippets through [UiPreferences].
 *
 * [save] normalizes its input (trimmed, no blank rows, capped) and returns what it wrote, so the
 * caller can use the returned list as the source of truth instead of re-reading.
 */
class SnippetStore(private val prefs: UiPreferences) {

    fun load(): List<Snippet> = parseSnippets(prefs.getString(UiPreferenceKeys.SNIPPETS, null))

    fun save(items: List<Snippet>): List<Snippet> {
        val normalized = normalize(items)
        prefs.setString(UiPreferenceKeys.SNIPPETS, serializeSnippets(normalized))
        return normalized
    }

    private fun normalize(items: List<Snippet>): List<Snippet> {
        val cleaned = items.asSequence()
            // The persisted form is one `id<TAB>label<TAB>command` row per line, so a tab in the
            // label or a line break in either field would split/forge rows. Collapse them here
            // instead of writing a value the reader cannot round-trip.
            .map {
                it.copy(
                    label = it.label.trim().replace('\t', ' ').replace('\r', ' ').replace('\n', ' '),
                    command = it.command.trim().replace('\r', ' ').replace('\n', ' '),
                )
            }
            .filter { it.label.isNotEmpty() && it.command.isNotEmpty() }
            .take(MAX_SNIPPETS)
            .toList()
        return normalizeSnippetIds(cleaned)
    }
}
