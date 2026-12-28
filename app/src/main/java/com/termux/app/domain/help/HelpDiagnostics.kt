package com.termux.app.domain.help

/** One safe label/value line in the local diagnostics summary. */
data class HelpDiagnosticFact(val label: String, val value: String)

/** Deterministic plain-text formatter for the fixed Copy diagnostics summary. */
object HelpDiagnosticsFormatter {
    const val HEADER = "Termux Help diagnostics"

    private val lineBreaks = Regex("[\r\n\u000B\u000C\u0085\u2028\u2029]+")

    fun format(facts: List<HelpDiagnosticFact>): String {
        val lines = ArrayList<String>(facts.size + 1)
        lines += HEADER
        for (fact in facts) {
            val label = fact.label.replace(lineBreaks, " ").trim()
            if (label.isEmpty()) continue
            val value = fact.value.replace(lineBreaks, " ").trim()
            lines += "$label: $value"
        }
        return lines.joinToString("\n")
    }
}
