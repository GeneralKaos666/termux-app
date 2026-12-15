package com.termux.view.textselection

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionToolbarPlacementTest {

    @Test
    fun `toolbar sits above the selection centred on it`() {
        val point = placeSelectionToolbar(
            anchorLeft = 0,
            anchorTop = 100,
            anchorWidth = 400,
            anchorHeight = 800,
            selectionLeft = 150,
            selectionTop = 300,
            selectionRight = 250,
            selectionBottom = 340,
            toolbarWidth = 200,
            toolbarHeight = 48,
            gapPx = 8,
        )

        assertEquals(100, point.x)
        assertEquals(100 + 300 - 48 - 8, point.y)
    }

    @Test
    fun `toolbar flips below the selection when there is no room above`() {
        val point = placeSelectionToolbar(
            anchorLeft = 0,
            anchorTop = 100,
            anchorWidth = 400,
            anchorHeight = 800,
            selectionLeft = 100,
            selectionTop = 10,
            selectionRight = 200,
            selectionBottom = 50,
            toolbarWidth = 150,
            toolbarHeight = 48,
            gapPx = 8,
        )

        assertEquals(75, point.x)
        assertEquals(100 + 50 + 8, point.y)
    }

    @Test
    fun `toolbar stays inside the anchor horizontally`() {
        val left = placeSelectionToolbar(
            anchorLeft = 20,
            anchorTop = 0,
            anchorWidth = 400,
            anchorHeight = 800,
            selectionLeft = 0,
            selectionTop = 300,
            selectionRight = 20,
            selectionBottom = 320,
            toolbarWidth = 200,
            toolbarHeight = 48,
            gapPx = 8,
        )
        val right = placeSelectionToolbar(
            anchorLeft = 20,
            anchorTop = 0,
            anchorWidth = 400,
            anchorHeight = 800,
            selectionLeft = 400,
            selectionTop = 300,
            selectionRight = 420,
            selectionBottom = 320,
            toolbarWidth = 200,
            toolbarHeight = 48,
            gapPx = 8,
        )

        assertEquals(20, left.x)
        assertEquals(220, right.x)
    }

    @Test
    fun `toolbar below the selection is clamped to the bottom edge`() {
        val point = placeSelectionToolbar(
            anchorLeft = 0,
            anchorTop = 0,
            anchorWidth = 400,
            anchorHeight = 500,
            selectionLeft = 100,
            selectionTop = 10,
            selectionRight = 200,
            selectionBottom = 30,
            toolbarWidth = 150,
            toolbarHeight = 48,
            gapPx = 8,
        )

        assertEquals(38, point.y)
        assertEquals(75, point.x)
    }
}
