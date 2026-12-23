# Non-Backup Review Fixes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix every high-confidence finding from the 2026-12-23 whole-app review except backup-related findings.

**Architecture:** Keep each fix inside its owning module and existing boundary. Prefer small pure helpers and injected test seams over new frameworks. Each task is an independently testable, signed commit; no backup code or backup tests are changed.

**Tech Stack:** Kotlin, Java, C/JNI, Jetpack Compose, Gradle 9, Robolectric, Android SDK 37, NDK 30, Bash (non-backup).

**Spec:** Findings from the 2026-12-23 read-only whole-app review; this plan is the remediation spec. No separate design doc is required for these targeted fixes.

## Global Constraints

- Do not touch backup code or backup scripts: `scripts/termux-backup/**`, `app/src/main/java/com/termux/app/data/backup/**`, `app/src/main/java/com/termux/app/ui/backup/**`, or any `BackupRunner*`, `BackupSnapshotReader*`, `BackupViewModel*`, or backup test.
- Deferred findings (explicitly out of scope): unverified backup restore archives/packages, backup cancel PID signal, backup config parser parity, backup cleanup trap, relative `termux-backup/install.sh` prefix, duplicate backup status scans.
- Never change package identity, `TermuxConstants` companion names, `:termux-shared` public API behavior, or the arm64-v8a-only build constraint.
- Keep `:termux-shared` runnable with `java.io` and no new runtime dependency; use `compileOnly`/test-only dependencies only for binary-compatibility tests.
- UI layer constraints from `AGENTS.md`: `ui` must not import activities/services or touch `SharedPreferences`; `Domain` stays Android-free; `LayeringTest` must stay green.
- TDD for every code fix: add the failing test, run the specific Gradle test, implement, rerun, then commit. Do not run the whole-app test suite as the default check; run the listed targeted tests.
- Commits: repo types are capitalized (`Fixed`, `Changed`, `Added`, etc.), every commit is GPG-signed with `git commit -S`, and verified with `git verify-commit HEAD`. Run the `gpg-commit` unlock script before committing if needed.
- No secrets in code, logs, tests, or commit messages.

## Review Focus

- A peer writing a native local-socket message in chunks must never overflow the Java buffer; pinned by `LocalSocketNativeReadTest > partialChunkReadNeverWritesPastArray`.
- A SAF tree grant for `$HOME` must not reach `..`, absolute, or sibling paths through any provider method; pinned by `TermuxDocumentsProviderTest > rejectsEscapingDocumentIds` and `rejectsEscapingCreateParent`.
- Debug tests can pass while release R8 strips reflected resize members; pinned by a minified-build verification/keep-rule test.
- An Apply failure or font copy failure must leave every persisted appearance value at its prior state, and background changes must not persist an invisible derived cursor; pinned by `AppearanceCommitterTest` and `AppearanceStoreTest`.
- Deleting or reordering a snippet must not rebind an existing session-bar action to another checked command; pinned by `SnippetCodecTest` / `SnippetStoreTest`.

---

### Task 1: Bound native local-socket reads

**Files:**
- Modify: `termux-shared/src/main/cpp/local-socket.cpp:401-407`
- Create: `termux-shared/src/androidTest/java/com/termux/shared/net/socket/local/LocalSocketNativeReadTest.java`

**Interfaces:**
- Consumes: `LocalSocketManager.read(String, int, byte[], long)` and its JNI `readNative`.
- Produces: `readNative` reads at most `bytes - bytesRead` remaining bytes into `current`.

- [ ] **Step 1: Add the failing JNI regression test**

Create an instrumented test that creates a pipe/stream pair, writes 5 bytes, then after a short delay writes 8 more bytes and closes the writer. Call `LocalSocketManager.read("test", readFd, byte[9], deadline)` and assert `retval == 0`, `intData == 9`, and the first 9 bytes match. Before the fix the second `read()` is allowed to write 9 bytes at offset 5, corrupting memory.

- [ ] **Step 2: Run the test to confirm failure**

Run: `./gradlew :termux-shared:connectedDebugAndroidTest --tests "com.termux.shared.net.socket.local.LocalSocketNativeReadTest"` (or the equivalent device instrumentation command). Expected: failure/crash on partial chunk read.

- [ ] **Step 3: Fix the read length**

In `local-socket.cpp`, replace `int ret = read(fd, current, bytes);` with `int ret = read(fd, current, bytes - bytesRead);`. Keep the EOF/deadline/error paths unchanged.

- [ ] **Step 4: Verify and commit**

Run the instrumented test plus `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.net.socket.local.LocalClientSocketReadTest"`. Expected: PASS.
Commit: `git add termux-shared/src/main/cpp/local-socket.cpp termux-shared/src/androidTest/java/com/termux/shared/net/socket/local/LocalSocketNativeReadTest.java && git commit -S -m "Fixed(shared): Bound native local socket reads"`.

### Task 2: Confine the SAF document provider to its root

**Files:**
- Modify: `app/src/main/java/com/termux/filepicker/TermuxDocumentsProvider.kt:37-199, 223-227, 270-319`
- Modify: `app/src/test/java/com/termux/filepicker/TermuxDocumentsProviderTest.java`

**Interfaces:**
- Consumes: existing `BASE_DIR = TermuxConstants.TERMUX_HOME_DIR`.
- Produces: a package/test-accessible root override for tests and one canonical containment helper used by every provider entry point:
  - `private fun canonicalRoot(): File`
  - `private fun getFileForDocId(docId: String): File` — canonical, must equal or be under root, else `FileNotFoundException`
  - `private fun newChildFile(parent: File, displayName: String): File` — rejects separators/traversal and verifies canonical containment

- [ ] **Step 1: Add failing traversal tests**

Update `TermuxDocumentsProviderTest` setup to set an injected temp root (add `setRootForTest(File?)` or equivalent `@VisibleForTesting` JVM-accessible override). Add tests:
- `rejectsEscapingDocumentIds`: `../sibling`, absolute outside path, and a symlink escaping the root are rejected by `queryDocument`, `openDocument`, `queryChildDocuments`, `getDocumentType`, and `deleteDocument`.
- `rejectsEscapingCreateParent`: `createDocument` with parent outside root is rejected; valid child creation still works.
- `isChildDocumentRejectsDotDotAndSiblingPrefix`: parent/child IDs with `..`, sibling path, and non-canonical paths return false; valid descendants return true.

