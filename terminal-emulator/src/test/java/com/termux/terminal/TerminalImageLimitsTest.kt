package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/** Size allowance for inline images, matching upstream's platform and system-property rules. */
class TerminalImageLimitsTest {

    private val mib = 1024L * 1024

    @Test
    fun preAndroid15DefaultsTo100MiB() {
        assertEquals(100L * mib, TerminalImageLimits.resolve(34, null))
    }

    @Test
    fun android15AndLaterDefaultTo150MiB() {
        assertEquals(150L * mib, TerminalImageLimits.resolve(35, null))
        assertEquals(150L * mib, TerminalImageLimits.resolve(36, null))
    }

    @Test
    fun positiveSystemPropertyOverridesThePlatformDefault() {
        assertEquals(200L * mib, TerminalImageLimits.resolve(36, "209715200"))
        assertEquals(80L * mib, TerminalImageLimits.resolve(34, "83886080"))
    }

    @Test
    fun nonPositiveOrInvalidSystemPropertyFallsBackToPlatformDefault() {
        assertEquals(150L * mib, TerminalImageLimits.resolve(36, "0"))
        assertEquals(150L * mib, TerminalImageLimits.resolve(36, "-5"))
        assertEquals(150L * mib, TerminalImageLimits.resolve(36, "not-a-number"))
        // Upstream parses the property as an int, so values above Int.MAX_VALUE also fall back.
        assertEquals(150L * mib, TerminalImageLimits.resolve(36, "2147483648"))
        assertEquals(100L * mib, TerminalImageLimits.resolve(34, "2147483648"))
    }
}
