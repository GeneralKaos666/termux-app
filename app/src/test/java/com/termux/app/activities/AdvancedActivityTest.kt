package com.termux.app.activities

import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** Robolectric test that the advanced screen opens and installs its Compose host. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AdvancedActivityTest {

    @Test
    fun `activity opens and renders its content`() {
        val controller = Robolectric.buildActivity(AdvancedActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()

        assertFalse("activity should not be finishing after setup", activity.isFinishing)
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("activity has no content view", content)
        assertTrue("activity rendered no child view", content.childCount >= 1)
        assertTrue(
            "the advanced screen's Compose host was not installed",
            content.getChildAt(0) is ComposeView,
        )
    }
}
