package com.termux.app.activities

import android.content.Context
import android.content.Intent
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.snippets.SnippetsActivity
import com.termux.app.ui.studio.StudioTab

/** Builds explicit local intents for Help settings actions. */
internal fun helpSettingsIntent(context: Context, target: HelpSettingsTarget): Intent =
    when (target) {
        HelpSettingsTarget.SETTINGS -> Intent(context, SettingsActivity::class.java)
        HelpSettingsTarget.KEYBOARD -> Intent(context, KeyboardActivity::class.java)
        HelpSettingsTarget.ADVANCED -> Intent(context, AdvancedActivity::class.java)
        HelpSettingsTarget.BACKUP_RESTORE -> Intent(context, BackupActivity::class.java)
        HelpSettingsTarget.SNIPPETS -> Intent(context, SnippetsActivity::class.java)
        HelpSettingsTarget.APPEARANCE -> Intent(context, AppearanceActivity::class.java)
        HelpSettingsTarget.APPEARANCE_TERMINAL ->
            appearanceTabIntent(context, AppearanceTab.TERMINAL)
        HelpSettingsTarget.APPEARANCE_INTERFACE ->
            appearanceTabIntent(context, AppearanceTab.INTERFACE)
        HelpSettingsTarget.APPEARANCE_LAYOUT ->
            appearanceTabIntent(context, AppearanceTab.LAYOUT)
        HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR ->
            appearanceTabIntent(context, AppearanceTab.STATUS_INDICATOR)
        HelpSettingsTarget.APPEARANCE_BAR_KEYS ->
            appearanceTabIntent(context, AppearanceTab.BAR_KEYS)
        HelpSettingsTarget.APPEARANCE_SESSION_BAR ->
            appearanceStudioIntent(context, StudioTab.SESSION_BAR)
        HelpSettingsTarget.APPEARANCE_EXTRA_KEYS ->
            appearanceStudioIntent(context, StudioTab.EXTRA_KEYS)
    }

private fun appearanceTabIntent(context: Context, tab: AppearanceTab): Intent =
    Intent(context, AppearanceActivity::class.java)
        .putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, tab.name)
