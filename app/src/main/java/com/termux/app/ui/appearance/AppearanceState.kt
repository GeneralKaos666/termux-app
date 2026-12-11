package com.termux.app.ui.appearance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplayPreferences
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalBackgroundMode
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.WallpaperFit

/**
 * Compose-observable staged appearance edits. [loaded] is what was last read from (or written to)
 * the store, [draft] is what the screen shows; [isDirty] is the difference the user must apply or
 * discard.
 */
class AppearanceState(
    private val defaultAppearance: TerminalAppearance,
    private val displayPreferences: DisplayPreferences? = null,
) {

    /** Background and margin values; loaded from the display keys and applied immediately. */
    var display: DisplaySettings by mutableStateOf(readDisplay())
        private set

    var loaded: TerminalAppearance by mutableStateOf(defaultAppearance)
        private set

    var draft: TerminalAppearance by mutableStateOf(defaultAppearance)
        private set

    val isDirty: Boolean
        get() = draft != loaded

    /**
     * True while a disk operation (copying or validating a picked font, or writing the appearance)
     * is in flight; the screen disables the controls that would start a second one.
     */
    var busy: Boolean by mutableStateOf(false)
        private set

    /** Publishes the in-flight state of the disk work the activity runs off the main thread. */
    fun markBusy(value: Boolean) {
        busy = value
    }

    private fun readDisplay(): DisplaySettings {
        val preferences = displayPreferences
        val path = preferences?.getImagePath()
        return DisplaySettings(
            mode = preferences?.getMode() ?: TerminalBackgroundMode.SOLID,
            // File existence is verified off the main thread; the terminal read site also treats a
            // missing file as solid, so a stale path cannot blank the background.
            imagePresent = path != null,
            dim = preferences?.getDim() ?: 60,
            blur = preferences?.getBlur() ?: 0,
            opacity = preferences?.getOpacity() ?: 100,
            marginEnabled = preferences?.isMarginEnabled() ?: false,
            linkActionSheet = preferences?.isLinkActionSheetEnabled() ?: true,
            interfaceTransparency = preferences?.getInterfaceTransparency() ?: 30,
            imagePath = path,
            fit = preferences?.getFit() ?: WallpaperFit.CROP,
            tintColor = preferences?.getTintColor() ?: 0xFF000000.toInt(),
            tintAlpha = preferences?.getTintAlpha() ?: 0,
        )
    }

    /** Writes and shows new display values; these apply immediately, unlike the staged appearance. */
    fun updateDisplay(settings: DisplaySettings) {
        displayPreferences?.let { preferences ->
            preferences.setMode(settings.mode)
            preferences.setDim(settings.dim)
            preferences.setBlur(settings.blur)
            preferences.setOpacity(settings.opacity)
            preferences.setMarginEnabled(settings.marginEnabled)
            preferences.setLinkActionSheetEnabled(settings.linkActionSheet)
            preferences.setInterfaceTransparency(settings.interfaceTransparency)
            preferences.setFit(settings.fit)
            preferences.setTintColor(settings.tintColor)
            preferences.setTintAlpha(settings.tintAlpha)
        }
        display = settings
    }

    /** Records the result of the off-main-thread file check for the stored picture. */
    fun setImagePresent(present: Boolean) {
        if (display.imagePresent != present) display = display.copy(imagePresent = present)
    }

    /** Takes the appearance just read from the store as both the draft and the applied value. */
    fun load(appearance: TerminalAppearance) {
        loaded = appearance
        draft = appearance
    }

    /**
     * Publishes an appearance written off the main thread. When the user edited the draft while the
     * write was in flight, the edits are kept: only the applied value is refreshed, so the screen
     * stays dirty and a second apply writes them.
     */
    fun publishApplied(appearance: TerminalAppearance, keepDraft: Boolean) {
        loaded = appearance
        if (!keepDraft) draft = appearance
    }

    /** Commits the draft, making it the applied appearance. */
    fun apply() {
        loaded = draft
    }

    /** Throws the draft away, restoring the applied appearance. */
    fun discard() {
        draft = loaded
    }

    /**
     * Stages the Termux default scheme: colors, cursor shape and blink. The chosen font family and
     * size are separate settings and are left alone. Cursor shape and blink are staged as "follow
     * `termux.properties`", so applying Reset hands control of the cursor back to the properties
     * file instead of pinning it to a value the user never chose.
     */
    fun resetToDefault() {
        draft = draft.copy(
            colors = ColorSchemes.TERMUX_DEFAULT.colors,
            cursorStyle = null,
            cursorBlinkRate = null,
        )
    }

    fun setForeground(color: Int) {
        draft = draft.copy(colors = draft.colors.copy(foreground = color))
    }

    fun setBackground(color: Int) {
        draft = draft.copy(colors = draft.colors.copy(background = color))
    }

    fun setCursorColor(color: Int) {
        draft = draft.copy(colors = draft.colors.copy(cursor = color))
    }

    fun setAnsiColor(index: Int, color: Int) {
        require(index in 0 until INDEXED_COLOR_COUNT) { "indexed color index out of range: $index" }
        val ansi = draft.colors.ansi.toMutableList()
        ansi[index] = color
        draft = draft.copy(colors = draft.colors.copy(ansi = ansi))
    }

    fun setColors(colors: TerminalColorSet) {
        draft = draft.copy(colors = colors)
    }

    fun setFontPath(path: String?) {
        draft = draft.copy(fontPath = path)
    }

    fun setFontSize(size: Int) {
        draft = draft.copy(fontSize = size)
    }

    /** Stages a cursor shape, or `null` to clear the override and follow `termux.properties`. */
    fun setCursorStyle(style: CursorStyle?) {
        draft = draft.copy(cursorStyle = style)
    }

    /** Stages a blink rate, or `null` to clear the override and follow `termux.properties`. */
    fun setCursorBlinkRate(rate: Int?) {
        draft = draft.copy(cursorBlinkRate = rate?.let(CursorBlink::sanitize))
    }

    fun setLigatures(enabled: Boolean) {
        draft = draft.copy(ligatures = enabled)
    }

    fun setFontWeight(weight: Int) {
        draft = draft.copy(fontWeight = com.termux.app.domain.appearance.sanitizeFontWeight(weight))
    }
}
