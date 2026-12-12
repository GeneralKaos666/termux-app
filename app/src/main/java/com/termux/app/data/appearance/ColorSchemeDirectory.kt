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
 * Reads the user's extra colour schemes from `*.properties` files in a directory and its
 * subdirectories, so the appearance screen can offer them next to the bundled presets. A file is
 * named by its path inside [load]'s directory without the extension (`gruvbox/dark`) and parsed
 * with the same key rules as `colors.properties`.
 */
object ColorSchemeDirectory {

    /** The directory under `~/.termux` that holds one scheme per file. */
    const val DIRECTORY_NAME = "colors"

    /** A scheme is a palette, not data: refuse anything large enough to exhaust the heap. */
    private const val MAX_SCHEME_BYTES = 256L * 1024

    /** Bounds a hostile or accidental symlink cycle while still allowing grouped scheme trees. */
    private const val MAX_DEPTH = 8

    /**
     * Loads every readable `*.properties` file under [directory], sorted by relative path
     * (case-insensitive). A missing directory yields an empty list, and unreadable or oversized
     * files are skipped.
     */
    fun load(directory: File): List<ColorSchemePreset> {
        if (!directory.isDirectory) return emptyList()
        return directory.walkTopDown()
            .maxDepth(MAX_DEPTH)
            .filter { it.isFile && it.name.endsWith(".properties", ignoreCase = true) }
            .sortedBy { it.relativeTo(directory).invariantSeparatorsPath.lowercase(Locale.ROOT) }
            .mapNotNull { file -> readScheme(file, schemeName(directory, file)) }
            .toList()
    }

    private fun schemeName(directory: File, file: File): String =
        file.relativeTo(directory).invariantSeparatorsPath.substringBeforeLast('.')

    private fun readScheme(file: File, name: String): ColorSchemePreset? {
        val text = runCatching {
            file.inputStream().use { readBounded(it, MAX_SCHEME_BYTES) }
        }.getOrNull() ?: return null

        val document = ColorPropertiesDocument(text)
        val defaults = ColorSchemes.TERMUX_DEFAULT.colors
        val background = document.color("background") ?: defaults.background
        return ColorSchemePreset(
            name = name,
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
