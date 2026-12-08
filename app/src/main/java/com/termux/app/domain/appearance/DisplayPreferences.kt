package com.termux.app.domain.appearance

/**
 * Display values owned by the Compose appearance screen. The keys behind them are unchanged from
 * the retired XML Display screen.
 */
data class DisplaySettings(
    val mode: String,
    val imagePresent: Boolean,
    val dim: Int,
    val blur: Int,
    val opacity: Int,
    val marginEnabled: Boolean,
    val linkActionSheet: Boolean,
    val interfaceTransparency: Int,
    val imagePath: String? = null,
)

/** The persisted terminal background modes; values are shared with the plugin-preferences stack. */
object TerminalBackgroundMode {
    const val SOLID = "solid"
    const val WALLPAPER = "wallpaper"
    const val IMAGE = "image"
}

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
    fun isLinkActionSheetEnabled(): Boolean
    fun setLinkActionSheetEnabled(value: Boolean)
    fun getInterfaceTransparency(): Int
    fun setInterfaceTransparency(value: Int)
    fun imageExists(path: String): Boolean
}
