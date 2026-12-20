package com.termux.app.activities

import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import com.termux.app.ui.settings.SettingsSummaries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** The settings entry is one Compose host; the XML preference stack is gone. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SettingsActivityTest {

    @Test
    fun `activity installs the Compose settings host`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val content = controller.get().findViewById<ViewGroup>(android.R.id.content)

        assertTrue("activity has no content view", content.childCount >= 1)
        assertTrue(
            "the settings Compose host was not installed",
            content.getChildAt(0) is ComposeView,
        )
    }

    @Test
    fun `the activity restores from saved instance state`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val state = Bundle()
        controller.saveInstanceState(state)

        val restored = Robolectric.buildActivity(SettingsActivity::class.java, controller.get().intent)
            .setup(state)
            .get()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(restored.isFinishing)
        val content = restored.findViewById<ViewGroup>(android.R.id.content)
        assertTrue(content.getChildAt(0) is ComposeView)
    }

    @Test
    fun `returning to the activity refreshes hub summaries`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        activity.settingsState.updateSummaries(SettingsSummaries("stale", "stale"))

        controller.pause().resume()

        assertNotEquals("stale", activity.settingsState.keyboardSummary)
        assertNotEquals("stale", activity.settingsState.advancedSummary)
    }

    @Test
    fun `the old xml settings screens are gone`() {
        val context = RuntimeEnvironment.getApplication()
        val resources = context.resources
        val packageName = context.packageName

        for (name in listOf(
            "root_preferences",
            "termux_preferences",
            "termux_api_preferences",
            "termux_api_debugging_preferences",
            "termux_tasker_preferences",
            "termux_widget_preferences",
        )) {
            assertEquals(
                "$name should have been deleted",
                0,
                resources.getIdentifier(name, "xml", packageName),
            )
        }
    }
}
