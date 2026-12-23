# termux-sync Replacement Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the bundled `termux-backup` tool with unmodified upstream `djunekz/termux-sync` v1.4.0 while keeping the in-app Backup screen working through termux-sync's JSON event protocol and confirmation gates.

**Architecture:** Vendor upstream `termux-sync.py` + `LICENSE` byte-identically under `scripts/termux-sync/upstream/`, package them in APK assets with an app-owned bash dispatcher, and verify their SHA-256 in Gradle and a Robolectric asset test. Keep the hidden `TermuxSession` runner: redirect `--json-events` stdout to `~/.config/termux-sync/events.jsonl`, parse protocol v2 in the domain layer, write restore gate confirmations to session stdin, and kill the process group on cancel. Read local status/list from termux-sync's `config.json`/`manifest.json`; use CLI `list --json-events` for remote backends; add a dependency probe/install card for Python + rich.

**Tech Stack:** Kotlin, Jetpack Compose, Robolectric/JUnit4, Gradle/AGP, Bash dispatcher, Python 3.10+ (upstream termux-sync), Android hidden terminal session.

**Spec:** `docs/specs/2026-12-23-termux-sync-replacement-design.md`

## Global Constraints

- **Upstream is untouched.** `scripts/termux-sync/upstream/termux-sync.py` must match SHA-256 `17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214`; `upstream/LICENSE` must match `b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3`. Never edit, patch, format or regenerate files under `upstream/`; app code lives beside `upstream/`.
- No changes to package identity (`com.termux`), companion-app constants, supported ABI (`arm64-v8a` only), Java 21 target, or Gradle wrapper/toolchain versions.
- Layering (`LayeringTest`): `domain` imports no Android/AndroidX/`ui`/`data`; `data` imports no Compose/`ui`; `ui` imports no activity/service/application/installer and does not touch `SharedPreferences`.
- Commits use Conventional Commits with exact capitalized types (`Added`, `Changed`, `Removed`, `Fixed`, `Security`), present-tense description, and must be GPG-signed (`git commit -S`; run `sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"`; verify `git verify-commit HEAD`).
- No migration of old `~/.config/termux-backup` config or `/sdcard/termux-backups` backups. Old `scripts/termux-backup/` tree is deleted; no old script tests remain in CI.
- SAF export/import/share operate only on local-backend backup directories; remote backends rely on termux-sync's own upload/download through the CLI. SAF/share actions are hidden/disabled when `status.backend != "local"`.
- UI strings stay in `app/src/main/res/values/strings.xml` (no new translation files). User input never becomes a shell string; argv arrays only.
- Upstream `--json-events` is stdout-only; stderr remains human output/transcript. Protocol version > 2 must be reported unsupported, never parsed by guesswork.
- Kotlin `:app` compiles as one unit, so replacing shared domain APIs and their only consumers is one atomic task (Task 2); its tests compile and pass at the end of that task. Do not split it into broken intermediate commits.

## Review Focus

- A restore process killed/exited while waiting at `RESTORE` or `AUTORUN` must become a failure/cancel state, never leave a stuck busy screen or stale lock; declined gate exits 0 but shows Cancelled (tested in Task 2 ViewModel/parser tests).
- Reopening the screen while a restore is waiting at a gate must show the correct dialog once, and confirming must reach the attached hidden session by pid; cancelling must kill the Python process group, not just bash (Task 2 runner + gate-derivation tests).
- Missing/corrupt `config.json` must fall back to termux-sync defaults without crashing; remote backend must not show a fake local root or leak tokens/repo credentials (Task 2 snapshot + ViewModel/UI tests).
- SAF import of a directory whose `manifest.name` differs from the chosen destination must rewrite the staged manifest name so CLI list/delete/restore agree; checksum mismatch/missing archive/free-space failure must leave no partial directory (Task 2 SAF tests).
- Missing Python/rich must disable CLI actions while local status/list/export/share remain usable; install cancellation or failure must clear busy/installing state and leave the dependency card actionable (Task 2 dependency + ViewModel/UI tests).

---

### Task 1: Vendor upstream termux-sync and package assets

**Files:**
- Create: `scripts/termux-sync/upstream/termux-sync.py` (byte copy of upstream v1.4.0)
- Create: `scripts/termux-sync/upstream/LICENSE` (byte copy of upstream v1.4.0)
- Create: `scripts/termux-sync/UPSTREAM.md`
- Create: `scripts/termux-sync/termux-sync` (app-owned bash dispatcher)
- Delete: `scripts/termux-backup/` (entire directory)
- Modify: `app/build.gradle` (`syncBackupAssets` around lines 185–220)
- Modify: `.github/workflows/run_tests.yml` (remove `shell` job old shellcheck/run steps)
- Create test: `app/src/test/java/com/termux/app/data/backup/BackupAssetsTest.kt`

