package com.termux.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ShellHandleGeometryTest {

    private val frame = HandleFrame(
        widthPx = 400f,
        heightPx = 800f,
        handleSizePx = 48f,
        marginPx = 4f,
    )

    @Test
    fun `default position sits in the requested corner`() {
        assertEquals(HandlePosition(348f, 4f), frame.defaultPosition(atTop = true))
        assertEquals(HandlePosition(348f, 748f), frame.defaultPosition(atTop = false))
    }

    @Test
    fun `bottom obstruction lifts the default bottom corner`() {
        val lifted = frame.copy(bottomObstructionPx = 200f)
        assertEquals(HandlePosition(348f, 548f), lifted.defaultPosition(atTop = false))
        assertEquals(HandlePosition(348f, 4f), lifted.defaultPosition(atTop = true))
    }

    @Test
    fun `clamp keeps the handle inside the margins`() {
        assertEquals(HandlePosition(4f, 748f), frame.clamp(HandlePosition(-50f, 900f)))
        assertEquals(HandlePosition(348f, 4f), frame.clamp(HandlePosition(1000f, -30f)))
    }

    @Test
    fun `clamp handles a container smaller than the handle`() {
        val tiny = HandleFrame(
            widthPx = 30f,
            heightPx = 30f,
            handleSizePx = 48f,
            marginPx = 4f,
        )
        assertEquals(HandlePosition(4f, 4f), tiny.clamp(HandlePosition(20f, 20f)))
    }

    @Test
    fun `tiny shells clamp the default handle position too`() {
        val tiny = HandleFrame(widthPx = 30f, heightPx = 30f, handleSizePx = 48f, marginPx = 4f)
        assertEquals(HandlePosition(4f, 4f), tiny.defaultPosition(atTop = true))
        assertEquals(HandlePosition(4f, 4f), tiny.defaultPosition(atTop = false))
    }

    @Test
    fun `a hidden bar stops obstructing even though its height is stale`() {
        val stale = 120

        assertEquals(
            "keys visible: the stale measurement still lifts the handle",
            184,
            bottomObstructionPx(
                extraKeysVisible = true,
                extraKeysBarHeightPx = stale,
                sessionsExpanded = true,
                sessionsAtTop = false,
                sessionsBarHeightPx = 64,
            ),
        )
        assertEquals(
            "keys hidden, sessions collapsed: nothing left at the bottom",
            0,
            bottomObstructionPx(
                extraKeysVisible = false,
                extraKeysBarHeightPx = stale,
                sessionsExpanded = false,
                sessionsAtTop = false,
                sessionsBarHeightPx = 64,
            ),
        )
        assertEquals(
            "a sessions bar above the terminal never obstructs the bottom corner",
            0,
            bottomObstructionPx(
                extraKeysVisible = false,
                extraKeysBarHeightPx = stale,
                sessionsExpanded = true,
                sessionsAtTop = true,
                sessionsBarHeightPx = 64,
            ),
        )
        assertEquals(
            "both bars at the bottom add up",
            184,
            bottomObstructionPx(
                extraKeysVisible = true,
                extraKeysBarHeightPx = stale,
                sessionsExpanded = true,
                sessionsAtTop = false,
                sessionsBarHeightPx = 64,
            ),
        )
    }
}
