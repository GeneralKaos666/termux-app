# Repository Review Remediation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix every defect recorded in the 2026-12-08 whole-repo review, ordered by severity, without changing the app's package identity or the public API of `:terminal-emulator` / `:termux-shared`.

**Architecture:** Severity-ordered phases. Each phase ends green on its module's test task, so a phase can ship alone. Phase 1 is the terminal engine (display correctness), Phase 2 `:termux-shared` (process safety and the published API), Phase 3 `:app` (service lifecycle, main-thread I/O, structural splits), Phase 4 build/CI/restore, Phase 5 docs and device checks. Structural splits that also fix a defect (sessions-bar projection, background controller) sit in Phase 3 after the behavior fixes they touch.

**Tech Stack:** Kotlin/Java, Jetpack Compose, Gradle 9.9.3 / AGP 9.5.3 / Kotlin 2.4.21, JUnit + Robolectric, JNI (`termux.c`), Bash (`scripts/termux-backup`), GitHub Actions.

**Spec:** this plan implements the findings in `docs/plans/2026-12-08-repo-review-remediation.md` § Findings index (the review itself is the source; it was not written to a separate spec file).

## Global Constraints

- JVM for every Gradle invocation: JDK 21. `ANDROID_HOME=/data/data/com.termux/files/usr/opt/android-sdk` (already in `local.properties`).
- `:app`'s `preBuild` depends on `downloadBootstraps` and `syncBackupAssets`; a cold cache needs network for the ~30 MB aarch64 bootstrap. Warm the cache once before Phase 3.
- Never change `import` of `com.termux.terminal.*` public surface in a way that breaks `:terminal-view`, `:app` or the companion apps; never change `TermuxConstants` package names or `manifestPlaceholders.TERMUX_PACKAGE_NAME`.
- `:termux-shared` stays Kotlin-free and `java.io`-only (no `java.nio.file` references anywhere in its class files).
- No new dependencies. No ktlint/detekt. `.editorconfig`: 4-space indent, LF, final newline.
- Commit messages: Conventional Commits with exact capitalized types — `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security` — capital present-tense description, e.g. `Fixed(terminal): Pack grapheme clusters into the render row`.
- Test-first for every behavior change. A test that cannot run on this host (JNI, real Canvas, real device) is recorded in `docs/ledger/manual-checks.md` instead of being asserted green.
- Any file already over 500 lines may not grow. When a task touches such a file and the finding calls for a split, the split ships in the same task or an earlier one.

## Review Focus

Inputs and conditions the review found by reading, not by test output. Each gets a test in the task that owns it:

1. Astral code points, combining marks and ZWJ clusters in a screen row (currently blank on screen, correct in clipboard).
2. `Os.kill` reached with a non-positive pid (`getPid` reflection failure).
3. A backup/restore running in the hidden session while visible sessions reach zero and the service is asked to stop.
4. Extraction of an archive over a destination where a member path already exists as a symlink.
5. `--no-overwrite-dir` vs a missing `return` after an error frame: the second frame written to a closed socket.

## Findings index

| ID | Finding | Task |
|---|---|---|
| E1 | `snapshotRow` drops clusters/astral glyphs, `spaceUsed` always `columns` | T1 |
| E2 | `rowFingerprint` hashes `cell.char` only | T2 |
| E3 | No renderer test feeds non-ASCII glyphs | T3 |
| E4 | DECSCUSR reset never restores client style | T4 |
| E5 | `windowTitle` never observed, `titleChanged` dead | T5 |
| E6 | `write(data, 0, 0)` throws | T6 |
| E7 | `termux.c` fd leak, ignored `waitpid`, unchecked `tcgetattr`, pending exception | T7 |
| E8 | `reloadColorScheme` injects OSC as terminal input | T8 |
| E9 | Resize via reflection into engine private fields | T9 |
| E10 | Dead `kitty` package (~700 lines) + int overflow | T10 |
| E11 | `TerminalView` 1676 lines, key/IME + animation mixed | T11 |
| E12 | Per-frame allocations, UI-thread bitmap decode, `getLinkIdAt` mutation, name lies, dead `AndroidUtils`, cursor stubs | T12 |
| S1 | `AppShell.kill` with pid `-1` kills the session | T13 |
| S2 | `ReflectionUtils` `success` never assigned | T14 |
| S3 | `PendingIntent` without `FLAG_IMMUTABLE` | T15 |
| S4 | `LocalClientSocket.available` uses server fd | T16 |
| S5 | `AmSocketServer` double result frame | T17 |
| S6 | `FilePaths` canonical failure fails open | T18 |
| S7 | `LocalSocketManager.isRunning` set before successful start | T19 |
| S8 | `LocalServerSocket` accept loop, stop, swallowed exceptions | T20 |
| S9 | No tests for sockets, commands, am, path containment | T21 |
| S10 | `FileUtils` size/symlink/payload-log/`java.nio.file` | T22 |
| S11 | Singleton visibility (`TermuxAppSharedProperties`, `Logger`) | T23 |
| S12 | `LocalClientSocket` NUL-terminated read, unbounded buffer, `ExecutionCommand` mutable payload, `ExtraKeysView` detach leak, hidden-API flag | T24 |
| A1 | Hidden backup session ignored by `shouldStopService` | T25 |
| A2 | Background preview decodes full-res in composition | T26 |
| A3 | Font copy + `apply()` on main thread | T27 |
| A4 | `BackupRunner` scope outlives activity; `awaitResult` blocks | T28 |
| A5 | `RunCommandService` never `stopSelf` | T29 |
| A6 | `TermuxActivity` 1679 lines + `/proc` on frame path + test gap | T30 |
| A7 | `AppearanceScreen` sections, draft lost on config change | T31 |
| A8 | `BackupScreen` dialogs, lifecycle-unaware collection, SAF import trust label | T32 |
| A9 | `TermuxOpenReceiver` containment/`uri.path!!`/`Int` size/write mode | T33 |
| A10 | Main-thread permission flow, wallpaper thread, font/colors cache | T34 |
| A11 | Duplicate unseen tracking, dead `onRunFinished`, receive-share overwrite/`startService` | T35 |
| A12 | Layering seams: PTY types in the view model, `domain` → `terminal`, `ui` ↔ service, `LayeringTest` matcher, SAF boundary untested | T32, T35 |
| B1 | Release publishes with no test/lint gate | T36 |
| B2 | Signature check does not pin the key | T37 |
| B3 | Restore writes through destination symlinks; preflight uses compressed size | T38 |
| B4 | JitPack JDK 17 vs Java 21; NDK mismatch | T39 |
| B5 | Bootstrap download has no timeout/retry | T40 |
| B6 | Workflow/script hygiene (masked JitPack failures, cache keys, unpinned shellcheck, branch filter, token scope, install symlink, art scripts, Gradle duplication/catalog/splits/outputs) | T41 |

