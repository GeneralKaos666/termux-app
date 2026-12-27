package com.termux.app.data.help

import com.termux.app.domain.help.HelpCommand
import java.io.File

/** Builds fixed argv commands for the Help manpage tools under the Termux prefix. */
class HelpCommandBuilder(prefixDir: File) {

    private val binDir = File(prefixDir, "bin")

    fun apropos(): HelpCommand =
        HelpCommand(File(binDir, "apropos").absolutePath, listOf("."))

    fun mandoc(path: String): HelpCommand =
        HelpCommand(File(binDir, "mandoc").absolutePath, listOf("-T", "html", path))

    fun withRedirectedStdout(command: HelpCommand, outputPath: String): HelpCommand =
        HelpCommand(
            File(binDir, "bash").absolutePath,
            listOf("-c", REDIRECT_SCRIPT, "_", outputPath, command.executable) + command.args,
        )

    private companion object {
        const val REDIRECT_SCRIPT = "output=\"\$1\"; shift; exec \"\$@\" > \"\$output\""
    }
}
