package com.termux.app.terminal

import androidx.appcompat.app.AppCompatActivity
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.nightModeName
import com.termux.shared.activity.media.AppCompatActivityUtils
import com.termux.shared.termux.theme.TermuxThemeUtils
import com.termux.shared.theme.NightMode

/**
 * Pushes the stored chrome mode into the AppCompat delegate.
 *
 * Compose recolours itself from the store, but the XML/AppCompat surfaces (activity theme, dialog
 * theme, extra-key colours, selection toolbar) only change when the delegate's night mode changes.
 * Called when the activity resumes after a mode change, so the screen is recoloured without the
 * Appearance screen having to recreate itself.
 */
fun applyChromeNightMode(activity: AppCompatActivity, mode: AppearanceMode) {
    TermuxThemeUtils.setAppNightMode(mode.nightModeName())
    AppCompatActivityUtils.setNightMode(activity, NightMode.getAppNightMode().getName(), true)
}
