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
    public final boolean cornerCut;
    public final int cornerRadiusDp;
    /** Opaque custom outline colour, or 0 for no native-surface border. */
    public final int cornerOutlineColor;

    public TermuxThemeColors(int background, int surface, int surfaceContainerHigh,
                             int onBackground, int onSurface, int onSurfaceVariant, int primary) {
        this(background, surface, surfaceContainerHigh, onBackground, onSurface,
                onSurfaceVariant, primary, false, 0, 0);
    }

    public TermuxThemeColors(int background, int surface, int surfaceContainerHigh,
                             int onBackground, int onSurface, int onSurfaceVariant, int primary,
                             boolean cornerCut, int cornerRadiusDp, int cornerOutlineColor) {
        this.background = background;
        this.surface = surface;
        this.surfaceContainerHigh = surfaceContainerHigh;
        this.onBackground = onBackground;
        this.onSurface = onSurface;
        this.onSurfaceVariant = onSurfaceVariant;
        this.primary = primary;
        this.cornerCut = cornerCut;
        this.cornerRadiusDp = Math.max(0, cornerRadiusDp);
        this.cornerOutlineColor = cornerOutlineColor;
    }
}