---

## Phase 0 — Baseline

### Task 0: Establish the gate

**Files:** none.

- [ ] **Step 1: Create the branch**

```bash
git switch -c fix/repo-review-remediation
```

- [ ] **Step 2: Run the full gate and save the output**

Run: `./gradlew test` then `shellcheck -S warning scripts/termux-backup/termux-backup scripts/termux-backup/lib/*.sh scripts/termux-backup/tests/*.sh scripts/termux-backup/install.sh` then `bash scripts/termux-backup/tests/run.sh`.
Expected: all pass. If any fails, record the failure and fix it in its own commit before Task 1 — do not carry a red baseline.

- [ ] **Step 3: Warm the bootstrap cache**

Run: `./gradlew :app:downloadBootstraps`.
Expected: the aarch64 zip present and checksum-verified. Note the elapsed time; later `:app` tasks skip the download.

---

## Phase 1 — Terminal engine and view

### Task 1: Pack grapheme clusters into the render row

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt:31-43,374-414`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/SnapshotGlyphTest.kt` (create)

**Interfaces:**
- Produces: `RowSnapshot.text` is a packed `CharArray` of at least `max(columns, packedLength)`; `RowSnapshot.spaceUsed` is the packed length. `styles`/`linkIds`/`underlineColors`/placeholder arrays stay indexed by **column**.
- Consumes: `TerminalCell.glyphString()` (already used by `getSelectedText`).

- [ ] **Step 1: Write the failing test**

Test name `snapshotRowPacksClustersAndReportsCharsUsed`. Feed `"e\u0301😀a👨‍👩"` through a real `TerminalEmulator` sized to 10 columns, then assert:
- `String(row.text, 0, row.spaceUsed) == "e\u0301😀a👨‍👩"`
- `row.spaceUsed == 10` only because that string is 9 chars plus the trailing space the engine stores; assert `spaceUsed == packed.length` against the string you build in the test, not against `columns`.
- `row.styles[0]` equals `row.styles[1]` for the two cells the cluster spans.

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.SnapshotGlyphTest"`.
Expected: FAIL — `String(text,0,spaceUsed)` is `"e    a      "`.

- [ ] **Step 3: Implement the packing**

In `snapshotRow`, build a `StringBuilder` while walking cells. For each non-spacer cell append `cell.glyphString()`, and record `styles[c]`, `linkIds[c]`, colors and placeholder ids as today. Set `spaceUsed = builder.length`; allocate `CharArray(maxOf(cols, builder.length))` and copy the builder in. Update the `RowSnapshot` KDoc: `text` is packed, `spaceUsed` is chars used, per-column arrays are indexed by column.

- [ ] **Step 4: Run the engine and view tests**

Run: `./gradlew :terminal-emulator:test :terminal-view:test`.
Expected: PASS, including the existing `JohNanFacadeBehaviorTest`, `SelectionCopyTest` and renderer suites.

- [ ] **Step 5: Commit**

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt terminal-emulator/src/test/java/com/termux/terminal/SnapshotGlyphTest.kt
git commit -m "Fixed(terminal): Pack grapheme clusters into the render row"
```

### Task 2: Hash the real glyph in the row fingerprint

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt:419-445`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/RowFingerprintTest.kt` (create)

- [ ] **Step 1: Write the failing test**

`twoDifferentEmojiInTheSameCellAreDirty`: render `"😀"`, call `clearDirtyState()`, render `"\r😁"`, assert `isRowDirty(0) == true`. `combiningMarkChangeIsDirty`: `"e"` → `"\re\u0301"`, same assertion.

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.RowFingerprintTest"`.
Expected: FAIL — both report clean.

- [ ] **Step 3: Implement**

In `rowFingerprint`, replace `hash * 31 + cell.char.code` with `cell.codepoint` plus `cell.extraCluster?.hashCode() ?: 0`, and include `cell.overline` in `encodeStyle`.

- [ ] **Step 4: Run**

Run: `./gradlew :terminal-emulator:test`.
Expected: PASS.

- [ ] **Step 5: Commit** — `Fixed(terminal): Invalidate rows on glyph cluster changes`

### Task 3: Renderer parity test for non-ASCII glyphs

**Files:**
- Test: `terminal-view/src/test/java/com/termux/view/TerminalRendererGlyphTest.kt` (create)

**Interfaces:** consumes `TerminalRenderer`'s recorded draw-call harness already used by `TerminalRendererPassTest`; if no text-capture exists, extend the test double to record `TextRun` substrings.

- [ ] **Step 1: Write the test**

