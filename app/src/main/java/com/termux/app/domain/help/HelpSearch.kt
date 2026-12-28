package com.termux.app.domain.help

/** Why a guide matched a search query, shown under the result when it is not a title match. */
sealed interface HelpSearchMatch {
    data class Action(val label: String) : HelpSearchMatch

    data class Keyword(val keyword: String) : HelpSearchMatch

    data class Section(val heading: String) : HelpSearchMatch

    data class Text(val snippet: String) : HelpSearchMatch

    data class Code(val snippet: String) : HelpSearchMatch

    data class Link(val label: String) : HelpSearchMatch
}

/** One matching guide and the matched field/snippet that explains the hit. */
data class HelpGuideMatch(
    val topic: HelpTopic,
    val match: HelpSearchMatch? = null,
)

/** Search output grouped for the Home screen. */
data class HelpSearchResults(
    val query: String,
    val guides: List<HelpGuideMatch>,
    val manPages: List<ManPageEntry>,
)

/** In-memory guide and installed-manpage search with deterministic ranking. */
object HelpSearch {

    private const val SNIPPET_LIMIT = 110

    fun search(query: String, topics: List<HelpTopic>, pages: List<ManPageEntry>): HelpSearchResults {
        val trimmed = query.trim()
        return HelpSearchResults(
            query = trimmed,
            guides = searchGuides(trimmed, topics),
            manPages = searchManPages(trimmed, null, pages),
        )
    }

    fun searchManPages(query: String, section: Int?, pages: List<ManPageEntry>): List<ManPageEntry> {
        val needle = query.trim().lowercase()
        val filtered = if (section == null) pages else pages.filter { it.key.section == section }
        if (needle.isEmpty()) {
            return filtered.sortedWith(
                compareBy<ManPageEntry> { it.key.name.lowercase() }
                    .thenBy { it.key.name }
                    .thenBy { it.key.section },
            )
        }
        return filtered
            .mapNotNull { entry ->
                val name = entry.key.name.lowercase()
                val rank = when {
                    name == needle -> 0
                    name.startsWith(needle) -> 1
                    name.contains(needle) -> 2
                    entry.description?.lowercase()?.contains(needle) == true -> 3
                    else -> null
                }
                rank?.let { entry to it }
            }
            .sortedWith(
                compareBy<Pair<ManPageEntry, Int>> { it.second }
                    .thenBy { it.first.key.name.lowercase() }
                    .thenBy { it.first.key.name }
                    .thenBy { it.first.key.section },
            )
            .map { it.first }
    }

    private fun searchGuides(query: String, topics: List<HelpTopic>): List<HelpGuideMatch> {
        val needle = query.lowercase()
        if (needle.isEmpty()) return emptyList()
        return topics
            .mapNotNull { topic ->
                val title = topic.title.lowercase()
                val titleRank = when {
                    title == needle -> 0
                    title.startsWith(needle) -> 1
                    title.contains(needle) -> 2
                    else -> null
                }
                if (titleRank != null) {
                    return@mapNotNull HelpGuideMatch(topic) to titleRank
                }
                val match = findBodyMatch(topic, needle) ?: return@mapNotNull null
                HelpGuideMatch(topic, match) to 3
            }
            .sortedWith(
                compareBy<Pair<HelpGuideMatch, Int>> { it.second }
                    .thenBy { it.first.topic.title.lowercase() }
                    .thenBy { it.first.topic.title },
            )
            .map { it.first }
    }

    private fun findBodyMatch(topic: HelpTopic, needle: String): HelpSearchMatch? {
        // Visible action labels explain a hit best, then visible body content, then the summary
        // and finally hidden search keywords.
        topic.blocks.firstNotNullOfOrNull { block ->
            if (block !is HelpBlock.Action) return@firstNotNullOfOrNull null
            block.label
                .takeIf {
                    it.contains(needle, ignoreCase = true) ||
                        block.summary.contains(needle, ignoreCase = true)
                }
                ?.let { HelpSearchMatch.Action(it) }
        }?.let { return it }
        for (block in topic.blocks) {
            val match = when (block) {
                is HelpBlock.Heading -> block.text.takeIf { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Section(it) }
                is HelpBlock.Paragraph -> block.text.takeIf { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Text(snippet(it, needle)) }
                is HelpBlock.Bullets -> block.items
                    .firstOrNull { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Text(snippet(it, needle)) }
                is HelpBlock.Code -> block.text.takeIf { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Code(snippet(it, needle)) }
                is HelpBlock.Note -> block.text.takeIf { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Text(snippet(it, needle)) }
                is HelpBlock.RelatedTopics -> null
                is HelpBlock.ExternalLink -> block.label
                    .takeIf { it.contains(needle, ignoreCase = true) }
                    ?.let { HelpSearchMatch.Link(it) }
                is HelpBlock.Action -> null
            }
            if (match != null) return match
        }
        if (topic.summary.contains(needle, ignoreCase = true)) {
            return HelpSearchMatch.Text(snippet(topic.summary, needle))
        }
        val keyword = topic.keywords.firstOrNull { it.contains(needle, ignoreCase = true) }
        if (keyword != null) return HelpSearchMatch.Keyword(keyword)
        return null
    }

    private fun snippet(text: String, needle: String): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.length <= SNIPPET_LIMIT) return normalized
        val matchStart = normalized.indexOf(needle, ignoreCase = true)
            .takeIf { it >= 0 } ?: 0
        val radius = (SNIPPET_LIMIT - needle.length).coerceAtLeast(16) / 2
        val start = (matchStart - radius).coerceAtLeast(0)
        val end = (start + SNIPPET_LIMIT).coerceAtMost(normalized.length)
        val adjustedStart = (end - SNIPPET_LIMIT).coerceAtLeast(0)
        val prefix = if (adjustedStart > 0) "…" else ""
        val suffix = if (end < normalized.length) "…" else ""
        return prefix + normalized.substring(adjustedStart, end).trim() + suffix
    }
}