- [ ] **Step 2: Run targeted test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.filepicker.TermuxDocumentsProviderTest" --console=plain`. Expected: new traversal tests fail because IDs are accepted as raw `File` paths.

- [ ] **Step 3: Implement canonical containment everywhere**

Use the effective root (`rootOverride ?: BASE_DIR`) for `queryRoots`, `queryChildDocuments`, `querySearchDocuments`, `includeFile`, `getDocIdForFile`, `openDocument`, `openDocumentThumbnail`, `deleteDocument`, `getDocumentType`, `createDocument`, `isChildDocument`, and `getFileForDocId`. `createDocument` must resolve its parent through `getFileForDocId(parentDocumentId)` (not `File(parentDocumentId)`), require a directory, validate the display name, and check the new child canonical path is under the canonical root. `isChildDocument` must canonicalize both IDs and compare with a separator or exact root containment; reject unresolvable paths.

- [ ] **Step 4: Verify and commit**

Run the same `TermuxDocumentsProviderTest` command. Expected: all tests PASS (including existing search/listing tests).
Commit: `git add app/src/main/java/com/termux/filepicker/TermuxDocumentsProvider.kt app/src/test/java/com/termux/filepicker/TermuxDocumentsProviderTest.java && git commit -S -m "Fixed(filepicker): Confine SAF document IDs to the provider root"`.

### Task 3: Keep reflected resize members in R8 release builds

**Files:**
- Modify: `terminal-emulator/proguard-rules.pro:20-28`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ReleaseReflectionContractTest.kt` (new)

**Interfaces:**
- Consumes: existing reflective names `TerminalRow.getCols()` and `ScreenBuffer.pendingWrap`.
- Produces: keep rules for those exact members and a regression test/CI check that the rules remain present.

- [ ] **Step 1: Add a failing keep-rule contract test**

Add a JVM test that reads `terminal-emulator/proguard-rules.pro` and asserts the `TerminalRow` keep rule declares `public int getCols()` and the `ScreenBuffer` keep rule declares `pendingWrap`. This is a build-config contract test; also add/run a minified release verification command in the task verification step.

- [ ] **Step 2: Run the test to confirm failure**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.ReleaseReflectionContractTest" --console=plain`. Expected: FAIL because the two members are absent.

- [ ] **Step 3: Add the two keep rules**

Under `-keepclassmembers class com.johnan.terminal.core.ScreenBuffer`, add `*** pendingWrap;`. Under `TerminalRow`, add `public int getCols();`. Keep the existing `com.termux.terminal.**` rule intact.

- [ ] **Step 4: Verify and commit**

Run the focused test, then verify a minified release compile if the environment supports it: `./gradlew :app:minifyReleaseWithR8` (or the release assemble/verification task required by CI) and confirm no warning/missing-field fallback log is emitted in the resize smoke path.
Commit: `git add terminal-emulator/proguard-rules.pro terminal-emulator/src/test/java/com/termux/terminal/ReleaseReflectionContractTest.kt && git commit -S -m "Fixed(terminal): Keep reflected resize members for R8"`.

### Task 4: Restore the old `FileUtils.deleteFilesOlderThanXDays` binary signature

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/file/FileUtils.java:874-884`
- Modify: `termux-shared/build.gradle` (compile/test-only dependency only if needed)
- Test: `termux-shared/src/test/java/com/termux/shared/file/FileUtilsBinaryCompatibilityTest.java` (new)

**Interfaces:**
- Consumes: existing `FileDelete.deleteFilesOlderThanXDays(String, String, FileFilter, int, boolean, int)`.
- Produces: deprecated overload with exact old descriptor:
  - `public static Error deleteFilesOlderThanXDays(String label, String filePath, org.apache.commons.io.filefilter.IOFileFilter dirFilter, int days, boolean ignoreNonExistentFile, int allowedFileTypeFlags)`

- [ ] **Step 1: Add the failing compatibility test**

Add a test that uses reflection to assert the old `IOFileFilter` descriptor exists, then calls it with `org.apache.commons.io.filefilter.TrueFileFilter.INSTANCE` against a temp directory containing an old file and a fresh file; assert the old file is removed and fresh file remains. Add `commons-io:2.5` only as a test/compile-only dependency, never as a runtime dependency of `termux-shared`.

- [ ] **Step 2: Run the test to confirm failure**

Run: `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.file.FileUtilsBinaryCompatibilityTest" --console=plain`. Expected: FAIL with missing method descriptor.

- [ ] **Step 3: Add the deprecated overload**

Implement the overload by adapting the filter to `java.io.FileFilter` (`if (dirFilter instanceof java.io.FileFilter) cast, else file -> dirFilter.accept(file)`) and delegating to the current `FileFilter` overload. Keep the runtime classpath free of commons-io; document that callers needing the legacy overload provide the legacy dependency. Verify `javap` shows the exact old descriptor.

- [ ] **Step 4: Verify and commit**

Run the new test plus existing `FileUtilsTest` and `FilePathsTest`. Expected: PASS.
Commit: `git add termux-shared/src/main/java/com/termux/shared/file/FileUtils.java termux-shared/src/test/java/com/termux/shared/file/FileUtilsBinaryCompatibilityTest.java <build file if changed> && git commit -S -m "Fixed(termux-shared): Restore deleteFilesOlderThanXDays binary overload"`.

### Task 5: Prevent workflow tokens from reaching build code

**Files:**
- Modify: `.github/workflows/attach_release_apks_to_release.yml` checkout steps
- Modify: `.github/workflows/dependency-submission.yml` checkout step

**Interfaces:**
- Consumes: `actions/checkout@3d3c42e...` checkout inputs.
- Produces: `persist-credentials: false` on checkout steps where later build/Gradle steps execute untrusted repository code under a write-permission job.

- [ ] **Step 1: Write the failing workflow policy check**

Run this Python check before editing; expected: exit 1 and list both workflows because they have write permission plus a checkout without `persist-credentials: false`:

```bash
python3 - <<'PY'
import pathlib, re, sys
bad = []
for path in pathlib.Path(".github/workflows").glob("*.yml"):
    text = path.read_text()
    if "contents: write" not in text:
        continue
    for m in re.finditer(r"- name: ([^\n]+)\n\s+uses: actions/checkout@.*?(?=\n\s*- name:|\Z)", text, re.S):
        if "persist-credentials: false" not in m.group(0):
            bad.append(f"{path}: {m.group(1)}")
print("\n".join(bad))
sys.exit(1 if bad else 0)
PY
```

