package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.termux.terminal.ImagePlacementInfo;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Slice geometry for kitty unicode placeholder cells. */
public class PlaceholderSlicesTest {

    private static ImagePlacementInfo placement(
            int imageId, int placementId, int cols, int rows,
            int srcX, int srcWidth, int srcHeight, boolean virtual) {
        return new ImagePlacementInfo(imageId, 0, 0, cols, rows, srcX, 0, srcWidth, srcHeight,
                0, 0, 0, placementId, virtual);
    }

    @Test
    public void placementSpanDrivesSliceMath() {
        ImagePlacementInfo p = placement(7, 0, 4, 2, 0, 40, 20, true);
        assertEquals(4, PlaceholderSlices.columnCount(p, 40, 10f));
        assertEquals(2, PlaceholderSlices.rowCount(p, 20, 10f));

        ImageViewport.IntRect topRight = PlaceholderSlices.sourceRect(0, 3, p, 40, 20, 4, 2);
        assertEquals(30, topRight.getLeft());
        assertEquals(0, topRight.getTop());
        assertEquals(40, topRight.getRight());
        assertEquals(10, topRight.getBottom());

        ImageViewport.IntRect bottomRight = PlaceholderSlices.sourceRect(1, 3, p, 40, 20, 4, 2);
        assertEquals(30, bottomRight.getLeft());
        assertEquals(10, bottomRight.getTop());
        assertEquals(40, bottomRight.getRight());
        assertEquals(20, bottomRight.getBottom());
    }

    @Test
    public void intrinsicSpanUsedWithoutPlacement() {
        assertEquals(3, PlaceholderSlices.columnCount(null, 25, 10f));
        assertEquals(4, PlaceholderSlices.rowCount(null, 35, 10f));

        ImageViewport.IntRect first = PlaceholderSlices.sourceRect(0, 0, null, 25, 35, 3, 4);
        assertEquals(0, first.getLeft());
        assertEquals(0, first.getTop());
        assertEquals(8, first.getRight());
        assertEquals(8, first.getBottom());
    }

    @Test
    public void outOfSpanReturnsNull() {
        ImagePlacementInfo p = placement(7, 0, 4, 2, 0, 40, 20, true);
        assertNull(PlaceholderSlices.sourceRect(2, 0, p, 40, 20, 4, 2));
        assertNull(PlaceholderSlices.sourceRect(0, 4, p, 40, 20, 4, 2));
    }

    @Test
    public void missingIndexesStartAtZero() {
        ImagePlacementInfo p = placement(7, 0, 4, 2, 0, 40, 20, true);
        ImageViewport.IntRect first = PlaceholderSlices.sourceRect(0, 0, p, 40, 20, 4, 2);
        ImageViewport.IntRect missing = PlaceholderSlices.sourceRect(-1, -1, p, 40, 20, 4, 2);
        assertEquals(first.getLeft(), missing.getLeft());
        assertEquals(first.getTop(), missing.getTop());
        assertEquals(first.getRight(), missing.getRight());
        assertEquals(first.getBottom(), missing.getBottom());
    }

    @Test
    public void slicesClampToPlacementRectAndBitmap() {
        ImagePlacementInfo offset = placement(7, 0, 4, 2, 5, 30, 20, true);
        ImageViewport.IntRect last = PlaceholderSlices.sourceRect(0, 3, offset, 40, 20, 4, 2);
        assertEquals(27, last.getLeft());
        assertEquals(35, last.getRight());

        ImagePlacementInfo overlong = placement(7, 0, 4, 2, 5, 100, 20, true);
        ImageViewport.IntRect clamped = PlaceholderSlices.sourceRect(0, 3, overlong, 40, 20, 4, 2);
        assertEquals(31, clamped.getLeft());
        assertEquals(40, clamped.getRight());
    }

    @Test
    public void placementLookupUsesImageAndPlacementId() {
        ImagePlacementInfo normal = placement(7, 0, 4, 2, 0, 40, 20, false);
        ImagePlacementInfo virtual2 = placement(7, 2, 4, 2, 0, 40, 20, true);
        ImagePlacementInfo other = placement(8, 0, 4, 2, 0, 40, 20, true);

        assertSame(virtual2, PlaceholderSlices.placementFor(7, 0,
                Arrays.asList(normal, virtual2, other)));
        assertSame(virtual2, PlaceholderSlices.placementFor(7, 2,
                Arrays.asList(normal, virtual2, other)));
        assertNull(PlaceholderSlices.placementFor(7, 3,
                Arrays.asList(normal, virtual2, other)));
        assertNull(PlaceholderSlices.placementFor(7, 0, Collections.singletonList(normal)));
    }
}
