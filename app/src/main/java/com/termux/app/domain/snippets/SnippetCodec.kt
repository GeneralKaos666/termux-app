package com.termux.app.domain.snippets

/** Separator between the label and the command in the persisted form. */
private const val FIELD_SEPARATOR = '\t'

/** Most snippets kept; beyond this the list stops growing. */
const val MAX_SNIPPETS = 20

/** Prefix of the ids assigned to saved snippets by the store and reader. */
const val SNIPPET_ID_PREFIX = "snippet-"

/** Longest id the generated `snippet-N` format can produce within [MAX_SNIPPETS]. */
const val MAX_SNIPPET_ID_LENGTH = SNIPPET_ID_PREFIX.length + MAX_SNIPPETS.toString().length

/** The persisted id for the snippet at one-based [index]. */
fun snippetIdFor(index: Int): String = "$SNIPPET_ID_PREFIX$index"

/** Whether [id] is a valid id for a saved snippet: `snippet-N` with 1 <= N <= [MAX_SNIPPETS]. */
fun isValidSnippetId(id: String): Boolean {
    if (id.length > MAX_SNIPPET_ID_LENGTH || !id.startsWith(SNIPPET_ID_PREFIX)) return false
    val index = id.removePrefix(SNIPPET_ID_PREFIX).toIntOrNull() ?: return false
    return index in 1..MAX_SNIPPETS && id == snippetIdFor(index)
}

/**
 * Parses the persisted snippet value: one `label<TAB>command` per line.
 *
 * Only the first tab separates the fields, so a command may itself contain tabs. Rows with a blank
 * label or command are dropped, and unknown junk yields an empty list rather than an error, because
 * the value is app-private and a bad write must not take the snippet UI down.
 */
fun parseSnippets(raw: String?): List<Snippet> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence()
        .mapNotNull { line -> parseSnippetLine(line) }
        .take(MAX_SNIPPETS)
        .mapIndexed { index, snippet -> snippet.copy(id = snippetIdFor(index + 1)) }
        .toList()
}

private fun parseSnippetLine(line: String): Snippet? {
    val tab = line.indexOf(FIELD_SEPARATOR)
    if (tab < 0) return null
    val label = line.substring(0, tab).trim()
    val command = line.substring(tab + 1).trim()
    if (label.isEmpty() || command.isEmpty()) return null
    return Snippet(id = "", label = label, command = command)
}

/** Serializes [items] back to the persisted form; ids are not stored, they are assigned on read. */
fun serializeSnippets(items: List<Snippet>): String =
    items.joinToString("\n") { "${it.label}$FIELD_SEPARATOR${it.command}" }