- [ ] **Step 2: Implement the checkout hardening**

Add `persist-credentials: false` to every checkout in `attach_release_apks_to_release.yml` and `dependency-submission.yml`; do not remove the explicit `GH_TOKEN` passed only to the attach step. Do not change release signing logic or permissions unless splitting the job is required.

- [ ] **Step 3: Verify and commit**

Rerun the same Python check; expected: no output and exit 0; parse YAML with the available workflow linter if installed.
Commit: `git add .github/workflows/attach_release_apks_to_release.yml .github/workflows/dependency-submission.yml && git commit -S -m "Security(ci): Do not persist workflow credentials into build checkouts"`.

### Task 6: Make positive TMPDIR retention values safe

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/shell/TermuxShellUtils.java:84-120`
- Test: `termux-shared/src/test/java/com/termux/shared/termux/shell/TermuxShellUtilsTmpDirTest.java` (new)

**Interfaces:**
- Consumes: `FileUtils.clearDirectory`, `FileUtils.deleteFilesOlderThanXDays`, `TermuxAppSharedProperties.getDeleteTMPDIRFilesOlderThanXDaysOnExit()`.
- Produces: a package-visible path-based helper used for tests, e.g. `static Error applyTmpDirRetention(String tmpDirPath, int days)`:
  - `< 0`: no delete
  - `0`: clear directory
  - `> 0`: delete only files older than `days`; never coerce positive to zero

- [ ] **Step 1: Add failing behavior tests**

With a temp directory containing an old file and fresh file, assert: `applyTmpDirRetention(path, 3)` removes only the old file; `applyTmpDirRetention(path, 0)` clears both; `applyTmpDirRetention(path, -1)` changes nothing.

- [ ] **Step 2: Run the test to confirm failure**

Run: `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.termux.shell.TermuxShellUtilsTmpDirTest" --console=plain`. Expected: FAIL because positive days currently becomes clear-all.

- [ ] **Step 3: Remove the coercion and route production through the helper**

Delete `if (days > 0) days = 0;`. Make `clearTermuxTMPDIR` call `FileUtils.deleteFilesOlderThanXDays("$TMPDIR", path, file -> true, days, true, FileTypes.FILE_TYPE_ANY_FLAGS)` when `days > 0`, `FileUtils.clearDirectory` when `days == 0`, and do nothing when `days < 0`. Keep existing logging/error returns.

- [ ] **Step 4: Verify and commit**

Run the focused test plus `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.termux.settings.properties.TermuxAppSharedPropertiesTest"`. Expected: PASS.
Commit: `git add termux-shared/src/main/java/com/termux/shared/termux/shell/TermuxShellUtils.java termux-shared/src/test/java/com/termux/shared/termux/shell/TermuxShellUtilsTmpDirTest.java && git commit -S -m "Fixed(shared): Do not clear all TMPDIR for positive retention days"`.

### Task 7: Copy directory files without following destination symlinks

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/file/FileCopyMove.java:463-570`
- Test: `termux-shared/src/test/java/com/termux/shared/file/FileCopyMoveDestinationSymlinkTest.java` (new)

**Interfaces:**
- Consumes: `copyDirectory(File, File, boolean)` / `FileUtils.copyDirectoryFile`.
- Produces: regular-file writes into a destination path must replace an existing destination symlink/file atomically, never open through it.

- [ ] **Step 1: Add failing symlink-overwrite test**

Create source directory with `a.txt = "safe"`, destination directory with `a.txt` symlink pointing to a victim file outside destination containing `"keep"`. Call directory copy. Assert victim still contains `"keep"` and destination `a.txt` is a regular file containing `"safe"` (or at minimum victim unchanged).

- [ ] **Step 2: Run the test to confirm failure**

Run: `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.file.FileCopyMoveDestinationSymlinkTest" --console=plain`. Expected: FAIL because victim is overwritten/truncated.

- [ ] **Step 3: Use atomic replacement in recursive copy**

Change the regular-file branch in `copyDirectoryRecursive` to use the existing `copyFileAtomically` (or a shared temp+rename helper) and ensure failure cleans temp. Ensure symlinked destination directories are not followed either; replace or reject them consistently with the documented no-follow contract. Preserve existing `FileUtilsTest` symlink behavior.

- [ ] **Step 4: Verify and commit**

Run the new test plus `./gradlew :termux-shared:testDebugUnitTest --tests "com.termux.shared.file.FileUtilsTest" --console=plain`. Expected: PASS.
Commit: `git add termux-shared/src/main/java/com/termux/shared/file/FileCopyMove.java termux-shared/src/test/java/com/termux/shared/file/FileCopyMoveDestinationSymlinkTest.java && git commit -S -m "Fixed(termux-shared): Replace destination symlinks during directory copy"`.

### Task 8: Persist stable snippet IDs with legacy migration

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/snippets/SnippetCodec.kt`
- Modify: `app/src/main/java/com/termux/app/data/snippets/SnippetStore.kt` only if normalization needs a shared ID helper
- Modify: `app/src/test/java/com/termux/app/domain/snippets/SnippetCodecTest.kt`
- Modify: `app/src/test/java/com/termux/app/data/snippets/SnippetStoreTest.kt`

**Interfaces:**
- Consumes: `Snippet(id, label, command)`, `MAX_SNIPPETS`, `snippetIdFor`, `isValidSnippetId`.
- Produces:
  - `serializeSnippets(List<Snippet>): String` writes a versioned format preserving each snippet's `id` (for example a `#termux-snippets-v2` header plus `id<TAB>label<TAB>command` rows).
  - `parseSnippets(String?): List<Snippet>` accepts both legacy `label<TAB>command` rows (assigning `snippet-1..N` once for migration) and the v2 format (preserving valid unique IDs; rejecting/repairing duplicate or invalid IDs).

- [ ] **Step 1: Add failing stability and migration tests**

Add `SnippetCodecTest` cases:
- `deleting a snippet does not renumber remaining ids`: parse three snippets, remove first, serialize/parse again, assert remaining IDs are `snippet-2`, `snippet-3` and commands unchanged.
- `reordering preserves ids`: reverse rows and assert IDs travel with each snippet.
- `legacy rows still get positional ids on first migration`: old raw input without header yields `snippet-1..N`.
- `invalid or duplicate stored ids are repaired without collision`.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.snippets.SnippetCodecTest" --tests "com.termux.app.data.snippets.SnippetStoreTest" --console=plain`. Expected: FAIL on deletion/reordering tests.

