package com.termux.shared.theme;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TermuxCornerGeometryTest {

    @Test
    public void chamferUsesTheComposeRatio() {
        assertEquals(8f * 0.655f, TermuxCornerGeometry.chamferCutPx(8f, 48f), 0.0001f);
    }

    @Test
    public void chamferIsCappedBelowHalfTheShorterSide() {
        assertEquals(23f, TermuxCornerGeometry.chamferCutPx(100f, 48f), 0.0001f);
    }

    @Test
    public void zeroRadiusHasNoChamfer() {
        assertEquals(0f, TermuxCornerGeometry.chamferCutPx(0f, 48f), 0.0001f);
    }
}
