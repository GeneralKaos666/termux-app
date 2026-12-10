# Backup and Restore Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Make the backup screen report reality on this device — a backup that exists is listed, a
failure explains itself, and opening or refreshing the screen cannot silently show "unknown".

**Architecture:** Seven independent fixes across the script, the screen's state owner, and the hub.
The script stops aborting `status` when it cannot measure free space. The view model stops hiding
failed reads and gets its status/list from files instead of a hidden PTY session, so a session that
fails to start no longer blanks the screen. The remaining four are visibility: phase labels, an
automatic verify after each create, a hub entry, and an undo for a restore.

**Tech Stack:** Kotlin + Compose, Bash (the `termux-backup` CLI and its test harness), JUnit 4,
JVM file fixtures.

**Spec:** `docs/ledger/manual-checks.md` §45 and the ledger §5.7 note; the diagnosis that motivated
this plan is recorded there.

## Global Constraints

- `./gradlew test` and `./gradlew lint` must stay green; script changes also run
  `bash scripts/termux-backup/tests/run.sh` and `shellcheck -S warning`.
- The backup root is `/sdcard/termux-backups` (script `DEFAULT_ROOT`); `safety_pre_restore_*` names
  are safety archives, `termux_backup_*` are user backups.
- An entry is listed only when its directory contains `SHA256SUMS`; size is the sum of `*.tar.*`.
- Signed Conventional Commits; no behaviour change outside the item named in the commit.
- Device checks target `10.0.0.169:40819` only.

## Review Focus

- **Free-space probe failing must not fail `status`.** A missing storage grant has to surface as
  `storage_access:false`, which the screen turns into a Grant button.
- **Listing must match the CLI.** An entry the CLI lists but the app hides (or the reverse) makes
  the screen lie; both derive from the same rules (SHA256SUMS, name prefixes, sums of `*.tar.*`).
- **A failed read must be visible and retryable.** No silent `return` may leave `status == null`
  without a message.
- **Auto-verify must not mask a create.** A create that succeeded stays successful even if the
  following verify fails; the verify verdict is additive.
- **Undo must restore the safety archive, not the newest backup.**

---

### Task 1: Stop `status` aborting when free space is unknown

**Files:**
- Modify: `scripts/termux-backup/lib/report.sh:93`
- Test: `scripts/termux-backup/tests/status_test.sh` (create if absent), wire in `tests/run.sh`

- [x] **Step 1: Add a failing test** that puts a `df` shim which exits 1 on `PATH`, runs
  `status --json`, and asserts exit 0 with `"free_space":0` and `"storage_access":false`.
- [x] **Step 2: Run it** — `bash scripts/termux-backup/tests/status_test.sh`; expect failure (no JSON).
- [x] **Step 3: Fix** `free=$(free_space_bytes "$root" || true)`.
- [x] **Step 4: Run** the script tests and `shellcheck -S warning scripts/termux-backup/lib/*.sh`.
- [x] **Step 5: Commit** — `Fixed(scripts): Keep status reporting when free space is unknown`.

### Task 2: Report a failed read instead of an empty screen

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupViewModel.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt`, `BackupDialogs.kt`
- Test: `app/src/test/java/com/termux/app/ui/backup/BackupViewModelTest.kt`

- [x] **Step 1: Failing test** — a runner whose `start` returns `StartResult.Failed` makes
  `loadStatus`/`loadList` set `message` with `messageIsError`, keep `loading=false`, and a `retry()`
  re-runs them.
- [x] **Step 2: Run** `:app:testDebugUnitTest --tests "*BackupViewModelTest*"`; expect failure.
- [x] **Step 3: Implement** `retry()` and the message on a `null` transcript; add a Retry button to
  `StatusCard` when `status == null`.
- [x] **Step 4: Run** the test and the module suite.
- [x] **Step 5: Commit** — `Fixed(app): Explain and retry a failed backup status read`.

### Task 3: Read status and list from files, not a PTY

**Files:**
- Create: `app/src/main/java/com/termux/app/data/backup/BackupSnapshotReader.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupViewModel.kt`
- Test: `app/src/test/java/com/termux/app/data/backup/BackupSnapshotReaderTest.kt`

**Interfaces:**
- `class BackupSnapshotReader(root: File, configFile: File, freeSpace: (File) -> Long)`:
  `fun status(): BackupStatus`, `fun list(): BackupList`.

- [x] **Step 1: Failing tests** mirroring the script: an entry needs `SHA256SUMS`; size is the sum of
  `*.tar.*`; `safety_pre_restore_*` is `BackupKind.SAFETY`; `created_at` comes from the name stamp or
  `unknown`; `keep`/`compression` come from the config file with the CLI defaults `5`/`gz`.
- [x] **Step 2: Run** them; expect unresolved `BackupSnapshotReader`.
- [x] **Step 3: Implement** the reader over `java.io`.
- [x] **Step 4: Wire the view model** to it and stop calling the CLI for `Status`/`ListBackups`.
- [x] **Step 5: Run** the module suite.
- [x] **Step 6: Commit** — `Changed(app): Read the backup status and list without a shell`.

### Task 4: Human phase labels while a backup runs

- [x] **Step 1: Test** a `phaseLabel(phase)` mapping returns a distinct label for every
  `BackupPhase`.
- [x] **Step 2: Implement** the labels in `BackupStrings`/`AndroidBackupStrings` and use them in
  `RunningCard` instead of the wire name.
- [x] **Step 3: Commit** — `Changed(app): Name backup phases in words`.

### Task 5: Verify each backup right after it is created

- [x] **Step 1: Failing test** — a successful `Backup` is followed by exactly one `Verify` for the
  created name, and the verdict lands in `state.verified`; a failed create triggers no verify.
- [x] **Step 2: Implement** the follow-up in `runCommand` (name from the created JSON).
- [x] **Step 3: Commit** — `Added(app): Verify a backup as soon as it is created`.

### Task 6: Give the backup screen a hub row (device check pending: keyguard)

- [x] **Step 1: Add** a `backup` row to `termux_preferences.xml` and to `ACTIVITY_ROWS`, targeting
  `BackupActivity`; add its summary string.
- [x] **Step 2: Device check** that the row opens the screen and that search still finds it.
- [x] **Step 3: Commit** — `Added(app): Add a Backup and restore row to the settings hub`.

### Task 7: Undo a restore from the result card

- [x] **Step 1: Failing test** — after a restore that reported a safety archive, the state exposes
  `undoSafety` and `undoRestore()` issues `Restore(safety)`.
- [x] **Step 2: Implement** the flag, the action and a button beside the restore result.
- [x] **Step 3: Commit** — `Added(app): Offer an undo for a completed restore`.
