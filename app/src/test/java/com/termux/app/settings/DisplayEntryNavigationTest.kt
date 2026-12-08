package com.termux.app.settings

import android.os.Looper
import androidx.preference.Preference
import com.termux.app.activities.SettingsActivity
import com.termux.app.fragments.settings.TermuxPreferencesFragment
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.snippets.SnippetsActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** The hub's Display row opens the Compose screen; there is no XML fragment behind it any more. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class DisplayEntryNavigationTest {

    @Test
    fun `tapping the hub display row opens the Compose appearance screen`() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fragment = TermuxPreferencesFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(com.termux.R.id.settings, fragment)
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()

        val row = fragment.findPreference<Preference>("display")
        row!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(AppearanceActivity::class.java.name, started?.component?.className)
    }

    @Test
    fun `tapping the hub snippets row opens the snippet editor`() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fragment = TermuxPreferencesFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(com.termux.R.id.settings, fragment)
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()

        val row = fragment.findPreference<Preference>("snippets")
        row!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(SnippetsActivity::class.java.name, started?.component?.className)
    }
}
