package com.termux.shared.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The app-wide chrome palette bridge for activities that do not use Compose.
 *
 * The app publishes its current colours here; {@code ReportActivity}, {@code TextIOActivity} and
 * dialog helpers read them and re-tint themselves. A null palette keeps the activity theme's
 * static colours, so a consuming app that never registers sees no behaviour change.
 */
public final class TermuxThemeProvider {

    /** Receives every palette update. */
    public interface Listener {
        void onTermuxThemeChanged(@NonNull TermuxThemeColors colors);

        /** Called when the palette is cleared; the default keeps listening for the next update. */
        default void onTermuxThemeCleared() {
        }
    }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static volatile TermuxThemeColors colors;

    private TermuxThemeProvider() {
    }

    /** Publishes the current palette and notifies every listener. */
    public static void setColors(@Nullable TermuxThemeColors newColors) {
        colors = newColors;
        for (Listener listener : listeners) {
            if (newColors == null) {
                listener.onTermuxThemeCleared();
            } else {
                listener.onTermuxThemeChanged(newColors);
            }
        }
    }

    /** The last published palette, or null when the app has not registered one. */
    @Nullable
    public static TermuxThemeColors getColors() {
        return colors;
    }

    public static void addListener(@NonNull Listener listener) {
        listeners.addIfAbsent(listener);
    }

    public static void removeListener(@NonNull Listener listener) {
        listeners.remove(listener);
    }
}
