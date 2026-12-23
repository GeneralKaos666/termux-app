package com.termux.app.data.appearance

import com.termux.app.domain.appearance.ColorPropertiesDocument
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.CursorBlink
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.FontError
import com.termux.app.domain.appearance.FontValidator
import com.termux.app.domain.appearance.DEFAULT_FONT_WEIGHT
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.sanitizeFontWeight
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.color
import com.termux.app.domain.appearance.colorToHex
import java.io.File
import java.io.IOException

/**
 * Outcome of [AppearanceStore.write]. [fontInstalled] says whether any custom font is in place when
 * the write returns; [fontError] says why a candidate was rejected, if it was.
 */
data class AppearanceWriteResult(val fontInstalled: Boolean, val fontError: FontError?)

/**
 * Reads and writes the appearance the engine consumes: `colors.properties` for colors, `font.ttf`
 * for the font family, plus the font-size and cursor preferences.
 *
 * The colors file is edited line by line, so keys this screen does not manage (anything other than
 * `foreground`/`background`/`cursor` and `color0`..`color255`) survive a write untouched.
 */
open class AppearanceStore(
    private val colorsFile: File,
    private val fontFile: File,
    private val preferences: AppearancePreferences,
    /**
     * How a validated candidate font is copied onto its install target. Injectable so a test can
     * force the copy to fail and check that the previously installed font survives.
     */
    private val copyForInstall: (source: File, target: File) -> Unit = { source, target ->
        source.copyTo(target, overwrite = true)
    },
) {

    /**
     * Reads the staged appearance: the managed colours from `colors.properties` (falling back to
     * the Termux default scheme per key), the installed font, the font size, and any app-local
     * cursor override (`null` when `termux.properties` governs the cursor instead).
     */
    open fun read(): TerminalAppearance {
        val document = ColorPropertiesDocument(existingColorsText())
        val defaults = ColorSchemes.TERMUX_DEFAULT.colors

        val background = document.color("background") ?: defaults.background
        val cursor = document.color("cursor")
        val colors = TerminalColorSet(
            foreground = document.color("foreground") ?: defaults.foreground,
            background = background,
            cursor = cursor ?: cursorColorFor(background),
            ansi = List(INDEXED_COLOR_COUNT) { index -> document.color("color$index") ?: defaults.ansi[index] },
        )

        return TerminalAppearance(
            colors = colors,
            fontPath = installedFontPath(),
            fontSize = preferences.getFontSize(),
            cursorStyle = preferences.getCursorStyleOverride()?.let(CursorStyle::fromValue),
            cursorBlinkRate = preferences.getCursorBlinkRateOverride()?.let(CursorBlink::sanitize),
            ligatures = preferences.getLigatures(),
            fontWeight = sanitizeFontWeight(preferences.getFontWeight()),
            cursorIsDerived = cursor == null,
        )
    }

    /**
     * The cursor shape the terminal falls back to when the appearance sets no override: the
     * `termux.properties` value, or the engine default when it sets none either. Used to resolve
     * the screen's "Default" state for the live preview.
     */
    fun defaultCursorStyle(): CursorStyle = CursorStyle.fromValue(preferences.getDefaultCursorStyle())

    /**
     * Validates any font candidate and writes temporary color/font files and preferences without
     * touching the live files or preferences. Call [StagedAppearanceWrite.commit] to swap them in
     * or [StagedAppearanceWrite.rollback] to discard the staged files.
     */
    internal open fun stage(appearance: TerminalAppearance, fontSource: File? = null): StagedAppearanceWrite? {
        if (fontSource != null && FontValidator.validate(fontSource) != null) return null
        val previousColors = if (colorsFile.isFile) colorsFile.readBytes() else null
        val previousFont = if (fontFile.isFile) fontFile.readBytes() else null
        val previousPreferences = AppearancePreferenceSnapshot(
            fontSize = preferences.getFontSize(),
            cursorStyle = preferences.getCursorStyleOverride(),
            cursorBlinkRate = preferences.getCursorBlinkRateOverride(),
            ligatures = preferences.getLigatures(),
            fontWeight = preferences.getFontWeight(),
        )
        val renderedColors = renderColorsDocument(appearance)
        val temporaryColors = File(colorsFile.parentFile, "${colorsFile.name}.tmp")
        try {
            colorsFile.parentFile?.mkdirs()
            temporaryColors.writeText(renderedColors)
        } catch (t: Throwable) {
            temporaryColors.delete()
            throw t
        }
        var temporaryFont: File? = null
        if (fontSource != null) {
            val directory = fontFile.parentFile
            if (directory == null) {
                temporaryColors.delete()
                return null
            }
            try {
                directory.mkdirs()
                val fontTemp = File(directory, fontFile.name + INSTALL_TEMP_SUFFIX)
                temporaryFont = fontTemp
                fontTemp.delete()
                copyForInstall(fontSource, fontTemp)
                if (!fontTemp.isFile) {
                    temporaryColors.delete()
                    fontTemp.delete()
                    return null
                }
            } catch (e: Exception) {
                temporaryColors.delete()
                temporaryFont?.delete()
                return null
            }
        }

        val stagedFont = temporaryFont
        return StagedAppearanceWrite(
            colorsFile = colorsFile,
            temporaryColors = temporaryColors,
            fontFile = fontFile,
            temporaryFont = stagedFont,
            previousColors = previousColors,
            previousFont = previousFont,
            applyPreferences = {
                preferences.setFontSize(appearance.fontSize)
                // A null cursor value clears the override, handing the cursor back to termux.properties.
                preferences.setCursorStyle(appearance.cursorStyle?.value)
                preferences.setCursorBlinkRate(appearance.cursorBlinkRate?.let(CursorBlink::sanitize))
                preferences.setLigatures(appearance.ligatures)
                preferences.setFontWeight(sanitizeFontWeight(appearance.fontWeight))
            },
            restorePreferences = {
                previousPreferences.restoreTo(preferences)
            },
        )
    }

    /**
     * Writes [appearance]. When [fontSource] is given it replaces the installed font if it is a
     * valid font file; otherwise the installed font is left alone, so a rejected candidate never
     * removes the font already in use.
     */
    open fun write(appearance: TerminalAppearance, fontSource: File? = null): AppearanceWriteResult {
        if (fontSource != null) {
            val error = FontValidator.validate(fontSource)
            if (error != null) return AppearanceWriteResult(installedFontPath() != null, error)
        }
        val staged = stage(appearance, fontSource)
            ?: return AppearanceWriteResult(
                fontInstalled = installedFontPath() != null,
                fontError = if (fontSource != null) FontError.COPY_FAILED else null,
            )
        return staged.commit()
    }

    /** Removes the installed custom font, returning to the monospace fallback. */
    open fun removeFont(): Boolean = !fontFile.exists() || fontFile.delete()

    /**
     * The cursor color to use when `colors.properties` does not set one. Mirrors the engine's
     * contrast rule, reimplemented here because the engine helper needs `android.graphics.Color`,
     * which plain JVM tests cannot execute.
     */
    internal fun cursorColorFor(background: Int): Int = cursorColorForBackground(background)

    private fun renderColorsDocument(appearance: TerminalAppearance): String {
        val document = ColorPropertiesDocument(existingColorsText())
        val colors = appearance.colors
        document.set("foreground", colorToHex(colors.foreground))
        document.set("background", colorToHex(colors.background))
        // Write the cursor only when it is an explicit choice. The engine otherwise derives a
        // contrast-safe cursor from the background, so persisting the derived value would make a
        // later background change keep a stale (possibly invisible) cursor.
        if (appearance.cursorIsDerived) {
            document.remove("cursor")
        } else {
            document.set("cursor", colorToHex(colors.cursor))
        }
        for (index in 0 until INDEXED_COLOR_COUNT) {
            document.set("color$index", colorToHex(colors.ansi[index]))
        }
        return document.render()
    }

    private fun existingColorsText(): String = if (colorsFile.isFile) colorsFile.readText() else ""

    private fun installedFontPath(): String? =
        if (fontFile.isFile && fontFile.length() > 0) fontFile.path else null

    private data class AppearancePreferenceSnapshot(
        val fontSize: Int,
        val cursorStyle: Int?,
        val cursorBlinkRate: Int?,
        val ligatures: Boolean,
        val fontWeight: Int,
    ) {
        fun restoreTo(preferences: AppearancePreferences) {
            runCatching { preferences.setFontSize(fontSize) }
            runCatching { preferences.setCursorStyle(cursorStyle) }
            runCatching { preferences.setCursorBlinkRate(cursorBlinkRate) }
            runCatching { preferences.setLigatures(ligatures) }
            runCatching { preferences.setFontWeight(fontWeight) }
        }
    }

    private companion object {
        const val INSTALL_TEMP_SUFFIX = ".tmp"
    }
}

