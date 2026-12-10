package com.termux.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Guards the `ExecutionCommand` payload accessors.
 *
 * The `arguments`, `stdin` and `workingDirectory` fields are deprecated and copy on every read and
 * write through the accessors; reading or writing the field directly silently skips that copy, so a
 * caller ends up sharing an array with the command. The fields stay public for one release so the
 * companion apps keep compiling, and are removed in the next major version. This test fails if
 * `:app` starts touching them again.
 */
class DeprecatedPayloadFieldUsageTest {

    @Test
    fun appSourcesDoNotUseTheDeprecatedPayloadFields() {
        val hits = DEPRECATED_FIELDS.flatMap { field ->
            scan(File("src/main"), Regex("""\.$field\b"""))
        }

        assertEquals(
            "Use getArguments()/setArguments(), getStdin()/setStdin() and " +
                "getWorkingDirectory()/setWorkingDirectory() instead of the deprecated fields: $hits",
            emptyList<String>(),
            hits,
        )
    }

    /** Every `path:line` under [root] whose `*.kt`/`*.java` source matches [pattern]. */
    private fun scan(root: File, pattern: Regex): List<String> {
        if (!root.isDirectory) return emptyList()

        return root.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".java")) }
            .flatMap { file ->
                val lines = file.readLines()
                lines.withIndex()
                    .filter { (_, line) -> pattern.containsMatchIn(stripComment(line)) }
                    .map { (index, _) -> "${file.path}:${index + 1}" }
            }
            .toList()
    }

    /** Drop everything after `//`, so prose about a field name is not reported as a use. */
    private fun stripComment(line: String): String = line.substringBefore("//")

    private companion object {
        val DEPRECATED_FIELDS = listOf("arguments", "stdin", "workingDirectory")
    }
}
