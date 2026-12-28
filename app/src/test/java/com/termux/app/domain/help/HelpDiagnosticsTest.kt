package com.termux.app.domain.help

import org.junit.Assert.assertEquals
import org.junit.Test

class HelpDiagnosticsTest {

    @Test
    fun `formats fixed facts with header and collapses line breaks`() {
        val facts = listOf(
            HelpDiagnosticFact("App version", "Termux 3.6.4 (364)"),
            HelpDiagnosticFact("Device\r\nModel", "Pixel\n8"),
            HelpDiagnosticFact("   ", "ignored"),
        )
        assertEquals(
            "Termux Help diagnostics\nApp version: Termux 3.6.4 (364)\nDevice Model: Pixel 8",
            HelpDiagnosticsFormatter.format(facts),
        )
        assertEquals("Termux Help diagnostics", HelpDiagnosticsFormatter.format(emptyList()))
    }
}
