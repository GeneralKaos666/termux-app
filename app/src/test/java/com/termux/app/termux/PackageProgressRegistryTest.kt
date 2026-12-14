package com.termux.app.termux

import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Plain JUnit, no Robolectric: a [TerminalSession] only needs JDK classes here, and Robolectric's
 * conscrypt JNI cannot load on this host (the session's handle is a `UUID.randomUUID()`).
 */
class PackageProgressRegistryTest {

    private fun newSession() = TerminalSession("/bin/sh", "/", arrayOf("-c", "true"), arrayOf(), 100, null)

    private fun TerminalSession.replay(text: String) {
        val bytes = text.toByteArray()
        dispatchOutputTap(bytes, bytes.size)
    }

    @Test
    fun `the tap feeds the session parser and detach stops it`() {
        val registry = PackageProgressRegistry()
        val session = newSession()

        registry.attach(session)
        session.replay("\rReading package lists... 0%\r")
        session.replay("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")

        assertEquals("ncdu", registry.snapshot(session)?.packageName)

        registry.detach(session)
        assertNull(registry.snapshot(session))
    }

    @Test
    fun `an untracked or null session has no progress`() {
        val registry = PackageProgressRegistry()

        assertNull(registry.snapshot(newSession()))
        assertNull(registry.snapshot(null))
    }
}
