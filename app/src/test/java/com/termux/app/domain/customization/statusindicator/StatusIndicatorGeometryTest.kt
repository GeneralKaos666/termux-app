package com.termux.app.domain.customization.statusindicator

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusIndicatorGeometryTest {
    @Test
    fun `top center uses resting inset and signed offsets`() {
        val placement = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 50,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.TOP_CENTER,
            offsetXDp = 10,
            offsetYDp = 5,
            density = 2f,
        )
        assertEquals(StatusIndicatorPlacement(420, 84), placement)
    }

    @Test
    fun `bottom end anchors to safe bottom right`() {
        val placement = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.BOTTOM_END,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(StatusIndicatorPlacement(776, 1876), placement)
    }

    @Test
    fun `offsets clamp inside safe bounds`() {
        val start = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 20,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.TOP_START,
            offsetXDp = -100,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(20, start.leftPx)

        val end = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 40,
            safeRightInsetPx = 30,
            safeBottomInsetPx = 40,
            anchor = StatusIndicatorAnchor.BOTTOM_END,
            offsetXDp = 100,
            offsetYDp = 100,
            density = 2f,
        )
        assertEquals(1000 - 30 - 200, end.leftPx)
        assertEquals(2000 - 40 - 100, end.topPx)
    }

    @Test
    fun `center anchor centers without resting inset`() {
        val placement = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 1f,
        )
        assertEquals(StatusIndicatorPlacement(400, 950), placement)
    }

    @Test
    fun `top and bottom chrome obstructions keep the card clear`() {
        val top = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 60,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.TOP_CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 1f,
            topObstructionPx = 96,
        )
        assertEquals(168, top.topPx)

        val bottom = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 40,
            anchor = StatusIndicatorAnchor.BOTTOM_CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 1f,
            bottomObstructionPx = 200,
        )
        assertEquals(1648, bottom.topPx)
    }

    @Test
    fun `start and bottom edges include resting inset`() {
        val start = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.BOTTOM_START,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(StatusIndicatorPlacement(24, 1876), start)

        val bottom = placeStatusIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            statusIndicatorWidthPx = 200,
            statusIndicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = StatusIndicatorAnchor.BOTTOM_CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(StatusIndicatorPlacement(400, 1876), bottom)
    }
}