- [ ] **Step 3: Implement versioned ID-preserving codec**

Update parser/serializer and any normalization to preserve existing valid IDs, assign only missing IDs, keep label/command tab/line sanitization, and cap at `MAX_SNIPPETS`. Ensure saved data from pre-fix builds remains readable; no control action migration needed because legacy positional IDs remain the same on first parse.

- [ ] **Step 4: Verify and commit**

Run both targeted test classes. Expected: PASS.
Commit: `git add app/src/main/java/com/termux/app/domain/snippets/SnippetCodec.kt app/src/main/java/com/termux/app/data/snippets/SnippetStore.kt app/src/test/java/com/termux/app/domain/snippets/SnippetCodecTest.kt app/src/test/java/com/termux/app/data/snippets/SnippetStoreTest.kt && git commit -S -m "Fixed(snippets): Preserve stable snippet ids across edits"`.

### Task 9: Model derived versus explicit cursor colors

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/appearance/AppearanceModel.kt:52-66` (add field)
- Modify: `app/src/main/java/com/termux/app/data/appearance/AppearanceStore.kt:49-123`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt:310-330`
- Test: `app/src/test/java/com/termux/app/data/appearance/AppearanceStoreTest.kt`, `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`

**Interfaces:**
- Consumes: `cursorColorForBackground(Int)`, `ColorPropertiesDocument`.
- Produces: `TerminalAppearance.cursorIsDerived: Boolean = false` (or equivalent explicit boolean). `AppearanceStore.read()` sets it true when `cursor` key is absent; `write()` removes `cursor` when derived and writes it only when explicit. `AppearanceState.setBackground()` updates `colors.cursor` to `cursorColorForBackground(background)` only when `cursorIsDerived` is true; `setCursorColor()` sets explicit false/derived false; `setColors()` marks supplied scheme cursor explicit.

- [ ] **Step 1: Add failing contrast tests**

In `AppearanceStoreTest` and `AppearanceStateTest`:
- `read marks missing cursor as derived`
- `background change updates derived cursor and write removes cursor key`
- `explicit cursor survives background change`
- `light background produces dark derived cursor and dark background produces light derived cursor`

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.appearance.AppearanceStoreTest" --tests "com.termux.app.ui.appearance.AppearanceStateTest" --console=plain`. Expected: cursor tests fail on stale persisted cursor.

- [ ] **Step 3: Implement the explicit/derived model**

Add the field with a compatible default for existing constructors, set it during read/scheme application/user cursor pick, and update background changes/write behavior as above. Verify `colors.properties` output omits the cursor key when derived.

- [ ] **Step 4: Verify and commit**

Run both targeted test classes. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(appearance): Track derived cursor colors explicitly"`.

### Task 10: Make Appearance Apply atomic with rollback

**Files:**
- Modify: `app/src/main/java/com/termux/app/data/appearance/AppearanceStore.kt:80-126`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceCommitter.kt:1-130`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt:200-245`
- Modify: `app/src/main/java/com/termux/app/data/appearance/BackgroundImageStore.kt` if needed for staged swap/rollback
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceCommitterTest.kt`, `app/src/test/java/com/termux/app/data/appearance/AppearanceStoreTest.kt`

**Interfaces:**
- Consumes: `AppearanceCustomizationWriter`, `DisplayPreferences`, `BackgroundImageStore`, `AppearancePreferences`.
- Produces: staged terminal write and rollback seam:
  - `AppearanceStore.stage(appearance, fontSource): StagedAppearanceWrite?` validates fonts and writes temp color/font files without mutating live files or preferences; `commit(): AppearanceWriteResult` swaps files/prefs; `rollback()` restores prior files/prefs.
  - `AppearanceCustomizationWriter.restore(snapshot: AppearanceSnapshot, showExtraKeysHandle: Boolean)` restores the previous persisted chrome/layout/transparency/components/status values.
  - `AppearanceCommitter.Request` includes `previous: AppearanceSnapshot` (or equivalent) captured by `AppearanceActivity`.

- [ ] **Step 1: Add failing partial-failure tests**

In `AppearanceCommitterTest`:
- `font copy failure leaves colors preferences and customization stores unchanged`
- `writer failure at each write restores prior customization stores`
- `terminal commit failure rolls back customization and display preferences`
- `background install happens only after other commits can succeed`.
In `AppearanceStoreTest`: injectable copy failure verifies colors/prefs/font all unchanged.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceCommitterTest" --tests "com.termux.app.data.appearance.AppearanceStoreTest" --console=plain`. Expected: FAIL on partial state assertions.

- [ ] **Step 3: Implement staging, ordered commit, and rollback**

Reorder `commit()` so all fallible staging/validation happens before live writes; capture previous values and restore on any `false`/exception. Keep custom-store writes reversible through the new writer restore method; commit terminal store through staged write; keep background image install/remove last with previous image preserved until success. Ensure `AppearanceActivity` passes `previous = state.applied` and updates UI only on non-null result.

- [ ] **Step 4: Verify and commit**

Run both targeted classes plus `AppearanceActivityTest` if it covers Apply. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(appearance): Make Apply transactional on failure"`.

### Task 11: Clean pending plugin commands on failed execution

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxService.kt:330-345, 386-445, 500-575, 785-805`
- Test: `app/src/test/java/com/termux/app/TermuxServicePendingCommandTest.kt` (new; use Robolectric/service test fixture or extract a package-visible pending-set helper if direct service construction is too heavy)

**Interfaces:**
- Consumes: `mShellManager.mPendingPluginExecutionCommands`, `ExecutionCommand`.
- Produces: every terminal failure/rejection path removes the command exactly once; cancellation only processes commands whose result has not already been sent.

- [ ] **Step 1: Add failing result-count test**

Use a fake `ExecutionCommand` or service fixture that triggers invalid runner, invalid `shellCreateMode`, `AppShell.execute()` returning null, and `TermuxSession.execute()` returning null. Assert each failure path sends exactly one result and `mPendingPluginExecutionCommands` is empty afterward; `killAllTermuxExecutionCommands()` does not send a second result.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxServicePendingCommandTest" --console=plain`. Expected: FAIL (entry remains / duplicate result).