/**
 * A staged replacement of the live color/font files and preferences. [commit] swaps the staged
 * files into place; [rollback] restores the files and preferences captured when staged.
 */
internal class StagedAppearanceWrite(
    private val colorsFile: File,
    private val temporaryColors: File,
    private val fontFile: File,
    private val temporaryFont: File?,
    private val previousColors: ByteArray?,
    private val previousFont: ByteArray?,
    private val applyPreferences: () -> Unit,
    private val restorePreferences: () -> Unit,
) {
    private enum class State { STAGED, COMMITTED, ROLLED_BACK }

    private var state = State.STAGED

    @Synchronized
    fun commit(): AppearanceWriteResult {
        check(state == State.STAGED) { "staged appearance was already committed or rolled back" }
        try {
            colorsFile.parentFile?.mkdirs()
            if (!temporaryColors.renameTo(colorsFile)) {
                throw IOException("Cannot replace ${colorsFile.path}")
            }
            if (temporaryFont != null) {
                fontFile.parentFile?.mkdirs()
                if (!temporaryFont.renameTo(fontFile)) {
                    throw IOException("Cannot replace ${fontFile.path}")
                }
            }
            applyPreferences()
            state = State.COMMITTED
            return AppearanceWriteResult(
                fontInstalled = fontFile.isFile && fontFile.length() > 0,
                fontError = null,
            )
        } catch (t: Throwable) {
            restoreFiles()
            runCatching { restorePreferences() }
            temporaryColors.delete()
            temporaryFont?.delete()
            state = State.ROLLED_BACK
            throw t
        }
    }

    @Synchronized
    fun rollback() {
        when (state) {
            State.STAGED -> {
                temporaryColors.delete()
                temporaryFont?.delete()
                state = State.ROLLED_BACK
            }
            State.COMMITTED -> {
                restoreFiles()
                runCatching { restorePreferences() }
                state = State.ROLLED_BACK
            }
            State.ROLLED_BACK -> Unit
        }
    }

    private fun restoreFiles() {
        try {
            if (previousColors == null) {
                colorsFile.delete()
            } else {
                colorsFile.parentFile?.mkdirs()
                colorsFile.writeBytes(previousColors)
            }
        } catch (_: Throwable) {
        }
        try {
            if (previousFont == null) {
                fontFile.delete()
            } else {
                fontFile.parentFile?.mkdirs()
                fontFile.writeBytes(previousFont)
            }
        } catch (_: Throwable) {
        }
    }
}

/**
 * The cursor colour the engine derives from [background] when `colors.properties` sets none:
 * white on dark backgrounds and black on light ones. Shared with the custom-scheme loader so a
 * file without a `cursor` key previews the same colour the terminal would draw.
 */
internal fun cursorColorForBackground(background: Int): Int {
    val red = background ushr 16 and 0xff
    val green = background ushr 8 and 0xff
    val blue = background and 0xff
    val brightness = Math.floor(
        Math.sqrt(red * red * 0.241 + green * green * 0.691 + blue * blue * 0.068),
    ).toInt()
    return if (brightness < BACKGROUND_BRIGHTNESS_THRESHOLD) CURSOR_ON_DARK else CURSOR_ON_LIGHT
}

private const val BACKGROUND_BRIGHTNESS_THRESHOLD = 130
private const val CURSOR_ON_DARK = 0xffffffff.toInt()
private const val CURSOR_ON_LIGHT = 0xff000000.toInt()