**Interfaces:**
- Produces APK assets under `termux-sync/`: `termux-sync.py`, `LICENSE`, `termux-sync` (dispatcher), `VERSION` containing `1.4.0\n`.
- Produces `scripts/termux-sync/upstream/termux-sync.py` and `LICENSE` for build hash pinning.
- Dispatcher behaviour: `#!/data/data/com.termux/files/usr/bin/bash`; resolves `prefix="${PREFIX:-/data/data/com.termux/files/usr}"`; `exec "$prefix/bin/python3" "$prefix/lib/termux-sync/termux-sync.py" "$@"`.

- [ ] **Step 1: Copy pinned upstream files and write provenance/dispatcher**

Run from repo root, verify hashes immediately:
```bash
mkdir -p scripts/termux-sync/upstream
curl -fsSL https://raw.githubusercontent.com/djunekz/termux-sync/v1.4.0/termux-sync.py -o scripts/termux-sync/upstream/termux-sync.py
curl -fsSL https://raw.githubusercontent.com/djunekz/termux-sync/v1.4.0/LICENSE -o scripts/termux-sync/upstream/LICENSE
printf '%s  %s\n' 17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214 scripts/termux-sync/upstream/termux-sync.py b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3 scripts/termux-sync/upstream/LICENSE | sha256sum -c -
```
Write `UPSTREAM.md` recording repo `https://github.com/djunekz/termux-sync`, tag `v1.4.0`, commit `482afa7190e72027703815c4cb6db9df4923c91f`, both hashes, and "files are copied byte-identically; upgrade by replacing both files and updating hashes/version, never by editing in place". Write the dispatcher above and `chmod +x scripts/termux-sync/termux-sync`. Delete `scripts/termux-backup`.

- [ ] **Step 2: Update Gradle asset task and CI**

In `app/build.gradle` point `backupToolSource` at `rootProject.file("scripts/termux-sync")`; copy `upstream/termux-sync.py`, `upstream/LICENSE`, and `scripts/termux-sync/termux-sync` into `termux-sync/`; in `doLast` verify both SHA-256 values with `java.security.MessageDigest`, fail `GradleException` on mismatch, read `VERSION = "..."` from `upstream/termux-sync.py`, fail if missing, and write `VERSION` with trailing newline. Keep declared generated `VERSION` output. In `.github/workflows/run_tests.yml` remove the `shell` job.

- [ ] **Step 3: Add asset-pin test**

Create `BackupAssetsTest` as a Robolectric test using `RuntimeEnvironment.getApplication().assets`; assert:
```kotlin
assertEquals("17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214", sha256("termux-sync/termux-sync.py"))
assertEquals("b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3", sha256("termux-sync/LICENSE"))
assertEquals("1.4.0\n", readText("termux-sync/VERSION"))
assertTrue(readText("termux-sync/termux-sync").contains("termux-sync.py"))
assertTrue(readText("termux-sync/termux-sync").contains("python3"))
```

- [ ] **Step 4: Run test to verify failure then pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.backup.BackupAssetsTest"`
Expected before Gradle change: asset-not-found failure. After change: PASS.

- [ ] **Step 5: Commit**

```bash
git add scripts/termux-sync app/build.gradle .github/workflows/run_tests.yml app/src/test/java/com/termux/app/data/backup/BackupAssetsTest.kt scripts/termux-backup
git commit -S -m "Added(backup): Vendor upstream termux-sync 1.4.0"
```

---

### Task 2: Atomic backend migration (domain, data, ViewModel, Compose UI)

