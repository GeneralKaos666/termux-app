package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.termux.terminal.SearchMatch;

import org.junit.Test;

import java.util.List;

/** Pure viewport math for search highlights: absolute rows to view pixels, per visual row. */
public class SearchHighlightsTest {

    private static final int ORIGIN = 4;
    private static final float CELL_W = 10f;
    private static final float ROW_H = 20f;

    @Test
    public void singleRowMatchMapsToViewport() {
        List<float[]> rects = SearchHighlights.rectsFor(
                new SearchMatch(2, 1, 2, 4), 0, 0, 0, 6, CELL_W, ROW_H, ORIGIN, 10);

        assertEquals(1, rects.size());
        float[] rect = rects.get(0);
        assertEquals(10f, rect[0], 0.01f);
        assertEquals(ORIGIN + 2 * ROW_H, rect[1], 0.01f);
        assertEquals(40f, rect[2], 0.01f);
        assertEquals(ORIGIN + 3 * ROW_H, rect[3], 0.01f);
    }

    @Test
    public void transcriptRowsShiftTheMatchToTheViewportTop() {
        List<float[]> rects = SearchHighlights.rectsFor(
                new SearchMatch(2, 0, 2, 1), -1, 3, -1, 6, CELL_W, ROW_H, ORIGIN, 10);

        assertEquals(1, rects.size());
        assertEquals(
                "external row 2 - 3 = -1 equals topRow -1, placing the highlight at the origin",
                ORIGIN, rects.get(0)[1], 0.01f);
    }

    @Test
    public void multiRowMatchYieldsOneRectPerRow() {
        List<float[]> rects = SearchHighlights.rectsFor(
                new SearchMatch(1, 5, 2, 3), 0, 0, 0, 6, CELL_W, ROW_H, ORIGIN, 10);

        assertEquals(2, rects.size());
        assertEquals(50f, rects.get(0)[0], 0.01f);
        assertEquals(100f, rects.get(0)[2], 0.01f);
        assertEquals(0f, rects.get(1)[0], 0.01f);
        assertEquals(30f, rects.get(1)[2], 0.01f);
    }

    @Test
    public void matchesOutsideTheBandAreSkipped() {
        List<float[]> rects = SearchHighlights.rectsFor(
                new SearchMatch(8, 0, 8, 2), 0, 0, 0, 6, CELL_W, ROW_H, ORIGIN, 10);
        assertTrue(rects.isEmpty());
    }

    @Test
    public void emptyMatchDrawsNothing() {
        List<float[]> rects = SearchHighlights.rectsFor(
                new SearchMatch(1, 3, 1, 3), 0, 0, 0, 6, CELL_W, ROW_H, ORIGIN, 10);
        assertTrue(rects.isEmpty());
    }
}
