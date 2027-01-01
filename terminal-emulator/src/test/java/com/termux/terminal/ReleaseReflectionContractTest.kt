package com.termux.terminal

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TerminalEmulator reads the row column count and the pending-wrap flag reflectively. R8 would
 * strip those members from a minified build unless the consumer keep rules name them explicitly.
 */
class ReleaseReflectionContractTest {
    private val rules: String by lazy { proguardRules().readText() }

    @Test
    fun screenBufferKeepRuleRetainsPendingWrap() {
        val body = classMembersRule("com.generalkaos666.terminal.core.ScreenBuffer")
        assertTrue(
            "ScreenBuffer keep rule must declare pendingWrap; body was:\n$body",
            Regex("""\bpendingWrap\s*;""").containsMatchIn(body),
        )
    }

    @Test
    fun screenBufferKeepRuleRetainsScrollRegionMargins() {
        val body = classMembersRule("com.generalkaos666.terminal.core.ScreenBuffer")
        assertTrue(
            "ScreenBuffer keep rule must declare scrollTop and scrollBottom; body was:\n$body",
            Regex("""\bscrollTop\s*;""").containsMatchIn(body) &&
                Regex("""\bscrollBottom\s*;""").containsMatchIn(body),
        )
    }

    @Test
    fun screenBufferKeepRuleRetainsSavedCursor() {
        val body = classMembersRule("com.generalkaos666.terminal.core.ScreenBuffer")
        assertTrue(
            "ScreenBuffer keep rule must declare savedCursorRow and savedCursorCol; body was:\n$body",
            Regex("""\bsavedCursorRow\s*;""").containsMatchIn(body) &&
                Regex("""\bsavedCursorCol\s*;""").containsMatchIn(body),
        )
    }

    @Test
    fun terminalRowKeepRuleRetainsGetCols() {
        val body = classMembersRule("com.generalkaos666.terminal.core.TerminalRow")
        assertTrue(
            "TerminalRow keep rule must declare public int getCols(); body was:\n$body",
            Regex("""\bpublic\s+int\s+getCols\s*\(\s*\)\s*;""").containsMatchIn(body),
        )
        assertTrue(
            "TerminalRow keep rule must declare public copy(); body was:\n$body",
            Regex("""\bpublic\s+\S+\s+copy\s*\(\s*\)\s*;""").containsMatchIn(body),
        )
    }

    @Test
    fun parserKeepRuleRetainsProcessBytes() {
        val emulatorBody = classMembersRule("com.generalkaos666.terminal.core.TerminalEmulator")
        assertTrue(
            "TerminalEmulator keep rule must declare ansiParser; body was:\n$emulatorBody",
            Regex("""\bansiParser\s*;""").containsMatchIn(emulatorBody),
        )
        val parserBody = classMembersRule("com.generalkaos666.terminal.core.AnsiParser")
        assertTrue(
            "AnsiParser keep rule must declare public void processBytes(byte[], int); body was:\n$parserBody",
            Regex("""\bpublic\s+void\s+processBytes\s*\(\s*byte\[\]\s*,\s*int\s*\)\s*;""").containsMatchIn(parserBody),
        )
    }

    @Test
    fun publishedTerminalApiRemainsKept() {
        assertTrue(
            "terminal-emulator public API keep rule must stay intact",
            Regex("""-keep\s+class\s+com\.termux\.terminal\.\*\*\s*\{\s*\*\s*;\s*\}""")
                .containsMatchIn(rules),
        )
    }

    private fun classMembersRule(className: String): String {
        val pattern = Regex(
            """-keepclassmembers\s+class\s+${Regex.escape(className)}\s*\{([^}]*)\}""",
        )
        val body = pattern.find(rules)?.groupValues?.get(1)
        assertTrue("missing -keepclassmembers rule for $className", body != null)
        return body!!
    }

    private fun proguardRules(): File =
        sequenceOf(File("proguard-rules.pro"), File("terminal-emulator/proguard-rules.pro"))
            .firstOrNull { it.isFile }
            ?: error("could not locate terminal-emulator/proguard-rules.pro from ${File(".").absolutePath}")
}
