package com.termux.app.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** The chamfer outline itself, not just the constructor: radius 0 must never build a path. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChamferCornerShapeTest {

    private val size = Size(48f, 48f)

    private fun outline(radiusDp: Int, radiusPx: Float = radiusDp.toFloat()): Outline =
        ChamferCornerShape(radiusDp).createOutline(
            size,
            radiusPx,
            radiusPx,
            radiusPx,
            radiusPx,
            LayoutDirection.Ltr,
        )

    @Test
    fun `zero radius collapses to a rectangle`() {
        assertTrue(outline(0, radiusPx = 0f) is Outline.Rectangle)
    }

    @Test
    fun `a maximum radius stays a cut path`() {
        val outline = outline(24)
        assertTrue("a 24 dp cut on 48 dp must still be a path", outline is Outline.Generic)
        val bounds = (outline as Outline.Generic).path.getBounds()
        assertEquals(0f, bounds.left, 0.001f)
        assertEquals(0f, bounds.top, 0.001f)
        assertEquals(48f, bounds.right, 0.001f)
        assertEquals(48f, bounds.bottom, 0.001f)
    }

    @Test
    fun `an empty control does not throw`() {
        val outline = ChamferCornerShape(24).createOutline(
            Size(0f, 0f),
            24f, 24f, 24f, 24f,
            LayoutDirection.Ltr,
        )
        assertTrue(outline is Outline.Rectangle)
    }
}
