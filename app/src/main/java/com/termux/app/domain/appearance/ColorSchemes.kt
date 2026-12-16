package com.termux.app.domain.appearance

/** A named preset of the 259 colors the appearance screen manages. */
data class ColorSchemePreset(val name: String, val colors: TerminalColorSet)

/**
 * Color schemes offered by the appearance screen. The values are the palettes each project
 * publishes for terminal emulators, so a chosen preset looks like its upstream theme.
 */
object ColorSchemes {

    /** The terminal engine's own default scheme; "Reset to default" stages exactly this. */
    val TERMUX_DEFAULT = preset(
        name = "Termux Default",
        foreground = "#ffffff",
        background = "#000000",
        cursor = "#ffffff",
        ansi = listOf(
            "#000000", "#cd0000", "#00cd00", "#cdcd00", "#6495ed", "#cd00cd", "#00cdcd", "#e5e5e5",
            "#7f7f7f", "#ff0000", "#00ff00", "#ffff00", "#5c5cff", "#ff00ff", "#00ffff", "#ffffff",
        ),
    )

    val NORD = preset(
        name = "Nord",
        foreground = "#d8dee9",
        background = "#2e3440",
        cursor = "#d8dee9",
        ansi = listOf(
            "#3b4252", "#bf616a", "#a3be8c", "#ebcb8b", "#81a1c1", "#b48ead", "#88c0d0", "#e5e9f0",
            "#4c566a", "#bf616a", "#a3be8c", "#ebcb8b", "#81a1c1", "#b48ead", "#8fbcbb", "#eceff4",
        ),
    )

    val DRACULA = preset(
        name = "Dracula",
        foreground = "#f8f8f2",
        background = "#282a36",
        cursor = "#f8f8f2",
        ansi = listOf(
            "#21222c", "#ff5555", "#50fa7b", "#f1fa8c", "#bd93f9", "#ff79c6", "#8be9fd", "#f8f8f2",
            "#6272a4", "#ff6e6e", "#69ff94", "#ffffa5", "#d6acff", "#ff92df", "#a4ffff", "#ffffff",
        ),
    )

    val SOLARIZED_DARK = preset(
        name = "Solarized Dark",
        foreground = "#839496",
        background = "#002b36",
        cursor = "#839496",
        ansi = listOf(
            "#073642", "#dc322f", "#859900", "#b58900", "#268bd2", "#d33682", "#2aa198", "#eee8d5",
            "#002b36", "#cb4b16", "#586e75", "#657b83", "#839496", "#6c71c4", "#93a1a1", "#fdf6e3",
        ),
    )

    val SOLARIZED_LIGHT = preset(
        name = "Solarized Light",
        // base01 rather than the canonical base00 body colour: #657b83 on #fdf6e3 is 4.13:1, below
        // WCAG AA for body text, while the official emphasized colour reaches 4.75:1.
        foreground = "#586e75",
        background = "#fdf6e3",
        cursor = "#586e75",
        ansi = listOf(
            "#073642", "#dc322f", "#859900", "#b58900", "#268bd2", "#d33682", "#2aa198", "#eee8d5",
            "#002b36", "#cb4b16", "#586e75", "#657b83", "#839496", "#6c71c4", "#93a1a1", "#fdf6e3",
        ),
    )

    val GRUVBOX_DARK = preset(
        name = "Gruvbox Dark",
        foreground = "#ebdbb2",
        background = "#282828",
        cursor = "#ebdbb2",
        ansi = listOf(
            "#282828", "#cc241d", "#98971a", "#d79921", "#458588", "#b16286", "#689d6a", "#a89984",
            "#928374", "#fb4934", "#b8bb26", "#fabd2f", "#83a598", "#d3869b", "#8ec07c", "#ebdbb2",
        ),
    )

    val ONE_DARK = preset(
        name = "One Dark",
        foreground = "#abb2bf",
        background = "#282c34",
        cursor = "#528bff",
        ansi = listOf(
            "#282c34", "#e06c75", "#98c379", "#e5c07b", "#61afef", "#c678dd", "#56b6c2", "#abb2bf",
            "#5c6370", "#e06c75", "#98c379", "#e5c07b", "#61afef", "#c678dd", "#56b6c2", "#ffffff",
        ),
    )

    val TOKYO_NIGHT = preset(
        name = "Tokyo Night",
        foreground = "#a9b1d6",
        background = "#1a1b26",
        cursor = "#c0caf5",
        ansi = listOf(
            "#15161e", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#a9b1d6",
            "#414868", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#c0caf5",
        ),
    )

    val CATPPUCCIN_MOCHA = preset(
        name = "Catppuccin Mocha",
        foreground = "#cdd6f4",
        background = "#1e1e2e",
        cursor = "#f5e0dc",
        ansi = listOf(
            "#45475a", "#f38ba8", "#a6e3a1", "#f9e2af", "#89b4fa", "#f5c2e7", "#94e2d5", "#bac2de",
            "#585b70", "#f38ba8", "#a6e3a1", "#f9e2af", "#89b4fa", "#f5c2e7", "#94e2d5", "#a6adc8",
        ),
    )

