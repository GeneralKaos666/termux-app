package com.termux.app.domain.customization.indicator

import org.junit.Assert.assertEquals
import org.junit.Test

class IndicatorGeometryTest {
    @Test
    fun `top center uses resting inset and signed offsets`() {
        val placement = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 50,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.TOP_CENTER,
            offsetXDp = 10,
            offsetYDp = 5,
            density = 2f,
        )
        assertEquals(IndicatorPlacement(420, 84), placement)
    }

    @Test
    fun `bottom end anchors to safe bottom right`() {
        val placement = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.BOTTOM_END,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(IndicatorPlacement(776, 1876), placement)
    }

    @Test
    fun `offsets clamp inside safe bounds`() {
        val start = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 20,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.TOP_START,
            offsetXDp = -100,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(20, start.leftPx)

        val end = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 40,
            safeRightInsetPx = 30,
            safeBottomInsetPx = 40,
            anchor = IndicatorAnchor.BOTTOM_END,
            offsetXDp = 100,
            offsetYDp = 100,
            density = 2f,
        )
        assertEquals(1000 - 30 - 200, end.leftPx)
        assertEquals(2000 - 40 - 100, end.topPx)
    }

    @Test
    fun `center anchor centers without resting inset`() {
        val placement = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 1f,
        )
        assertEquals(IndicatorPlacement(400, 950), placement)
    }

    @Test
    fun `start and bottom edges include resting inset`() {
        val start = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.BOTTOM_START,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(IndicatorPlacement(24, 1876), start)

        val bottom = placeIndicator(
            containerWidthPx = 1000,
            containerHeightPx = 2000,
            indicatorWidthPx = 200,
            indicatorHeightPx = 100,
            safeLeftPx = 0,
            safeTopPx = 0,
            safeRightInsetPx = 0,
            safeBottomInsetPx = 0,
            anchor = IndicatorAnchor.BOTTOM_CENTER,
            offsetXDp = 0,
            offsetYDp = 0,
            density = 2f,
        )
        assertEquals(IndicatorPlacement(400, 1876), bottom)
    }
}
