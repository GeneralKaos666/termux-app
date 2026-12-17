package com.termux.shared.termux.extrakeys;

import androidx.annotation.Nullable;

import java.util.Objects;

/**
 * Additive immutable style DTO for {@link ExtraKeysView}. Each role is nullable: a null role keeps
 * the view's existing default/legacy appearance for keys of that role.
 */
public final class ExtraKeysStyle {

    /** Concrete style values for one key role. All colors are ARGB. */
    public static final class KeyStyle {
        public final int fillColor;
        public final int contentColor;
        public final int outlineColor;
        public final float outlineWidthDp;
        public final boolean cutCorners;
        public final float cornerRadiusDp;
        public final float textSizeSp;

        public KeyStyle(
            int fillColor,
            int contentColor,
            int outlineColor,
            float outlineWidthDp,
            boolean cutCorners,
            float cornerRadiusDp,
            float textSizeSp
        ) {
            this.fillColor = fillColor;
            this.contentColor = contentColor;
            this.outlineColor = outlineColor;
            this.outlineWidthDp = outlineWidthDp;
            this.cutCorners = cutCorners;
            this.cornerRadiusDp = cornerRadiusDp;
            this.textSizeSp = textSizeSp;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof KeyStyle)) return false;
            KeyStyle that = (KeyStyle) other;
            return fillColor == that.fillColor
                && contentColor == that.contentColor
                && outlineColor == that.outlineColor
                && Float.compare(that.outlineWidthDp, outlineWidthDp) == 0
                && cutCorners == that.cutCorners
                && Float.compare(that.cornerRadiusDp, cornerRadiusDp) == 0
                && Float.compare(that.textSizeSp, textSizeSp) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                fillColor, contentColor, outlineColor, outlineWidthDp, cutCorners,
                cornerRadiusDp, textSizeSp);
        }
    }

    @Nullable
    public final KeyStyle normalKey;
    @Nullable
    public final KeyStyle modifierKey;
    @Nullable
    public final KeyStyle modifierActiveKey;
    @Nullable
    public final KeyStyle pressedKey;
    @Nullable
    public final KeyStyle popupKey;

    public ExtraKeysStyle(
        @Nullable KeyStyle normalKey,
        @Nullable KeyStyle modifierKey,
        @Nullable KeyStyle modifierActiveKey,
        @Nullable KeyStyle pressedKey,
        @Nullable KeyStyle popupKey
    ) {
        this.normalKey = normalKey;
        this.modifierKey = modifierKey;
        this.modifierActiveKey = modifierActiveKey;
        this.pressedKey = pressedKey;
        this.popupKey = popupKey;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ExtraKeysStyle)) return false;
        ExtraKeysStyle that = (ExtraKeysStyle) other;
        return Objects.equals(normalKey, that.normalKey)
            && Objects.equals(modifierKey, that.modifierKey)
            && Objects.equals(modifierActiveKey, that.modifierActiveKey)
            && Objects.equals(pressedKey, that.pressedKey)
            && Objects.equals(popupKey, that.popupKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(normalKey, modifierKey, modifierActiveKey, pressedKey, popupKey);
    }
}
