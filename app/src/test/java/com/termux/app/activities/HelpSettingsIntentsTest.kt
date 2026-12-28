package com.termux.app.activities

import android.content.Context
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.snippets.SnippetsActivity
import com.termux.app.ui.studio.StudioTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpSettingsIntentsTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `maps every settings target to its explicit local activity and extras`() {
        val expectedActivities = mapOf(
            HelpSettingsTarget.SETTINGS to SettingsActivity::class.java,
            HelpSettingsTarget.KEYBOARD to KeyboardActivity::class.java,
            HelpSettingsTarget.ADVANCED to AdvancedActivity::class.java,
            HelpSettingsTarget.BACKUP_RESTORE to BackupActivity::class.java,
            HelpSettingsTarget.SNIPPETS to SnippetsActivity::class.java,
            HelpSettingsTarget.APPEARANCE to AppearanceActivity::class.java,
        )
        for ((target, activity) in expectedActivities) {
            val intent = helpSettingsIntent(context, target)
            assertEquals(activity.name, intent.component?.className)
            assertFalse(intent.hasExtra(AppearanceActivity.EXTRA_INITIAL_TAB))
        }
        val tabs = mapOf(
            HelpSettingsTarget.APPEARANCE_TERMINAL to AppearanceTab.TERMINAL,
            HelpSettingsTarget.APPEARANCE_INTERFACE to AppearanceTab.INTERFACE,
            HelpSettingsTarget.APPEARANCE_LAYOUT to AppearanceTab.LAYOUT,
            HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR to AppearanceTab.STATUS_INDICATOR,
            HelpSettingsTarget.APPEARANCE_BAR_KEYS to AppearanceTab.BAR_KEYS,
        )
        for ((target, tab) in tabs) {
            val intent = helpSettingsIntent(context, target)
            assertEquals(AppearanceActivity::class.java.name, intent.component?.className)
            assertEquals(tab.name, intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB))
            assertFalse(intent.hasExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB))
        }
        val sessionBar = helpSettingsIntent(context, HelpSettingsTarget.APPEARANCE_SESSION_BAR)
        assertEquals(AppearanceActivity::class.java.name, sessionBar.component?.className)
        assertEquals(
            AppearanceTab.BAR_KEYS.name,
            sessionBar.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            StudioTab.SESSION_BAR.name,
            sessionBar.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )
        val extraKeys = helpSettingsIntent(context, HelpSettingsTarget.APPEARANCE_EXTRA_KEYS)
        assertEquals(
            StudioTab.EXTRA_KEYS.name,
            extraKeys.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )
    }
}
