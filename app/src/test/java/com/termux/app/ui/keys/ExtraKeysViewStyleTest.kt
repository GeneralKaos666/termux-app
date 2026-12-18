package com.termux.app.ui.keys

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.PopupWindow
import com.google.android.material.button.MaterialButton
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysStyle
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.extrakeys.SpecialButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysViewStyleTest {

    private fun context() = ContextThemeWrapper(
        RuntimeEnvironment.getApplication(),
        com.termux.R.style.Theme_TermuxApp_DayNight_NoActionBar,
    )

    private fun keyStyle(
        fill: Int,
        content: Int,
        outline: Int = 0xFF000000.toInt(),
        outlineWidthDp: Float = 1f,
        cutCorners: Boolean = false,
        cornerRadiusDp: Float = 8f,
        textSizeSp: Float = 14f,
    ) = ExtraKeysStyle.KeyStyle(
        fill, content, outline, outlineWidthDp, cutCorners, cornerRadiusDp, textSizeSp,
    )

    private fun nativeStyle(
        normal: ExtraKeysStyle.KeyStyle? = null,
        modifier: ExtraKeysStyle.KeyStyle? = null,
        modifierActive: ExtraKeysStyle.KeyStyle? = null,
        pressed: ExtraKeysStyle.KeyStyle? = null,
        popup: ExtraKeysStyle.KeyStyle? = null,
    ) = ExtraKeysStyle(normal, modifier, modifierActive, pressed, popup)

    private fun viewFor(
        style: ExtraKeysStyle?,
        layout: String = """[["A","B"]]""",
    ): ExtraKeysView {
        val context = context()
        val view = ExtraKeysView(context, null)
        if (style != null) view.setExtraKeysStyle(style)
        FrameLayout(context).addView(view)
        view.reload(ExtraKeysInfo(layout, "none", ExtraKeysConstants.ExtraKeyDisplayMap()), 96f)
        return view
    }

    private fun button(view: ExtraKeysView, index: Int): MaterialButton =
        view.getChildAt(index) as MaterialButton

    private fun fillOf(button: MaterialButton): Int? =
        (button.background as? GradientDrawable)?.color?.defaultColor

    private fun expectedPx(sp: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        sp,
        RuntimeEnvironment.getApplication().resources.displayMetrics,
    )

    private fun touch(button: MaterialButton, action: Int, y: Float = 10f) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, 10f, y, 0)
        try {
            button.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    @Test
    fun `normal key receives style fill content and text size`() {
        val normal = keyStyle(
            fill = 0xFF112233.toInt(),
            content = 0xFF445566.toInt(),
            outline = 0xFF778899.toInt(),
            cornerRadiusDp = 10f,
            textSizeSp = 15.5f,
        )
        val view = viewFor(nativeStyle(normal = normal), layout = """[["A"]]""")
        val key = button(view, 0)

        assertEquals(0xFF445566.toInt(), key.currentTextColor)
        assertEquals(expectedPx(15.5f), key.textSize, 0.01f)
        assertEquals(0xFF112233.toInt(), fillOf(key))
    }

    @Test
    fun `modifier key uses modifier style and active state uses modifier-active style`() {
        val normal = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt())
        val modifier = keyStyle(fill = 0xFF222222.toInt(), content = 0xFFBBBBBB.toInt())
        val active = keyStyle(fill = 0xFF333333.toInt(), content = 0xFFCCCCCC.toInt(), cutCorners = true)
        val view = viewFor(
            nativeStyle(normal = normal, modifier = modifier, modifierActive = active),
            layout = """[["CTRL","A"]]""",
        )
        val ctrl = button(view, 0)
        val key = button(view, 1)

        assertEquals(0xFFBBBBBB.toInt(), ctrl.currentTextColor)
        assertEquals(0xFF222222.toInt(), fillOf(ctrl))
        assertNotEquals(key.currentTextColor, ctrl.currentTextColor)
        assertNotEquals(fillOf(key), fillOf(ctrl))

        view.specialButtons.getValue(SpecialButton.CTRL).setIsActive(true)
        assertEquals(0xFFCCCCCC.toInt(), ctrl.currentTextColor)
        assertNotEquals(0xFF222222.toInt(), fillOf(ctrl))
        assertSame("styled active modifier must be bold", Typeface.DEFAULT_BOLD, ctrl.typeface)
    }

    @Test
    fun `clearing a styled modifier restores its styled resting cap`() {
        val modifier = keyStyle(
            fill = 0xFF222222.toInt(),
            content = 0xFFBBBBBB.toInt(),
            cornerRadiusDp = 12f,
            textSizeSp = 16f,
        )
        val active = keyStyle(fill = 0xFF333333.toInt(), content = 0xFFCCCCCC.toInt(), cutCorners = true)
        val view = viewFor(
            nativeStyle(modifier = modifier, modifierActive = active),
            layout = """[["CTRL","A"]]""",
        )
        val ctrl = button(view, 0)
        val state = view.specialButtons.getValue(SpecialButton.CTRL)

        state.setIsActive(true)
        state.setIsActive(false)

        assertEquals(0xFFBBBBBB.toInt(), ctrl.currentTextColor)
        assertEquals(expectedPx(16f), ctrl.textSize, 0.01f)
        assertTrue("clearing must restore a cap, not the stock pill", ctrl.background is GradientDrawable)
        assertTrue("clearing must not leave a flat color fill", ctrl.background !is ColorDrawable)
        assertEquals(0xFF222222.toInt(), fillOf(ctrl))
    }

    @Test
    fun `pressed style applies while touch is down`() {
        val normal = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt(), textSizeSp = 13f)
        val pressed = keyStyle(fill = 0xFF444444.toInt(), content = 0xFFDDDDDD.toInt(), textSizeSp = 17f)
        val view = viewFor(nativeStyle(normal = normal, pressed = pressed), layout = """[["A"]]""")
        val key = button(view, 0)
        val normalBackground = key.background

        touch(key, MotionEvent.ACTION_DOWN)
        assertEquals(0xFF444444.toInt(), fillOf(key))
        assertEquals(0xFFDDDDDD.toInt(), key.currentTextColor)
        assertEquals(expectedPx(17f), key.textSize, 0.01f)

        touch(key, MotionEvent.ACTION_UP)
        assertSame(normalBackground, key.background)
        assertEquals(0xFF111111.toInt(), fillOf(key))
        assertEquals(0xFFAAAAAA.toInt(), key.currentTextColor)
        assertEquals(expectedPx(13f), key.textSize, 0.01f)
    }

    @Test
    fun `style set after reload restores current styled cap after touch`() {
        val first = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt())
        val second = keyStyle(fill = 0xFF222222.toInt(), content = 0xFFBBBBBB.toInt())
        val pressed = keyStyle(fill = 0xFF444444.toInt(), content = 0xFFDDDDDD.toInt())
        val view = viewFor(nativeStyle(normal = first), layout = """[["A"]]""")
        val key = button(view, 0)

        view.setExtraKeysStyle(nativeStyle(normal = second, pressed = pressed))
        val restingBackground = key.background
        assertEquals(0xFF222222.toInt(), fillOf(key))

        touch(key, MotionEvent.ACTION_DOWN)
        assertEquals(0xFF444444.toInt(), fillOf(key))
        assertEquals(0xFFDDDDDD.toInt(), key.currentTextColor)
        touch(key, MotionEvent.ACTION_UP)
        assertSame(restingBackground, key.background)
        assertEquals(0xFF222222.toInt(), fillOf(key))
        assertEquals(0xFFBBBBBB.toInt(), key.currentTextColor)

        touch(key, MotionEvent.ACTION_DOWN)
        touch(key, MotionEvent.ACTION_CANCEL)
        assertSame(restingBackground, key.background)
        assertEquals(0xFF222222.toInt(), fillOf(key))
        assertEquals(0xFFBBBBBB.toInt(), key.currentTextColor)
    }

    @Test
    fun `clearing style after reload restores legacy background after touch`() {
        val normal = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt())
        val pressed = keyStyle(fill = 0xFF444444.toInt(), content = 0xFFDDDDDD.toInt())
        val view = viewFor(nativeStyle(normal = normal, pressed = pressed), layout = """[["A"]]""")
        val key = button(view, 0)

        view.setExtraKeysStyle(null)
        val legacyBackground = key.background
        val legacyTint = key.backgroundTintList
        assertTrue(legacyBackground !is GradientDrawable)
        assertEquals(view.buttonTextColor, key.currentTextColor)

        touch(key, MotionEvent.ACTION_DOWN)
        touch(key, MotionEvent.ACTION_UP)
        assertSame(legacyBackground, key.background)
        assertSame(legacyTint, key.backgroundTintList)
        assertEquals(view.buttonTextColor, key.currentTextColor)

        touch(key, MotionEvent.ACTION_DOWN)
        touch(key, MotionEvent.ACTION_CANCEL)
        assertSame(legacyBackground, key.background)
        assertSame(legacyTint, key.backgroundTintList)
        assertEquals(view.buttonTextColor, key.currentTextColor)
    }

    @Test
    fun `popup affordance color updates after in place style change`() {
        val view = viewFor(null, layout = """[["A",{"key":"-","popup":"|"}]]""")
        val key = button(view, 1)
        val before = affordanceDrawable(key)
        assertNotNull(before)
        assertEquals(view.buttonTextColor, affordancePaintColor(before))

        val styled = keyStyle(fill = 0xFF111111.toInt(), content = 0xFF123456.toInt())
        view.setExtraKeysStyle(nativeStyle(normal = styled))
        val after = affordanceDrawable(key)
        assertNotNull(after)
        assertNotSame(before, after)
        assertEquals(0xFF123456.toInt(), affordancePaintColor(after))

        view.setExtraKeysStyle(null)
        val legacy = affordanceDrawable(key)
        assertNotNull(legacy)
        assertNotSame(after, legacy)
        assertEquals(view.buttonTextColor, affordancePaintColor(legacy))
    }

    private fun affordanceDrawable(button: MaterialButton) =
        button.compoundDrawablesRelative.filterNotNull().single()

    private fun affordancePaintColor(drawable: android.graphics.drawable.Drawable): Int {
        val field = drawable.javaClass.getDeclaredField("paint")
        field.isAccessible = true
        return (field.get(drawable) as Paint).color
    }

    @Test
    fun `null style keeps stock flat behavior`() {
        val view = viewFor(null, layout = """[["A"]]""")
        val key = button(view, 0)

        assertTrue(key.background !is GradientDrawable)
        assertEquals(view.buttonTextColor, key.currentTextColor)
    }

    @Test
    fun `popup key uses popup style`() {
        val normal = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt())
        val popup = keyStyle(
            fill = 0xFF555555.toInt(),
            content = 0xFFEEEEEE.toInt(),
            cornerRadiusDp = 6f,
            textSizeSp = 18f,
        )
        val context = context()
        val view = object : ExtraKeysView(context, null) {
            fun popupWindow(): PopupWindow? = mPopupWindow
        }
        view.setExtraKeysStyle(nativeStyle(normal = normal, popup = popup))
        FrameLayout(context).addView(view)
        val layout = """[["A",{"key":"-","popup":"|"}]]"""
        view.reload(ExtraKeysInfo(layout, "none", ExtraKeysConstants.ExtraKeyDisplayMap()), 96f)
        val target = button(view, 1)

        touch(target, MotionEvent.ACTION_DOWN)
        touch(target, MotionEvent.ACTION_MOVE, y = -20f)

        val popupWindow = view.popupWindow()
        assertNotNull("swipe up must open the popup", popupWindow)
        val popupButton = popupWindow!!.contentView as MaterialButton
        assertEquals(0xFFEEEEEE.toInt(), popupButton.currentTextColor)
        assertEquals(expectedPx(18f), popupButton.textSize, 0.01f)
        assertEquals(0xFF555555.toInt(), fillOf(popupButton))
    }
}
