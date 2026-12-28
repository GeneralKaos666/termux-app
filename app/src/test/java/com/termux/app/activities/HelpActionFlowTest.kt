package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Looper
import com.termux.R
import com.termux.app.data.help.HelpActivityHooks
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopicId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpActionFlowTest {

    @After
    fun tearDown() {
        HelpActivity.testHooks = null
    }

    @Test
    fun `clipboard failure shows toast and keeps the troubleshooting topic open`() {
        HelpActivity.testHooks = HelpActivityHooks(clipboardWriter = { _, _ -> false })
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(
                RuntimeEnvironment.getApplication(),
                HelpTopicId.TROUBLESHOOTING_STARTUP,
            ),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.performHelpAction(HelpAction.CopyDiagnostics)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            activity.getString(R.string.help_diagnostics_copy_failed),
            ShadowToast.getTextOfLatestToast(),
        )
        assertEquals(
            HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
            activity.stateHolder.navigation.current,
        )
        assertFalse(activity.isFinishing)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `settings action launches mapped intent and keeps the Help topic`() {
        val launched = mutableListOf<Intent>()
        HelpActivity.testHooks = HelpActivityHooks(launchActivity = { launched += it })
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(
                RuntimeEnvironment.getApplication(),
                HelpTopicId.TROUBLESHOOTING_STARTUP,
            ),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.performHelpAction(HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD))
        shadowOf(Looper.getMainLooper()).idle()

        val started = launched.single()
        assertEquals(KeyboardActivity::class.java.name, started.component?.className)
        assertEquals(
            HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
            activity.stateHolder.navigation.current,
        )
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `settings launch failure shows toast and keeps Help open`() {
        HelpActivity.testHooks = HelpActivityHooks(
            launchActivity = { throw ActivityNotFoundException("missing") },
        )
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(
                RuntimeEnvironment.getApplication(),
                HelpTopicId.TROUBLESHOOTING_STARTUP,
            ),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.performHelpAction(HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            activity.getString(R.string.help_settings_unavailable),
            ShadowToast.getTextOfLatestToast(),
        )
        assertFalse(activity.isFinishing)
        assertEquals(
            HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
            activity.stateHolder.navigation.current,
        )
    }
}
