package com.termux.app.ui.sessions

import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.ui.ShellIcons
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionBarIconsTest {

    private fun collapseControl(icon: SessionBarIcon? = null) = SessionBarControl(
        id = "collapse",
        action = SessionBarAction.Collapse,
        slot = SessionBarSlot.LEADING,
        icon = icon,
    )

    @Test
    fun `the collapse icon points the way the bar leaves`() {
        assertSame(
            SessionIcons.ChevronUp,
            SessionBarIcons.forControl(collapseControl(), SessionIcons.ChevronUp),
        )
        assertSame(
            SessionIcons.ChevronDown,
            SessionBarIcons.forControl(collapseControl(), SessionIcons.ChevronDown),
        )
    }

    @Test
    fun `a chosen icon still wins over the placement default`() {
        assertSame(
            SessionIcons.Plus,
            SessionBarIcons.forControl(collapseControl(SessionBarIcon.PLUS), SessionIcons.ChevronDown),
        )
    }

    @Test
    fun `bell and keyboard share the canonical shell vectors`() {
        assertSame(ShellIcons.Bell, SessionBarIcons.from(SessionBarIcon.BELL))
        assertSame(ShellIcons.Keyboard, SessionBarIcons.from(SessionBarIcon.KEYBOARD))
        assertSame(ShellIcons.Keyboard, SessionBarIcons.forControl(collapseControl(SessionBarIcon.KEYBOARD)))
    }

    @Test
    fun `catalogue includes expanded glyph choices`() {
        val expected = setOf(
            "COPY",
            "PASTE",
            "SEARCH",
            "REFRESH",
            "HOME",
            "STAR",
            "BELL",
            "LINK",
            "LOCK",
            "DOWNLOAD",
            "UPLOAD",
            "ARROW_BACK",
        )
        val names = SessionBarIcon.entries.map { it.name }.toSet()
        assertTrue("missing glyph choices: ${expected - names}", names.containsAll(expected))
    }
}
