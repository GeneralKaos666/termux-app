package com.termux.app.settings

import android.os.Looper
import androidx.preference.Preference
import com.termux.app.activities.AdvancedActivity
import com.termux.app.activities.SettingsActivity
import com.termux.app.fragments.settings.TermuxPreferencesFragment
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** The hub's Advanced row opens the Compose screen; there is no XML fragment behind it any more. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AdvancedEntryNavigationTest {

    @Test
    fun `tapping the hub advanced row opens the Compose advanced screen`() {
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val fragment = TermuxPreferencesFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(com.termux.R.id.settings, fragment)
            .commitNow()
        shadowOf(Looper.getMainLooper()).idle()

        val row = fragment.findPreference<Preference>("advanced")
        row!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(AdvancedActivity::class.java.name, started?.component?.className)
    }
}
