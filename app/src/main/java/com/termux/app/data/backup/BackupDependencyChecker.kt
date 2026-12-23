package com.termux.app.data.backup

import com.termux.shared.termux.TermuxConstants
import java.io.File
import java.util.concurrent.TimeUnit

/** Availability of termux-sync's Python prerequisites. */
sealed interface DependencyStatus {
    data object Ready : DependencyStatus
    data object MissingPython : DependencyStatus
    data object MissingRich : DependencyStatus
    data class Failed(val message: String) : DependencyStatus
}

/** Runs `import rich` against the given interpreter; injectable for tests. */
fun interface RichProbe {
    fun importsRich(python: File): Boolean
}

/** Checks Python and rich without touching the network. */
class BackupDependencyChecker(
    private val pythonPath: File,
    private val richProbe: RichProbe,
) {

    fun check(): DependencyStatus {
        if (!pythonPath.isFile || !pythonPath.canExecute()) return DependencyStatus.MissingPython
        return try {
            if (richProbe.importsRich(pythonPath)) DependencyStatus.Ready else DependencyStatus.MissingRich
        } catch (e: Exception) {
            DependencyStatus.Failed(e.message ?: "could not check Python dependencies")
        }
    }
}

/** Executes the interpreter with a short timeout using Termux's environment. */
class ProcessRichProbe : RichProbe {

    override fun importsRich(python: File): Boolean {
        val process = ProcessBuilder(python.path, "-c", "import rich")
            .redirectErrorStream(true)
            .apply {
                val prefix = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH)
                environment()["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
                environment()["PREFIX"] = prefix.path
                environment()["TMPDIR"] = File(prefix, "tmp").path
                environment()["LD_LIBRARY_PATH"] = File(prefix, "lib").path
            }
            .start()
        return try {
            if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0
            }
        } finally {
            runCatching { process.inputStream.close() }
        }
    }

    private companion object {
        const val PROBE_TIMEOUT_SECONDS = 5L
    }
}