    val GRUVBOX_LIGHT = preset(
        name = "Gruvbox Light",
        foreground = "#3c3836",
        background = "#fbf1c7",
        cursor = "#3c3836",
        ansi = listOf(
            "#fbf1c7", "#cc241d", "#98971a", "#d79921", "#458588", "#b16286", "#689d6a", "#7c6f64",
            "#928374", "#9d0006", "#79740e", "#b57614", "#076678", "#8f3f71", "#427b58", "#3c3836",
        ),
    )

    val ROSE_PINE = preset(
        name = "Rosé Pine",
        foreground = "#e0def4",
        background = "#191724",
        cursor = "#e0def4",
        ansi = listOf(
            "#26233a", "#eb6f92", "#31748f", "#f6c177", "#9ccfd8", "#c4a7e7", "#ebbcba", "#e0def4",
            "#6e6a86", "#eb6f92", "#31748f", "#f6c177", "#9ccfd8", "#c4a7e7", "#ebbcba", "#e0def4",
        ),
    )


    val CATPPUCCIN_LATTE = preset(
        name = "Catppuccin Latte",
        foreground = "#4c4f69",
        background = "#eff1f5",
        cursor = "#dc8a78",
        ansi = listOf(
            "#5c5f77", "#d20f39", "#40a02b", "#df8e1d", "#1e66f5", "#ea76cb", "#179299", "#acb0be",
            "#6c6f85", "#d20f39", "#40a02b", "#df8e1d", "#1e66f5", "#ea76cb", "#179299", "#bcc0cc",
        ),
    )

    val TOKYO_NIGHT_STORM = preset(
        name = "Tokyo Night Storm",
        foreground = "#c0caf5",
        background = "#24283b",
        cursor = "#c0caf5",
        ansi = listOf(
            "#1d202f", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#a9b1d6",
            "#414868", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#c0caf5",
        ),
    )

    val ROSE_PINE_MOON = preset(
        name = "Rosé Pine Moon",
        foreground = "#e0def4",
        background = "#232136",
        cursor = "#e0def4",
        ansi = listOf(
            "#393552", "#eb6f92", "#3e8fb0", "#f6c177", "#9ccfd8", "#c4a7e7", "#ea9a97", "#e0def4",
            "#6e6a86", "#eb6f92", "#3e8fb0", "#f6c177", "#9ccfd8", "#c4a7e7", "#ea9a97", "#e0def4",
        ),
    )

    val GRUVBOX_LIGHT_HARD = preset(
        name = "Gruvbox Light Hard",
        foreground = "#3c3836",
        background = "#f9f5d7",
        cursor = "#3c3836",
        ansi = listOf(
            "#f9f5d7", "#cc241d", "#98971a", "#d79921", "#458588", "#b16286", "#689d6a", "#7c6f64",
            "#928374", "#9d0006", "#79740e", "#b57614", "#076678", "#8f3f71", "#427b58", "#3c3836",
        ),
    )

    /** Every preset, in the order the screen shows them. */
    val presets: List<ColorSchemePreset> =
        listOf(
            TERMUX_DEFAULT, NORD, DRACULA, SOLARIZED_DARK, SOLARIZED_LIGHT, GRUVBOX_DARK, ONE_DARK,
            TOKYO_NIGHT, CATPPUCCIN_MOCHA, GRUVBOX_LIGHT, ROSE_PINE, CATPPUCCIN_LATTE,
            TOKYO_NIGHT_STORM, ROSE_PINE_MOON, GRUVBOX_LIGHT_HARD,
        )

    /** Looks a preset up by its display name, or `null` when it is not a bundled scheme. */
    fun byName(name: String): ColorSchemePreset? = presets.firstOrNull { it.name == name }

    private fun preset(
        name: String,
        foreground: String,
        background: String,
        cursor: String,
        ansi: List<String>,
    ) = ColorSchemePreset(
        name = name,
        colors = TerminalColorSet(
            foreground = hex(name, foreground),
            background = hex(name, background),
            cursor = hex(name, cursor),
            // Presets only author the 16 ANSI colours; the extended palette is always the engine's
            // default 6×6×6 cube plus grayscale ramp.
            ansi = ansi.map { hex(name, it) } + defaultExtendedPalette(),
        ),
    )

    private fun hex(scheme: String, value: String): Int =
        requireNotNull(parseColor(value)) { "$scheme has an invalid color literal: $value" }

    /**
     * The engine's default extended palette (indices 16..255): the 6×6×6 RGB cube at levels
     * 0/95/135/175/215/255, then the 24-step grayscale ramp (8..238). Matches the values in the
     * engine's `TerminalColorScheme` so a fresh extended palette round-trips unchanged.
     */
    internal fun defaultExtendedPalette(): List<Int> {
        val levels = intArrayOf(0, 95, 135, 175, 215, 255)
        val cube = buildList(216) {
            for (red in levels) for (green in levels) for (blue in levels) {
                add(0xff000000.toInt() or (red shl 16) or (green shl 8) or blue)
            }
        }
        val grayscale = (0 until 24).map { step ->
            val gray = 8 + 10 * step
            0xff000000.toInt() or (gray shl 16) or (gray shl 8) or gray
        }
        return cube + grayscale
    }
}
