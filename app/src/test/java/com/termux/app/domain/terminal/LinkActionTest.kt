package com.termux.app.domain.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkActionTest {

    @Test
    fun `http gets open copy share`() {
        assertEquals(
            listOf(LinkAction.OPEN, LinkAction.COPY, LinkAction.SHARE),
            availableLinkActions("http://example.com/a"),
        )
    }

    @Test
    fun `https gets open copy share`() {
        assertEquals(
            listOf(LinkAction.OPEN, LinkAction.COPY, LinkAction.SHARE),
            availableLinkActions("HTTPS://example.com"),
        )
    }

    @Test
    fun `mailto gets open and copy only`() {
        assertEquals(
            listOf(LinkAction.OPEN, LinkAction.COPY),
            availableLinkActions("mailto:user@example.com"),
        )
    }

    @Test
    fun `blank url gets no actions`() {
        assertEquals(emptyList<LinkAction>(), availableLinkActions(""))
        assertEquals(emptyList<LinkAction>(), availableLinkActions("   "))
    }

    @Test
    fun `unknown scheme is copy only`() {
        assertEquals(
            listOf(LinkAction.COPY),
            availableLinkActions("ssh://host"),
        )
    }

    @Test
    fun `file uri is copy only`() {
        assertEquals(
            listOf(LinkAction.COPY),
            availableLinkActions("file:///data/data/com.termux/files"),
        )
    }

    @Test
    fun `only schemes with an external handler may open`() {
        assertTrue(canOpenLink("https://example.com"))
        assertTrue(canOpenLink("mailto:user@example.com"))
        assertFalse(canOpenLink("file:///data/data/com.termux/files"))
        assertFalse(canOpenLink("ssh://host"))
        assertFalse(canOpenLink(""))
    }
}
