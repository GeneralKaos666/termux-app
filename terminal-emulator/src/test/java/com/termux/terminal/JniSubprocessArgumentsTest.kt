package com.termux.terminal

import org.junit.Assert.fail
import org.junit.Test

/**
 * The Java side of the JNI boundary must reject null command and working-directory strings before
 * they can reach GetStringUTFChars (which expects a non-null jstring).
 */
class JniSubprocessArgumentsTest {

    private fun assertRejected(session: TerminalSession) {
        try {
            session.initializeEmulator(80, 24, 10, 20)
            fail("null command or cwd must be rejected before the JNI call")
        } catch (expected: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test
    fun nullCommandIsRejectedBeforeJni() {
        assertRejected(TerminalSession(null, "/", emptyArray(), emptyArray(), 100, null))
    }

    @Test
    fun nullWorkingDirectoryIsRejectedBeforeJni() {
        assertRejected(TerminalSession("/bin/sh", null, emptyArray(), emptyArray(), 100, null))
    }
}
