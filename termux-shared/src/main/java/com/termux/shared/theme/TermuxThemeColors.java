package com.termux.shared.theme;

/**
 * The runtime chrome palette shared with non-Compose activities.
 *
 * The app registers the current values through {@link TermuxThemeProvider}; consumers are expected
 * to treat a null provider palette as "keep the theme's static colours".
 */
public final class TermuxThemeColors {

    public final int background;
    public final int surface;
    public final int surfaceContainerHigh;
    public final int onBackground;
    public final int onSurface;
    public final int onSurfaceVariant;
    public final int primary;

    public TermuxThemeColors(int background, int surface, int surfaceContainerHigh,
                             int onBackground, int onSurface, int onSurfaceVariant, int primary) {
        this.background = background;
        this.surface = surface;
        this.surfaceContainerHigh = surfaceContainerHigh;
        this.onBackground = onBackground;
        this.onSurface = onSurface;
        this.onSurfaceVariant = onSurfaceVariant;
        this.primary = primary;
    }
}
