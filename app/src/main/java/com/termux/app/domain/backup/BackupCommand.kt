package com.termux.app.domain.backup

/**
 * One invocation of the `termux-sync` CLI, modelled as data rather than a process.
 *
 * The command never builds a shell string: [argv] returns the exact element list handed to the
 * Python process, so a label or a name containing spaces stays one argument.
 */
sealed interface BackupCommand {

    /** The CLI subcommand (`backup`, `restore`, `delete` or `list`). */
    val subcommand: String

    /** Arguments after the Python script path; every command ends with `--json-events`. */
    fun argv(): List<String>

    /** Create a backup, optionally carrying a label. */
    data class Backup(val label: String?) : BackupCommand {

        override val subcommand: String = "backup"

        override fun argv(): List<String> = buildList {
            add(subcommand)
            if (!label.isNullOrEmpty()) {
                add("--label")
                add(label)
            }
            add("--json-events")
        }
    }

    /** Restore the named backup. Confirmation gates are written to stdin in events mode. */
    data class Restore(val name: String) : BackupCommand {

        override val subcommand: String = "restore"

        override fun argv(): List<String> = listOf(subcommand, "--name", name, "--json-events")
    }

    /** Delete the named backup; events mode requires `--yes`. */
    data class Delete(val name: String) : BackupCommand {

        override val subcommand: String = "delete"

        override fun argv(): List<String> = listOf(subcommand, "--name", name, "--yes", "--json-events")
    }

    /** List backups from the configured storage backend. */
    data object ListBackups : BackupCommand {

        override val subcommand: String = "list"

        override fun argv(): List<String> = listOf(subcommand, "--json-events")
    }

    companion object {

        /**
         * The label rule the app applies: letters, digits, dot, underscore and dash only, because
         * the label becomes part of the backup directory name.
         */
        private val LABEL_PATTERN = Regex("[A-Za-z0-9._-]+")

        /** Leaves room for the directory prefix and the longest member name in a ustar header. */
        const val LABEL_MAX_LENGTH = 48

        /** Why [label] cannot be used as a backup label, or `null` when it can. */
        fun labelError(label: String): String? =
            if (label.length > LABEL_MAX_LENGTH) {
                "Use at most $LABEL_MAX_LENGTH characters."
            } else if (LABEL_PATTERN.matches(label)) {
                null
            } else {
                "Use letters, digits, dot, underscore or dash."
            }
    }
}
