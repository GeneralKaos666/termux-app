package com.termux.app.domain.snippets

/** Separator between the fields in the persisted form. */
private const val FIELD_SEPARATOR = '\t'

/** First line of the versioned format that stores each snippet's id alongside its fields. */
const val SNIPPETS_V2_HEADER = "#termux-snippets-v2"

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
 * Parses the persisted snippet value.
 *
 * Legacy values are one `label<TAB>command` per line and get positional `snippet-1..N` ids on
 * first read. Values starting with [SNIPPETS_V2_HEADER] are one `id<TAB>label<TAB>command` per
 * line and keep each snippet's valid, unique id across edits. In v2, only the first two tabs
 * separate fields, so a command may itself contain tabs. Rows with a blank label or command are
 * dropped, and unknown junk yields an empty list rather than an error, because the value is
 * app-private and a bad write must not take the snippet UI down.
 */
fun parseSnippets(raw: String?): List<Snippet> {
    if (raw.isNullOrBlank()) return emptyList()
    val lines = raw.lineSequence().toList()
    val parsed = if (lines.firstOrNull()?.trimEnd('\r') == SNIPPETS_V2_HEADER) {
        lines.drop(1)
            .mapNotNull { line -> parseVersionedSnippetLine(line) }
            .take(MAX_SNIPPETS)
            .toList()
            .let(::normalizeSnippetIds)
    } else {
        lines
            .mapNotNull { line -> parseLegacySnippetLine(line) }
            .take(MAX_SNIPPETS)
            .mapIndexed { index, snippet -> snippet.copy(id = snippetIdFor(index + 1)) }
            .toList()
    }
    return parsed
}

private fun parseLegacySnippetLine(line: String): Snippet? {
    val tab = line.indexOf(FIELD_SEPARATOR)
    if (tab < 0) return null
    val label = line.substring(0, tab).trim()
    val command = line.substring(tab + 1).trim()
    if (label.isEmpty() || command.isEmpty()) return null
    return Snippet(id = "", label = label, command = command)
}

private fun parseVersionedSnippetLine(line: String): Snippet? {
    val firstTab = line.indexOf(FIELD_SEPARATOR)
    if (firstTab < 0) return null
    val secondTab = line.indexOf(FIELD_SEPARATOR, firstTab + 1)
    if (secondTab < 0) return null
    val id = line.substring(0, firstTab)
    val label = line.substring(firstTab + 1, secondTab).trim()
    val command = line.substring(secondTab + 1).trim()
    if (label.isEmpty() || command.isEmpty()) return null
    return Snippet(id = id, label = label, command = command)
}

/**
 * Keeps every valid unique id already on [items] and assigns the lowest free `snippet-N` ids to
 * the rest, so deleting or reordering rows never rebinds another row's id. Valid ids are reserved
 * before allocation so a repaired row cannot steal a later row's stored id. Caps at [MAX_SNIPPETS].
 */
internal fun normalizeSnippetIds(items: List<Snippet>): List<Snippet> {
    val limited = items.take(MAX_SNIPPETS)
    val usedIds = HashSet<String>()
    val keepId = BooleanArray(limited.size)
    limited.forEachIndexed { index, snippet ->
        if (isValidSnippetId(snippet.id) && usedIds.add(snippet.id)) keepId[index] = true
    }
    var nextIndex = 1
    fun nextFreeId(): String {
        while (!usedIds.add(snippetIdFor(nextIndex))) nextIndex++
        return snippetIdFor(nextIndex++)
    }
    return limited.mapIndexed { index, snippet ->
        if (keepId[index]) snippet else snippet.copy(id = nextFreeId())
    }
}

/** Serializes [items] to the versioned form, preserving each snippet's id. */
fun serializeSnippets(items: List<Snippet>): String {
    if (items.isEmpty()) return ""
    return buildString {
        append(SNIPPETS_V2_HEADER)
        items.forEach { snippet ->
            append('\n')
            append(snippet.id)
            append(FIELD_SEPARATOR)
            append(snippet.label)
            append(FIELD_SEPARATOR)
            append(snippet.command)
        }
    }
}
