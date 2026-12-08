package com.termux.app.ui.appearance

import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import java.io.File

/** Display values owned by the Compose screen; keys are unchanged from the XML Display screen. */
data class DisplaySettings(
    val mode: String,
    val imagePresent: Boolean,
    val dim: Int,
    val blur: Int,
    val opacity: Int,
    val marginEnabled: Boolean,
)

/** Seam over the display preference keys so the state is testable without the shared-prefs stack. */
interface DisplayPreferences {
    fun getMode(): String?
    fun setMode(value: String)
    fun getImagePath(): String?
    fun setImagePath(value: String?)
    fun getDim(): Int
    fun setDim(value: Int)
    fun getBlur(): Int
    fun setBlur(value: Int)
    fun getOpacity(): Int
    fun setOpacity(value: Int)
    fun isMarginEnabled(): Boolean
    fun setMarginEnabled(value: Boolean)
    fun imageExists(path: String): Boolean
}

/** [DisplayPreferences] backed by the app preferences; the keys match the retired XML screen. */
class TermuxDisplayPreferences(
    private val preferences: TermuxAppSharedPreferences,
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
    override fun imageExists(path: String): Boolean = File(path).isFile
}
