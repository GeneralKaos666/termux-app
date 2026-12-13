package com.termux.app.terminal

import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import com.termux.app.domain.customization.AppearanceMode
import com.termux.shared.activities.ReportActivity
import com.termux.shared.models.ReportInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** The stored chrome mode must reach the AppCompat delegate, not only the Compose theme. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChromeNightModeTest {

    private fun activity(): ReportActivity {
        val context = RuntimeEnvironment.getApplication()
        val info = ReportInfo("About", "sender", "About").apply { setReportString("Hello") }
        val intent = ReportActivity.newInstance(context, info).contentIntent
        val controller = Robolectric.buildActivity(ReportActivity::class.java, intent)
        shadowOf(Looper.getMainLooper()).idle()
        return controller.get()
    }

    @Test
    fun `dark mode reaches the AppCompat delegate`() {
        val activity = activity()

        applyChromeNightMode(activity, AppearanceMode.DARK)

        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, activity.delegate.localNightMode)
    }

    @Test
    fun `light mode reaches the AppCompat delegate`() {
        val activity = activity()

        applyChromeNightMode(activity, AppearanceMode.LIGHT)

        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, activity.delegate.localNightMode)
    }
}
