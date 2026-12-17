package com.termux.app.terminal

import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.snippets.Snippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SessionBarActionRunnerTest {

    @Test
    fun `send text and run command write with submit semantics`() {
        val writes = mutableListOf<String>()
        assertEquals(
            SessionBarDispatchResult.Written,
            dispatchSessionBarWrite(SessionBarAction.SendText("hi", false), emptyList(), true) { writes += it },
        )
        assertEquals(
            SessionBarDispatchResult.Written,
            dispatchSessionBarWrite(SessionBarAction.RunCommand("ls"), emptyList(), true) { writes += it },
        )
        assertEquals(listOf("hi", "ls\r"), writes)
    }

    @Test
    fun `snippet action finds snippet or reports missing`() {
        val s = Snippet(id = "id1", label = "Build", command = "gradle build")
        val writes = mutableListOf<String>()
        assertEquals(
            SessionBarDispatchResult.Written,
            dispatchSessionBarWrite(SessionBarAction.InsertSnippet("id1", true), listOf(s), true) { writes += it },
        )
        assertEquals(listOf("gradle build\r"), writes)
        assertEquals(
            SessionBarDispatchResult.MissingSnippet,
            dispatchSessionBarWrite(SessionBarAction.InsertSnippet("gone", false), listOf(s), true) {},
        )
    }

    @Test
    fun `custom writes are refused without a running session`() {
        var wrote = false
        assertEquals(
            SessionBarDispatchResult.NoRunningSession,
            dispatchSessionBarWrite(SessionBarAction.SendText("hi", true), emptyList(), false) { wrote = true },
        )
        assertFalse(wrote)
    }

    @Test
    fun `missing snippet is reported before no running session`() {
        var wrote = false
        assertEquals(
            SessionBarDispatchResult.MissingSnippet,
            dispatchSessionBarWrite(
                SessionBarAction.InsertSnippet("gone", true),
                emptyList(),
                false,
            ) { wrote = true },
        )
        assertFalse(wrote)
    }

    @Test
    fun `existing snippet without a running session reports no running session`() {
        val s = Snippet(id = "id1", label = "Build", command = "gradle build")
        assertEquals(
            SessionBarDispatchResult.NoRunningSession,
            dispatchSessionBarWrite(
                SessionBarAction.InsertSnippet("id1", true),
                listOf(s),
                false,
            ) {},
        )
    }

    @Test
    fun `built-ins are not custom writes`() {
        assertEquals(
            SessionBarDispatchResult.NotCustomAction,
            dispatchSessionBarWrite(SessionBarAction.OpenPalette, emptyList(), true) {},
        )
    }
}
