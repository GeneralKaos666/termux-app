package com.termux.app.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.HandleShape
import org.junit.Assert.assertEquals
import org.junit.Test

class ShellHandleStyleTest {

    @Test
    fun `handle shape setting maps to the matching outline`() {
        assertEquals(CircleShape, handleShapeFor(HandleShape.CIRCLE))
        assertEquals(RoundedCornerShape(16.dp), handleShapeFor(HandleShape.ROUNDED_SQUARE))
        assertEquals(RectangleShape, handleShapeFor(HandleShape.SQUARE))
    }
}
