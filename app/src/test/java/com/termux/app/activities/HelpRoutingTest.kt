package com.termux.app.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.platform.ComposeView
import com.termux.R
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.help.HelpStateHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpRoutingTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `intent helper carries only known topic wire ids and omits null extras`() {
        val home = HelpActivity.intent(context)
        assertEquals(HelpActivity::class.java.name, home.component?.className)
        assertFalse(home.hasExtra(HelpActivity.EXTRA_HELP_TOPIC))

        val explicitHome = HelpActivity.intent(context, null)
        assertFalse(explicitHome.hasExtra(HelpActivity.EXTRA_HELP_TOPIC))

        for (topic in HelpTopicId.entries) {
            val intent = HelpActivity.intent(context, topic)
            assertEquals(HelpActivity::class.java.name, intent.component?.className)
            assertEquals(topic.wire, intent.getStringExtra(HelpActivity.EXTRA_HELP_TOPIC))
        }
    }

    @Test
    fun `direct topic launch creates a direct-entry stack and back finishes`() {
        val intent = HelpActivity.intent(context, HelpTopicId.KEYBOARD)
        val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        val expected = HelpRoute.Topic(HelpTopicId.KEYBOARD, directEntry = true)
        assertEquals(expected, activity.stateHolder.navigation.current)
        assertFalse(activity.stateHolder.navigation.canPop)
        val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue(content.getChildAt(0) is ComposeView)

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("direct-topic root back should finish Help", activity.isFinishing)
    }

    @Test
    fun `unknown topic extra opens home`() {
        val intent = Intent(context, HelpActivity::class.java)
            .putExtra(HelpActivity.EXTRA_HELP_TOPIC, "not-a-topic")
        val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        assertEquals(HelpRoute.Home, activity.stateHolder.navigation.current)
        assertFalse(activity.stateHolder.navigation.canPop)
    }

    @Test
    fun `rotation restores navigation and local search state`() {
        val intent = HelpActivity.intent(context)
        val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.stateHolder.homeQuery = "git"
        activity.stateHolder.manPageQuery = "ls"
        activity.stateHolder.manPageSection = 3
        activity.stateHolder.openTopic(HelpTopicId.APPEARANCE)
        activity.stateHolder.openManPages()

        val state = Bundle()
        controller.saveInstanceState(state)

        val restoredController = Robolectric.buildActivity(HelpActivity::class.java, intent)
            .setup(state)
        shadowOf(Looper.getMainLooper()).idle()
        val restored = restoredController.get()
        val restoredState = restored.stateHolder

        assertEquals(activity.stateHolder.navigation, restoredState.navigation)
        assertEquals(HelpRoute.ManPages, restoredState.navigation.current)
        assertEquals("git", restoredState.homeQuery)
        assertEquals("ls", restoredState.manPageQuery)
        assertEquals(3, restoredState.manPageSection)
    }

    @Test
    fun `direct troubleshooting topic survives rotation and back finishes`() {
        val intent = HelpActivity.intent(context, HelpTopicId.TROUBLESHOOTING_MANPAGES)
        val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val state = Bundle()
        controller.saveInstanceState(state)

        val restored = Robolectric.buildActivity(HelpActivity::class.java, intent)
            .setup(state).get()
        shadowOf(Looper.getMainLooper()).idle()
        val expected = HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_MANPAGES, directEntry = true)
        assertEquals(expected, restored.stateHolder.navigation.current)

        restored.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(restored.isFinishing)
    }

    @Test
    fun `home back finishes`() {
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(context),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `settings help entry uses the offline hub summary`() {
        val summary = context.getString(R.string.settings_help_summary)
        assertFalse(summary.contains("wiki", ignoreCase = true))
        assertTrue(summary.contains("Offline", ignoreCase = true))
    }

    @Test
    fun `call sites use the single helper with the contextual topic`() {
        val sources = File("src/main/java/com/termux/app").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(File("src/main/java/com/termux/app")).path to it.readText() }

        val expectedRoutes = mapOf(
            "activities/KeyboardActivity.kt" to "HelpActivity.start(this, HelpTopicId.KEYBOARD)",
            "ui/appearance/AppearanceActivity.kt" to
                "HelpActivity.start(this, HelpTopicId.APPEARANCE)",
            "ui/backup/BackupActivity.kt" to
                "HelpActivity.start(this, HelpTopicId.BACKUP_RESTORE)",
            "activities/AdvancedActivity.kt" to
                "HelpActivity.start(this, HelpTopicId.ADVANCED_NOTIFICATIONS)",
        )
        for ((path, call) in expectedRoutes) {
            val source = sources[path]
            assertNotNull("missing source: $path", source)
            assertTrue("$path must route through $call", source!!.contains(call))
        }
        assertTrue(sources.getValue("TermuxActivity.kt").contains("HelpActivity.start(this)"))
        assertTrue(
            sources.getValue("activities/SettingsActivity.kt").contains("HelpActivity.start(this)"),
        )

        for ((path, source) in sources) {
            if (path == "activities/HelpActivity.kt") continue
            assertFalse(
                "$path must not construct HelpActivity directly",
                source.contains("Intent(this, HelpActivity::class.java)") ||
                    source.contains("HelpActivity::class.java)"),
            )
            assertFalse(
                "$path must not call openActivity(HelpActivity",
                source.contains("openActivity(HelpActivity"),
            )
        }
        assertNull(sources.keys.firstOrNull { it.contains("HelpActivity") && it != "activities/HelpActivity.kt" })
    }
}
