package com.termux.shared.theme;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.WindowCompat;

/**
 * Applies {@link TermuxThemeColors} to an XML activity, its toolbar and its dialogs.
 *
 * These activities do not run Compose, so they read the palette the app published and re-tint the
 * views they already own. The helper never changes a theme resource; a missing palette simply means
 * the caller does not call it.
 */
public final class TermuxActivityTheming {

    private TermuxActivityTheming() {
    }

    public static void apply(@NonNull Activity activity, Toolbar toolbar,
                             @NonNull TermuxThemeColors colors) {
        Window window = activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(colors.background));
        window.setStatusBarColor(colors.background);
        // The navigation bar follows the same background; setting only the icon appearance would
        // leave dark icons over the theme's black bar.
        window.setNavigationBarColor(colors.background);
        // The app themes hardcode light icons; a light chrome background needs dark icons.
        boolean lightBackground = ColorUtils.calculateLuminance(colors.background) > 0.5;
        WindowCompat.getInsetsController(window, window.getDecorView())
            .setAppearanceLightStatusBars(lightBackground);
        WindowCompat.getInsetsController(window, window.getDecorView())
            .setAppearanceLightNavigationBars(lightBackground);
        if (toolbar != null) {
            toolbar.setBackgroundColor(colors.background);
            toolbar.setTitleTextColor(colors.onBackground);
            if (toolbar.getNavigationIcon() != null) {
                DrawableCompat.setTint(toolbar.getNavigationIcon(), colors.onBackground);
            }
            if (toolbar.getOverflowIcon() != null) {
                DrawableCompat.setTint(toolbar.getOverflowIcon(), colors.onBackground);
            }
        }
    }

    /** Tints the text and controls inside an XML layout to match the palette. */
    public static void tintTextViews(@NonNull View view, @NonNull TermuxThemeColors colors) {
        if (view instanceof ImageView) {
            ((ImageView) view).setImageTintList(
                android.content.res.ColorStateList.valueOf(colors.primary));
        } else if (view instanceof RadioButton) {
            ((RadioButton) view).setButtonTintList(
                android.content.res.ColorStateList.valueOf(colors.primary));
        } else if (view instanceof CheckedTextView) {
            ((CheckedTextView) view).setTextColor(colors.onBackground);
            ((CheckedTextView) view).setCheckMarkTintList(
                android.content.res.ColorStateList.valueOf(colors.primary));
        } else if (view instanceof EditText) {
            ((EditText) view).setTextColor(colors.onBackground);
            ((EditText) view).setHintTextColor(colors.onSurfaceVariant);
            ((EditText) view).setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(colors.primary));
        } else if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setTextColor(colors.onBackground);
            text.setLinkTextColor(colors.primary);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintTextViews(group.getChildAt(i), colors);
            }
        }
    }

    /** The shared-module equivalent of the app's flat dialog theming. */
    public static void applyDialog(@NonNull Dialog dialog, @NonNull TermuxThemeColors colors) {
        Window window = dialog.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        float density = dialog.getContext().getResources().getDisplayMetrics().density;
        // The decor carries the shaped surface; the window behind it must not paint a square
        // rectangle into the cut or rounded corners.
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        decor.setBackground(TermuxCornerDrawable.create(
                colors.surface,
                colors.cornerCut,
                colors.cornerRadiusDp,
                colors.cornerOutlineColor,
                density
        ));
        tintTextViews(decor, colors);
    }
}
