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
}
