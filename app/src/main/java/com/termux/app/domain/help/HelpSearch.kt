package com.termux.app.domain.help

/** Search output grouped for the Home screen. */
data class HelpSearchResults(
    val query: String,
    val guides: List<HelpTopic>,
    val manPages: List<ManPageEntry>,
)

/** In-memory guide and installed-manpage search with deterministic ranking. */
object HelpSearch {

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

    private fun searchGuides(query: String, topics: List<HelpTopic>): List<HelpTopic> {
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
                val rank = titleRank ?: if (containsInBody(topic, needle)) 3 else null
                rank?.let { topic to it }
            }
            .sortedWith(
                compareBy<Pair<HelpTopic, Int>> { it.second }
                    .thenBy { it.first.title.lowercase() }
                    .thenBy { it.first.title },
            )
            .map { it.first }
    }

    private fun containsInBody(topic: HelpTopic, needle: String): Boolean {
        if (topic.summary.lowercase().contains(needle)) return true
        if (topic.keywords.any { it.lowercase().contains(needle) }) return true
        for (block in topic.blocks) {
            val match = when (block) {
                is HelpBlock.Heading -> block.text.contains(needle, ignoreCase = true)
                is HelpBlock.Paragraph -> block.text.contains(needle, ignoreCase = true)
                is HelpBlock.Bullets -> block.items.any { it.contains(needle, ignoreCase = true) }
                is HelpBlock.Code -> block.text.contains(needle, ignoreCase = true)
                is HelpBlock.Note -> block.text.contains(needle, ignoreCase = true)
                is HelpBlock.RelatedTopics -> false
                is HelpBlock.ExternalLink -> block.label.contains(needle, ignoreCase = true)
                is HelpBlock.Action -> block.label.contains(needle, ignoreCase = true) ||
                    block.summary.contains(needle, ignoreCase = true)
            }
            if (match) return true
        }
        return false
    }
}
