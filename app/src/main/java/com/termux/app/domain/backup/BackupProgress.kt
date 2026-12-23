package com.termux.app.domain.backup

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** Restore progress stages reported by `termux-sync` events. */
enum class BackupStage(val wire: String) {
    PACKAGES("packages"),
    ARCHIVE("archive"),
    MANIFEST("manifest"),
    UPLOAD("upload"),
    METADATA("metadata"),
    DOWNLOAD("download"),
    VERIFY("verify"),
    EXTRACT_HOME("extract:home"),
    EXTRACT_ETC("extract:usr_etc"),
    CLEANUP("cleanup"),
    ;

    companion object {

        /** The stage named [value] in an event, or `null` for an unknown stage id. */
        fun fromWire(value: String): BackupStage? = entries.firstOrNull { it.wire == value }
    }
}

/** A stdin gate that waits for a JSON confirmation line. */
enum class ConfirmationGate { RESTORE, AUTORUN }

/** The restore plan reported before the first confirmation gate. */
data class RestorePlan(
    val name: String,
    val date: String,
    val label: String,
    val storage: String,
    val packages: Int,
    val toInstall: Int?,
    val alreadyInstalled: Int?,
    val deviceOnly: Int?,
    val diffAvailable: Boolean,
    val sizeBytes: Long,
    val backupVersion: String,
    val currentVersion: String,
)

/** The `error` event payload. */
data class BackupError(val message: String, val hint: String, val exitCode: Int)

/** The `result` event payload, with defaults for fields the command does not use. */
data class BackupResult(
    val command: String = "",
    val ok: Boolean = true,
    val name: String = "",
    val sizeBytes: Long = 0,
    val packages: Int = 0,
    val packagesInstalled: Int = 0,
    val packagesFailed: List<String> = emptyList(),
    val archives: Int = 0,
    val archivesFailed: List<String> = emptyList(),
    val storage: String = "",
    val verified: Boolean? = null,
    val warnings: Boolean = false,
    val restartRequired: Boolean = false,
    val deleted: Boolean = false,
    val count: Int = 0,
)

/** What the event stream says about the current or last run. */
sealed interface BackupRunState {

    /** No run has started, or the events file is missing or empty. */
    data object Idle : BackupRunState

    /** A run is in flight; [stage] is the last stage announced, if any. */
    data class Running(
        val command: String,
        val stage: BackupStage?,
        val stageLabel: String? = null,
    ) : BackupRunState

    /** The run ended with a terminal event; [cancelled] is true for a `cancelled` event. */
    data class Finished(
        val command: String,
        val exitCode: Int,
        val ok: Boolean,
        val cancelled: Boolean = false,
    ) : BackupRunState

    /** The run had no terminal event but its process is gone. Produced by the runner. */
    data object Interrupted : BackupRunState

    /** The producer spoke a newer protocol version than this app understands. */
    data class Unsupported(val version: Int) : BackupRunState
}

/**
 * A parsed event stream: current state, restore plan and auto-run list, pending confirmation
 * gate, terminal payloads and list entries.
 */
data class BackupProgress(
    val state: BackupRunState,
    val plan: RestorePlan? = null,
    val autorunFiles: List<String> = emptyList(),
    val pendingGate: ConfirmationGate? = null,
    val result: BackupResult? = null,
    val error: BackupError? = null,
    val cancelledReason: String? = null,
    val entries: List<BackupEntry> = emptyList(),
) {

    companion object {

        /** The value of a file that cannot be read, or that holds no run. */
        val EMPTY: BackupProgress = BackupProgress(BackupRunState.Idle)
    }
}

/**
 * Parses the JSONL produced by `termux-sync --json-events` (protocol version 2).
 *
 * Unknown fields and unknown event kinds are ignored so later additive changes keep working. A
 * protocol version greater than 2 is reported as [BackupRunState.Unsupported] without guessing.
 */
object BackupProgressParser {

    private const val SUPPORTED_PROTOCOL = 2

