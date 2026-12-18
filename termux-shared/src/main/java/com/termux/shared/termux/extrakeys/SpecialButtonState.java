package com.termux.shared.termux.extrakeys;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** The {@link Class} that maintains a state of a {@link SpecialButton} */
public class SpecialButtonState {

    /** If special button has been created for the {@link ExtraKeysView}. */
    boolean isCreated = false;
    /** If special button is active. */
    boolean isActive = false;
    /** If special button is locked due to long hold on it and should not be deactivated if its
     * state is read. */
    boolean isLocked = false;

    List<MaterialButton> buttons = new ArrayList<>();

    /** The stock background tint of each key, restored when the key is not active. */
    final Map<MaterialButton, ColorStateList> defaultBackgroundTints = new IdentityHashMap<>();

    /** The stock background of each key, restored when the key is not active. */
    final Map<MaterialButton, Drawable> defaultBackgrounds = new IdentityHashMap<>();

    ExtraKeysView mExtraKeysView;

    /**
     * Initialize a {@link SpecialButtonState} to maintain state of a {@link SpecialButton}.
     *
     * @param extraKeysView The {@link ExtraKeysView} instance in which the {@link SpecialButton}
     *                      is to be registered.
     */
    public SpecialButtonState(ExtraKeysView extraKeysView) {
        mExtraKeysView = extraKeysView;
    }

    /** Set {@link #isCreated}. */
    public void setIsCreated(boolean value) {
        isCreated = value;
    }

    /** Set {@link #isActive}. */
    public void setIsActive(boolean value) {
        isActive = value;
        for (MaterialButton button : buttons) {
            button.setTextColor(mExtraKeysView.specialButtonTextColor(value));
            // The text colour alone cannot carry the active state: the stock key background is
            // black, so paint the active background too and restore the resting one when cleared.
            if (value) {
                button.setBackground(mExtraKeysView.activeSpecialButtonBackground());
                button.setBackgroundTintList(null);
            } else {
                Drawable defaultBackground = defaultBackgrounds.get(button);
                if (defaultBackground != null) button.setBackground(defaultBackground);
                button.setBackgroundTintList(defaultBackgroundTints.get(button));
            }
            mExtraKeysView.applySpecialButtonTextSize(button, value);
            mExtraKeysView.applySpecialButtonTypeface(button, value);
            mExtraKeysView.refreshPopupAffordance(button);
        }
    }

    /** Set {@link #isLocked}. */
    public void setIsLocked(boolean value) {
        isLocked = value;
    }

}