**Files:**
- Create: `app/src/main/java/com/termux/app/data/backup/BackupDependencyChecker.kt`
- Modify: `app/src/main/java/com/termux/app/domain/backup/BackupCommand.kt`
- Modify: `app/src/main/java/com/termux/app/domain/backup/BackupProgress.kt`
- Modify: `app/src/main/java/com/termux/app/domain/backup/BackupSummary.kt`
- Modify: `app/src/main/java/com/termux/app/domain/backup/SafBackupManifest.kt`
- Modify: `app/src/main/java/com/termux/app/domain/backup/SafBackupName.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupDefaults.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupScriptProvisioner.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupSessionRunner.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupRunner.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupSessionClient.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupSnapshotReader.kt`
- Modify: `app/src/main/java/com/termux/app/data/backup/SafBackupTransfer.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxService.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupStrings.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupViewModel.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupDialogs.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/CreateBackupCard.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/AndroidBackupStrings.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Tests: modify all tests under `app/src/test/java/com/termux/app/{domain,data,ui}/backup/` listed below; delete `domain/backup/BackupSummaryTest.kt`; create `BackupDefaultsTest.kt`, `BackupDependencyCheckerTest.kt`.

**Interfaces:**

Domain:

```kotlin
sealed interface BackupCommand {
    val subcommand: String
    fun argv(): List<String>
    data class Backup(val label: String?) : BackupCommand
    data class Restore(val name: String) : BackupCommand
    data class Delete(val name: String) : BackupCommand
    data object ListBackups : BackupCommand
    companion object {
        const val LABEL_MAX_LENGTH = 48
        fun labelError(label: String): String?
    }
}
// argv(): Backup -> ["backup", (--label label)?, "--json-events"]
// Restore -> ["restore","--name",name,"--json-events"]
// Delete -> ["delete","--name",name,"--yes","--json-events"]
// ListBackups -> ["list","--json-events"]
```
Label validation: `[A-Za-z0-9._-]+`, nonempty, ≤48.

```kotlin
enum class BackupStage(val wire: String) {
    PACKAGES("packages"), ARCHIVE("archive"), MANIFEST("manifest"), UPLOAD("upload"),
    METADATA("metadata"), DOWNLOAD("download"), VERIFY("verify"),
    EXTRACT_HOME("extract:home"), EXTRACT_ETC("extract:usr_etc"), CLEANUP("cleanup");
    companion object { fun fromWire(value: String): BackupStage? }
}
enum class ConfirmationGate { RESTORE, AUTORUN }
data class RestorePlan(val name: String, val date: String, val label: String, val storage: String,
    val packages: Int, val toInstall: Int?, val alreadyInstalled: Int?, val deviceOnly: Int?,
    val diffAvailable: Boolean, val sizeBytes: Long, val backupVersion: String, val currentVersion: String)
data class BackupError(val message: String, val hint: String, val exitCode: Int)
data class BackupResult(val command: String = "", val ok: Boolean = true, val name: String = "",
    val sizeBytes: Long = 0, val packages: Int = 0, val packagesInstalled: Int = 0,
    val packagesFailed: List<String> = emptyList(), val archives: Int = 0,
    val archivesFailed: List<String> = emptyList(), val storage: String = "",
    val verified: Boolean? = null, val warnings: Boolean = false,
    val restartRequired: Boolean = false, val deleted: Boolean = false, val count: Int = 0)
sealed interface BackupRunState {
    data object Idle : BackupRunState
    data class Running(val command: String, val stage: BackupStage?, val stageLabel: String? = null) : BackupRunState
    data class Finished(val command: String, val exitCode: Int, val ok: Boolean, val cancelled: Boolean = false) : BackupRunState
    data object Interrupted : BackupRunState
    data class Unsupported(val version: Int) : BackupRunState
}
data class BackupProgress(val state: BackupRunState, val plan: RestorePlan? = null,
    val autorunFiles: List<String> = emptyList(), val pendingGate: ConfirmationGate? = null,
    val result: BackupResult? = null, val error: BackupError? = null,
    val cancelledReason: String? = null, val entries: List<BackupEntry> = emptyList())
object BackupProgressParser { fun parse(text: String): BackupProgress; fun parseFile(file: File): BackupProgress }
```
`BackupProgress.EMPTY`. Remove `BackupPhase`, old `BackupProgress` fields, `BackupKind`, all `BackupJson` result classes/methods.

Parser rules: parse JSONL v2; ignore unknown fields/events and corrupt/partial lines; line may contain multiple objects (JSONTokener loop); `"v"` > 2 returns `BackupProgress(BackupRunState.Unsupported(v))`; no `v` field tolerated as absent; events:
- `start`: `Running(command, null)`.
- `stage`: `Running(command, BackupStage.fromWire(id), label)`; after `plan` any stage or `verify` marks RESTORE advanced; after `autorun` any stage id `extract:*`/`packages`/`cleanup` marks AUTORUN advanced.
- `plan`: parse `RestorePlan` (versions object `backup`/`current`, optional diff counts when `diff_available`; defaults empty/0/false).
- `package_diff`, `progress`, `log`: ignored.
- `autorun`: files list.
- `backup`: append `BackupEntry(name,date,label,packages,size,version,compression)` from list events.
- `result`: parse `BackupResult`, state `Finished(command, 0, true)` (command from start, or result.command if present).
- `error`: parse `BackupError(message,hint,exit_code)`, state `Finished(command, exitCode, false)`.
- `cancelled`: reason `declined` -> `Finished(command, 0, false, cancelled = true)`; other -> exit 130; store reason; `ok = false`.
After loop, pending gate only while Running: plan != null && !restoreAdvanced -> RESTORE; else autorunFiles nonempty && !autorunAdvanced -> AUTORUN. Terminal events clear pending gate.

Summary models:
```kotlin
data class BackupEntry(val name: String, val createdAt: String, val sizeBytes: Long, val packages: Int,
    val label: String = "", val version: String = "", val compression: String = "")
data class BackupList(val root: String, val entries: List<BackupEntry>)
data class BackupStatus(val backend: String, val target: String, val writable: Boolean?,
    val storageAccess: Boolean?, val backups: Int, val compression: String, val keep: Int,
    val freeSpaceBytes: Long?)
