package com.termux.app.ui.keys

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.material.button.MaterialButton
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.extrakeys.SpecialButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/**
 * The view wiring behind the keycap styles: the helpers are unit-tested in `:termux-shared`, this
 * proves the style actually reaches the buttons.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysViewKeycapTest {

    private fun viewFor(style: Int, layout: String = """[["A","B"]]"""): ExtraKeysView {
        val context = ContextThemeWrapper(
            RuntimeEnvironment.getApplication(),
            com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
        )
        val view = ExtraKeysView(context, null)
        view.setKeycapStyle(style)
        // A parent with a height keeps GridLayout's row sizing happy.
        FrameLayout(context).addView(view)
        view.reload(ExtraKeysInfo(layout, "none", ExtraKeysConstants.ExtraKeyDisplayMap()), 96f)
        return view
    }

    private fun button(view: ExtraKeysView, index: Int): MaterialButton =
        view.getChildAt(index) as MaterialButton

    @Test
    fun `elevated lifts every key`() {
        val view = viewFor(ExtraKeysView.KEYCAP_STYLE_ELEVATED)
        assertTrue(button(view, 0).elevation > 0f)
        assertTrue(button(view, 1).elevation > 0f)
    }

    @Test
    fun `outlined strokes every key`() {
        val view = viewFor(ExtraKeysView.KEYCAP_STYLE_OUTLINED)
        val background = button(view, 0).background
        assertTrue("outlined background must be a cap", background is GradientDrawable)
        assertTrue(
            "outlined cap must be rounded",
            (background as GradientDrawable).cornerRadius > 0f,
        )
    }

    @Test
    fun `divided separates interior edges and leaves the bar edge clean`() {
        val view = viewFor(ExtraKeysView.KEYCAP_STYLE_DIVIDED)
        val first = button(view, 0)
        val last = button(view, 1)

        val firstParams = first.layoutParams as ViewGroup.MarginLayoutParams
        val lastParams = last.layoutParams as ViewGroup.MarginLayoutParams
        assertTrue("interior gutter missing", firstParams.rightMargin > 0)
        assertEquals("last column must not add a trailing gutter", 0, lastParams.rightMargin)
        assertEquals("last row must not add a trailing gutter", 0, firstParams.bottomMargin)
    }

    @Test
    fun `a flat special key reloaded while active does not stay lit`() {
        val view = viewFor(ExtraKeysView.KEYCAP_STYLE_FLAT, layout = """[["CTRL","A"]]""")
        val state = view.specialButtons.getValue(SpecialButton.CTRL)

        state.setIsActive(true)
        // Reload while active: the view is rebuilt and the active paint runs again.
        view.reload(ExtraKeysInfo("""[["CTRL","A"]]""", "none", ExtraKeysConstants.ExtraKeyDisplayMap()), 96f)
        state.setIsActive(false)

        assertTrue(
            "clearing a reloaded flat CTRL must restore the stock key, not leave the lit fill",
            button(view, 0).background !is ColorDrawable,
        )
    }

    @Test
    fun `a special key keeps its cap when it is cleared`() {
        val view = viewFor(ExtraKeysView.KEYCAP_STYLE_DIVIDED, layout = """[["CTRL","A"]]""")
        val state = view.specialButtons.getValue(SpecialButton.CTRL)
        val ctrl = button(view, 0)

        state.setIsActive(true)
        assertTrue("active CTRL must keep the cap shape", ctrl.background is GradientDrawable)

        state.setIsActive(false)
        assertTrue(
            "clearing CTRL must restore the styled cap, not the stock pill",
            ctrl.background is GradientDrawable,
        )
    }
}