`rendersAstralAndClusterGlyphs`: render a row containing `"e\u0301😀中👨‍👩"`, assert the concatenated drawn text equals that string and that the drawn column count is 9 (2+2+2+1... use the engine's own widths; assert against `GraphemeClusters.clusterWidth` sums rather than a hardcoded guess).

- [ ] **Step 2: Run and expect PASS after Task 1** — this test is the regression gate, not a red-first test. Record in the commit that it fails on the Task 1 parent and passes now.

Run: `./gradlew :terminal-view:test --tests "com.termux.view.TerminalRendererGlyphTest"`.

- [ ] **Step 3: Commit** — `Added(terminal-view): Test non-ASCII glyph rendering`

### Task 4: Restore the client cursor style on DECSCUSR reset

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:117-135`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/JohNanFacadeBehaviorTest.kt`

- [ ] **Step 1: Write the failing test**

`decscusrResetRestoresTheClientStyle`: set a client style of `TERMINAL_CURSOR_STYLE_UNDERLINE`, feed `\e[5 q` (assert bar), then `\e[0 q`, assert `mCursorStyle` equals the client's underline style. Current code leaves the bar.

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.JohNanFacadeBehaviorTest"`.
Expected: FAIL on the reset assertion.

- [ ] **Step 3: Implement**

In `syncEngineCursorStyle`, when `!overridden`, set `lastEngineCursorShape = null` and call `setCursorStyle()` (the no-arg overload at line 119 that reads the client). Keep the existing early return for the overridden, unchanged-shape case.

- [ ] **Step 4: Run** — `./gradlew :terminal-emulator:test` → PASS.

- [ ] **Step 5: Commit** — `Fixed(terminal): Restore the client cursor style on DECSCUSR reset`

### Task 5: Propagate window title changes

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:145-165,376`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/TitlePropagationTest.kt` (create)

- [ ] **Step 1: Write the failing test**

`oscTitleChangeNotifiesTheSessionClient`: a recording `TerminalSessionClient`; feed `\e]0;build\a`, assert `onTitleChanged` called once and `getTitle() == "build"`. Feed the same title twice, assert still one call.

- [ ] **Step 2: Run and watch it fail** — `./gradlew :terminal-emulator:test --tests "com.termux.terminal.TitlePropagationTest"`.

- [ ] **Step 3: Implement**

Add `private var lastWindowTitle: String? = null`. In `append`, after `processOutputSync`, compare `johNan.windowTitle.value` with `lastWindowTitle`; on change call `session.titleChanged(lastWindowTitle, newTitle)` (the existing method at `TerminalSession.java:284`). Reset the field in `reset()`.

- [ ] **Step 4: Run** — engine suite, then `./gradlew :app:testDebugUnitTest` to confirm the tab-title consumers compile.

- [ ] **Step 5: Commit** — `Fixed(terminal): Notify the session when the window title changes`

### Task 6: Ignore zero-length writes

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java:195-215`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/TerminalSessionTest.java`

- [ ] **Step 1: Write the failing test**

`zeroLengthWriteIsIgnored`: `session.write(new byte[0], 0, 0)` and `session.write(new byte[]{1}, 0, 0)` must not throw and must not block.

- [ ] **Step 2: Run and watch it fail** — expect `IllegalArgumentException: length <= 0`.

- [ ] **Step 3: Implement** — return early when `count <= 0` in `write(byte[], int, int)` before touching the queue.

- [ ] **Step 4: Run** — `./gradlew :terminal-emulator:test`.

- [ ] **Step 5: Commit** — `Fixed(terminal): Ignore zero-length PTY writes`

### Task 7: Harden the PTY JNI error paths

**Files:**
- Modify: `terminal-emulator/src/main/jni/termux.c:52-90,125-220,240-252`
- Test: `docs/ledger/manual-checks.md` (new rows; JNI is not unit-testable)

- [ ] **Step 1: Fix the leak and checks**

Close `ptm` on every failure path after `open("/dev/ptmx")` (grantpt, unlockpt, ptsname_r, `GetPrimitiveArrayCritical`, fork). Check `tcgetattr` before `tcsetattr`. In `Java_com_termux_terminal_JNI_waitFor`, branch on `waitpid(...) == -1` and return a defined status. After `create_subprocess` throws, `return -1` immediately instead of continuing with a pending exception.

- [ ] **Step 2: Build the native code**

Run: `./gradlew :terminal-emulator:externalNativeBuildDebug`.
Expected: compiles clean; `-Werror` is on, so a warning fails this step.

- [ ] **Step 3: Record the device check**

Add rows to `docs/ledger/manual-checks.md`: open a session (no fd growth across 20 sessions in `ls /proc/<pid>/fd | wc -l`), `exit 7` in a shell and confirm the session exit code reads 7, and a bad `tcgetattr` path is not reachable from the UI (note as not directly testable).

- [ ] **Step 4: Commit** — `Fixed(terminal): Close the pty master on JNI error paths`

### Task 8: Reset engine colors without injecting terminal input

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:190-215`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ColorResetTest.kt` (create)

- [ ] **Step 1: Inspect the engine API**

Run: `javap -classpath $(find ~/.gradle -name 'terminal-core-jvm*1.2.0.jar' | head -1) com.johnan.terminal.core.TerminalCore | grep -i 'color\|palette\|reset'`.
Decision: if an explicit reset entry point exists, call it; if not, keep the OSC injection but only when the engine parser has consumed all buffered input (the sync parser guarantees this) and record the upstream gap in `docs/ledger/outstanding-work.md` as `[needs spec]`.

- [ ] **Step 2: Write the failing test (explicit-API branch only)**

`reloadColorSchemeClearsEngineOverridesWithoutOutput`: set an OSC 4 override through the parser, call `reloadColorScheme()`, then feed plain text and assert the override did not return.

- [ ] **Step 3: Implement, then run** — `./gradlew :terminal-emulator:test`, expect the color parity suite green.

- [ ] **Step 4: Commit** — `Fixed(terminal): Reset engine colors without injecting terminal input`

### Task 9: Cache the resize reflection fields and assert the re-anchor ran

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:260-330`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ResizeAnchoringTest.kt`

- [ ] **Step 1: Write the failing assertion**

Add `resizeReanchorsInsteadOfTopAnchoring`: resize a scrolled buffer and assert the visible first row after the resize equals the pre-resize row, failing (not skipping) when the reflection path no-ops. Today the test passes even when the fields are missing.

- [ ] **Step 2: Implement** — resolve the four `Field` objects once in a `private val` lazy block, reuse them; keep `catch (Throwable)` but log at warn instead of silent.

- [ ] **Step 3: Run** — `./gradlew :terminal-emulator:test`.

- [ ] **Step 4: Commit** — `Changed(terminal): Reuse the resize reflection fields and fail loudly when they drift`

### Task 10: Delete the dead kitty package

**Files:**
- Delete: `terminal-emulator/src/main/java/com/termux/terminal/kitty/**` and its tests (`KittyBase64Test`, `KittyGraphicsParserTest`, `KittyGraphicsSizeTest`, `KittyGraphicsTransferTest`, `KittyImageSizingTest`)
- Modify: `docs/ledger/outstanding-work.md` (record the deletion and the API note)

- [ ] **Step 1: Prove it is dead**

Run: `grep -rn "com.termux.terminal.kitty" --include=*.kt --include=*.java app terminal-view termux-shared terminal-emulator/src/main | grep -v '/kitty/'`.
Expected: no output. If anything appears, stop and re-scope.

- [ ] **Step 2: Delete and run the suites** — `./gradlew test`. Expected: PASS. If the published-API rule blocks a hard delete, mark the classes `@Deprecated(level = DeprecationLevel.WARNING)` for one release instead and remove the int overflow at `decode` in the same commit.

- [ ] **Step 3: Commit** — `Removed(terminal): Delete the unused kitty graphics parser`

### Task 11: Split key/IME and animation out of `TerminalView`

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/TerminalKeyHandler.kt`, `terminal-view/src/main/java/com/termux/view/TerminalAnimator.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt` (1676 → target under 1200)
- Test: existing `terminal-view/src/test/java/com/termux/view/KeyCodePointsTest.java`, `ImeTextEncoderTest.java`, `KittyAnimationClockTest.java`

- [ ] **Step 1: Move with no behavior change.** Extract `onKeyDown`/`onKeyUp`/`onCreateInputConnection` into `TerminalKeyHandler`, and the kitty animation ticker into `TerminalAnimator`; delegate from `TerminalView`. Move the 95-line keymap KDoc with the code.
- [ ] **Step 2: Run** — `./gradlew :terminal-view:test`. Expected: PASS with no test edits. Any required test edit means behavior moved, not just code — stop and fix.
- [ ] **Step 3: Commit** — `Changed(terminal-view): Extract key handling and animation from TerminalView`

### Task 12: Engine/view performance and naming cleanup

**Files:**
- Modify: `TerminalBuffer.kt` (scratch row arrays, `getLinkIdAt` read-only lookup, rename `isRowDirty` → `takeRowDirty` with a deprecated alias, `getImageBitmap` off-thread), `TerminalRenderer.kt` (sort placements once), `TerminalSession.java` (`volatile` pid), delete `AndroidUtils.java`, `TerminalEmulator.kt` (drop `isCursorEnabled` stub, collapse the two blink setters), `GraphemeClusters.java` KDoc.

**Interfaces:** `getLinkIdAt` becomes lookup-only; `snapshotRow` owns registration. Renderer calls `takeRowDirty`.

- [ ] **Step 1: Write the failing tests** — `linkHoverDoesNotRegister`: call `getLinkIdAt` twice on a fresh URL and assert the registry count is unchanged; `imageDecodeDoesNotBlockTheUiThread`: with a fake decoder that asserts its thread, `getImageBitmap` returns a placeholder immediately and the bitmap later.
- [ ] **Step 2: Implement, one concern per commit**, running `./gradlew :terminal-emulator:test :terminal-view:test` after each.
- [ ] **Step 3: Commit** — one commit per concern, `Changed(terminal): …` / `Changed(terminal-view): …`.

---

## Phase 2 — `:termux-shared`

### Task 13: Never signal a non-positive pid

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/shell/command/runner/app/AppShell.java:280-292`
- Test: `termux-shared/src/test/java/com/termux/shared/shell/command/runner/app/AppShellKillTest.java` (create)

- [ ] **Step 1: Write the failing test** — `killDoesNotSignalNonPositivePid`: inject `ShellUtils.getPid` failure (make the pid accessor a package-private seam if needed) and assert no `Os.kill` invocation reaches the native layer. If direct injection is impossible, extract `int safePid(Process)` and test it returns `-1` unchanged, plus a static check that `kill` returns before `Os.kill` for `pid <= 0`.
- [ ] **Step 2: Implement** — `if (pid <= 0) { Logger.logWarn(...); return; }` before `Os.kill`.
- [ ] **Step 3: Run** — `./gradlew :termux-shared:test`.
- [ ] **Step 4: Commit** — `Security(app): Never signal a non-positive pid`

### Task 14: Fix the reflection result `success` field

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/reflection/ReflectionUtils.java:74-80,174-180`
- Test: `termux-shared/src/test/java/com/termux/shared/reflection/ReflectionUtilsTest.java` (create)

- [ ] **Step 1: Write the failing test** — `invokeFieldReportsSuccess`: invoke an existing field and assert `result.success`; `invokeMissingFieldReportsFailure`: assert `!result.success`. Same pair for `invokeMethod`.
- [ ] **Step 2: Implement** — `this.success = success;`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Assign the reflection result success flag`

### Task 15: Make `PendingIntent` immutable

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/plugins/TermuxPluginUtils.java:380-390`, `termux-shared/src/main/java/com/termux/shared/termux/crash/TermuxCrashUtils.java:340-352`
- Create: `termux-shared/src/main/java/com/termux/shared/android/PendingIntentUtils.java`
- Test: `termux-shared/src/test/java/com/termux/shared/android/PendingIntentUtilsTest.java`

**Interfaces:** `static int immutableFlags(int baseFlags)` returns `baseFlags | FLAG_IMMUTABLE` (API 23+, minSdk 28).

- [ ] **Step 1: Write the failing test** — `immutableFlagsAddsImmutable`: assert the flag bit is set for `FLAG_UPDATE_CURRENT` and other caller flags preserved.
- [ ] **Step 2: Implement the helper and use it at all four call sites.**
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Create plugin intents as immutable`

### Task 16: Report the client socket's own queue

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/net/socket/local/LocalClientSocket.java:277`
- Test: `termux-shared/src/test/java/com/termux/shared/net/socket/local/LocalClientSocketFdTest.java`

- [ ] **Step 1: Write the failing test** — `availableUsesTheClientFd`: configure distinct server/client fds and assert the JNI call receives the client fd (seam the `LocalSocketManager.available` static through a package-private indirection or assert on a recorded argument).
- [ ] **Step 2: Implement** — pass `mFD`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Check available data on the client socket fd`

### Task 17: Stop writing a second result frame

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/shell/am/AmSocketServer.java:105-126`
- Test: `termux-shared/src/test/java/com/termux/shared/shell/am/AmSocketServerResultTest.java`

- [ ] **Step 1: Write the failing test** — `failedCommandSendsOneErrorFrame`: a fake client recording frames; a failing `runAmCommand` must record exactly one frame with exit code 1.
- [ ] **Step 2: Implement** — `return;` after the error `sendResultToClient`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Send one result frame when an am command fails`

### Task 18: Fail closed when the canonical path is unavailable

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/file/FilePaths.java:34-55`, `FileUtils.java:120-140` (`isDirectChildPath`, `isPathInDirPaths`)
- Test: `termux-shared/src/test/java/com/termux/shared/file/PathContainmentTest.java` (create)

**Interfaces:** `getCanonicalPath` keeps its signature; a `Throwable` now yields the unresolved path **and** `isDirectChildPath`/`isPathInDirPaths` treat a non-canonical input as not contained.

- [ ] **Step 1: Write the failing tests** — `dottedPathIsNotContainedAfterCanonicalFailure`, `symlinkLoopIsNotContained`, `prefixSiblingIsNotContained` (`/files-x` vs `/files` across both helpers).
- [ ] **Step 2: Implement** — containment compares `path == dir || path.startsWith(dir + File.separator)` on canonical strings; canonical failure returns `null` from a new private helper and the public helpers return `false`.
- [ ] **Step 3: Run and commit** — `Security(termux-shared): Fail closed when a path cannot be canonicalized`

### Task 19: Report running only after a successful start

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/net/socket/local/LocalSocketManager.java:78-95`
- Test: `termux-shared/src/test/java/com/termux/shared/net/socket/local/LocalSocketManagerStateTest.java`

- [ ] **Step 1: Write the failing test** — `failedStartLeavesManagerStopped`: force `serverSocket.start()` to return an `Error` and assert `isRunning() == false`.
- [ ] **Step 2: Implement** — assign `mIsRunning = (error == null)`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Mark the socket manager running only after a successful start`

### Task 20: Harden the local socket server loop

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/net/socket/local/LocalServerSocket.java:100-135,180-215,265-300`
- Create: `termux-shared/src/main/java/com/termux/shared/net/socket/local/SocketOps.java` (interface: `accept(int)`, `close(int)`, `shutdown(int)`)
- Test: `termux-shared/src/test/java/com/termux/shared/net/socket/local/LocalServerSocketLoopTest.java`

**Interfaces:** `SocketOps` is package-private and defaults to the existing `LocalSocketManager` statics; tests inject a fake.

- [ ] **Step 1: Write the failing tests**
  - `acceptFatalErrorStopsTheServer`: fake `accept` returns `EBADF`; after the loop, `onError` called once and the loop exited.
  - `acceptTransientErrorBacksOff`: fake returns `EMFILE` three times then a valid fd; assert at least one `Thread.sleep`/`delay` and bounded attempts.
  - `stopWakesABlockedAccept`: fake blocks until `shutdown` is called; `stop()` must return and the listener must end.
  - `secondStartFailsLoudly`: after `stop()`, `start()` must return an `Error`, not `null`.
- [ ] **Step 2: Implement** — move the `Thread` creation into `start()`; `stop()` calls `shutdown(fd, SHUT_RDWR)` then closes; fatal errnos exit the loop; consecutive failures capped (e.g. 10) with a backoff; replace the two `catch (Exception ignored)` with a logged throwable routed through `onError`; only `InterruptedException` is a normal exit.
- [ ] **Step 3: Run** — `./gradlew :termux-shared:test`.
- [ ] **Step 4: Commit** — `Fixed(termux-shared): Harden the local socket accept and stop paths`

### Task 21: Cover commands, paths and result sending with tests

**Files:**
- Create: `termux-shared/src/test/java/com/termux/shared/shell/command/ExecutionCommandStateTest.java`, `termux-shared/src/test/java/com/termux/shared/shell/command/ResultSenderTest.java`

- [ ] **Step 1: Write the tests** — `ExecutionCommand` legal/illegal state transitions (`setState` from `PRE_EXECUTION` to `EXECUTING`, terminal states frozen); `ResultSender` basename rejection of `/`, `..`, empty, and of a suffix containing `/`; result file size limit.
- [ ] **Step 2: Run and commit** — `Added(termux-shared): Test command state and result-path rules`

### Task 22: Split `FileUtils` and fix its symlink/log/nio defects

**Files:**
- Create: `termux-shared/src/main/java/com/termux/shared/file/FilePermissions.java`, `FileContentIO.java`, `FileDelete.java`, `FileCopyMove.java`
- Modify: `FileUtils.java` (2113 → target under 400, re-export the moved methods)
- Test: `termux-shared/src/test/java/com/termux/shared/file/FileCopySymlinkTest.java`, `FileContentIoTest.java`

- [ ] **Step 1: Write the failing tests** — `copyDirectoryDoesNotFollowSymlinkCycles` (a `ln -s . loop` must not recurse), `copyDirectoryRecreatesSymlinks`, `writeTextDoesNotLogThePayload` (a recording logger sees only the length).
- [ ] **Step 2: Split by responsibility** — move the permission model, text/serializable I/O, recursive delete and copy/move into the four files; keep `FileUtils` delegating with identical signatures.
- [ ] **Step 3: Fix the defects** — branch on `getFileType(path, false)` in `copyDirectoryRecursive`; replace the `java.nio.file.Files` symlink copy with `Os.readlink` + `createSymlinkFile` and delete both imports; log only `dataString.length()` in `writeTextToFile`.
- [ ] **Step 4: Prove no `java.nio.file` reference remains**

Run: `./gradlew :termux-shared:assembleDebug` then `javap -c -p -classpath termux-shared/build/intermediates/javac/debug/classes com.termux.shared.file.FileUtils | grep -c 'java/nio/file'`.
Expected: `0`.

- [ ] **Step 5: Run and commit** — `Changed(termux-shared): Split FileUtils and stop following symlinks`

### Task 23: Make the shared statics safe to publish

**Files:**
- Modify: `TermuxAppSharedProperties.java:25-50`, `Logger.java:20-45`
- Test: `termux-shared/src/test/java/com/termux/shared/termux/settings/properties/TermuxAppSharedPropertiesTest.java`

- [ ] **Step 1: Write the failing test** — `initIsSafeUnderConcurrentCalls`: 32 threads calling `init()`, assert one instance and no exception.
- [ ] **Step 2: Implement** — `synchronized` init with a `volatile` field; `volatile` log-level and default-tag fields; reject a truncated-tag collision in `setDefaultLogTag`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Make the shared singletons thread safe`

### Task 24: Close the remaining shared reliability findings

**Files:**
- Modify: `LocalClientSocket.java:185-200`, `ExecutionCommand.java:150-240,465-480`, `ExtraKeysView.java:210-230`, `ReflectionUtils.java:30-40`
- Test: extend `LocalClientSocket…Test`, `ExecutionCommandStateTest`

- [ ] **Step 1: Write the failing tests** — `readDoesNotStopAtNul` (a stream with `\0` then more data), `readIsCapped` (a 10 MB stream stops at the configured max); `argumentsAreCopiedAtConstruction`.
- [ ] **Step 2: Implement** — read until `-1` with a cap; copy `arguments` at construction and document concurrency in the class KDoc; override `onDetachedFromWindow()` in `ExtraKeysView` to stop executors and dismiss the popup; set `HIDDEN_API_REFLECTION_RESTRICTIONS_BYPASSED` only after the bypass call succeeds; `getExecutionCommandMarkdownString` no longer mutates `commandLabel`.
- [ ] **Step 3: Run and commit** — `Fixed(termux-shared): Bound socket reads and release view state on detach`

---

## Phase 3 — `:app`

### Task 25: Keep the service alive while a hidden backup session runs

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/notifications/ServiceNotificationPolicy.kt`, `app/src/main/java/com/termux/app/TermuxService.kt:585-600,835-850`
- Test: `app/src/test/java/com/termux/app/domain/notifications/ServiceNotificationPolicyTest.kt`

**Interfaces:** `shouldStopService(wakeLockHeld: Boolean, sessionCount: Int, taskCount: Int, floatRunning: Boolean, hiddenSessionsRunning: Int)`.

- [ ] **Step 1: Write the failing tests** — `hiddenSessionKeepsTheServiceAlive` (all counts zero, `hiddenSessionsRunning = 1` → false); `noWorkStillStops` (all zero → true).
- [ ] **Step 2: Implement** — add the parameter; `TermuxService` tracks `hiddenSessionsRunning` by incrementing in `createBackupSession`, decrementing when the backup session exits (its client already knows), and passes it from `updateNotification()`.
- [ ] **Step 3: Run** — `./gradlew :app:testDebugUnitTest`.
- [ ] **Step 4: Commit** — `Fixed(app): Keep the service alive while a backup session runs`

### Task 26: Decode the background preview off the main thread

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt:800-820`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceScreenTest.kt`

- [ ] **Step 1: Write the failing test** — with a decode seam that records its thread, composing `BackgroundImagePreview` must not decode on the test main looper, and must call `inJustDecodeBounds`/`inSampleSize` for a source larger than the preview.
- [ ] **Step 2: Implement** — `val bitmap by produceState<ImageBitmap?>(null, path) { value = withContext(Dispatchers.IO) { decodeSampled(path, targetWidthPx) } }`, reusing the sampling helper from `AndroidWallpaperSource.customImage`.
- [ ] **Step 3: Run and commit** — `Fixed(app): Decode the background preview off the main thread`

### Task 27: Move font install and appearance apply off the main thread

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt:85-105`, `AppearanceScreen.kt:365-385`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceActivityTest.kt` (create if absent)

- [ ] **Step 1: Write the failing test** — `pickingAFontDoesNotTouchDiskOnTheMainThread`: a recording file-system seam; the activity-result callback must schedule the copy on an IO scope and publish the result back on main.
- [ ] **Step 2: Implement** — run `copyFontToCache` and `controller.apply()` in `lifecycleScope.launch(Dispatchers.IO)` with the picker button disabled, then publish state on main.
- [ ] **Step 3: Run and commit** — `Fixed(app): Install fonts and apply appearance off the main thread`

### Task 28: Make the backup runner's lifetime explicit

**Files:**
- Modify: `app/src/main/java/com/termux/app/data/backup/BackupRunner.kt:55-70,180-200`, `BackupSessionRunner.kt:25-35`, `BackupViewModel.kt:225-280`, `BackupActivity.kt:40-100`
- Test: `app/src/test/java/com/termux/app/data/backup/BackupRunnerLifecycleTest.kt` (create), `BackupViewModelTest.kt`

**Interfaces:** `BackupSessionRunner.awaitResult` becomes `suspend fun awaitResult(timeoutMs: Long = AWAIT_TIMEOUT_MS): String?`; `BackupRunner` takes a `scope: CoroutineScope` and gains `fun close()`.

- [ ] **Step 1: Write the failing tests** — `cancellingTheCallerCancelsAwait` (a never-finishing session; cancel the job; the await returns promptly), `closeStopsThePoller`.
- [ ] **Step 2: Implement** — `suspend` + `withTimeoutOrNull`; inject `workScope`; `viewModel.onCleared`/activity `onDestroy` calls `close()`.
- [ ] **Step 3: Run and commit** — `Fixed(app): Tie the backup runner to its screen lifetime`

### Task 29: Stop the run-command service when finished

**Files:**
- Modify: `app/src/main/java/com/termux/app/RunCommandService.kt:230-300`
- Test: `app/src/test/java/com/termux/app/RunCommandServiceTest.kt` (create)

- [ ] **Step 1: Write the failing test** — `finishingStopsTheService`: `onStartCommand` returns and `stopSelfResult(startId)` is called with the id that arrived.
- [ ] **Step 2: Implement** — thread `startId` through `stopService(startId)` and call `stopSelfResult(startId)`.
- [ ] **Step 3: Run and commit** — `Fixed(app): Stop the run-command service after a command`

### Task 30: Extract the sessions-bar projection out of `TermuxActivity`

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/sessions/SessionsBarPresenter.kt`, `app/src/main/java/com/termux/app/TerminalBackgroundController.kt`, `app/src/main/java/com/termux/app/ui/chrome/ChromeController.kt`, `app/src/main/java/com/termux/app/FirstRunFlow.kt`
- Modify: `TermuxActivity.kt` (1679 → target under 900)
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionsBarPresenterTest.kt` (create), rename `TermuxActivityTest.java` to `TermuxUrlUtilsTest.java` since that is all it covers

**Interfaces:** `SessionsBarPresenter.present(snapshot: List<SessionSnapshot>, foregroundLabel: String?): SessionsBarModel`, pure and testable; the `/proc` label is read by the caller on `Dispatchers.IO` and passed in.

- [ ] **Step 1: Write the failing tests** — `labelsUseStableIdsAfterReorder`, `foregroundLabelIsAttachedToTheRightSession`, `unseenOutputIsProjectedFromOneSource`.
- [ ] **Step 2: Extract in four commits** (presenter, background controller, chrome, first-run), running `./gradlew :app:testDebugUnitTest` after each. The presenter extraction moves the `/proc` reads off the frame path (`TermuxActivity.kt:889`).
- [ ] **Step 3: Commit** — `Changed(app): Extract the sessions bar and terminal chrome from TermuxActivity`

### Task 31: Split the appearance screen and keep its draft across recreation

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`, `FontSection.kt`, `BackgroundSection.kt`, `DisplaySection.kt`
- Modify: `AppearanceScreen.kt` (963 → ~150), `AppearanceActivity.kt` (draft into a `ViewModel`/`SavedStateHandle`)
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`

- [ ] **Step 1: Write the failing test** — `draftSurvivesActivityRecreation`: recreate with the saved state and assert the pending font/colour edits are still staged.
- [ ] **Step 2: Implement** — move the four sections into their own files (pure `state` + `controller` parameters only), move the draft to `SavedStateHandle`.
- [ ] **Step 3: Run and commit** — `Changed(app): Split the appearance screen and persist its draft`

### Task 32: Split the backup screen and label imported backups

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/backup/BackupDialogs.kt`, `CreateBackupCard.kt`
- Modify: `BackupScreen.kt` (664 → target under 300), `BackupActivity.kt` (lifecycle-aware collection), `SafBackupTransfer.kt:100-120`, `BackupStrings`
- Test: `app/src/test/java/com/termux/app/ui/backup/BackupScreenTest.kt`, `SafBackupTransferTest.kt`

- [ ] **Step 1: Write the failing tests** — `importedBackupIsMarkedUnverified` (model flag survives a SAF import), `collectionStopsWhenTheScreenStops` (a fake flow is not collected after `onStop`), `safDocumentTreeBuildsTheExpectedUris` (Robolectric shadow `ContentResolver`: tree/document URI construction, child names, `delete`, `"wt"` truncation).
- [ ] **Step 2: Implement** — extract the dialogs and the create card; `collectAsStateWithLifecycle()` and `repeatOnLifecycle(STARTED)`; add the "unverified" label plus the overwrite-path summary to the restore confirmation; add the Robolectric test against `AndroidSafDocumentTree` (the existing SAF tests use in-memory fakes, so the real boundary is untested).
- [ ] **Step 3: Run and commit** — `Changed(app): Split the backup screen and mark imported backups unverified`

### Task 33: Harden `TermuxOpenReceiver`

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxOpenReceiver.kt:130-240`
- Test: `app/src/test/java/com/termux/app/TermuxOpenReceiverTest.kt`

- [ ] **Step 1: Write the failing tests** — `prefixSiblingPathIsRejected`, `nullUriPathReturnsEmptyResultInsteadOfCrashing`, `largeFileSizeIsNotTruncated`.
- [ ] **Step 2: Implement** — separator-aware containment, null-safe `uri.path`, `query` returns `Long`, and non-owner callers always get mode `"r"`.
- [ ] **Step 3: Run and commit** — `Security(app): Harden the open-file provider`

### Task 34: Remove the remaining main-thread work

**Files:**
- Modify: `TermuxActivity.kt` (storage permission flow, wallpaper thread), `TermuxTerminalSessionActivityClient.kt:490-520` (typeface/colors cache), `AppearanceActivity.kt:190-210` (destroy guard)
- Test: `app/src/test/java/com/termux/app/terminal/FontAndColorsCacheTest.kt`, extend the sessions presenter tests

- [ ] **Step 1: Write the failing tests** — `permissionRequestRunsOnMainThread` (a fake that throws off-main), `wallpaperDecodeCancelsOnDestroy`, `typefaceIsReusedUntilMtimeChanges`.
- [ ] **Step 2: Implement** — main-thread permission request with only `setupStorageSymlinks` off-main; lifecycle-scoped wallpaper coroutine with an `isDestroyed` check; mtime-keyed typeface cache.
- [ ] **Step 3: Run and commit** — `Fixed(app): Remove blocking work from the activity paths`

### Task 35: Fix the state, receive-path and layering nits

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsState.kt`, `ui/backup/BackupViewModel.kt:110-120`, `api/file/FileReceiverActivity.kt:200-290`
- Create: `app/src/main/java/com/termux/app/data/backup/BackupSessionFactory.kt`
- Modify: `app/src/main/java/com/termux/app/domain/appearance/AppearanceModel.kt:1-30`, `TermuxService.kt:15-25`, `ui/backup/BackupViewModel.kt:28-45`, `app/src/test/java/com/termux/app/LayeringTest.kt`
- Test: `SessionsStateTest.kt`, `BackupViewModelTest.kt`, `ReceivedFileNamesTest.kt`, `LayeringTest.kt`

**Interfaces:** `BackupSessionFactory.create(command: ExecutionCommand, client: BackupSessionClient): TerminalSession?`, supplied by the composition root; `BackupViewModel` no longer takes `ExecutionCommand` or `TerminalSession`. Cursor styles move into `domain/appearance/CursorStyle.kt` as plain `Int` constants compiled from the commit's own constants; `LayeringTest` additionally bans `com.termux.terminal.` and `com.termux.shared.` from `domain` and `com.termux.app.TermuxService`/`TermuxActivity` from `ui`.

- [ ] **Step 1: Write the failing tests** — `unseenOutputHasOneSource`, `receivingASecondFileDoesNotOverwriteTheFirst` (expect a suffixed name), `api26UsesStartForegroundService`, `viewModelSpeaksOnlyBackupCommands`, `domainImportsNoTerminalOrSharedPackage`, `layeringMatcherIgnoresComments`.
- [ ] **Step 2: Implement the nits** — delete the duplicated unseen set; delete `onRunFinished`; `startForegroundService` with fallback and a de-duplicated receive name.
- [ ] **Step 3: Implement the layering seams** — introduce `BackupSessionFactory` and drop PTY types from the view model; move the cursor constants into `domain`; make `LayeringTest` match parsed import lines with a `.`-bounded prefix; invert the `ui ↔ TermuxService` edge through the existing `FloatSessionSource` seam so the service no longer imports `ui.floating`.
- [ ] **Step 4: Run** — `./gradlew :app:testDebugUnitTest`. A failure here means a real layering violation, not a test that needs relaxing.
- [ ] **Step 5: Commit** — two commits: `Fixed(app): De-duplicate session state and received file names`, then `Changed(app): Close the layering seams around the backup screen`.

---

## Phase 4 — Build, CI and restore

### Task 36: Gate releases on the test suite

**Files:**
- Modify: `.github/workflows/attach_release_apks_to_release.yml`

- [ ] **Step 1: Add a gate** — a `test` job in the same workflow (or `workflow_run` on `Unit tests` for the tagged commit) that runs `./gradlew test` plus `lint`; make `attach-apks` `needs:` it.
- [ ] **Step 2: Verify the YAML parses** — `python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/attach_release_apks_to_release.yml'))"`.
- [ ] **Step 3: Commit** — `Changed(ci): Require tests before attaching release APKs`

### Task 37: Pin the signing certificate

**Files:**
- Modify: `.github/workflows/attach_release_apks_to_release.yml:95-105`

- [ ] **Step 1: Add the expected digest** — read the cert SHA-256 from `apksigner verify --print-certs` and compare it against a repository variable `TERMUX_RELEASE_CERT_SHA256`.
- [ ] **Step 2: Fail closed when the variable is unset.**
- [ ] **Step 3: Commit** — `Security(ci): Verify release APKs are signed by the pinned certificate`

### Task 38: Make restore extraction symlink-safe and size preflight honest

**Files:**
- Modify: `scripts/termux-backup/lib/restore.sh:150-165,45-70`
- Test: `scripts/termux-backup/tests/restore_test.sh`

- [ ] **Step 1: Write the failing tests** — `restoreDoesNotWriteThroughAPreExistingSymlink`: `$HOME/.termux/colors.properties` is a symlink to a file outside `$HOME`; restore a backup containing a regular file at that path; assert the outside file is unchanged. `preflightUsesUncompressedSize`: a highly compressible archive larger than free/2 uncompressed is refused.
- [ ] **Step 2: Implement** — add `--unlink-first --no-same-permissions` (GNU tar, present on Termux) to both extractions; compute the uncompressed total from the tar listings and compare against free space.
- [ ] **Step 3: Run** — `bash scripts/termux-backup/tests/run.sh` and `shellcheck -S warning …`.
- [ ] **Step 4: Commit** — `Security(backup): Do not extract through existing symlinks`

### Task 39: Fix the library publication toolchain

**Files:**
- Modify: `jitpack.yml`

- [ ] **Step 1: Verify the requirement** — `./gradlew :termux-shared:compileDebugJavaWithJavac --version` records the Java 21 toolchain pin in `build.gradle`.
- [ ] **Step 2: Change** `jdk: [openjdk21]`, and align `JITPACK_NDK_VERSION` with `gradle.properties` (`30.0.16248370`). If JitPack's image cannot take the NDK value, document the reason in a comment and in `docs/ledger/outstanding-work.md`.
- [ ] **Step 3: Commit** — `Fixed(ci): Build JitPack libraries on Java 21`

### Task 40: Bound the bootstrap download

**Files:**
- Modify: `app/build.gradle:270-300`

- [ ] **Step 1: Add timeouts and a bounded retry** — `setConnectTimeout`, `setReadTimeout`, three attempts with a short backoff, then fail with the checksum expectation in the message.
- [ ] **Step 2: Verify** — remove the cached zip and run `./gradlew :app:downloadBootstraps`.
- [ ] **Step 3: Commit** — `Changed(build): Fail fast when the bootstrap download stalls`

### Task 41: Clean up the workflow, script and Gradle hygiene items

Group into one commit per bullet so each is reviewable:

- [ ] **Step 1: CI scripts** — `set -euo pipefail` and `|| exit 1` in the JitPack trigger loop; include `github.ref_name` in the Gradle cache key and save on `master` only; pin the shellcheck version; drop the stale `android-10` branch filter in `gradle-wrapper-validation.yml`; move `GH_TOKEN` and the keystore exports out of the build step.
- [ ] **Step 2: Release validation** — reject a tag whose versionCode is not greater than the previous release; exercise `TERMUX_RELEASE_SIGNING_REQUIRED=1` in `debug_build.yml` with a throwaway keystore.
- [ ] **Step 3: Gradle** — one shared vulnerability-force closure (align `protobuf-java`/`protobuf-kotlin`); move hardcoded versions into `gradle/libs.versions.toml`; scope the `jitpack.io` repository to the module that needs it; enable ABI splits unconditionally or gate on a project property; declare `syncBackupAssets`'s `VERSION` as an output; remove the duplicate `compileSdkVersion`/empty `cppFlags` in `termux-shared/build.gradle`.
- [ ] **Step 4: Shell/art scripts** — `install.sh` refuses to replace a regular file; `art/*.sh` get `set -eu`, quoting, portable `sed`, and join the shellcheck list; `scripts/termux-backup/tests/run.sh` captures per-test output and prints it on failure instead of discarding stdout/stderr.
- [ ] **Step 5: Correct the `newDsl=false` rationale** — state the legacy behaviour actually kept, or flip the flag and verify the `androidComponents.onVariants` rename still produces release APK names.
- [ ] **Step 6: Run gates** — `shellcheck -S warning …`, `bash scripts/termux-backup/tests/run.sh`, `./gradlew test`.
- [ ] **Step 7: Commit** — one Conventional Commit per bullet, e.g. `Fixed(ci): Fail the JitPack trigger when a module fails`.

---

## Phase 5 — Record

### Task 42: Update the ledger and device checks

**Files:**
- Modify: `docs/ledger/outstanding-work.md`, `docs/ledger/manual-checks.md`

- [ ] **Step 1: Record** the JNI checks (Task 7), emoji/cluster rendering, DECSCUSR reset, restore-over-symlink, backup-during-service-stop, and the `newDsl` decision.
- [ ] **Step 2: Mark deferred items** with the existing legend: `android.net.LocalSocket` migration (`[needs spec]`), `ExecutionCommand` field encapsulation (`[deferred]` — major-version API break for companions), engine color-reset API (`[needs spec]` if Task 8 kept the OSC injection).
- [ ] **Step 3: Commit** — `Changed(docs): Record the review remediation state`

### Task 43: Final verification

- [ ] **Step 1: Full gate** — `./gradlew test`, `./gradlew lint`, `./gradlew assembleDebug`, `shellcheck …`, `bash scripts/termux-backup/tests/run.sh`.
- [ ] **Step 2: Confirm no file regressed in size** — compare `git ls-files | xargs wc -l | sort -rn | head -20` with the review's table; `TermuxActivity.kt`, `AppearanceScreen.kt`, `BackupScreen.kt`, `TerminalView.kt`, `FileUtils.java` must all be smaller.
- [ ] **Step 3: Confirm identity untouched** — `grep -n 'TERMUX_PACKAGE_NAME' app/build.gradle` and `git diff master -- termux-shared/src/main/java/com/termux/shared/termux/TermuxConstants.java` must show no package-name change.
- [ ] **Step 4: Open the PR** with the findings index table and the verification output as the description.

---

## Execution notes

- Phases 1 and 2 are independent of Phase 3; Phase 4 is independent of 1–3. Run them in parallel if more than one worker is available, with one exception: Task 11 (TerminalView split) must land before Task 12 touches the renderer/view.
- Tasks 30 and 31 are the largest. Split Task 30 into its four extraction commits before review if the diff exceeds ~400 lines.
- Any finding that turns out to be wrong when you read the code: record the evidence in the PR and drop the task rather than inventing a change.
