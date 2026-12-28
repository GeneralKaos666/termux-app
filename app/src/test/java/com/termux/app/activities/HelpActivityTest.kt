package com.termux.app.activities

import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.R
import com.termux.app.data.help.HelpCatalog
import com.termux.app.domain.help.HelpAction
import com.termux.app.domain.help.HelpBlock
import com.termux.app.domain.help.HelpSettingsTarget
import com.termux.app.domain.help.HelpTopicId
import com.termux.app.ui.help.HelpTags
import com.termux.shared.termux.TermuxConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpActivityTest {

    @get:Rule
    val compose = createAndroidComposeRule<HelpActivity>()

    @Test
    fun `activity uses secondary no action bar theme and Help label`() {
        val activity = compose.activity

        assertNull("HelpActivity must not inherit an ActionBar", activity.supportActionBar)
        assertNull("HelpActivity must not show an ActionBar", activity.actionBar)
        assertEquals("Help", activity.title.toString())
        val info = activity.packageManager.getActivityInfo(
            ComponentName(activity, HelpActivity::class.java),
            0,
        )
        assertEquals(R.string.settings_help_title, info.labelRes)
        assertEquals(R.style.Theme_TermuxSecondaryActivity, info.theme)
    }

    @Test
    fun `launch shows the offline home without starting a browser or creating a WebView`() {
        compose.waitForIdle()
        val activity = compose.activity

        compose.onNodeWithTag(HelpTags.HOME).assertExists()
        assertNull("Help must not launch a browser automatically", shadowOf(activity).nextStartedActivity)
        assertNull("Home must not create a WebView", findWebView(activity.window.decorView))
    }

    @Test
    fun `wiki overflow invokes the external browser only after the explicit tap`() {
        compose.waitForIdle()
        val activity = compose.activity
        assertNull(shadowOf(activity).nextStartedActivity)

        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW).performClick()
        compose.waitForIdle()
        assertNull("opening the menu must not start a browser", shadowOf(activity).nextStartedActivity)

        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).performClick()
        compose.waitForIdle()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started?.action)
        assertEquals(Uri.parse(TermuxConstants.TERMUX_WIKI_URL), started?.data)
    }

    @Test
    fun `missing browser shows the no-browser toast without crashing`() {
        compose.waitForIdle()
        val activity = compose.activity
        shadowOf(activity.application).checkActivities(true)

        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_OVERFLOW_WIKI).performClick()
        compose.waitForIdle()

        assertEquals(
            activity.getString(R.string.help_no_browser),
            ShadowToast.getTextOfLatestToast(),
        )
        assertTrue(!activity.isFinishing)
    }

    @Test
    fun `search query and results survive opening a guide and popping back`() {
        compose.waitForIdle()

        compose.onNodeWithTag(HelpTags.HOME_SEARCH).performTextInput("keyboard")
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_GUIDES_GROUP).assertExists()

        compose.onNodeWithTag(HelpTags.guideResult(HelpTopicId.KEYBOARD)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.TOPIC).assertExists()

        compose.onNodeWithTag(HelpTags.TOPIC_BACK).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.HOME_SEARCH).assertTextContains("keyboard")
        compose.onNodeWithTag(HelpTags.guideResult(HelpTopicId.KEYBOARD)).assertExists()
    }

    @Test
    fun `copy diagnostics writes safe summary to clipboard and shows toast`() {
        compose.waitForIdle()
        val topic = requireNotNull(HelpCatalog.find(HelpTopicId.TROUBLESHOOTING_STARTUP))
        val copyIndex = topic.blocks.indexOfFirst {
            it is HelpBlock.Action && it.action == HelpAction.CopyDiagnostics
        }
        compose.onNodeWithTag(HelpTags.HOME_SECTION_TROUBLESHOOTING).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.TROUBLESHOOTING_STARTUP))
            .performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.action(copyIndex)).performScrollTo().performClick()
        compose.waitForIdle()

        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
        val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(text.startsWith("Termux Help diagnostics\n"))
        assertTrue(text.contains("Package: ${compose.activity.packageName}"))
        assertTrue(text.contains("Android:"))
        assertTrue(text.contains("Termux:Float: Built in"))
        assertTrue(text.contains("Termux:Styling: Replaced by Appearance"))
        assertFalse(text.contains("Brightness: true"))
        assertFalse(text.contains("Brightness: false"))
        assertEquals(
            compose.activity.getString(R.string.help_diagnostics_copied),
            ShadowToast.getTextOfLatestToast(),
        )
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test
    fun `settings action row opens the mapped screen`() {
        compose.waitForIdle()
        val topic = requireNotNull(HelpCatalog.find(HelpTopicId.TROUBLESHOOTING_STARTUP))
        val settingsIndex = topic.blocks.indexOfFirst {
            it is HelpBlock.Action &&
                it.action == HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS)
        }
        compose.onNodeWithTag(HelpTags.HOME_SECTION_TROUBLESHOOTING).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.TROUBLESHOOTING_STARTUP))
            .performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(HelpTags.action(settingsIndex)).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(
            SettingsActivity::class.java.name,
            shadowOf(compose.activity).nextStartedActivity?.component?.className,
        )
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
}
