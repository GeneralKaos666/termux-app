package com.termux.view;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Scroll viewport state and scrollbar metrics. */
public class TerminalViewportTest {

    @Test
    public void clampsToTranscriptAndTop() {
        TerminalViewport viewport = new TerminalViewport();
        assertEquals(0, viewport.clamp(5, 3));
        assertEquals(-3, viewport.clamp(-9, 3));
        assertEquals(-2, viewport.clamp(-2, 3));
    }

    @Test
    public void scrollByMovesOneRowPerDirection() {
        TerminalViewport viewport = new TerminalViewport();
        viewport.scrollBy(-1, 3);
        assertEquals(-1, viewport.getTopRow());
        viewport.scrollBy(1, 3);
        assertEquals(0, viewport.getTopRow());
    }

    @Test
    public void scrollbarMetricsMatchTheView() {
        TerminalViewport viewport = new TerminalViewport();
        viewport.setTopRow(-2);
        assertEquals(10, viewport.scrollRange(10));
        assertEquals(4, viewport.scrollExtent(4));
        assertEquals(4, viewport.scrollOffset(10, 4));
    }
}
