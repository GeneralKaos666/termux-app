package com.termux.view;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Scroll target for bringing a search match into view; topRow is negative in the transcript. */
public class SearchScrollTest {

    @Test
    public void scrollbackMatchCentersInTheTranscript() {
        // absolute 20 - transcript 100 = external -80; 24 rows -> -92.
        assertEquals(-92, SearchScroll.targetTopRow(-80, 24, 100));
    }

    @Test
    public void screenBottomMatchStaysAtTheBottom() {
        assertEquals(0, SearchScroll.targetTopRow(20, 24, 100));
    }

    @Test
    public void oldestRowClampsToTheTranscriptStart() {
        assertEquals(-100, SearchScroll.targetTopRow(-120, 24, 100));
    }

    @Test
    public void zeroTranscriptClampsToZero() {
        assertEquals(0, SearchScroll.targetTopRow(0, 24, 0));
    }
}
