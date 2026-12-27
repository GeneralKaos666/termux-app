package com.termux.app.activities

import android.content.ComponentName
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpActivityTest {

    private fun launch(): HelpActivity {
        val controller = Robolectric.buildActivity(HelpActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        return controller.get()
    }

    @Test
    fun `activity uses secondary no action bar theme and Help label`() {
        val activity = launch()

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
    fun `custom header shows Help title and back control returns`() {
        val activity = launch()

        val title = findText(activity.window.decorView, activity.getString(R.string.settings_help_title))
        assertNotNull("Help header title missing", title)

        val back = findByContentDescription(
            activity.window.decorView,
            activity.getString(R.string.settings_back),
        )
        assertNotNull("Help header back button missing", back)

        back!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("back control should finish the root Help screen", activity.isFinishing)
    }

    @Test
    fun `error state is scrollable, announces as live region and focuses its title`() {
        val activity = launch()
        showError(activity)
        shadowOf(Looper.getMainLooper()).idle()

        val root = activity.window.decorView
        val errorTitle = findText(root, activity.getString(R.string.help_error_title))
        assertNotNull("error title missing", errorTitle)
        assertTrue("error title should be visible", errorTitle!!.isShown)
        assertNotNull("error content must be scrollable", findAncestor<ScrollView>(errorTitle))
        assertEquals(
            "error content must be a polite accessibility live region",
            ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE,
            liveRegionOf(errorTitle),
        )
        assertTrue(
            "error title should receive focus",
            errorTitle.isFocused || errorTitle.isAccessibilityFocused,
        )

        for (label in listOf(
            R.string.help_retry_action,
            R.string.help_open_browser_action,
        )) {
            val button = findText(root, activity.getString(label))
            assertNotNull("error action missing: $label", button)
            assertTrue("error action should be visible: $label", button!!.isShown)
            assertNotNull(
                "error action must stay reachable in the scroll container: $label",
                findAncestor<ScrollView>(button),
            )
        }
    }

    private fun showError(activity: HelpActivity) {
        val method = HelpActivity::class.java.getDeclaredMethod("showError")
        method.isAccessible = true
        method.invoke(activity)
    }

    private fun findText(root: View, text: String): TextView? {
        if (root is TextView && root.text.toString() == text) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findText(root.getChildAt(index), text)?.let { return it }
            }
        }
        return null
    }

    private fun findByContentDescription(root: View, description: String): View? {
        if (root.contentDescription?.toString() == description) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findByContentDescription(root.getChildAt(index), description)?.let { return it }
            }
        }
        return null
    }

    private inline fun <reified T : View> findAncestor(view: View): T? {
        var parent = view.parent
        while (parent is View) {
            if (parent is T) return parent
            parent = parent.parent
        }
        return null
    }

    private fun liveRegionOf(view: View): Int {
        var current: View? = view
        while (current != null) {
            val region = current.accessibilityLiveRegion
            if (region != ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE) return region
            current = current.parent as? View
        }
        return ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE
    }
}