- [ ] **Step 3: Add a single remove helper and call it on every failure**

Add `private fun finishPendingPluginCommand(executionCommand)` that removes from the pending collection and is called after success and after every error/return path. Ensure cancellation checks `processingResultsAlreadyCalled`/result state before sending.

- [ ] **Step 4: Verify and commit**

Run targeted test plus existing `ExecutionCommandStateTest` and `ResultSenderTest` in `:termux-shared`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(service): Remove failed plugin commands from pending set"`.

### Task 12: Stop orphaned foreground service when activity is not visible

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt:595-635, 785-815`
- Test: `app/src/test/java/com/termux/app/TermuxActivityServiceLifecycleTest.kt` (new or extend existing Robolectric activity tests)

**Interfaces:**
- Consumes: `startService`, `bindService`, `stopService`, `onServiceConnected`.
- Produces: if `onServiceConnected` has no sessions and `!mIsVisible`, the started service is stopped before the activity finishes.

- [ ] **Step 1: Add failing Robolectric test**

Drive `TermuxActivity` with a fake/real empty `TermuxService` connection while hidden; assert `stopService(Intent(activity, TermuxService::class.java))` is called before finish. Add a regression assertion that visible empty service still launches/create-session path.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxActivityServiceLifecycleTest" --console=plain`. Expected: FAIL because service remains started.

- [ ] **Step 3: Stop service on the hidden empty path**

In `onServiceConnected`'s `!mIsVisible` empty-session branch, call `stopService` before `finishActivityIfNotFinishing()`. Do not alter the bind-failure catch path or visible first-run behavior.

- [ ] **Step 4: Verify and commit**

Run targeted test plus existing activity unit tests that exercise `onServiceConnected`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(activity): Stop empty service when activity is hidden"`.

### Task 13: Reattach bootstrap install progress across activity recreation

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxInstaller.kt:77-110, 140-235, 350-385` (or extract installer state holder)
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt:791-805, 1016-1037`
- Modify: `app/src/main/java/com/termux/app/terminal/FirstRunFlow.kt` if needed

**Interfaces:**
- Consumes: `TermuxInstaller.{isBootstrapInstalled, setupBootstrapIfNeeded}`, `FirstRunFlow`.
- Produces: one activity-owned/application-scoped installer listener that always targets the current activity and preserves progress across recreation; no static `Runnable`/`BootstrapProgressListener` holding a destroyed Activity after completion.

- [ ] **Step 1: Add failing installer recreation test**

Add `TermuxInstallerTest` / Robolectric activity test: start a fake in-flight install, destroy/recreate activity, assert the new activity shows the current stage and receives completion; assert old activity reference is cleared and only one completion callback runs.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxInstallerTest" --tests "com.termux.app.TermuxActivityInstallRecreationTest" --console=plain`. Expected: FAIL because new activity does not reattach progress.

- [ ] **Step 3: Move install listener/progress ownership out of the static callback**

Provide a thread-safe in-flight installer state (`installing`, `stage`, `failureReason`, current listener) with an `attach(activity, listener, whenDone)` method; clear listener on Activity destroy; update current listener on recreation and let completion complete current activity/session. Preserve `showDialogs` legacy path.

- [ ] **Step 4: Verify and commit**

Run targeted tests. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(bootstrap): Reattach install progress after activity recreation"`.

### Task 14: Harden FileReceiver delivery and `file://` handling

**Files:**
- Modify: `app/src/main/java/com/termux/app/api/file/FileReceiverActivity.kt:109-137, 162-290, 295-355`
- Test: `app/src/test/java/com/termux/app/api/file/FileReceiverActivityTest.java` and/or new Kotlin Robolectric test

**Interfaces:**
- Consumes: `lifecycleScope`, `startForegroundService`, `copyStreamToFile`.
- Produces:
  - delivery awaits `RESUMED` (or defers until `onStart`) and catches `IllegalStateException` from foreground-service start;
  - `file://` only accepts regular shared-storage files (not `/dev/*` or other special files);
  - copy has a bounded max size and resolves/opens off the main thread.

- [ ] **Step 1: Add failing tests**

Add tests using injected/throwing service starter and lifecycle state:
- `copy completion while stopped does not start service or crash` (simulate `Lifecycle.State.CREATED`, callback refuses foreground start; assert no uncaught exception).
- `file uri special file is rejected` (use a fake `file:///dev/zero` path or injected stat).
- `oversized stream fails without writing partial file` (feed stream over cap; assert no received file).
- `content uri resolution runs off main thread` (instrument dispatcher/thread assertion).

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.api.file.FileReceiverActivityTest" --tests "com.termux.app.api.file.FileReceiverActivityLifecycleTest" --console=plain`. Expected: FAIL.

- [ ] **Step 3: Implement lifecycle gating, file validation, and bounded copy**

Before UI/service actions check `lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)` and defer or finish safely if not; wrap `startForegroundService` in a failure path. For `file://`, canonicalize and require regular file under allowed shared storage; reject `/dev`, `/proc`, and non-regular files. Enforce a documented max byte count (matching background image max or a new constant) in `copyStreamToFile` and delete partial output on overflow. Keep stream close behavior and existing safe filename helpers.

- [ ] **Step 4: Verify and commit**

Run both focused tests plus existing `FileReceiverThemeTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(file-receiver): Gate background delivery and bound shared files"`.

### Task 15: Enforce OpenReceiver query policy and fix invalid action fallback

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxOpenReceiver.kt:43-51, 131-163, 196-218`
- Test: `app/src/test/java/com/termux/app/TermuxOpenReceiverTest.kt`

**Interfaces:**
- Consumes: `TermuxPluginUtils.checkIfAllowExternalAppsPolicyIsViolated`, `isAllowedPath`.
- Produces: `query()` enforces the same `allow-external-apps` gate as `openFile()`; invalid action is replaced with `Intent.ACTION_VIEW` rather than merely logged.

- [ ] **Step 1: Add failing tests**

Add tests that configure `allow-external-apps=false` (using existing properties fixture) and assert `provider.query(allowedFileUri, ...)` returns an empty cursor / rejects; also test `TermuxOpenReceiver` invalid action invokes `ACTION_VIEW` fallback. Keep existing `largeFileSizeIsNotTruncated` behavior when policy is enabled.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxOpenReceiverTest" --console=plain`. Expected: FAIL.

- [ ] **Step 3: Implement policy check and `val` -> `var` action fallback**

