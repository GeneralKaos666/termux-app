package com.termux.app.ui.theme

import android.util.TypedValue
import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SelectionToolbarStyleTest {

    @Test
    fun `dark background keeps the dark toolbar`() {
        assertEquals(R.style.TermuxSelectionToolbarOverlayDark, selectionToolbarStyleRes(0xFF000000.toInt()))
    }

    @Test
    fun `light background selects the light toolbar`() {
        assertEquals(R.style.TermuxSelectionToolbarOverlayLight, selectionToolbarStyleRes(0xFFFDF6E3.toInt()))
    }

    @Test
    fun `applying the light overlay changes the action mode style`() {
        val context = RuntimeEnvironment.getApplication()
        context.setTheme(R.style.Theme_TermuxActivity_DayNight_NoActionBar)
        context.theme.applyStyle(selectionToolbarStyleRes(0xFFFDF6E3.toInt()), true)

        val value = TypedValue()
        assertTrue(context.theme.resolveAttribute(android.R.attr.actionModeStyle, value, true))
        assertEquals(R.style.TermuxSelectionToolbar_Light, value.resourceId)
    }
}
