package com.termux.shared.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class TermuxThemeProviderTest {

    @After
    public void resetProvider() {
        TermuxThemeProvider.setColors(null);
    }

    @Test
    public void colorsDefaultToNull() {
        assertNull(TermuxThemeProvider.getColors());
    }

    @Test
    public void listenersReceiveTheNewColorsAndCanBeRemoved() {
        List<TermuxThemeColors> seen = new ArrayList<>();
        TermuxThemeProvider.Listener listener = seen::add;
        TermuxThemeProvider.addListener(listener);

        TermuxThemeColors first = colors(0xFF101820);
        TermuxThemeProvider.setColors(first);

        assertEquals(1, seen.size());
        assertEquals(first.background, seen.get(0).background);

        TermuxThemeProvider.removeListener(listener);
        TermuxThemeProvider.setColors(colors(0xFF202830));

        assertEquals("a removed listener must not be called", 1, seen.size());
    }

    @Test
    public void listenersAreToldWhenThePaletteIsCleared() {
        List<String> events = new ArrayList<>();
        TermuxThemeProvider.Listener listener = new TermuxThemeProvider.Listener() {
            @Override
            public void onTermuxThemeChanged(TermuxThemeColors colors) {
                events.add("changed");
            }

            @Override
            public void onTermuxThemeCleared() {
                events.add("cleared");
            }
        };
        TermuxThemeProvider.addListener(listener);
        try {
            TermuxThemeProvider.setColors(colors(0xFF101820));
            TermuxThemeProvider.setColors(null);
        } finally {
            TermuxThemeProvider.removeListener(listener);
        }

        assertEquals(List.of("changed", "cleared"), events);
        assertNull(TermuxThemeProvider.getColors());
    }

    private static TermuxThemeColors colors(int background) {
        return new TermuxThemeColors(
            background, background, background, 0xFFE6EDF3, 0xFFE6EDF3, 0xFFAAB6C0, 0xFF7AA2F7
        );
    }
}
