package com.termux.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.ui.ChamferCornerShape
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every Material shape role follows the Appearance corner setting at 1:1. */
class ShapeScaleTest {

    @Test
    fun `rounded corners reach every role`() {
        val shapes = termuxShapes(CornerStyle.ROUNDED, 24)
        val expected = RoundedCornerShape(24.dp)

        assertEquals(expected, shapes.extraSmall)
        assertEquals(expected, shapes.small)
        assertEquals(expected, shapes.medium)
        assertEquals(expected, shapes.large)
        assertEquals(expected, shapes.extraLarge)
    }

    @Test
    fun `cut corners reach every role`() {
        val shapes = termuxShapes(CornerStyle.CUT, 8)
        val expected = ChamferCornerShape(8)

        assertEquals(expected, shapes.extraSmall)
        assertEquals(expected, shapes.small)
        assertEquals(expected, shapes.medium)
        assertEquals(expected, shapes.large)
        assertEquals(expected, shapes.extraLarge)
    }

    @Test
    fun `zero radius is a rectangle in both styles`() {
        assertEquals(RoundedCornerShape(0.dp), termuxShapes(CornerStyle.ROUNDED, 0).large)
        assertEquals(ChamferCornerShape(0), termuxShapes(CornerStyle.CUT, 0).large)
    }
}
