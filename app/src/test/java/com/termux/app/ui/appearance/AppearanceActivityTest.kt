package com.termux.app.ui.appearance

import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import com.termux.app.TermuxApplication
import com.termux.app.data.appearance.AppearanceStyling
import com.termux.app.domain.customization.AppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/**
 * Robolectric test that the appearance screen opens and renders. The staged-vs-applied behaviour is
 * covered by [AppearanceControllerTest]; here only the Compose host has to come up without throwing.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceActivityTest {

    @Test
    fun `activity opens and renders its content`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()

        assertFalse("activity should not be finishing after setup", activity.isFinishing)
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("activity has no content view", content)
        assertTrue("activity rendered no child view", content.childCount >= 1)
        assertTrue(
            "the appearance screen's Compose host was not installed",
            content.getChildAt(0) is ComposeView,
        )
    }

    @Test
    fun `a chrome mode change bumps the styling revision the terminal reloads on`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val repository = (activity.application as TermuxApplication).customizationRepository
        val chrome = repository.state.value.chrome
        // The delegate follows the stored mode only through the resume-path reload, which runs when
        // the revision changes; without the bump a brightness switch would wait for a restart.
        val mode = if (chrome.mode == AppearanceMode.LIGHT) AppearanceMode.DARK else AppearanceMode.LIGHT

        val beforeMode = AppearanceStyling.revision(activity)
        activity.updateChrome(chrome.copy(mode = mode))
        assertEquals(mode, repository.state.value.chrome.mode)
        assertTrue(
            "a mode change must bump the revision",
            AppearanceStyling.revision(activity) > beforeMode,
        )

        val beforeAccent = AppearanceStyling.revision(activity)
        activity.updateChrome(chrome.copy(mode = mode, accent = 0xFF123456.toInt()))
        assertEquals(
            "an accent edit must not reload the activity",
            beforeAccent,
            AppearanceStyling.revision(activity),
        )
    }
}
