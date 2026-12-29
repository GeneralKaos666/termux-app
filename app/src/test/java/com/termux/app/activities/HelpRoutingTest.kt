package com.termux.app.activities

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.platform.ComposeView
import com.termux.R
import com.termux.app.data.help.HelpActivityHooks
import com.termux.app.data.help.HelpCatalog
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpRoute
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.appearance.AppearanceTab
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.help.HelpStateHolder
import com.termux.app.ui.snippets.SnippetsActivity
import com.termux.app.ui.studio.StudioTab
import org.junit.After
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
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpRoutingTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @After
    fun tearDown() {
        HelpActivity.testHooks = null
    }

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
            "ui/snippets/SnippetsActivity.kt" to
                "HelpActivity.start(this, HelpTopicId.SNIPPETS_AND_COMMAND_PALETTE)",
            "activities/SettingsActivity.kt" to
                "HelpActivity.start(this@SettingsActivity, HelpTopicId.COMPANION_APPS)",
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

    @Test
    fun `maps every settings target to its explicit local activity and extras`() {
        val expectedActivities = mapOf(
            HelpSettingsTarget.SETTINGS to SettingsActivity::class.java,
            HelpSettingsTarget.KEYBOARD to KeyboardActivity::class.java,
            HelpSettingsTarget.ADVANCED to AdvancedActivity::class.java,
            HelpSettingsTarget.BACKUP_RESTORE to BackupActivity::class.java,
            HelpSettingsTarget.SNIPPETS to SnippetsActivity::class.java,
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

    @Test
    fun `troubleshooting actions have unique destinations and exact destination labels`() {
        val expectedLabels = mapOf(
            HelpSettingsTarget.SETTINGS to "Open Settings",
            HelpSettingsTarget.KEYBOARD to "Open keyboard settings",
            HelpSettingsTarget.ADVANCED to "Open advanced settings",
            HelpSettingsTarget.BACKUP_RESTORE to "Open Backup & restore",
            HelpSettingsTarget.SNIPPETS to "Open snippets settings",
            HelpSettingsTarget.APPEARANCE_TERMINAL to "Open terminal settings",
            HelpSettingsTarget.APPEARANCE_INTERFACE to "Open App theme settings",
            HelpSettingsTarget.APPEARANCE_LAYOUT to "Open layout settings",
            HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR to "Open status indicator settings",
            HelpSettingsTarget.APPEARANCE_SESSION_BAR to "Open session bar settings",
            HelpSettingsTarget.APPEARANCE_EXTRA_KEYS to "Open extra keys settings",
        )
        val troubleshootingTopics = HelpCatalog.topics.filter { it.id.isTroubleshooting }
        for (topic in troubleshootingTopics) {
            val actions = topic.blocks.filterIsInstance<HelpBlock.Action>()
            val settingsActions = actions.mapNotNull { block ->
                (block.action as? HelpAction.OpenSettings)?.let { block to it.target }
            }
            val signatures = settingsActions.map { (_, target) ->
                val intent = helpSettingsIntent(context, target)
                Triple(
                    intent.component?.className,
                    intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
                    intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
                )
            }
            assertEquals(
                "${topic.id} has duplicate settings destinations",
                signatures.size,
                signatures.distinct().size,
            )
            for ((block, target) in settingsActions) {
                assertEquals(
                    "${topic.id} label for $target",
                    expectedLabels.getValue(target),
                    block.label,
                )
            }
        }
    }

    @Test
    fun `home search overflow hands query to man pages and back restores home query`() {
        HelpActivity.testHooks = HelpActivityHooks(scan = { emptyList() })
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(context),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.stateHolder.homeQuery = "man"
        activity.stateHolder.manPageQuery = "ls"
        activity.stateHolder.manPageSection = 3
        activity.openManPagesFromSearch("  man  ")
        assertEquals(HelpRoute.ManPages, activity.stateHolder.navigation.current)
        assertEquals("man", activity.stateHolder.manPageQuery)
        assertNull(activity.stateHolder.manPageSection)

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(HelpRoute.Home, activity.stateHolder.navigation.current)
        assertEquals("man", activity.stateHolder.homeQuery)

        activity.stateHolder.manPageQuery = "ls"
        activity.stateHolder.manPageSection = 2
        activity.openManPagesFromSearch("   ")
        assertEquals("ls", activity.stateHolder.manPageQuery)
        assertEquals(2, activity.stateHolder.manPageSection)
    }
}
