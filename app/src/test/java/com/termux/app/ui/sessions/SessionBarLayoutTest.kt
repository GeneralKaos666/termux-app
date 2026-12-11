package com.termux.app.ui.sessions

import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.sanitized
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionBarLayoutTest {

    @Test
    fun `compact tabs are narrower than regular tabs`() {
        assertTrue(sessionTabWidth(SessionBarDensity.COMPACT) < sessionTabWidth(SessionBarDensity.REGULAR))
    }

    @Test
    fun `top placement renders above the terminal`() {
        assertTrue(sessionsBarAboveTerminal(SessionBarPlacement.TOP))
        assertEquals(false, sessionsBarAboveTerminal(SessionBarPlacement.BOTTOM))
    }

    @Test
    fun `configured actions keep their order and drop duplicates`() {
        val layout = LayoutSettings(
            visibleSessionActions = listOf(SessionAction.PALETTE, SessionAction.FLOAT, SessionAction.PALETTE),
        )
        assertEquals(
            listOf(SessionAction.PALETTE, SessionAction.FLOAT),
            layout.sanitized().visibleSessionActions,
        )
    }
}
