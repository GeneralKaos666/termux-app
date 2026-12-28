package com.termux.shared.termux.extrakeys;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * The keycap style constants are published API and the style geometry is pure arithmetic.
 */
public class ExtraKeysKeycapStyleTest {

    @Test
    public void constantsKeepTheirPublishedValues() {
        assertEquals(0, ExtraKeysView.KEYCAP_STYLE_FLAT);
        assertEquals(1, ExtraKeysView.KEYCAP_STYLE_OUTLINED);
        assertEquals(2, ExtraKeysView.KEYCAP_STYLE_ELEVATED);
        assertEquals(3, ExtraKeysView.KEYCAP_STYLE_DIVIDED);
    }

    @Test
    public void dividedKeysGetAOneDpGutter() {
        assertEquals(3, ExtraKeysView.keycapGutterPx(ExtraKeysView.KEYCAP_STYLE_DIVIDED, 3f));
        assertEquals(1, ExtraKeysView.keycapGutterPx(ExtraKeysView.KEYCAP_STYLE_DIVIDED, 0.5f));
        assertEquals(0, ExtraKeysView.keycapGutterPx(ExtraKeysView.KEYCAP_STYLE_FLAT, 3f));
        assertEquals(0, ExtraKeysView.keycapGutterPx(ExtraKeysView.KEYCAP_STYLE_OUTLINED, 3f));
        assertEquals(0, ExtraKeysView.keycapGutterPx(ExtraKeysView.KEYCAP_STYLE_ELEVATED, 3f));
    }

    @Test
    public void onlyElevatedKeysRestLifted() {
        assertEquals(3f, ExtraKeysView.keycapElevationPx(ExtraKeysView.KEYCAP_STYLE_ELEVATED, 3f), 0.001f);
        assertEquals(1f, ExtraKeysView.keycapElevationPx(ExtraKeysView.KEYCAP_STYLE_ELEVATED, 0.2f), 0.001f);
        assertEquals(0f, ExtraKeysView.keycapElevationPx(ExtraKeysView.KEYCAP_STYLE_DIVIDED, 3f), 0.001f);
        assertEquals(0f, ExtraKeysView.keycapElevationPx(ExtraKeysView.KEYCAP_STYLE_OUTLINED, 3f), 0.001f);
        assertEquals(0f, ExtraKeysView.keycapElevationPx(ExtraKeysView.KEYCAP_STYLE_FLAT, 3f), 0.001f);
    }

    @Test
    public void onlyOutlinedKeysGetAStroke() {
        assertEquals(3, ExtraKeysView.keycapStrokeWidthPx(ExtraKeysView.KEYCAP_STYLE_OUTLINED, 3f));
        assertEquals(1, ExtraKeysView.keycapStrokeWidthPx(ExtraKeysView.KEYCAP_STYLE_OUTLINED, 0.5f));
        assertEquals(0, ExtraKeysView.keycapStrokeWidthPx(ExtraKeysView.KEYCAP_STYLE_ELEVATED, 3f));
        assertEquals(0, ExtraKeysView.keycapStrokeWidthPx(ExtraKeysView.KEYCAP_STYLE_DIVIDED, 3f));
        assertEquals(0, ExtraKeysView.keycapStrokeWidthPx(ExtraKeysView.KEYCAP_STYLE_FLAT, 3f));
    }

    @Test
    public void chamferStrokeIsInsetByHalfItsWidth() {
        assertEquals(1f, ExtraKeysView.chamferStrokeInsetPx(2), 0.001f);
        assertEquals(0.5f, ExtraKeysView.chamferStrokeInsetPx(1), 0.001f);
        assertEquals(0f, ExtraKeysView.chamferStrokeInsetPx(0), 0.001f);
    }

    @Test
    public void chamferCutClampsTheRadiusToHalfTheSideBeforeCutting() {
        assertEquals(12.28125f, ExtraKeysView.chamferCutPx(24f, 37.5f), 0.001f);
        assertEquals(6.55f, ExtraKeysView.chamferCutPx(24f, 20f), 0.001f);
        assertEquals(15.72f, ExtraKeysView.chamferCutPx(24f, 48f), 0.001f);
        assertEquals(0f, ExtraKeysView.chamferCutPx(0f, 48f), 0.001f);
        assertEquals(0f, ExtraKeysView.chamferCutPx(24f, 0f), 0.001f);
    }
}
