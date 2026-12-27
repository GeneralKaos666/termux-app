package com.termux.app.data.help

import com.termux.app.domain.help.HelpCommand
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HelpCommandBuilderTest {

    @Test
    fun `apropos uses the fixed prefix binary and dot query argument`() {
        val prefix = Files.createTempDirectory("help-prefix").toFile()
        try {
            val builder = HelpCommandBuilder(prefix)
            val command = builder.apropos()

            assertEquals(File(prefix, "bin/apropos").absolutePath, command.executable)
            assertEquals(listOf("."), command.args)
        } finally {
            prefix.deleteRecursively()
        }
    }

    @Test
    fun `mandoc keeps paths with spaces and metacharacters as one argument`() {
        val prefix = Files.createTempDirectory("help-prefix").toFile()
        try {
            val path = "/tmp/a page;$(bad)'\"\$x.1"
            val command = HelpCommandBuilder(prefix).mandoc(path)

            assertEquals(File(prefix, "bin/mandoc").absolutePath, command.executable)
            assertEquals(listOf("-T", "html", path), command.args)
        } finally {
            prefix.deleteRecursively()
        }
    }

    @Test
    fun `redirect wrapper passes paths and argv as positional parameters only`() {
        val prefix = Files.createTempDirectory("help-prefix").toFile()
        try {
            val builder = HelpCommandBuilder(prefix)
            val command = HelpCommand(
                File(prefix, "bin/mandoc").absolutePath,
                listOf("-T", "html", "/tmp/a page; \$(bad).1"),
            )
            val outputPath = "/cache/out file.html; \$(rm -rf /)"

            val wrapped = builder.withRedirectedStdout(command, outputPath)

            assertEquals(File(prefix, "bin/bash").absolutePath, wrapped.executable)
            assertEquals("-c", wrapped.args[0])
            val script = wrapped.args[1]
            assertFalse("script must be constant", script.contains(outputPath))
            assertFalse("script must not contain command path", script.contains(command.executable))
            assertFalse("script must not contain manpage path", script.contains("a page"))
            assertEquals("_", wrapped.args[2])
            assertEquals(outputPath, wrapped.args[3])
            assertEquals(command.executable, wrapped.args[4])
            assertEquals(command.args, wrapped.args.drop(5))
        } finally {
            prefix.deleteRecursively()
        }
    }
}
