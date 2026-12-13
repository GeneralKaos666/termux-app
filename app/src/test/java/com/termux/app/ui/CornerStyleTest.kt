package com.termux.app.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class CornerStyleTest {

    private val themeOutline = Color(0xFF777777)

    @Test
    fun `corner style and radius build the matching outline`() {
        assertEquals(RoundedCornerShape(24.dp), cornerShape(CornerStyle.ROUNDED, 24))
        assertEquals(RoundedCornerShape(0.dp), cornerShape(CornerStyle.ROUNDED, 0))
        assertEquals(CutCornerShape(8.dp), cornerShape(CornerStyle.CUT, 8))
        assertEquals(CutCornerShape(0.dp), cornerShape(CornerStyle.CUT, 0))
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
