package com.termux.app.domain.help

/** Parses installed manpage file names into page keys. */
object ManPageFileName {
    private val namePattern = Regex("^[A-Za-z0-9][A-Za-z0-9._+-]*$")

    fun parse(fileName: String): ManPageKey? {
        if (fileName.isEmpty() || fileName.contains('/')) return null
        val withoutGz = if (fileName.endsWith(".gz")) fileName.dropLast(3) else fileName
        val dot = withoutGz.lastIndexOf('.')
        if (dot <= 0 || dot == withoutGz.lastIndex) return null
        val name = withoutGz.substring(0, dot)
        val sectionText = withoutGz.substring(dot + 1)
        if (sectionText.length != 1) return null
        val section = sectionText[0] - '0'
        if (section !in 1..8) return null
        if (!namePattern.matches(name)) return null
        return ManPageKey(name, section)
    }
}

/** Boundary checks for validated manpage paths. */
object ManPagePathPolicy {
    fun isInside(rootCanonicalPath: String, candidateCanonicalPath: String): Boolean {
        if (rootCanonicalPath.isBlank() || candidateCanonicalPath.isBlank()) return false
        val root = normalize(rootCanonicalPath)
        val candidate = normalize(candidateCanonicalPath)
        if (root.isEmpty() || candidate.isEmpty() || candidate == root) return false
        val prefix = if (root == "/") "/" else "$root/"
        return candidate.startsWith(prefix)
    }

    private fun normalize(path: String): String {
        val absolute = path.startsWith("/")
        val parts = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (parts.isNotEmpty() && parts.last() != "..") {
                        parts.removeLast()
                    } else if (!absolute) {
                        parts.addLast("..")
                    }
                }
                else -> parts.addLast(segment)
            }
        }
        val joined = parts.joinToString("/")
        return if (absolute) "/$joined" else joined
    }
}

/** Parses local `apropos` output into page descriptions. */
object AproposParser {
    private val linePattern = Regex("^\\s*([^()]*?)\\s*\\(([0-9]+)\\)\\s*-(.*)$")
    private val namePattern = Regex("^[^\\s]+$")

    fun parse(output: String): Map<ManPageKey, String> {
        val parsed = LinkedHashMap<ManPageKey, String>()
        for (rawLine in output.lineSequence()) {
            val match = linePattern.matchEntire(rawLine.trim()) ?: continue
            val namesPart = match.groupValues[1]
            val section = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..8 } ?: continue
            val description = match.groupValues[3].trim()
            if (description.isEmpty()) continue
            for (rawName in namesPart.split(',')) {
                val name = rawName.trim()
                if (name.isEmpty() || !namePattern.matches(name)) continue
                parsed.putIfAbsent(ManPageKey(name, section), description)
            }
        }
        return parsed
    }
}
