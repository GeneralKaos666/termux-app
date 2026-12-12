package com.termux.app.data.appearance

import com.termux.app.domain.appearance.ColorPropertiesDocument
import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.color
import com.termux.app.domain.appearance.readBounded
import java.io.File
import java.util.Locale

/**
 * Reads the user's extra colour schemes from `*.properties` files in a directory, so the appearance
 * screen can offer them next to the bundled presets. Each file is named by its filename (without
 * the extension) and parsed with the same key rules as `colors.properties`.
 */
object ColorSchemeDirectory {

    /** The directory under `~/.termux` that holds one scheme per file. */
    const val DIRECTORY_NAME = "colors"

    /** A scheme is a palette, not data: refuse anything large enough to exhaust the heap. */
    private const val MAX_SCHEME_BYTES = 256L * 1024

    /**
     * Loads every readable `*.properties` file in [directory], sorted by filename (case-insensitive).
     * A missing directory yields an empty list, and unreadable or oversized files are skipped.
     */
    fun load(directory: File): List<ColorSchemePreset> {
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".properties", ignoreCase = true) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .mapNotNull(::readScheme)
    }

    private fun readScheme(file: File): ColorSchemePreset? {
        val text = runCatching {
            file.inputStream().use { readBounded(it, MAX_SCHEME_BYTES) }
        }.getOrNull() ?: return null

        val document = ColorPropertiesDocument(text)
        val defaults = ColorSchemes.TERMUX_DEFAULT.colors
        val background = document.color("background") ?: defaults.background
        return ColorSchemePreset(
            name = file.nameWithoutExtension,
            colors = TerminalColorSet(
                foreground = document.color("foreground") ?: defaults.foreground,
                background = background,
                cursor = document.color("cursor") ?: cursorColorForBackground(background),
                ansi = List(INDEXED_COLOR_COUNT) { index ->
                    document.color("color$index") ?: defaults.ansi[index]
                },
            ),
        )
    }
}
