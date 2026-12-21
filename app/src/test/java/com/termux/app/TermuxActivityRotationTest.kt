package com.termux.app

import android.content.res.Configuration
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import com.termux.app.ui.statusindicator.StatusIndicatorState
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxActivityRotationTest {

    @Test
    fun `orientation change drops an in-flight status indicator`() {
        val controller = Robolectric.buildActivity(TermuxActivity::class.java).create()
        try {
            val activity = controller.get()
            val field = TermuxActivity::class.java.getDeclaredField("mStatusIndicatorState")
            field.isAccessible = true
            val state = field.get(activity) as StatusIndicatorState
            state.show(
                StatusIndicatorPayload(
                    index = 1,
                    id = 1,
                    count = 1,
                    name = "bash",
                    title = null,
                    cwd = null,
                    event = StatusIndicatorEvent.SWITCH,
                    timestampMs = 0L,
                ),
            )
            assertNotNull(state.payload)

            val rotated = Configuration(activity.resources.configuration).apply {
                orientation = if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    Configuration.ORIENTATION_PORTRAIT
                } else {
                    Configuration.ORIENTATION_LANDSCAPE
                }
            }
            activity.onConfigurationChanged(rotated)

            assertNull("rotation must drop the transient status indicator", state.payload)
        } finally {
            controller.destroy()
        }

    }
}