    fun parse(text: String): BackupProgress {
        var command = ""
        var running = false
        var stage: BackupStage? = null
        var stageLabel: String? = null
        var plan: RestorePlan? = null
        var autorunFiles: List<String> = emptyList()
        var autorunSeen = false
        var result: BackupResult? = null
        var error: BackupError? = null
        var cancelledReason: String? = null
        var entries = mutableListOf<BackupEntry>()
        var terminal: BackupRunState? = null
        var unsupported: BackupRunState.Unsupported? = null
        var restoreAdvanced = false
        var autorunAdvanced = false
        var planSeen = false

        for (line in text.split('\n')) {
            if (line.isBlank()) continue
            for (event in eventsOf(line)) {
                if (!event.has("v")) continue
                val version = event.optInt("v", 0)
                if (version > SUPPORTED_PROTOCOL) {
                    unsupported = BackupRunState.Unsupported(version)
                    break
                }
                val kind = event.optString("event")
                when (kind) {
                    "start" -> {
                        command = event.optString("command").ifEmpty {
                            if (event.has("name")) "backup" else ""
                        }
                        running = true
                        terminal = null
                        stage = null
                        stageLabel = null
                        plan = null
                        planSeen = false
                        restoreAdvanced = false
                        autorunFiles = emptyList()
                        autorunSeen = false
                        autorunAdvanced = false
                    }

                    "stage" -> {
                        val id = event.optString("id")
                        val mapped = BackupStage.fromWire(id)
                        stage = mapped
                        stageLabel = event.optString("label").takeIf { it.isNotEmpty() }
                        if (running) {
                            if (planSeen) restoreAdvanced = true
                            if (autorunSeen && (id.startsWith("extract:") || id == "packages" || id == "cleanup")) {
                                autorunAdvanced = true
                            }
                        }
                    }

                    "verify" -> {
                        if (planSeen) restoreAdvanced = true
                    }

                    "plan" -> {
                        plan = parsePlan(event)
                        planSeen = true
                    }

                    "autorun" -> {
                        autorunFiles = strings(event.optJSONArray("files"))
                        autorunSeen = true
                    }

                    "backup" -> {
                        entries += BackupEntry(
                            name = event.optString("name"),
                            createdAt = event.optString("date").ifEmpty { "unknown" },
                            sizeBytes = event.optLong("size", 0L),
                            packages = event.optInt("packages", 0),
                            label = event.optString("label"),
                            version = event.optString("version"),
                            compression = event.optString("compression"),
                        )
                    }

                    "result" -> {
                        val parsed = parseResult(event)
                        result = parsed
                        val finishedCommand = command.ifEmpty {
                            event.optString("command").ifEmpty { if (parsed.name.isNotEmpty()) "backup" else "" }
                        }
                        terminal = BackupRunState.Finished(finishedCommand, 0, true)
                        running = false
                    }

                    "error" -> {
                        val parsed = BackupError(
                            message = event.optString("message"),
                            hint = event.optString("hint"),
                            exitCode = event.optInt("exit_code", 1),
                        )
                        error = parsed
                        terminal = BackupRunState.Finished(command, parsed.exitCode, false)
                        running = false
                    }

                    "cancelled" -> {
                        val reason = event.optString("reason")
                        cancelledReason = reason
                        val exitCode = if (reason == "declined") 0 else 130
                        terminal = BackupRunState.Finished(command, exitCode, false, cancelled = true)
                        running = false
                    }
                }
            }
            if (unsupported != null) break
        }

        val state: BackupRunState = when {
            unsupported != null -> unsupported
            terminal != null -> terminal!!
            running -> BackupRunState.Running(command, stage, stageLabel)
            else -> BackupRunState.Idle
        }
        val pendingGate = if (state is BackupRunState.Running) {
            when {
                plan != null && !restoreAdvanced -> ConfirmationGate.RESTORE
                autorunSeen && autorunFiles.isNotEmpty() && !autorunAdvanced -> ConfirmationGate.AUTORUN
                else -> null
            }
        } else {
            null
        }
        return BackupProgress(
            state = state,
            plan = plan,
            autorunFiles = autorunFiles,
            pendingGate = pendingGate,
            result = result,
            error = error,
            cancelledReason = cancelledReason,
            entries = entries,
        )
    }

    /** Parse [file]; a missing or unreadable file is [BackupProgress.EMPTY]. */
    fun parseFile(file: File): BackupProgress {
        val text = runCatching { file.readText() }.getOrNull() ?: return BackupProgress.EMPTY
        return parse(text)
    }

    private fun parsePlan(event: JSONObject): RestorePlan {
        val versions = event.optJSONObject("versions") ?: JSONObject()
        val diff = event.optBoolean("diff_available", false)
        return RestorePlan(
            name = event.optString("name"),
            date = event.optString("date"),
            label = event.optString("label"),
            storage = event.optString("storage"),
            packages = event.optInt("packages", 0),
            toInstall = if (diff && event.has("to_install")) event.optInt("to_install") else null,
            alreadyInstalled = if (diff && event.has("already_installed")) event.optInt("already_installed") else null,
            deviceOnly = if (diff && event.has("device_only")) event.optInt("device_only") else null,
            diffAvailable = diff,
            sizeBytes = event.optLong("size", 0L),
            backupVersion = versions.optString("backup"),
            currentVersion = versions.optString("current"),
        )
    }

    private fun parseResult(event: JSONObject): BackupResult = BackupResult(
        command = event.optString("command"),
        ok = event.optBoolean("ok", true),
        name = event.optString("name"),
        sizeBytes = event.optLong("size", 0L),
        packages = event.optInt("packages", 0),
        packagesInstalled = event.optInt("packages_installed", 0),
        packagesFailed = strings(event.optJSONArray("packages_failed")),
        archives = event.optInt("archives", 0),
        archivesFailed = strings(event.optJSONArray("archives_failed")),
        storage = event.optString("storage"),
        verified = if (event.has("verified") && !event.isNull("verified")) event.optBoolean("verified") else null,
        warnings = event.optBoolean("warnings", false),
        restartRequired = event.optBoolean("restart_required", false),
        deleted = event.optBoolean("deleted", false),
        count = event.optInt("count", 0),
    )

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val values = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val value = array.opt(index)
            if (value is String) values += value
        }
        return values
    }

    /**
     * The JSON objects on one line. A line usually holds exactly one, but a partial append can
     * leave a complete object glued to the next, so read every object the line holds.
     */
    private fun eventsOf(line: String): List<JSONObject> {
        val tokener = JSONTokener(line)
        val events = mutableListOf<JSONObject>()
        while (true) {
            val value = try {
                tokener.nextValue()
            } catch (_: Exception) {
                return events
            }
            if (value is JSONObject) events.add(value)
        }
    }
}
