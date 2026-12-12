package com.termux.app.fragments.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.annotation.Keep
import androidx.appcompat.widget.SearchView
import androidx.preference.Preference
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import com.termux.R
import com.termux.app.activities.AdvancedActivity
import com.termux.app.activities.KeyboardActivity
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.filterSettings
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.settings.leafSettings
import com.termux.app.settings.settingsIndex
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.settings.PreferenceTheming
import com.termux.app.ui.settings.ThemedPreferenceFragment
import com.termux.app.ui.snippets.SnippetsActivity
import com.termux.app.ui.theme.shellColors
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences

@Keep
class TermuxPreferencesFragment : ThemedPreferenceFragment() {

    /** Every row the search can offer, captured once from the inflated screen. */
    private var mAllEntries: List<SettingsEntry> = emptyList()

    /** Keys rendered by the last search; a keystroke with the same matches does not rebuild. */
    private var lastMatchKeys: List<String>? = null

    /** False until the first view exists; the initial screen is already inflated by onCreate. */
    private var firstView = true

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = this.context ?: return

        val preferenceManager: PreferenceManager = preferenceManager

        setPreferencesFromResource(R.xml.termux_preferences, rootKey)
        bindHubActions()

        setHasOptionsMenu(true)
        // The hub rows plus every leaf control, so a query like "font size" finds the Display
        // control instead of reporting no match.
        mAllEntries = settingsIndex(preferenceScreen ?: return) +
            leafSettings { stringId -> getString(stringId) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // The search view is rebuilt with the view and starts collapsed and empty, so a filtered
        // screen must not survive a return from a result row; show the real screen again. The
        // first view already shows it from onCreatePreferences.
        if (firstView) {
            firstView = false
        } else {
            setPreferencesFromResource(R.xml.termux_preferences, null)
            bindHubActions()
        }
        super.onViewCreated(view, savedInstanceState)
    }

    /** Rows that open an activity carry no `app:fragment`, so their click has to be bound here. */
    private fun bindHubActions() {
        for ((key, type) in ACTIVITY_ROWS) {
            findPreference<Preference>(key)?.setOnPreferenceClickListener {
                openActivity(type)
                true
            }
        }
    }

    private fun openActivity(type: Class<*>) {
        startActivity(Intent(requireContext(), type))
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        val context = this.context ?: return

        val searchView = SearchView(context)
        searchView.queryHint = getString(R.string.settings_search_hint)
        searchView.setIconifiedByDefault(false)
        PreferenceTheming.applySearchView(searchView, shellColors(context))
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String): Boolean {
                return true
            }

            override fun onQueryTextChange(query: String): Boolean {
                showMatches(query)
                return true
            }
        })

        val item = menu.add(
            Menu.NONE, R.id.settings_search, Menu.NONE,
            R.string.settings_search_hint,
        )
        item.actionView = searchView
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM or MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW)
    }

    /**
     * Replaces the screen with the rows matching [query].
     *
     * A blank query restores the real screen rather than a rebuilt copy: the resource is the one
     * source of the list, and re-inflating it cannot drift from it.
     *
     * Matches are rendered into a fresh screen and swapped in whole. Mutating the attached screen
     * (`removeAll()` plus `addPreference()`) while its list is laid out leaves the preference list
     * bound to a stale hierarchy; opening a row from that rebuilt screen then crashed with
     * `PreferenceFragmentCompat.bindPreferences` on a null list.
     */
    private fun showMatches(query: String) {
        // Collapsing the search view fires one last query change, and that can arrive after the
        // fragment's view was replaced by the row that was just tapped. Rebuilding then posts a
        // bind to a destroyed list view (PreferenceFragmentCompat.bindPreferences NPE).
        if (view == null) return

        if (query.trim().isEmpty()) {
            lastMatchKeys = null
            setPreferencesFromResource(R.xml.termux_preferences, null)
            bindHubActions()
            return
        }

        val matches = filterSettings(mAllEntries, query)
        val matchKeys = matches.map { it.key }
        // The search view calls back on every keystroke; rebuilding ~40 preferences when the match
        // set did not change is wasted work and a source of hierarchy churn.
        if (matchKeys == lastMatchKeys) return
        lastMatchKeys = matchKeys
        val screen: PreferenceScreen = preferenceManager.createPreferenceScreen(requireContext())

        if (matches.isEmpty()) {
            val empty = Preference(requireContext())
            empty.setTitle(R.string.settings_search_no_results)
            empty.isSelectable = false
            screen.addPreference(empty)
        } else {
            for (entry in matches) {
                val row = Preference(requireContext())
                row.key = entry.key
                row.title = entry.title
                row.summary = entry.summary
                row.fragment = entry.fragment
                val target = entry.target
                if (target is SettingsTarget.Activity) {
                    row.setOnPreferenceClickListener {
                        if (target.type == AppearanceActivity::class.java) {
                            val tab = when {
                                entry.key.startsWith("leaf.chrome.") -> AppearanceTab.CHROME
                                entry.key.startsWith("leaf.layout.") -> AppearanceTab.LAYOUT
                                else -> AppearanceTab.TERMINAL
                            }
                            startActivity(
                                Intent(requireContext(), target.type)
                                    .putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, tab.name)
                                    .putExtra(AppearanceActivity.EXTRA_TARGET_KEY, entry.key),
                            )
                        } else {
                            openActivity(target.type)
                        }
                        true
                    }
                } else ACTIVITY_ROWS[entry.key]?.let { type ->
                    row.setOnPreferenceClickListener {
                        openActivity(type)
                        true
                    }
                }
                screen.addPreference(row)
            }
        }

        setPreferenceScreen(screen)
    }

    private companion object {
        /** The hub rows that open an activity directly instead of a preference fragment. */
        val ACTIVITY_ROWS: Map<String, Class<*>> = mapOf(
            "display" to AppearanceActivity::class.java,
            "advanced" to AdvancedActivity::class.java,
            "keyboard" to KeyboardActivity::class.java,
            "snippets" to SnippetsActivity::class.java,
            "backup" to com.termux.app.ui.backup.BackupActivity::class.java,
        )
    }
}
