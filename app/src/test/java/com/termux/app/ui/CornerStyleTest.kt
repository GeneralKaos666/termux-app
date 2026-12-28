package com.termux.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerStyleTest {

    private val themeOutline = Color(0xFF777777)

    @Test
    fun `corner style and radius build the matching outline`() {
        assertEquals(RoundedCornerShape(24.dp), cornerShape(CornerStyle.ROUNDED, 24))
        assertEquals(RoundedCornerShape(0.dp), cornerShape(CornerStyle.ROUNDED, 0))
        assertEquals(ChamferCornerShape(8), cornerShape(CornerStyle.CUT, 8))
        assertEquals(ChamferCornerShape(0), cornerShape(CornerStyle.CUT, 0))
    }

    @Test
    fun `segmented buttons keep outer corners styled and inner corners square`() {
        assertEquals(
            RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 0.dp,
                bottomEnd = 0.dp,
                bottomStart = 12.dp,
            ),
            segmentedButtonShape(index = 0, count = 2, style = CornerStyle.ROUNDED, radiusDp = 12),
        )
        assertEquals(
            RoundedCornerShape(
                topStart = 0.dp,
                topEnd = 12.dp,
                bottomEnd = 12.dp,
                bottomStart = 0.dp,
            ),
            segmentedButtonShape(index = 1, count = 2, style = CornerStyle.ROUNDED, radiusDp = 12),
        )
        assertEquals(
            ChamferCornerShape(
                radiusDp = 12,
                cutTopStart = true,
                cutTopEnd = false,
                cutBottomEnd = false,
                cutBottomStart = true,
            ),
            segmentedButtonShape(index = 0, count = 2, style = CornerStyle.CUT, radiusDp = 12),
        )
        assertEquals(
            ChamferCornerShape(
                radiusDp = 12,
                cutTopStart = false,
                cutTopEnd = true,
                cutBottomEnd = true,
                cutBottomStart = false,
            ),
            segmentedButtonShape(index = 1, count = 2, style = CornerStyle.CUT, radiusDp = 12),
        )
    }

    @Test
    fun `a cut corner matches the area a rounded corner removes instead of becoming a diamond`() {
        val radius = 24
        val side = 48f
        val cut = chamferCutPx(radius.toFloat(), side)

        assertTrue(
            "the cut must stay well below half the 48 dp side, not 24 dp: $cut",
            cut < side / 2f - 4f,
        )
        val cutArea = cut * cut / 2.0
        val roundedArea = radius * radius * (1 - Math.PI / 4)
        assertEquals("equal removed corner area", roundedArea, cutArea, 0.5)
    }

    @Test
    fun `the chamfer clamps the radius to half the shorter side before cutting`() {
        assertEquals(6.55f, chamferCutPx(24f, minSidePx = 20f), 0.001f)
        assertEquals(12.28125f, chamferCutPx(24f, minSidePx = 37.5f), 0.001f)
        assertEquals(15.72f, chamferCutPx(24f, minSidePx = 48f), 0.001f)
        assertEquals(0f, chamferCutPx(0f, minSidePx = 48f), 0.001f)
    }

    @Test
    fun `outline colour falls back to the theme`() {
        assertEquals(themeOutline, cornerOutlineColor(null, themeOutline))
    }

    @Test
    fun `custom outline colour is forced opaque`() {
        assertEquals(Color(0xFF123456), cornerOutlineColor(0x00123456, themeOutline))
    }
}
