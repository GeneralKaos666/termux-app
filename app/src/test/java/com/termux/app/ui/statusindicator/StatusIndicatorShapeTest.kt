package com.termux.app.ui.statusindicator

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.ChamferCornerShape
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusIndicatorShapeTest {

    @Test
    fun `cut corner layout chamfers the status indicator radius`() {
        val shape = statusIndicatorShape(
            StatusIndicatorSettings(cornerRadiusDp = 24),
            CornerStyle.CUT,
        )

        assertEquals(ChamferCornerShape(24), shape)
    }

    @Test
    fun `rounded corner layout rounds the status indicator radius`() {
        val shape = statusIndicatorShape(
            StatusIndicatorSettings(cornerRadiusDp = 12),
            CornerStyle.ROUNDED,
        )

        assertEquals(RoundedCornerShape(12.dp), shape)
    }
}
