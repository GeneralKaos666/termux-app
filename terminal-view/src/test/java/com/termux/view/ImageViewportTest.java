package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.termux.terminal.ImagePlacementInfo;

import org.junit.Test;

/**
 * Pure geometry for image placements: absolute anchor rows to viewport coordinates, source-rect
 * clamping, and the negative/positive z split. Android graphics is deliberately absent so this runs
 * as a plain JVM test.
 */
public class ImageViewportTest {

    private static ImagePlacementInfo placement(
            int anchorLine, int column, int columns, int rows,
            int srcX, int srcY, int srcWidth, int srcHeight, int zIndex) {
        return new ImagePlacementInfo(
                1, anchorLine, column, columns, rows,
                srcX, srcY, srcWidth, srcHeight, 0, 0, zIndex);
    }

    @Test
    public void destinationMapsAbsoluteRowsThroughTranscript() {
        // anchor 6, transcript 5 -> external row 1; topRow 0, origin 4, cell 10x20.
        ImageViewport.Rect rect = ImageViewport.destination(
                placement(6, 2, 3, 2, 0, 0, 0, 0, 0),
                0, 5, 4f, 10f, 20f, 1, 4);

        assertEquals(20f, rect.getLeft(), 0.01f);
        assertEquals(24f, rect.getTop(), 0.01f);
        assertEquals(50f, rect.getRight(), 0.01f);
        assertEquals(64f, rect.getBottom(), 0.01f);
    }

    @Test
    public void offScreenPlacementHasNoRect() {
        assertNull(ImageViewport.destination(
                placement(20, 0, 1, 1, 0, 0, 0, 0, 0),
                0, 5, 4f, 10f, 20f, 0, 4));
        assertNull("rows above the band are skipped", ImageViewport.destination(
                placement(5, 0, 1, 1, 0, 0, 0, 0, 0),
                0, 5, 4f, 10f, 20f, 1, 4));
    }

    @Test
    public void cellOffsetsShiftTheDestination() {
        ImagePlacementInfo p = new ImagePlacementInfo(
                1, 5, 1, 2, 1, 0, 0, 0, 0, 2, 3, 0);
        ImageViewport.Rect rect = ImageViewport.destination(p, 0, 5, 4f, 10f, 20f, 0, 4);
        assertEquals(12f, rect.getLeft(), 0.01f);
        assertEquals(7f, rect.getTop(), 0.01f);
    }

    @Test
    public void partialBandIntersectionStillDraws() {
        // External row 0, two rows tall, band starts at row 1: the second image row is visible.
        ImageViewport.Rect rect = ImageViewport.destination(
                placement(5, 0, 2, 2, 0, 0, 0, 0, 0),
                1, 5, 4f, 10f, 20f, 1, 4);
        assertEquals(-16f, rect.getTop(), 0.01f);
        assertTrue(rect.getBottom() > 0f);
    }

    @Test
    public void sourceRectDefaultsToTheImageRemainder() {
        ImageViewport.Rect src = ImageViewport.source(
                placement(0, 0, 1, 1, 0, 0, 0, 0, 0), 100, 40);
        assertEquals(0f, src.getLeft(), 0.01f);
        assertEquals(0f, src.getTop(), 0.01f);
        assertEquals(100f, src.getRight(), 0.01f);
        assertEquals(40f, src.getBottom(), 0.01f);
    }

    @Test
    public void sourceRectClampsToTheImage() {
        ImageViewport.Rect src = ImageViewport.source(
                placement(0, 0, 1, 1, 90, 0, 50, 0, 0), 100, 40);
        assertEquals(90f, src.getLeft(), 0.01f);
        assertEquals(100f, src.getRight(), 0.01f);
        assertEquals(40f, src.getBottom(), 0.01f);
    }

    @Test
    public void emptySourceRectIsRejected() {
        assertNull(ImageViewport.source(
                placement(0, 0, 1, 1, 100, 0, 0, 0, 0), 100, 40));
    }

    @Test
    public void negativeZIsTheUnderTextPass() {
        assertTrue(ImageViewport.isNegativeZ(placement(0, 0, 1, 1, 0, 0, 0, 0, -1)));
        assertFalse(ImageViewport.isNegativeZ(placement(0, 0, 1, 1, 0, 0, 0, 0, 0)));
        assertFalse(ImageViewport.isNegativeZ(placement(0, 0, 1, 1, 0, 0, 0, 0, 1)));
    }
}
