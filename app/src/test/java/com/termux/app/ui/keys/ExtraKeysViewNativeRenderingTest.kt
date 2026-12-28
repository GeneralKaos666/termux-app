package com.termux.app.ui.keys

import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import kotlin.math.max
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ExtraKeysViewNativeRenderingTest {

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
        layout: String,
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

    private fun density(): Float =
        RuntimeEnvironment.getApplication().resources.displayMetrics.density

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

    private fun field(target: Any, name: String): Any? {
        var type: Class<*>? = target.javaClass
        while (type != null) {
            try {
                val field = type.getDeclaredField(name)
                field.isAccessible = true
                return field.get(target)
            } catch (_: NoSuchFieldException) {
                type = type.superclass
            }
        }
        error("No field $name on ${target.javaClass.name}")
    }

    private fun strokeField(state: Any, token: String): Any? {
        var type: Class<*>? = state.javaClass
        while (type != null) {
            val match = type.declaredFields.firstOrNull {
                it.name.contains(token, ignoreCase = true)
            }
            if (match != null) {
                match.isAccessible = true
                return match.get(state)
            }
            type = type.superclass
        }
        return null
    }

    private fun gradientStrokeWidth(background: GradientDrawable): Int {
        val state = field(background, "mGradientState")!!
        return strokeField(state, "StrokeWidth") as Int
    }

    private fun gradientStrokeColor(background: GradientDrawable): Int {
        val state = field(background, "mGradientState")!!
        return when (val value = strokeField(state, "StrokeColor")) {
            is ColorStateList -> value.defaultColor
            is Int -> value
            else -> error("Unexpected stroke color field: $value")
        }
    }

    private fun affordanceDrawable(button: MaterialButton): Drawable =
        button.compoundDrawablesRelative.filterNotNull().single()

    private fun affordancePaintColor(drawable: Drawable): Int {
        val paint = field(drawable, "paint") as Paint
        return paint.color
    }

    @Test
    fun `rounded role style applies radius and outline stroke`() {
        val fill = 0xFF112233.toInt()
        val outline = 0xFF778899.toInt()
        val normal = keyStyle(
            fill = fill,
            content = 0xFF445566.toInt(),
            outline = outline,
            outlineWidthDp = 2f,
            cornerRadiusDp = 10f,
        )
        val view = viewFor(nativeStyle(normal = normal), """[["A"]]""")
        val background = button(view, 0).background as GradientDrawable

        assertEquals(10f * density(), background.cornerRadius, 0.01f)
        assertEquals(fill, background.color?.defaultColor)
        val expectedStroke = max(1, (2f * density()).roundToInt())
        assertEquals(expectedStroke, gradientStrokeWidth(background))
        assertEquals(outline, gradientStrokeColor(background))
    }

    @Test
    fun `chamfer role style applies cut and insets its outline stroke`() {
        val fill = 0xFF102030.toInt()
        val outline = 0xFF405060.toInt()
        val cutDp = 6f
        val normal = keyStyle(
            fill = fill,
            content = 0xFF708090.toInt(),
            outline = outline,
            outlineWidthDp = 2f,
            cutCorners = true,
            cornerRadiusDp = cutDp,
        )
        val view = viewFor(nativeStyle(normal = normal), """[["A"]]""")
        val background = button(view, 0).background

        assertEquals("ChamferedKeycapDrawable", background.javaClass.simpleName)
        val strokeWidth = field(background, "strokeWidthPx") as Int
        assertEquals(max(1, (2f * density()).roundToInt()), strokeWidth)
        assertEquals(cutDp * density(), field(background, "radiusPx") as Float, 0.01f)
        assertEquals(fill, field(background, "fillColor"))
        assertEquals(outline, field(background, "outlineColor"))
        assertEquals(strokeWidth / 2f, field(background, "strokeInsetPx") as Float, 0.001f)
    }

    @Test
    fun `popup with null popup role retains the parent chamfered cap and stroke`() {
        val fill = 0xFF112233.toInt()
        val outline = 0xFF778899.toInt()
        val normal = keyStyle(
            fill = fill,
            content = 0xFF445566.toInt(),
            outline = outline,
            outlineWidthDp = 2f,
            cutCorners = true,
            cornerRadiusDp = 6f,
        )
        val theme = context()
        val view = object : ExtraKeysView(theme, null) {
            fun popupWindow(): PopupWindow? = mPopupWindow
        }
        view.setExtraKeysStyle(nativeStyle(normal = normal))
        FrameLayout(theme).addView(view)
        view.reload(
            ExtraKeysInfo("""[["-",{"key":"-","popup":"|"}]]""", "none", ExtraKeysConstants.ExtraKeyDisplayMap()),
            96f,
        )
        val target = button(view, 1)

        touch(target, MotionEvent.ACTION_DOWN)
        touch(target, MotionEvent.ACTION_MOVE, y = -20f)

        val popupWindow = view.popupWindow()
        assertNotNull("swipe up must open the popup", popupWindow)
        val popupBackground = (popupWindow!!.contentView as MaterialButton).background
        assertEquals("ChamferedKeycapDrawable", popupBackground.javaClass.simpleName)
        assertEquals(fill, field(popupBackground, "fillColor"))
        assertEquals(outline, field(popupBackground, "outlineColor"))
        assertEquals(max(1, (2f * density()).roundToInt()), field(popupBackground, "strokeWidthPx"))
        assertEquals(6f * density(), field(popupBackground, "radiusPx") as Float, 0.01f)
    }

    @Test
    fun `temporary popup special button does not retain stock map entries`() {
        val theme = context()
        val view = object : ExtraKeysView(theme, null) {
            fun popupWindow(): PopupWindow? = mPopupWindow
        }
        FrameLayout(theme).addView(view)
        view.reload(
            ExtraKeysInfo("""[[{"key":"A","popup":"CTRL"}]]""", "none", ExtraKeysConstants.ExtraKeyDisplayMap()),
            96f,
        )
        val stockBefore = (field(view, "mStockBackgrounds") as Map<*, *>).size
        val tintsBefore = (field(view, "mStockBackgroundTints") as Map<*, *>).size
        val sizesBefore = (field(view, "mBaseTextSizes") as Map<*, *>).size

        val target = button(view, 0)
        touch(target, MotionEvent.ACTION_DOWN)
        touch(target, MotionEvent.ACTION_MOVE, y = -20f)
        assertNotNull("swipe up must open the special popup", view.popupWindow())

        assertEquals(stockBefore, (field(view, "mStockBackgrounds") as Map<*, *>).size)
        assertEquals(tintsBefore, (field(view, "mStockBackgroundTints") as Map<*, *>).size)
        assertEquals(sizesBefore, (field(view, "mBaseTextSizes") as Map<*, *>).size)
    }

    @Test
    fun `style change between touch down and up restores live resting style`() {
        val first = keyStyle(fill = 0xFF111111.toInt(), content = 0xFFAAAAAA.toInt(), textSizeSp = 13f)
        val second = keyStyle(fill = 0xFF222222.toInt(), content = 0xFFBBBBBB.toInt(), textSizeSp = 16f)
        val pressed = keyStyle(fill = 0xFF444444.toInt(), content = 0xFFDDDDDD.toInt(), textSizeSp = 17f)
        val view = viewFor(nativeStyle(normal = first, pressed = pressed), """[["A"]]""")
        val key = button(view, 0)

        touch(key, MotionEvent.ACTION_DOWN)
        assertEquals(0xFF444444.toInt(), fillOf(key))

        view.setExtraKeysStyle(nativeStyle(normal = second, pressed = pressed))
        touch(key, MotionEvent.ACTION_UP)

        assertEquals(0xFF222222.toInt(), fillOf(key))
        assertEquals(0xFFBBBBBB.toInt(), key.currentTextColor)
        assertEquals(expectedPx(16f), key.textSize, 0.01f)
    }

    @Test
    fun `pressing styled key without pressed role keeps its keycap instead of legacy grey`() {
        val normal = keyStyle(
            fill = 0xFF112233.toInt(),
            content = 0xFF445566.toInt(),
            outline = 0xFF778899.toInt(),
            cornerRadiusDp = 10f,
            textSizeSp = 13f,
        )
        val view = viewFor(nativeStyle(normal = normal), """[["A"]]""")
        val key = button(view, 0)
        val restingBackground = key.background

        touch(key, MotionEvent.ACTION_DOWN)
        assertEquals(0xFF112233.toInt(), fillOf(key))
        assertEquals(0xFF445566.toInt(), key.currentTextColor)
        assertEquals(expectedPx(13f), key.textSize, 0.01f)
        assertEquals(10f * density(), (key.background as GradientDrawable).cornerRadius, 0.01f)

        touch(key, MotionEvent.ACTION_UP)
        assertSame(restingBackground, key.background)
        assertEquals(0xFF112233.toInt(), fillOf(key))
    }

    @Test
    fun `tapping each modifier lights a strong keycap and consuming clears it`() {
        val modifiers = listOf(
            SpecialButton.CTRL,
            SpecialButton.ALT,
            SpecialButton.SHIFT,
            SpecialButton.FN,
        )
        val view = viewFor(null, """[["CTRL","ALT","SHIFT","FN"]]""")
        modifiers.forEachIndexed { index, modifier ->
            val key = button(view, index)
            val restingBackground = key.background
            val restingTextColor = key.currentTextColor
            val restingTypeface = key.typeface

            touch(key, MotionEvent.ACTION_DOWN)
            touch(key, MotionEvent.ACTION_UP)

            assertEquals(true, view.readSpecialButton(modifier, false))
            assertNotSame(restingBackground, key.background)
            assertEquals(view.buttonActiveBackgroundColor, fillOf(key))
            val activeBackground = key.background as GradientDrawable
            assertTrue("active key needs an outline ring", gradientStrokeWidth(activeBackground) > 0)
            assertEquals(view.buttonActiveTextColor, key.currentTextColor)
            assertSame("active key label must be bold", Typeface.DEFAULT_BOLD, key.typeface)

            assertEquals(true, view.readSpecialButton(modifier, true))
            assertSame(restingBackground, key.background)
            assertEquals(restingTextColor, key.currentTextColor)
            assertSame(restingTypeface, key.typeface)
        }
    }

    @Test
    fun `active modifier style identical to resting still gets a strong highlight`() {
        val same = keyStyle(
            fill = 0xFF202020.toInt(),
            content = 0xFFE0E0E0.toInt(),
            outline = 0xFF404040.toInt(),
            outlineWidthDp = 1f,
            cutCorners = true,
            cornerRadiusDp = 10f,
            textSizeSp = 14f,
        )
        val view = viewFor(
            nativeStyle(modifier = same, modifierActive = same),
            layout = """[["CTRL"]]""",
        )
        val ctrl = button(view, 0)
        val restingFill = fillOf(ctrl)
        val restingText = ctrl.currentTextColor

        touch(ctrl, MotionEvent.ACTION_DOWN)
        touch(ctrl, MotionEvent.ACTION_UP)

        assertEquals(true, view.readSpecialButton(SpecialButton.CTRL, false))
        assertNotEquals(restingFill, fillOf(ctrl))
        assertNotEquals(restingText, ctrl.currentTextColor)
        assertEquals(view.buttonActiveBackgroundColor, fillOf(ctrl))
        assertEquals(view.buttonActiveTextColor, ctrl.currentTextColor)
        val activeBackground = ctrl.background as GradientDrawable
        assertEquals("ChamferedKeycapDrawable", activeBackground.javaClass.simpleName)
        assertTrue("active key needs an outline ring", gradientStrokeWidth(activeBackground) > 0)
        assertSame(Typeface.DEFAULT_BOLD, ctrl.typeface)
    }

    @Test
    fun `modifier active content override keeps resting fill and adds highlight ring`() {
        val modifier = keyStyle(
            fill = 0xFF202020.toInt(),
            content = 0xFFE0E0E0.toInt(),
            outline = 0xFF404040.toInt(),
            outlineWidthDp = 1f,
            cutCorners = true,
            cornerRadiusDp = 10f,
            textSizeSp = 14f,
        )
        val active = keyStyle(
            fill = 0xFF202020.toInt(),
            content = 0xFFFF0000.toInt(),
            outline = 0xFF404040.toInt(),
            outlineWidthDp = 1f,
            cutCorners = true,
            cornerRadiusDp = 10f,
            textSizeSp = 14f,
        )
        val view = viewFor(
            nativeStyle(modifier = modifier, modifierActive = active),
            layout = """[["CTRL"]]""",
        )
        val ctrl = button(view, 0)

        touch(ctrl, MotionEvent.ACTION_DOWN)
        touch(ctrl, MotionEvent.ACTION_UP)

        assertEquals(0xFF202020.toInt(), fillOf(ctrl))
        assertEquals(0xFFFF0000.toInt(), ctrl.currentTextColor)
        val activeBackground = ctrl.background as GradientDrawable
        assertEquals("ChamferedKeycapDrawable", activeBackground.javaClass.simpleName)
        assertTrue("active key needs an outline ring", gradientStrokeWidth(activeBackground) > 0)
        assertSame(Typeface.DEFAULT_BOLD, ctrl.typeface)
    }

    @Test
    fun `tapping an active modifier again turns the highlight off`() {
        val view = viewFor(null, """[["CTRL"]]""")
        val key = button(view, 0)
        val restingBackground = key.background
        val restingTypeface = key.typeface

        touch(key, MotionEvent.ACTION_DOWN)
        touch(key, MotionEvent.ACTION_UP)
        assertEquals(true, view.readSpecialButton(SpecialButton.CTRL, false))

        touch(key, MotionEvent.ACTION_DOWN)
        touch(key, MotionEvent.ACTION_UP)
        assertEquals(false, view.readSpecialButton(SpecialButton.CTRL, false))
        assertSame(restingBackground, key.background)
        assertSame(restingTypeface, key.typeface)
    }

    @Test
    fun `modifier active toggle refreshes popup affordance color`() {
        val modifier = keyStyle(fill = 0xFF111111.toInt(), content = 0xFF123456.toInt())
        val active = keyStyle(fill = 0xFF222222.toInt(), content = 0xFF654321.toInt())
        val view = viewFor(
            nativeStyle(modifier = modifier, modifierActive = active),
            layout = """[[{"key":"CTRL","popup":"A"}]]""",
        )
        val ctrl = button(view, 0)
        val state = view.specialButtons.getValue(SpecialButton.CTRL)

        assertEquals(0xFF123456.toInt(), affordancePaintColor(affordanceDrawable(ctrl)))

        state.setIsActive(true)
        assertEquals(0xFF654321.toInt(), ctrl.currentTextColor)
        assertEquals(0xFF654321.toInt(), affordancePaintColor(affordanceDrawable(ctrl)))

        state.setIsActive(false)
        assertEquals(0xFF123456.toInt(), ctrl.currentTextColor)
        assertEquals(0xFF123456.toInt(), affordancePaintColor(affordanceDrawable(ctrl)))
    }
}
