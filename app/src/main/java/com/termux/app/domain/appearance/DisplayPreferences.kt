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
    val fit: WallpaperFit = WallpaperFit.CROP,
    val tintColor: Int = 0xFF000000.toInt(),
    val tintAlpha: Int = 0,
)

/** Highest interface transparency the chrome accepts; 100 leaves only the content visible. */
const val MAX_INTERFACE_TRANSPARENCY_PERCENT = 100

/** Shared default for terminal margin adjustment, matching the preference stack default. */
const val DEFAULT_MARGIN_ENABLED = true

/** How the background picture maps into the shell area. */
enum class WallpaperFit {
    CROP,
    FIT,
    FILL,
}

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

    /** Picture mapping; defaults keep the historical centre crop. */
    fun getFit(): WallpaperFit = WallpaperFit.CROP
    fun setFit(value: WallpaperFit) = Unit

    /** Overlay tint drawn above the picture; transparent by default. */
    fun getTintColor(): Int = 0xFF000000.toInt()
    fun setTintColor(value: Int) = Unit
    fun getTintAlpha(): Int = 0
    fun setTintAlpha(value: Int) = Unit
}