Add the policy validation before metadata query (return empty cursor for unauthorized callers, matching provider contract) and assign `intentAction = Intent.ACTION_VIEW` in the else branch. Do not weaken openFile checks.

- [ ] **Step 4: Verify and commit**

Run targeted test. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(providers): Enforce query policy and invalid action fallback"`.

### Task 16: Restore full URL/word extraction on taps

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt:238-310`
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalViewClient.kt:199-210` only if URL extraction needs logical-line text
- Test: `terminal-emulator/src/test/java/com/termux/terminal/SnapshotGlyphTest.kt` and/or new `terminal-emulator/src/test/java/com/termux/terminal/TerminalWordUrlTest.kt`

**Interfaces:**
- Consumes: `snapshotRow`, `GraphemeClusters`, `TerminalBuffer` logical-line APIs/scrollback rows.
- Produces: `getWordAtLocation(column, row)` returns the full contiguous URL/token across soft-wrapped rows, includes `? & = % # ! + @ , ; ()` as word characters, and maps a wide-glyph continuation column to its owning cluster.

- [ ] **Step 1: Add failing regression tests**

Tests:
- `queryStringUrlIsReturnedWhole`: write `https://example.com/p?q=1&x=2` and assert full string at a URL column.
- `softWrappedUrlIsReturnedWhole`: force narrow columns and wrap a long URL; tap in second row and assert full joined URL.
- `tappingWideGlyphContinuationSelectsCluster`: write `中`, tap column 1, assert `中` (not empty).
- Preserve existing combining-cluster tests.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.SnapshotGlyphTest" --tests "com.termux.terminal.TerminalWordUrlTest" --console=plain`. Expected: FAIL on URL/wide continuation tests.

- [ ] **Step 3: Implement logical wrapping and expanded word character set**

Map column to owning cluster start; expand `isWordChar` to the URL/token punctuation contract; walk adjacent soft-wrapped rows until hard newline/blank boundary and concatenate without inserting a space at a soft wrap. Keep grapheme-safe start/end scanning.

- [ ] **Step 4: Verify and commit**

Run focused terminal-emulator tests plus `TermuxTerminalViewClientLinkTest` / relevant app link tests. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(terminal): Restore URL word extraction across wraps"`.

### Task 17: Propagate cursor visibility and stop hidden-cursor blinking

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:250-345` (track last cursor visibility and notify client; preserve reset behavior)
- Modify: `terminal-view/src/main/java/com/termux/view/CursorBlinkController.kt:110-160` (stop scheduling/invalidation when cursor hidden)
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt` where cursor visibility is read during render/invalidation if needed
- Test: `terminal-emulator/src/test` + `terminal-view/src/test/java/com/termux/view/CursorBlinkControllerTest.kt`, `TerminalViewCursorIntegrationTest.kt`

**Interfaces:**
- Consumes: `TerminalSessionClient.onTerminalCursorStateChange(boolean)`, `ScreenState.cursorVisible`, `CursorBlinkController`.
- Produces: `append()`/`reset()` compare current `cursorVisible` to last reported value and call the client on change; blink controller checks `shouldCursorBeVisible()` before posting frames/invalidating cursor and resumes only when visible.

- [ ] **Step 1: Add failing tests**

Add terminal-emulator facade test asserting `CSI ?25l`/`?25h` triggers `onTerminalCursorStateChange(true/false)` once per change, and `CursorBlinkControllerTest` asserting no scheduler repost/invalidation while cursor hidden, then resume when visible.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.CursorVisibilityTest" --console=plain` and `./gradlew :terminal-view:test --tests "com.termux.view.CursorBlinkControllerTest" --console=plain`. Expected: FAIL because callback is never called and hidden cursor keeps posting.

- [ ] **Step 3: Implement visibility synchronization**

Track last cursor visibility in the facade, initialize on reset, notify client on change, and add an explicit visible predicate to the blink controller's post/invalidate path. Ensure cursor-only frame clearing behavior remains correct when hidden and visible.

- [ ] **Step 4: Verify and commit**

Run both focused tests plus `TerminalViewCursorIntegrationTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(terminal): Propagate cursor visibility and stop hidden blink"`.

### Task 18: Resize when cell pixel dimensions change

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt:621-655`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalViewViewportIntegrationTest.kt` or new focused test

**Interfaces:**
- Consumes: `mRenderer.getFontWidth()`, `getFontLineSpacing()`, `TerminalSession.updateSize(columns, rows, cellWidthPixels, cellHeightPixels)`.
- Produces: resize guard compares columns, rows, and cell width/height; calls `updateSize` whenever any changes and updates emulator/PTY dimensions.

- [ ] **Step 1: Add failing test**

With a fake renderer/session, call `updateSize()` with same columns/rows but changed font cell width/height; assert `TerminalSession.updateSize` is called with the new pixel dimensions and emulator pixel sizes reflect them.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :terminal-view:test --tests "com.termux.view.TerminalViewResizeCellSizeTest" --console=plain`. Expected: FAIL (guard skips update).

- [ ] **Step 3: Extend the condition**

Capture `newCellWidth`/`newCellHeight` as integers matching the renderer's values, include both in the guard, and pass them to `updateSize`. Preserve selection stop and top-row restoration only when grid dimensions change as appropriate.

- [ ] **Step 4: Verify and commit**

Run focused test plus `TerminalViewViewportIntegrationTest` and `TerminalViewCursorIntegrationTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(terminal-view): Resize when cell pixel dimensions change"`.

### Task 19: Make paste and IME writes non-blocking for the UI thread

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java:195-235` and/or `terminal-emulator/src/main/java/com/termux/terminal/ByteQueue.java`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalKeyHandler.kt` / IME call site if needed
- Test: `terminal-emulator/src/test/java/com/termux/terminal/TerminalSessionWriteBackpressureTest.kt`, `terminal-view/src/test/java/com/termux/view/KeyHandlerInputTest.kt` (new/extend)

**Interfaces:**
- Consumes: `ByteQueue.write`, `TerminalSession.write`, `TerminalSession.writeCodePoint`, `TerminalKeyHandler.inputCodePoint`.
- Produces: clipboard/IME writes are enqueued on an ordered writer worker or bounded non-blocking path; UI thread never waits on queue-full, and byte ordering of writes is preserved.

- [ ] **Step 1: Add failing bounded-write test**

