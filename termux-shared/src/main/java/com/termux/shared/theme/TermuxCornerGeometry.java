package com.termux.shared.theme;

/**
 * Corner geometry shared by the non-Compose surfaces that mirror the Appearance corner setting.
 *
 * The cut ratio matches the Compose {@code ChamferCornerShape}: a chamfer removes about the same
 * corner area as a rounded corner of the same radius.
 */
public final class TermuxCornerGeometry {

    public static final float CHAMFER_RATIO = 0.655f;

    private TermuxCornerGeometry() {
    }

    /** The chamfer in pixels for {@code radiusPx} on a surface whose shorter side is {@code minSidePx}. */
    public static float chamferCutPx(float radiusPx, float minSidePx) {
        float limit = Math.max(0f, minSidePx / 2f - 1f);
        return Math.min(Math.max(0f, radiusPx) * CHAMFER_RATIO, limit);
    }
}
