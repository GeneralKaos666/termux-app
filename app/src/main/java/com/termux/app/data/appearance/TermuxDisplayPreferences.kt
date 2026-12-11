package com.termux.app.data.appearance

import com.termux.app.data.ui.UiPreferences
import com.termux.app.data.ui.UiPreferenceKeys
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File

/** [DisplayPreferences] backed by the app preferences; the keys match the retired XML screen. */
class TermuxDisplayPreferences(
    private val preferences: TermuxAppSharedPreferences,
    private val uiPreferences: UiPreferences,
) : DisplayPreferences {
    override fun getMode(): String? = preferences.getTerminalBackground()
    override fun setMode(value: String) = preferences.setTerminalBackground(value)
    override fun getImagePath(): String? = preferences.getTerminalBackgroundImagePath()
    override fun setImagePath(value: String?) = preferences.setTerminalBackgroundImagePath(value)
    override fun getDim(): Int = preferences.getTerminalBackgroundDim()
    override fun setDim(value: Int) = preferences.setTerminalBackgroundDim(value)
    override fun getBlur(): Int = preferences.getTerminalBackgroundBlur()
    override fun setBlur(value: Int) = preferences.setTerminalBackgroundBlur(value)
    override fun getOpacity(): Int = preferences.getTerminalBackgroundOpacity()
    override fun setOpacity(value: Int) = preferences.setTerminalBackgroundOpacity(value)
    override fun isMarginEnabled(): Boolean = preferences.isTerminalMarginAdjustmentEnabled()
    override fun setMarginEnabled(value: Boolean) = preferences.setTerminalMarginAdjustment(value)
    override fun isLinkActionSheetEnabled(): Boolean =
        uiPreferences.getBoolean(UiPreferenceKeys.LINK_ACTION_SHEET, true)
    override fun setLinkActionSheetEnabled(value: Boolean) =
        uiPreferences.setBoolean(UiPreferenceKeys.LINK_ACTION_SHEET, value)
    override fun getInterfaceTransparency(): Int = preferences.getInterfaceTransparency()
    override fun setInterfaceTransparency(value: Int) = preferences.setInterfaceTransparency(value)
    override fun imageExists(path: String): Boolean = File(path).isFile

    override fun getFit(): WallpaperFit {
        val raw = uiPreferences.getString(UiPreferenceKeys.BACKGROUND_FIT, null) ?: return WallpaperFit.CROP
        return WallpaperFit.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WallpaperFit.CROP
    }

    override fun setFit(value: WallpaperFit) =
        uiPreferences.setString(UiPreferenceKeys.BACKGROUND_FIT, value.name)

    override fun getTintColor(): Int =
        uiPreferences.getInt(UiPreferenceKeys.BACKGROUND_TINT, 0xFF000000.toInt())

    override fun setTintColor(value: Int) = uiPreferences.setInt(UiPreferenceKeys.BACKGROUND_TINT, value)

    override fun getTintAlpha(): Int = uiPreferences.getInt(UiPreferenceKeys.BACKGROUND_TINT_ALPHA, 0)

    override fun setTintAlpha(value: Int) = uiPreferences.setInt(UiPreferenceKeys.BACKGROUND_TINT_ALPHA, value)
}