Use a queue/session fixture whose child does not drain; invoke a UI-facing paste/commit method and assert it returns within a small deadline without blocking the calling thread; assert queued bytes remain ordered and no exception is thrown on full queue/overflow. Verify normal writes still reach PTY in order.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.TerminalSessionWriteBackpressureTest" --console=plain` and the specific terminal-view key handler test. Expected: FAIL because `write()` blocks on `wait()`.

- [ ] **Step 3: Implement ordered asynchronous/bounded writes**

Add a single ordered writer worker or a non-blocking bounded queue for input; make UI methods enqueue without waiting, define overflow behavior explicitly (reject/drop notification rather than block), and ensure all callers (paste, IME commit, key input) use the same ordering. Keep `TerminalSession.write` API behavior compatible for blocking callers outside UI if needed.

- [ ] **Step 4: Verify and commit**

Run focused tests plus existing `ByteQueueTest` / `KeyHandlerTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(terminal): Avoid blocking UI on paste and IME writes"`.

### Task 20: Make JNI fork child path async-signal-safe

**Files:**
- Modify: `terminal-emulator/src/main/jni/termux.c:80-129, 195-220`
- Test: `terminal-emulator/src/test` (JVM facade behavior) plus native build/compile verification; optional JNI instrumentation test on device

**Interfaces:**
- Consumes: `create_subprocess` envp/argv construction and JNI `GetStringUTFChars`.
- Produces: after `fork()`, only async-signal-safe syscalls and `_exit(1)` are used; env/argv/cwd are prepared before fork; null `cmd`/`cwd` Java strings return a Java exception rather than crashing.

- [ ] **Step 1: Add failing contracts**

Add a facade test for null `cmd`/`cwd` validating the JNI boundary rejects instead of passing null to `GetStringUTFChars`; add a native smoke/compile check for the child path. If device instrumentation is available, fork a shell under repeated multithreaded append to ensure no hang.

- [ ] **Step 2: Run test to confirm failure**

Run targeted `./gradlew :terminal-emulator:test --tests "com.termux.terminal.JohNanFacadeSmokeTest"` and add the null-command test; expected failure on null path or missing safe child handling.

- [ ] **Step 3: Refactor child setup before fork**

Build argv/envp/cwd strings in the parent, validate null JNI strings, and in the child use only `POSIX` async-signal-safe calls (`close`, `dup2`, `setsid`, `chdir`, `execvp`) plus `_exit(1)` on failure; avoid `opendir/readdir/putenv/asprintf/perror/fflush/exit` after fork. If descriptor cleanup is needed, collect descriptors before fork or use `/proc/self/fd` read-only in a safe pre-fork step. Keep `JNI` package/class names intact.

- [ ] **Step 4: Verify and commit**

Run `./gradlew :terminal-emulator:externalNativeBuildDebug` (or module native compile task), focused tests, and `./gradlew :terminal-app`-independent facade tests. Expected: compile and tests PASS.
Commit: `git add ... && git commit -S -m "Fixed(terminal): Make JNI child setup async-signal-safe"`.

### Task 21: Avoid double row hashing per terminal frame

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt:70-85, 506-544`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt:397-403, 700-701` if needed
- Test: `terminal-emulator/src/test/java/com/termux/terminal/RowFingerprintTest.kt`, `DirtyStatePruneTest.kt`

**Interfaces:**
- Consumes: `rowFingerprints`, `dirtyByIndex`, `isRowDirty`, `clearDirtyState(rowsInFrame)`.
- Produces: `clearDirtyState` retains existing fingerprints for drawn rows and drops entries outside the frame without recomputing `rowFingerprint()` for unchanged rows; dirty detection semantics unchanged.

- [ ] **Step 1: Add failing call-count/behavior test**

Expose a test-only counter or instrument a row fingerprint helper and assert one draw + clear cycle computes each drawn row's fingerprint at most once, while row changes still mark dirty and existing prune tests remain green.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.RowFingerprintTest" --tests "com.termux.terminal.DirtyStatePruneTest" --console=plain`. Expected: FAIL on fingerprint call count.

- [ ] **Step 3: Retain fingerprints for rowsInFrame**

Change `clearDirtyState()` to update the map from already-computed dirty results rather than calling `rowFingerprint()` again; remove stale entries only. Keep hash/content semantics identical.

- [ ] **Step 4: Verify and commit**

Run focused tests. Expected: PASS.
Commit: `git add ... && git commit -S -m "Changed(terminal): Reuse row fingerprints across frame clear"`.

### Task 22: Expand extra-key page-dot touch targets to 48dp

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt:459-523`
- Test: `app/src/test/java/com/termux/app/ui/keys/ExtraKeysBarCollapseTest.kt` (or new accessibility test)

**Interfaces:**
- Consumes: `Modifier.clickable`, Compose semantics target size.
- Produces: visual pill remains 28dp high, while the next-page and hide-keys clickable nodes expose at least 48dp hit bounds via minimum interactive component size/padding/hit slop without changing layout overlap semantics.

- [ ] **Step 1: Add failing bounds test**

Assert the semantics bounds of page-dot next and hide targets are at least 48dp in both axes; click at the edge still invokes callbacks.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysBarCollapseTest" --tests "com.termux.app.ui.keys.ExtraKeysBarAccessibilityTest" --console=plain`. Expected: FAIL on 28dp bounds.

- [ ] **Step 3: Implement 48dp interactive wrappers**

Keep visuals unchanged; use `Modifier.minimumInteractiveComponentSize()` / outer 48dp clickable wrapper around the 28dp pill and chevron, preserving semantics role/contentDescription and swipe behavior.

- [ ] **Step 4: Verify and commit**

Run focused tests plus `ExtraKeysBarStyleTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(extra-keys): Meet 48dp touch targets for page pill"`.

### Task 23: Preserve unsent extra-key text draft across toolbar hide

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt`, `app/src/main/java/com/termux/app/ui/keys/ExtraKeysTextInput.kt:99-137`
- Modify: `app/src/main/java/com/termux/app/ui/ShellChrome.kt:112-150`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt:1380-1394` and `ExtraKeysState` if draft ownership belongs there
- Test: `app/src/test/java/com/termux/app/ui/keys/ExtraKeysDraftTest.kt` or existing collapse test

**Interfaces:**
- Consumes: `initialText`, `pendingText`, `ExtraKeysState.visible`, `ShellHostCallbacks`.
- Produces: an activity/state-owned `textInputDraft` updated from the writing field and restored into `EditText` whenever the bar/page is recreated; hiding toolbar (`extraKeysState.visible = false`) preserves draft.

