package com.termux.app.activities

import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.appcompat.widget.Toolbar
import com.termux.shared.activities.ReportActivity
import com.termux.shared.models.ReportInfo
import com.termux.shared.theme.TermuxActivityTheming
import com.termux.shared.theme.TermuxThemeColors
import com.termux.shared.theme.TermuxThemeProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** ReportActivity follows the chrome palette instead of the fixed black report theme. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ReportActivityThemeTest {

    @After
    fun clearProvider() {
        TermuxThemeProvider.setColors(null)
    }

    private fun colors(background: Int, title: Int, primary: Int = 0xFF7AA2F7.toInt()) = TermuxThemeColors(
        background,
        0xFF16212B.toInt(),
        0xFF1C2A36.toInt(),
        title,
        title,
        0xFFAAB6C0.toInt(),
        primary,
    )

    private fun launch(): ReportActivity {
        val context = RuntimeEnvironment.getApplication()
        val info = ReportInfo("About", "sender", "About").apply { setReportString("Hello") }
        val intent = ReportActivity.newInstance(context, info).contentIntent
        val controller = Robolectric.buildActivity(ReportActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        return controller.get()
    }

    @Test
    fun `report window and toolbar follow the registered palette`() {
        val palette = colors(0xFF101820.toInt(), 0xFFE6EDF3.toInt())
        TermuxThemeProvider.setColors(palette)

        val activity = launch()

        assertEquals(
            palette.background,
            (activity.window.decorView.background as ColorDrawable).color,
        )
        val toolbar = activity.findViewById<Toolbar>(com.termux.shared.R.id.toolbar)
        assertEquals(palette.background, (toolbar.background as ColorDrawable).color)
    }

    @Test
    fun `report body text uses the palette foreground`() {
        val palette = colors(0xFF101820.toInt(), 0xFFE6EDF3.toInt())
        val text = TextView(RuntimeEnvironment.getApplication())

        TermuxActivityTheming.tintTextViews(text, palette)

        assertEquals(palette.onBackground, text.currentTextColor)
        assertEquals(palette.primary, text.linkTextColors.defaultColor)
    }

    @Test
    fun `a light palette switches the status bar icons to dark`() {
        TermuxThemeProvider.setColors(colors(0xFFF4F4F4.toInt(), 0xFF101014.toInt()))
        val activity = launch()

        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)

        assertTrue(controller.isAppearanceLightStatusBars)
        assertTrue(controller.isAppearanceLightNavigationBars)
    }

    @Test
    fun `a light palette also colours the navigation bar`() {
        val palette = colors(0xFFF4F4F4.toInt(), 0xFF101014.toInt())
        TermuxThemeProvider.setColors(palette)
        val activity = launch()
        @Suppress("DEPRECATION")
        val navigationBarColor = activity.window.navigationBarColor

        assertEquals(
            "dark navigation icons need the matching bar colour, not the theme's black",
            palette.background,
            navigationBarColor,
        )
    }

    @Test
    fun `a palette change repaints the open report`() {
        TermuxThemeProvider.setColors(colors(0xFF101820.toInt(), 0xFFE6EDF3.toInt()))
        val activity = launch()

        val recycler = activity.findViewById<RecyclerView>(com.termux.shared.R.id.recycler_view)
        val adapterBefore = recycler.adapter

        val next = colors(0xFF202830.toInt(), 0xFFF4F4F4.toInt(), 0xFFFF8800.toInt())
        TermuxThemeProvider.setColors(next)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(activity.isFinishing)
        assertNotSame("the Markwon adapter must be rebuilt with the new link colour", adapterBefore, recycler.adapter)
        assertTrue("the rebuilt adapter must keep the report content", recycler.adapter!!.itemCount > 0)
        assertEquals(
            next.background,
            (activity.window.decorView.background as ColorDrawable).color,
        )
        val toolbar = activity.findViewById<Toolbar>(com.termux.shared.R.id.toolbar)
        assertEquals(next.background, (toolbar.background as ColorDrawable).color)
    }
}