```

Snapshot reader:
```kotlin
data class BackupSyncConfig(val storage: String, val localPath: File, val gdriveFolderId: String,
    val githubRepo: String, val githubBranch: String, val compression: String, val maxBackups: Int)
open class BackupSnapshotReader(private val defaultRoot: File, private val configFile: File,
    private val homeDir: File, private val freeSpace: (File) -> Long) {
    open fun config(): BackupSyncConfig
    open fun list(): BackupList?   // null when storage != "local"
    open fun status(backups: Int): BackupStatus
}
```
Defaults: storage `local`, localPath `defaultRoot`, compression `gz`, maxBackups `5`, empty remote fields; missing/invalid JSON uses defaults; `~`/`~/...` expanded against `homeDir`, relative against `homeDir`. Local list: dirs with manifest object containing files object, packages array, safe `name` equal to directory name; createdAt date or `"unknown"`, size sum nonnegative numeric `files[*].size` (ignore boolean/negative), packages array length, label/version/compression strings; sorted name descending. Local status(backups): backend `local`, target localPath path, writable dir&&canWrite, storageAccess writable || parent.canWrite, freeSpace probe (root if dir else parent ?: root) default 0. Remote status: backend storage; github target `"$githubRepo ($githubBranch)"` (or `"GitHub"` if repo empty), gdrive target `gdriveFolderId.ifEmpty { "(root)" }`; writable/storageAccess/freeSpace null.

Provisioning defaults:
```kotlin
object BackupDefaults {
    val homeDir: File; val configDir: File; val rootDir: File; val configFile: File
    val eventsFile: File; val lockFile: File; val transferStateFile: File
    val pythonPath: File; val scriptInstallDir: File; val dispatcherPath: File
    val scriptPath: File; val scriptBinLink: File
    const val pollIntervalMs = 500L
}
```
Paths: `homeDir=TermuxConstants.TERMUX_HOME_DIR_PATH`, `configDir=~/.config/termux-sync`, `rootDir=~/termux-backups`, `configFile=configDir/config.json`, `eventsFile=configDir/events.jsonl`, `lockFile=configDir/run.lock`, `transferStateFile=configDir/transfer.json`, `pythonPath=$PREFIX/bin/python3`, `scriptInstallDir=$PREFIX/lib/termux-sync`, `dispatcherPath=scriptInstallDir/termux-sync`, `scriptPath=scriptInstallDir/termux-sync.py`, `scriptBinLink=$PREFIX/bin/termux-sync`.

Provisioner: `ApkAssetSource.files()` returns flat `context.assets.list("termux-sync")`; `read` opens `termux-sync/$path`. Provisioner assets `termux-sync.py`, `termux-sync`, `LICENSE`, `VERSION`; `.app-version` marker; `isCurrent` requires version match + executable dispatcher + existing `termux-sync.py`; only dispatcher executable (mode 700); atomic staging/swap/INSTALL_LOCK unchanged. After success/up-to-date repair, best-effort cleanup: legacy dir `File(installDir.parentFile,"termux-backup")` delete recursively only if it contains `.app-version`; legacy bin `File(binLink.parentFile,"termux-backup")` delete only if symlink whose normalized target equals `File(legacyDir,"termux-backup").toPath()`; never delete regular files/unmarked dirs.

Runner/confirmations:
```kotlin
interface BackupSessionRunner {
    val state: StateFlow<BackupProgress>
    fun refresh(): BackupProgress
    fun attach(): BackupProgress
    fun start(command: BackupCommand, releaseSession: (TerminalSession) -> Unit = {},
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?): StartResult
    fun cancel()
    fun ownsRun(): Boolean = true
    fun canCancel(): Boolean = ownsRun()
    suspend fun awaitResult(timeoutMs: Long = AWAIT_TIMEOUT_MS): String?
    fun sweepStaleLock()
    fun sendConfirmation(token: String): Boolean
    fun exitStatus(): Int?
    fun startDependencyInstall(releaseSession: (TerminalSession) -> Unit = {},
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?): StartResult
    companion object { const val AWAIT_TIMEOUT_MS: Long = 3_600_000L }
}
class BackupRunner(
    private val configDir: File, private val pythonPath: File, private val scriptPath: File,
    private val pidAlive: (Int) -> Boolean = ::defaultPidAlive,
    private val pidStart: (Int) -> String? = ::defaultPidStart,
    private val signalGroup: (Int) -> Unit = ::defaultSignalGroup,
    private val writeToPid: (Int, ByteArray) -> Boolean = { _, _ -> false },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : BackupSessionRunner
```
- `eventsFile = configDir/events.jsonl`; `start` clears it, writes provisional lock `RunLock(command.subcommand, 0, now, null)`, starts hidden bash with args `["-c", "events=\"\$1\"; shift; exec \"\$@\" > \"\$events\"", "_", eventsFile.path, pythonPath.path, scriptPath.path] + command.argv()`, records shell pid/start time in lock, polling unchanged. `refresh()` parses events file; dead pid with Running -> Interrupted; stale-lock sweep unchanged.
- Owned/attached cancel calls `signalGroup(pid)` (default `Os.kill(-pid, OsConstants.SIGKILL)`), waits pid gone, deletes events/lock as current code does. Keep `keepsPolling(ownsRun, runFinished, state)` semantics updated for `Finished`/`Unsupported`: owned polls until session done; attached polls only while `Running`.
- `sendConfirmation(token)`: allow only `"RESTORE"`, `"AUTORUN"`, `"CANCEL"`; line `{"confirm":"TOKEN"}\n`; owned session writes via `TerminalSession.write(bytes, 0, size)`; attached live lock calls `writeToPid(lock.pid, bytes)`; false otherwise.
- `startDependencyInstall`: clears events file, lock command `"install-dependencies"`, bash args `["-c", "pkg install -y python python-pip && python3 -m pip install rich"]`, same start/pid/lock/polling lifecycle; no protocol events.
- `BackupSessionClient` records `exitStatus: Int?` from `finishedSession.exitStatus` on finish; runner `exitStatus()` returns active/last client exit status.
- `TermuxService` adds `@Synchronized fun writeToHiddenSession(shellPid: Int, data: ByteArray): Boolean` writing to matching hidden `TermuxSession` terminal.

Dependency checker:
```kotlin
sealed interface DependencyStatus {
    data object Ready; data object MissingPython; data object MissingRich
    data class Failed(val message: String)
}
fun interface RichProbe { fun importsRich(python: File): Boolean }
class BackupDependencyChecker(private val pythonPath: File, private val richProbe: RichProbe) {
    fun check(): DependencyStatus
}
class ProcessRichProbe : RichProbe
```
Check: python missing/not executable -> MissingPython without probing; probe true -> Ready; false -> MissingRich; exception -> Failed(message). `ProcessRichProbe` runs `[python.path, "-c", "import rich"]`, sets `HOME`, `PREFIX`, `TMPDIR`, `LD_LIBRARY_PATH` from Termux paths, redirects error stream, 5-second timeout destroys process, returns exit 0.

SAF:
```kotlin
data class SafArchiveEntry(val name: String, val sha256: String, val size: Long)
data class SafManifest(val name: String, val createdAt: String?, val archives: List<SafArchiveEntry>)
object SafBackupManifest { fun parse(text: String): SafManifest } // throws InvalidBackupException
object SafBackupName {
    fun sanitize(displayName: String): String
    fun destination(manifestName: String?, manifestDate: String?, now: Instant): String
    fun collision(base: String, taken: Set<String>): String
}
```
Manifest parse: JSON object; `files` object with at least one entry; each entry object with safe basename `archive`, `checksum` `[0-9a-f]{64}`, nonnegative integer non-boolean `size`; `packages` array of strings; optional string `name`/`date`; unknown keys allowed. `destination`: safe plain manifestName (nonempty, not `.`/`..`, no `/` or `\`) preserved, else `termux_backup_yyyyMMdd_HHmmss` from date/now. Transfer: export verifies each archive SHA-256 while copying archives + `manifest.json` + `packages.txt` if present into existing-safe destination; import reads manifest/archives + optional packages.txt, validates checksums, checks free space (archive sizes + 5%), staging dir, collision suffix; if final destination name differs from manifest name, write staged manifest with `"name"` set to final destination; return final name; failure/cancel deletes staging. Export destination existing refuses. No `SHA256SUMS`.

UI state/strings:
```kotlin
data class BackupUiState(
    val loading: Boolean = true, val provision: ProvisionResult? = null,
    val status: BackupStatus? = null, val entries: List<BackupEntry> = emptyList(),
    val busy: Boolean = false, val message: String? = null, val messageIsError: Boolean = true,
    val run: BackupProgress? = null, val dependency: DependencyStatus? = null,
    val installingDependencies: Boolean = false, val restorePlan: RestorePlan? = null,
    val autorunFiles: List<String>? = null, val confirmDelete: BackupEntry? = null,
    val result: RunResult? = null, val restartRequired: Boolean = false,
    val transfer: TransferState? = null, val canCancelRun: Boolean = false,
)
sealed interface RunResult { Success(summary); Partial(summary); Failure(exitCode, lastError); Cancelled }
interface BackupStrings {
    fun transferRunning(): String
    fun created(name: String?, size: String?, packages: Int?): String
    fun restored(name: String?): String
    fun restoredPartial(name: String?, packagesFailed: Int, archivesFailed: Int): String
    fun deleted(name: String?): String
    fun commandFailed(): String
    fun done(): String
    fun readFailed(): String
    fun unsupportedProtocol(version: Int): String
    fun phase(stage: BackupStage): String
}
class BackupViewModel(
    provisioner: BackupProvisioner, snapshot: BackupSnapshotReader,
    dependencies: BackupDependencyChecker, runner: BackupSessionRunner,
    startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    async: (suspend () -> Unit) -> Unit, strings: BackupStrings,
    releaseSession: (TerminalSession) -> Unit = {},
)
```
ViewModel methods: `open`, `refreshList`, `start(command)`, `onRestore(entry)` (starts Restore), `onConfirmRestore()`, `onDeclineRestore()`, `onConfirmAutorun()`, `onDeclineAutorun()`, `onDelete(entry)`, `onConfirmDelete(entry)`, `onDismissDialog()`, `onRestartHandled()`, `cancel()`, `reinstallScript()`, `onTransfer(transfer)`, `onProgress(progress)`, `retry()`, `onInstallDependencies()`.
Behaviour: open provisions then probes dependencies (catch -> `Failed`), then loads: local uses `snapshot.list()`/`status(entries.size)`; remote if Ready runs `BackupCommand.ListBackups` through runner and uses parsed entries + `snapshot.status(entries.size)`, else empty entries. Gate handling: `handledGate` reset per command; on plan gate set `restorePlan`; on autorun gate set `autorunFiles`; confirm/decline send confirmations via runner (`RESTORE`/`AUTORUN`/`CANCEL`), set handled, clear dialog; send failure sets error message and leaves dialog visible. Terminal `Finished` mapping: cancelled -> Cancelled; error -> Failure(exitCode, message + optional hint); result -> Backup/Restore/Delete summary; restore `warnings` -> Partial using `restoredPartial(name, packagesFailed.size, archivesFailed.size)`; restartRequired = result.restartRequired; Unsupported -> Failure(2, unsupportedProtocol); no terminal event -> Failure(exitStatus ?: 1, last transcript line or commandFailed). After finish reload all. Remove verify/prune/undo/safety/partialSuccess/verified flows and automatic verify. `onInstallDependencies`: guard busy/transfer/dependency; set busy/installing, start install, await, re-probe, success reload all, failure message; always clear busy/installing. `cancel` clears installing and re-probes after cancel.

Compose/actions:
```kotlin
data class BackupActions(
    val onCreate: (BackupCommand.Backup) -> Unit,
    val onRestore: (BackupEntry) -> Unit,
    val onConfirmRestore: () -> Unit,
    val onDeclineRestore: () -> Unit,
    val onConfirmAutorun: () -> Unit,
    val onDeclineAutorun: () -> Unit,
    val onDelete: (BackupEntry) -> Unit,
    val onExport: (BackupEntry) -> Unit,
    val onShare: (BackupEntry) -> Unit,
    val onConfirmDelete: (BackupEntry) -> Unit,
    val onDismissDialog: () -> Unit,
    val onCancelTransfer: () -> Unit,
    val onImport: () -> Unit,
    val onCancel: () -> Unit,
    val onRetry: () -> Unit,
    val onReinstallScript: () -> Unit,
    val onGrantStorage: () -> Unit,
    val onInstallDependencies: () -> Unit,
    val onRestart: () -> Unit,
    val onRestartHandled: () -> Unit,
)
```
`BackupScreen` shows `DependencyCard` (missing/failed text, install button/disabled while installing/busy); `CreateCard` label-only; `StatusCard` backend/target labels and local-only writable/free space/shared access/warning/grant; `RunningCard` phase from `Running.stage` via strings.phase (stageLabel optional ignored); `EntryCard` gets `transfersEnabled = status?.backend == "local"` hiding/disabling Export/Share for remote; overflow Export/Share/Delete only; header Import only when local; remove Prune/Verify/Undo/kind/safety UI. `RestorePlanDialog` shows title/name/date/size/packages and diff counts/labels when diffAvailable, warning, Confirm -> onConfirmRestore, dismiss/Cancel -> onDeclineRestore. `AutorunDialog` scrollable file list + warning, Confirm -> onConfirmAutorun, dismiss/Cancel -> onDeclineAutorun. Keep delete/restart/leave dialogs and transfer card. Activity builds runner with `pythonPath`/`scriptPath`, `writeToPid={ pid, data -> service?.writeToHiddenSession(pid, data) ?: false }`, snapshot with `homeDir`, checker with `ProcessRichProbe`; SAF pickers/share use `File(status.target)` and only when backend local.

Strings: remove obsolete old phase/verify/prune/undo/safety/kind/keep/include/exclude/restore-safety-packages strings; add `backup_restored_partial`, `backup_unsupported_protocol`, `backup_phase_{packages,archive,manifest,upload,metadata,download,verify,extract_home,extract_etc,cleanup}`, `backup_status_backend_label`, `backup_status_target_label`, `backup_dependencies_missing_python`, `backup_dependencies_missing_rich`, `backup_dependencies_failed`, `backup_install_dependencies_action`, `backup_dependencies_installing`, `backup_restore_plan_confirm_action`, `backup_restore_plan_packages`, `backup_restore_plan_to_install`, `backup_restore_plan_already_installed`, `backup_restore_plan_device_only`, `backup_autorun_dialog_title`, `backup_autorun_dialog_message`, `backup_autorun_confirm_action`. Keep required old base strings (`backup_created*`, `backup_restored`, `backup_restored_detail`, `backup_deleted*`, `backup_command_failed`, `backup_done`, `backup_read_failed`, `backup_restore_dialog_title`, `backup_restore_targets`, `backup_restore_action`, `backup_cancel_action`, `backup_delete_*`, `backup_restart_*`, `backup_result_failure`, `backup_invalid_label`, `backup_sdcard_warning`, `backup_transfer_running`, `backup_phase_running`, `backup_packages_value`, `backup_yes/no`, `backup_label_hint`, `backup_create_*`, `backup_list_header`, `backup_empty`, `backup_entry_actions`, `backup_more_actions`, `backup_refresh_action`, `backup_import/export/share/delete/reinstall/grant_storage_*`, `backup_directory_label`, `backup_writable_label`, `backup_storage_label`, `backup_free_space_label`, `backup_count_label`, `backup_storage_missing`, `backup_unknown_value`). `AndroidBackupStrings` implements new interface mapping stages to new phase resources; `backup_invalid_label` remains the label rule.

- [ ] **Step 1: Write the new/updated tests first**

Update/rewrite tests with these concrete cases:
- `BackupCommandTest`: exact argv assertions above + label validation.
- `BackupProgressTest`: parser v2 start/stage/result, error message/hint/exit, cancelled declined (exit 0, cancelled true) vs interrupted (130), plan + package_diff pending RESTORE and plan fields/diff absent, stage/verify clears RESTORE, autorun files -> AUTORUN, empty autorun no gate, extract stage clears AUTORUN, list backup events order/fields, unknown fields/events and partial/concat lines, v3 -> `Unsupported(3)`.
- Delete `BackupSummaryTest` old JSON parsing tests.
- `BackupSnapshotReaderTest`: config defaults/missing/invalid, `~` expansion using injected home, manifest validation/skip mismatched name/bad shape, fields/order/size/packages/label/version/compression, local status writable/storageAccess/freeSpace/keep/compression/count, remote github/gdrive `list()==null` and target/backend/null local fields.
- `BackupDefaultsTest`: exact default paths as above; `BackupScriptProvisionerTest`: flat asset source `VERSION/termux-sync.py/termux-sync/LICENSE`, dispatcher mode 700/link, version skip/force, missing link repair, failed swap cleanup, legacy cleanup removes marked dir + symlink only and preserves unmarked dir/regular file.
- `BackupRunnerTest`/`BackupRunnerLifecycleTest`: constructor with pythonPath/scriptPath/signalGroup; dispatch captures bash `-c` args with events path/python/script/command argv; clears events file; v2 refresh + Unsupported; stale/live locks/poll lifecycle; attached `sendConfirmation` uses injected `writeToPid` with exact JSON line bytes and rejects invalid token/no lock; cancel invokes signalGroup with pid for owned/attached; `startDependencyInstall` captures bash command/lock; exitStatus after client finish; cancel/await/close lifecycle.
- `BackupDependencyCheckerTest`: missing/non-executable -> MissingPython, probe false -> MissingRich, true -> Ready, throw -> Failed(message).
- `SafBackupManifestTest`: valid manifest fields; reject invalid JSON/missing or empty files/unsafe archive/bad checksum/negative or boolean size/non-string packages; unknown keys allowed.
- `SafBackupNameTest`: safe manifest name preserved; missing/unsafe name synthesized from date/now; collision suffix.
- `SafBackupTransferTest`: manifest-based fixtures; export copies arrays/metadata and verifies checksum, mismatch deletes dir, existing destination refuses, indeterminate progress; import verifies/copies, returns manifest name; mismatch/missing manifest/archive/unsafe entry/free-space/cancel leaves no partial dir; collision suffix rewrites staged manifest `name`; SHA256SUMS-only rejected.
- `BackupViewModelTest`: fake runner implements new methods; open loads local entries + Ready; missing dependency keeps local list and no CLI starts; install dependencies transitions MissingPython -> Ready and reloads; install failure shows transcript error; backup result summary/no verify; restore plan gate opens dialog once, confirm sends RESTORE, second same plan ignored; autorun confirm/decline sends AUTORUN/CANCEL; declined restore -> Cancelled not Failure/restart; warnings -> Partial + restart; error message/hint; unsupported protocol failure; remote backend lists via CLI + status no local fields; remote list blocked when dependency missing; confirmation write failure reports error and keeps dialog; attached finish reloads; snapshot failure retry.
- `BackupScreenComponentsTest`: create label-only (old toggles/chips gone); dependency card missing/failed + install callback; restore plan dialog shows diff + confirm/decline callbacks; autorun dialog lists files + confirm/decline callbacks; partial result no Undo; remote status hides local fields and disables export/share/import; no Prune/Verify controls; delete/restart dialogs still work. `AndroidBackupStringsTest`: all stages unique/nonblank/no `_`; new restoredPartial/unsupportedProtocol methods map to resources.

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.backup.*" --tests "com.termux.app.data.backup.*" --tests "com.termux.app.ui.backup.*"`
Expected: compile failures from old API / missing new tests/classes.

- [ ] **Step 3: Implement domain layer**

Implement `BackupCommand`, `BackupProgress` + parser, `BackupSummary` models, `SafBackupManifest`, `SafBackupName` exactly as Interfaces. Remove obsolete old domain classes (`BackupPhase`, `BackupKind`, `BackupJson` and old result classes).

- [ ] **Step 4: Implement data layer**

Implement `BackupDefaults`, `BackupScriptProvisioner` + `ApkAssetSource`, `BackupSnapshotReader` + `BackupSyncConfig`, `BackupDependencyChecker` + `ProcessRichProbe`, `BackupSessionRunner`/`BackupRunner`/`BackupSessionClient`, `TermuxService.writeToHiddenSession`, `SafBackupTransfer`. Keep `BackupTransferCoordinator`/`BackupTransfer`/`SafDocumentTree` contracts; update only references to changed defaults/status names. Ensure `BackupDefaults.pollIntervalMs` remains used by runner.

- [ ] **Step 5: Implement UI layer and resources**

Implement `BackupState`, `BackupStrings`, `BackupViewModel`, `BackupActivity`, Compose `BackupScreen`/`BackupDialogs`/`CreateBackupCard`/`AndroidBackupStrings`, update `strings.xml` as listed. Wire new runner/snapshot/checker constructors and new actions. Ensure dialogs/composition roots don't touch SharedPreferences; keep `BackupArchive` unchanged.

- [ ] **Step 6: Run all backup tests and full app unit tests**

Run:
```bash
./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.backup.*" --tests "com.termux.app.data.backup.*" --tests "com.termux.app.ui.backup.*"
./gradlew :app:testDebugUnitTest
```
Expected: PASS. Fix compile/reference errors across other tests (e.g., settings entry tests) rather than skipping.

- [ ] **Step 7: Commit**

```bash
git add app/src/main app/src/test/java/com/termux/app scripts/termux-sync
git commit -S -m "Changed(backup): Replace termux-backup with termux-sync backend"
```
(Stage only the files listed in this task plus any other test references required to compile; do not stage Task 3 docs here.)

---

### Task 3: Documentation, ledger/manual checks and final verification

**Files:**
- Modify: `README.md` (Backup and restore section)
- Modify: `docs/ledger/outstanding-work.md`
- Modify: `docs/ledger/manual-checks.md`
- Modify: `docs/specs/2026-12-23-termux-sync-replacement-design.md` only if implementation changed an approved detail (e.g., clarify SAF local-only), preserving approval record.

- [ ] **Step 1: Update docs**

README: replace `scripts/termux-backup` text with termux-sync v1.4.0 upstream link/license, APK assets/provision paths, Python/rich install behaviour, `termux-sync setup` for remote/advanced config, restore `RESTORE`/`AUTORUN` gates, SAF local-only, dropped verify/prune/safety/old-backup migration. Ledger: add `5.8` entry stating replacement done, upstream pinned hashes, local-only SAF, old backups not migrated, remote config in terminal, and remaining limitations inherited from upstream. Manual checks: append next numbered section after `## 64` with unchecked checks for dependency install, local backup/list/restore gates (decline + accept autorun), cancel/attach restore gate, remote backend list, SAF export/import/collision/share.

- [ ] **Step 2: Run full verification**

```bash
./gradlew test
./gradlew :app:lint
sha256sum -c <(printf '%s  %s\n' 17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214 scripts/termux-sync/upstream/termux-sync.py b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3 scripts/termux-sync/upstream/LICENSE)
git diff --name-only -- scripts/termux-sync/upstream
grep -rn "termux-backup\|BackupPhase\|BackupJson\|SHA256SUMS\|safety_pre_restore\|backup_verified\|backup_prune\|undoSafety" app/src scripts README.md .github/workflows
```
Expected: all tests/lint PASS; hash check OK; upstream diff empty; grep only historical references in spec/ledger/README provenance text (no live code/UI/CI references).

- [ ] **Step 3: Commit**

```bash
git add README.md docs/ledger/outstanding-work.md docs/ledger/manual-checks.md docs/specs/2026-12-23-termux-sync-replacement-design.md
git commit -S -m "Changed(docs): Document termux-sync replacement"
```