- [ ] **Step 1: Add failing Compose behavior test**

Show writing page, type text, hide keys/toolbar so `ExtraKeysBar` leaves composition, show again, assert draft text is restored; sending clears draft only after send.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysDraftTest" --console=plain`. Expected: FAIL (empty field on re-show).

- [ ] **Step 3: Hoist draft text and synchronize on dispose**

Add `onDraftTextChanged`/state field; update on every edit; pass saved draft as `initialText`/pending text on recreation; clear after `onExtraKeysTextSend`. Keep rotation save path working without duplicate restore.

- [ ] **Step 4: Verify and commit**

Run focused test and `ExtraKeysBarCollapseTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(extra-keys): Keep unsent text draft when toolbar hides"`.

### Task 24: Correct Appearance changed-section count and include new status glyphs

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt:356-425`
- Modify: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`

**Interfaces:**
- Consumes: `AppearanceSnapshot`, `StatusIndicatorSettings` including `iconGlyph`/`eventGlyphSet`.
- Produces: `changedSectionCount()` counts each distinct Appearance section predicate once (no duplicate `draft.colors` predicate) and includes every field that marks that section changed, including new status glyph choices.

- [ ] **Step 1: Add failing count tests**

Add tests that changing only `statusIndicator.iconGlyph`, only `eventGlyphSet`, only colors, and combinations each change the count by exactly one section; update the existing test that expected duplicate color count if necessary (assert actual distinct count). Keep `changedSectionCount` consistent with `hasUnsavedChanges`.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceStateTest" --console=plain`. Expected: FAIL for glyph-only edits and duplicate color count.

- [ ] **Step 3: Fix predicates and add missing fields**

Remove duplicate color predicate, include `statusIndicator.iconGlyph` and `statusIndicator.eventGlyphSet` in the content bucket, and keep every other section predicate unchanged.

- [ ] **Step 4: Verify and commit**

Run targeted test. Expected: PASS.
Commit: `git add ... && git commit -S -m "Fixed(appearance): Correct changed-section count for all fields"`.

### Task 25: Reduce Appearance recomposition and move preview file stats off main thread

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt:495-499, 630-665`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt:95-104`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/FontSection.kt:172-181`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceScreenTest.kt` (or existing screen tests), `BackgroundSectionTest`/`FontSectionTest` if present

**Interfaces:**
- Consumes: `AppearanceState`, `AppearanceApplyBar`, `produceState`, `Dispatchers.IO`.
- Produces: apply bar reads derived section count in its own state scope; preview file stamps are loaded off the composition/main thread and update via `produceState` keys without `File.lastModified()/length()` in composition.

- [ ] **Step 1: Add failing tests**

Add a Compose test asserting editing one section does not recompose unrelated preview/content subtree (counter or invalidation hook), and a test injecting a file-stat provider that records calling thread, asserting `File.lastModified/length` are not called on main.

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceScreenTest" --tests "com.termux.app.ui.appearance.AppearancePreviewFileTest" --console=plain`. Expected: FAIL.

- [ ] **Step 3: Isolate state reads and dispatch stats**

Move `changedSectionCount`/`hasUnsavedChanges` reads into `AppearanceApplyBar` or `derivedStateOf` child scope; pass state-derived values, not whole draft, where possible. Load file stamps with `produceState` on `Dispatchers.IO` keyed by paths and refresh when known file state changes. Keep preview behavior/layout and existing color/font tests green.

- [ ] **Step 4: Verify and commit**

Run focused tests plus existing Appearance screen/tab tests touched by this refactor. Expected: PASS.
Commit: `git add ... && git commit -S -m "Changed(appearance): Reduce recomposition and move preview stats off main"`.

### Task 26: Low-priority cleanup and consistency

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/statusindicator/StatusIndicatorGlyphs.kt` / `app/src/main/java/com/termux/app/ui/ShellIcons.kt` / `app/src/main/java/com/termux/app/ui/studio/SessionBarIcons.kt` (deduplicate Bell and Keyboard glyph definitions)
- Modify: `app/src/main/java/com/termux/app/ui/ScreenScaffold.kt:45-60` (use `DisposableEffect` keyed on backdrop)
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt` and `app/src/main/java/com/termux/app/TermuxService.kt` (remove dead `toToastTitle`, unreachable `else` branch if compiler confirms)
- Test: existing glyph/session UI tests + focused `ScreenScaffoldTest` if available

**Interfaces:**
- Consumes: existing glyph vectors, `TermuxShellTheme`, `ScreenScaffold(backdrop=...)`.
- Produces: one shared Bell/Keyboard vector source, no duplicate vector path constants; backdrop effect runs only when backdrop identity changes; dead code removed with no public API break.

- [ ] **Step 1: Add/adjust tests**

Add/retain tests asserting shared glyph mappings still render and `ScreenScaffold` updates backdrop when changed and does not call `window.setBackgroundDrawable` on unrelated recompositions (Robolectric window shadow or fake). Confirm removing dead code breaks no compile/reflection callers.

- [ ] **Step 2: Run focused tests to confirm baseline**

Run targeted existing status/session glyph tests and `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.ScreenScaffoldTest"`; if no test exists, add one. Expected: new backdrop test fails on current `SideEffect`.

- [ ] **Step 3: Deduplicate glyphs, fix backdrop effect, remove dead code**

Move shared vectors to a single canonical object/import, use `DisposableEffect(backdrop)` (or keyed update) for `window.setBackgroundDrawable`, and delete only confirmed-unreachable methods/branches. Preserve existing UI tags and icon names.

- [ ] **Step 4: Verify and commit**

Run all targeted glyph/UI tests named above and `LayeringTest`. Expected: PASS.
Commit: `git add ... && git commit -S -m "Changed(ui): Remove duplicate glyph vectors and low-risk dead code"`.

## Final Verification

- Run only the targeted Gradle tests from the tasks above after each task; run `./gradlew :app:testDebugUnitTest --tests "com.termux.app.LayeringTest"` after any `ui/domain/data` changes.
- Run `git diff --check` before each commit.
- Every commit: `git verify-commit HEAD` must report Good signature and `git log -1 --show-signature --format='%h %G?'`.
- Do not modify backup files or execute backup-related repair tasks in this plan.
