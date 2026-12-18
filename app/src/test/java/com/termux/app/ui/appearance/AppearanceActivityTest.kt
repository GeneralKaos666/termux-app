package com.termux.app.ui.appearance

import android.os.Looper
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import com.termux.R
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarSlot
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
import org.robolectric.shadows.ShadowToast

/**
 * Robolectric tests for the appearance activity host. Staged-vs-applied behaviour is covered by
 * [AppearanceStateTest], [AppearanceControllerTest] and [AppearanceCommitterTest]; the invalid
 * Apply path returns before any store write, so it is safe to run here.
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
    fun `invalid component draft blocks apply before any write`() {
        val controller = Robolectric.buildActivity(AppearanceActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        activity.controller.state.studio.update {
            it.copy(
                sessionBar = it.sessionBar.copy(
                    controls = listOf(
                        SessionBarControl(
                            id = "custom",
                            action = SessionBarAction.RunCommand("  "),
                            slot = SessionBarSlot.TRAILING,
                        ),
                    ),
                ),
            )
        }

        activity.applyAppearance()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse("invalid apply must leave the screen open", activity.isFinishing)
        assertTrue("draft stays dirty for correction", activity.controller.hasUnsavedChanges)
        assertEquals(
            activity.getString(R.string.studio_validation_failed),
            ShadowToast.getTextOfLatestToast(),
        )
    }
}
