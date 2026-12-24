# Audit Fixes (Excluding Backup) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix every confirmed 2026-12-24 audit finding outside backup/restore: terminal engine/view crashes and state bugs, shared file/report/notification defects, app session/service/UI state bugs, build verification drift, and non-backup lint/docs cleanup.

**Architecture:** Keep fixes inside existing module boundaries and public APIs. Engine/view fixes align local grapheme widths with terminal-core, publish fresh engine snapshots, and preserve legacy Java API shims. Shared fixes keep JVM-safe file helpers and report lifecycle intact. App fixes repair session/service/activity state without touching backup code. Build/docs cleanup runs last after behavior tests pass.

**Tech Stack:** Kotlin 2.4.21, Java 21, Android Gradle Plugin 9.5.3, Gradle 9.9.4, JUnit 4/Robolectric, Compose Material 3.

**Spec:** 2026-12-24 audit findings (recorded in task descriptions below); colour-reset task follows `docs/specs/2026-12-09-engine-colour-reset-design.md`; constraints from `AGENTS.md`.

## Global Constraints

- Package identity stays `com.termux`; do not change `sharedUserName`, `TERMUX_PACKAGE_NAME`, or companion package names.
- App and `:terminal-emulator` remain `arm64-v8a` only; do not add other ABIs.
- Keep `:termux-shared` public API and behavior backward compatible; keep `com.termux.terminal.*` public surface compatible.
- Java source/target stays 21; minSdk 28, targetSdk 28, compileSdk 37.1, NDK `30.0.16248370`.
- Do not edit backup/restore code, tests, strings, or docs in this plan: no `data/backup`, `domain/backup`, `ui/backup`, `scripts/termux-sync`, `Backup*`, `MainThreadGate`, `SafBackupTransfer`, backup tests/strings, or termux-sync provisioning.
- Commit after each task with the repo convention: capitalized Conventional Commits (`Fixed(scope): ...`, `Changed(scope): ...`, etc.).
- Use `./gradlew :module:test --tests "..."` for fast red/green loops; full `./gradlew test lint` and `:app:assembleDebug` before the final task.

## Review Focus

- Rows whose engine widths differ from local Unicode tables (`U+1F100`, wide emoji ranges) and ZWJ clusters followed by a separate cell: renderer must never read past packed text or shift following glyphs.
- Session lifecycle after `TermuxActivity` is unbound: background shell exit and plugin/`RUN_COMMAND` completion must still call `finish()`, remove the session, clear history/pending results, and refresh notification.
- Rotation/recreation and lifecycle races: file-backed reports, saved selection, animations, and cursor invalidation must not delete source state or leave stale pixels.
- Resize while DECSET 2026 synchronized output is active, and resize/transcript inputs at boundaries (negative/zero/huge transcript rows): new grid dimensions must be reflected in every snapshot immediately.
- Overflow/right-edge/control inputs: bracketed paste near the 1 MiB backlog, selection handles dragged past the last column, middle-button drag motion, NUL via IME, and oversized selected ranges must not corrupt input or selection.

## Out of Scope (backup only)

All backup/restore code, UI, tests, strings, and docs stay untouched, including `BackupActivity`, `BackupViewModel`, `BackupRunner`, `BackupTransferCoordinator`, `SafBackupTransfer`, `BackupArchive`, `MainThreadGate`, `scripts/termux-sync`, backup binary/archive flows, and `backup_*` resources. Remaining lint warnings for backup strings (`backup_directory_label`, `backup_restored_partial`) are expected and not fixed here.

---

### Task 1: Align terminal grapheme widths and guard renderer cluster walk

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/GraphemeClusters.java`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/GraphemeClustersTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalRendererGlyphTest.java`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/SnapshotGlyphTest.kt`

**Interfaces:**
- Consumes: `com.johnan.terminal.core.UnicodeWidth.INSTANCE` public methods `wcwidth(int)`, `isExtendedPictographic(int)`, `isRegionalIndicator(int)`, `isEmojiModifier(int)`, `isGraphemeExtend(int)`, `canPromoteWithVs16(int)`, `canDemoteWithVs15(int)`.
- Produces: unchanged `GraphemeClusters.baseWidth(int)`, `isContinuation(int,int)`, `clusterEnd(char[],int,int)`, `clusterWidth(char[],int,int)`; renderer row loop treats an exhausted packed row as blank single-column cells.

- [ ] **Step 1: Write failing width/cluster tests**

Add to `GraphemeClustersTest`:
- `baseWidth(0x1F100) == 2`, `baseWidth(0x1F000) == 2`, `baseWidth(0x1FAFF) == 2`.
- `clusterWidth(charsOf('a', VS16), 0, 2) == 1` and `clusterWidth(charsOf(heart, VS16), 0, 2) == 2`.
- `clusterWidth(charsOf(0x2705, VS15), 0, 2) == 1`.
- `isContinuation(ZWJ, 'a') == false`; keep `isContinuation(ZWJ, EMOJI_WOMAN) == true`.
- Add `SnapshotGlyphTest.snapshotWidthsMatchEngineWidthsForAstralSymbol`: feed `String(Character.toChars(0x1F100)) + "a"` and assert packed text and engine-width-driven walk do not read past `spaceUsed`.

Add to `TerminalRendererGlyphTest`:
- `rendersWideAstralSymbolWithoutLocalWidthEntry`: `enter(new String(Character.toChars(0x1F100)) + "a")`, render row 0, assert no exception and drawn text contains `"a"` after symbol.
- `zwjEndingCellDoesNotConsumeNextCell`: `enter("\uD83D\uDC68\u200Da")`, render row 0, assert no exception and drawn text contains original sequence.

- [ ] **Step 2: Run tests to verify red**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.GraphemeClustersTest" --tests "com.termux.terminal.SnapshotGlyphTest"` and `./gradlew :terminal-view:test --tests "com.termux.view.TerminalRendererGlyphTest"`.
Expected: `GraphemeClustersTest` width/continuation assertions fail; renderer tests throw `ArrayIndexOutOfBoundsException` or fail assertions.

- [ ] **Step 3: Implement engine-width alignment and renderer bounds check**

In `GraphemeClusters`:
- Use `UnicodeWidth.INSTANCE.wcwidth(codePoint)` in `baseWidth` and zero-width continuation check; keep regional indicator special case matching engine.
- Replace ZWJ continuation rule with `preceding == ZWJ && UnicodeWidth.INSTANCE.isExtendedPictographic(codePoint)` instead of `codePoint != ' '`.
- Use engine `isRegionalIndicator`, `isEmojiModifier`, `isGraphemeExtend`/`wcwidth <= 0`, and `canPromoteWithVs16`/`canDemoteWithVs15` in continuation/width calculations.

In `TerminalRenderer` row loop:
- Guard high-surrogate read with `currentCharIndex + 1 < line.size`.
- If `currentCharIndex >= charsUsedInLine`, treat cell as a one-char blank cluster (`clusterEnd = currentCharIndex`, `clusterWidth = 1`) instead of calling `clusterEnd` at `spaceUsed`.
- Keep all run/style column indexing within `0 until columns`.

- [ ] **Step 4: Run tests to verify green**

Run the commands from Step 2, then `./gradlew :terminal-emulator:test :terminal-view:test`.
Expected: all pass.

- [ ] **Step 5: Commit**

```bash
git add terminal-emulator/src/main/java/com/termux/terminal/GraphemeClusters.java terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt terminal-emulator/src/test/java/com/termux/terminal/GraphemeClustersTest.java terminal-emulator/src/test/java/com/termux/terminal/SnapshotGlyphTest.kt terminal-view/src/test/java/com/termux/view/TerminalRendererGlyphTest.java
git commit -m "Fixed(terminal): Match engine grapheme widths in renderer walks"
```

---

### Task 2: Publish resize snapshots and normalize transcript rows

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ResizeSynchronizedOutputTest.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/TranscriptRowsNormalizationTest.kt`

**Interfaces:**
- Consumes: `johNan.resizeSync(rows, columns)`, `johNan.snapshotScreenState()`, existing `johNan` facade internals.
- Produces: `internal fun normalizeTranscriptRows(value: Int?): Int` and `internal val maxScrollbackRows: Int` on `TerminalEmulator`; resize always publishes current engine screen state.

- [ ] **Step 1: Write failing tests**

`TranscriptRowsNormalizationTest`:
- Cases `null`, `0`, `99`, `50_001`, `-1` → `ember.maxScrollbackRows == TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS`.
- Boundary cases `100`, `50_000`, `1234` preserve value.

`ResizeSynchronizedOutputTest`:
- Create `TerminalEmulator` 20×6, append `\u001B[?2026h` (synchronized output), append one line, call `emulator.resize(10, 3, 10, 20)`.
- Assert `emulator.johNan.screenState.value.cols == 10`, `.rows == 3`; `emulator.screen.snapshotRow(0).styles.size == 10`.

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.TranscriptRowsNormalizationTest" --tests "com.termux.terminal.ResizeSynchronizedOutputTest"`.
Expected: fail (negative rows / stale state).

- [ ] **Step 2: Implement normalization and snapshot publication**

In `TerminalEmulator` companion add:
```kotlin
internal fun normalizeTranscriptRows(value: Int?): Int =
    if (value == null || value !in TERMINAL_TRANSCRIPT_ROWS_MIN..TERMINAL_TRANSCRIPT_ROWS_MAX)
        DEFAULT_TERMINAL_TRANSCRIPT_ROWS else value
```
Use normalized value for `TerminalConfig.maxScrollback` and `maxScrollbackRows` (make `internal val maxScrollbackRows`).

At the end of `resize()` after pending-wrap/reanchor/fit updates, call `johNan.snapshotScreenState()` before updating last-scrollback/change counters so `screenState.value` always matches the new buffer.

- [ ] **Step 3: Run tests green and commit**

Run the two test classes, then `./gradlew :terminal-emulator:test`.
Commit:
```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt terminal-emulator/src/test/java/com/termux/terminal/ResizeSynchronizedOutputTest.kt terminal-emulator/src/test/java/com/termux/terminal/TranscriptRowsNormalizationTest.kt
git commit -m "Fixed(terminal): Publish resized state and normalize transcript rows"
```

---

### Task 3: Defer terminal colour reset across parser boundaries

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt`
- Reference: `docs/specs/2026-12-09-engine-colour-reset-design.md`

**Interfaces:**
- Produces: private `pendingColorReset: Boolean`, `overridesRemain(): Boolean`, `flushColorReset(): Boolean`; unchanged public `reloadColorScheme()`, `reset()`, `append(byte[], int)`.

- [ ] **Step 1: Write failing incomplete-escape test**

Add `ColorParityTest.reloadDuringIncompleteEscapeDropsOverridesAfterNextChunk`:
- Feed an incomplete OSC sequence (e.g. `"\u001B]10;rgb:ffff/0000/"`) so parser ends mid-escape.
- Set scheme color 1 to `#123456`; call `reloadColorScheme()`; assert local `mColors[1] == 0xff123456`.
- Feed completion/output chunk (`"0000\u001B\\x"`).
- Assert engine overrides are empty and `mColors[1] == 0xff123456`; assert notification count increments only once for reload.

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.ColorParityTest"`.
Expected: new test fails; overrides resurrect/remain.

- [ ] **Step 2: Implement pending reset**

In `TerminalEmulator`:
- Add `private var pendingColorReset = false`.
- `reloadColorScheme()`: attempt current reset injection, reset local `mColors` from scheme, sync colors, notify once; set `pendingColorReset = overridesRemain()`.
- `append(buffer, length)`: before parsing chunk, if `pendingColorReset` feed reset bytes; parse chunk; after parsing, if `pendingColorReset` feed reset bytes once more at parser boundary; clear flag when `!overridesRemain()`; sync colors without duplicate callbacks.
- `reset()`: clear `pendingColorReset` and keep current reset sequence behavior.
- Keep `ColorParityTest.reloadColorSchemeDropsEngineOverrides` passing for idle parser.

- [ ] **Step 3: Run tests green and commit**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.ColorParityTest"` then `./gradlew :terminal-emulator:test`.
Commit:
```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt
git commit -m "Fixed(terminal): Flush deferred colour reset at parser boundaries"
```

---

### Task 4: Make bracketed paste enqueue atomic

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/TerminalSessionWriteBackpressureTest.kt`

**Interfaces:**
- Consumes: `TerminalSession.write(byte[], int, int)` non-blocking whole-write contract in `ByteQueue.writeNonBlocking`.
- Produces: `paste(text: String)` builds one byte array and calls `write` once.

- [ ] **Step 1: Write failing partial-paste overflow test**

Add `pasteNearBacklogLimitIsAllOrNothing`:
- Start session, create emulator, append `\u001B[?2004h` to enable bracketed paste.
- Fill session write queue to leave room for the 6-byte `ESC[200~` prefix but not the whole bracketed body (use known 1 MiB queue max and a body of at least 64 bytes).
- Call `emulator.paste("0123456789...")`.
- Read queue bytes and assert stored bytes equal the filler prefix exactly: either all bracketed bytes accepted or none; never a lone `\u001B[200~` prefix.

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.TerminalSessionWriteBackpressureTest"`.
Expected: fails (prefix present without body).

- [ ] **Step 2: Implement single enqueue**

Build `ByteArrayOutputStream` with optional `\u001B[200~`, sanitized body bytes, optional `\u001B[201~`; call `session.write(all, 0, all.size)` once.

- [ ] **Step 3: Run tests green and commit**

Run backpressure test, then `:terminal-emulator:test`.
Commit:
```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt terminal-emulator/src/test/java/com/termux/terminal/TerminalSessionWriteBackpressureTest.kt
git commit -m "Fixed(terminal): Queue bracketed paste as one atomic write"
```

---

### Task 5: Terminal input, accessibility, and selection bounds fixes

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalGestureHandler.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/ImeTextEncoder.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalGeometry.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/textselection/TextSelectionCursorController.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalGestureHandlerTest.kt`
- Test: `terminal-view/src/test/java/com/termux/view/ImeTextEncoderTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalGeometryTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/textselection/TextSelectionCursorControllerTest.java`

**Interfaces:**
- Produces: `internal fun shouldPasteOnTertiaryButton(action: Int, buttonState: Int): Boolean`, `TerminalGeometry.visibleSelectionEndRow(topRow: Int, rows: Int): Int`, `TextSelectionCursorController.clampSelectionColumn(column: Int, columns: Int): Int`.
- Changes: `getText()` passes `visibleSelectionEndRow(topRow, rows)`; `updatePosition` clamps both `mSelX1/mSelX2` to `0..mColumns-1`.

- [ ] **Step 1: Write failing tests**

- `TerminalGestureHandlerTest`: pure helper asserts true only when action == `ACTION_DOWN` and `(buttonState and BUTTON_TERTIARY) != 0`; add motion test verifying MOVE with tertiary button state does not paste.
- `ImeTextEncoderTest`: encode `"\u0000"` returns one stroke `codePoint == 0`, `controlHeld == false` (or true? choose no control remap; explicitly `0` remains NUL).
- `TerminalGeometryTest`: `visibleSelectionEndRow(-3, 24) == 20`.
- `TextSelectionCursorControllerTest`: `clampSelectionColumn(25, 20) == 19`, `clampSelectionColumn(-1, 20) == 0`; existing `validCursorColumn` test for beyond-line behavior remains but `updatePosition` clamps result.

Run: `./gradlew :terminal-view:test --tests "com.termux.view.TerminalGestureHandlerTest" --tests "com.termux.view.ImeTextEncoderTest" --tests "com.termux.view.TerminalGeometryTest" --tests "com.termux.view.textselection.TextSelectionCursorControllerTest"`.
Expected: failures for new helper/behavior.

- [ ] **Step 2: Implement**

- `TerminalGestureHandler.onTouchEvent`: replace tertiary-button condition with `shouldPasteOnTertiaryButton(action, event.buttonState)`, call `pasteFromClipboard()`, then `return true`.
- `ImeTextEncoder.encode`: special-case `codePoint == 0` to keep `0` and `ctrlHeld = false`; keep newline/other C0 mappings unchanged.
- `TerminalGeometry`: add `visibleSelectionEndRow`; use in `TerminalView.getText()`.
- `TextSelectionCursorController`: add clamp helper; after `getValidCurX` in both handle branches set `mSelX1 = clampSelectionColumn(mSelX1, emulator.mColumns)` / `mSelX2 = ...`.
- In `TerminalView.invalidateCursor` expand horizontal invalidation by one cell each side (covering wide glyph and neighboring glide cells).

- [ ] **Step 3: Run tests green and commit**

Run the four test classes, then `./gradlew :terminal-view:test`.
Commit:
```bash
git add terminal-view/src/main/java/com/termux/view/TerminalGestureHandler.kt terminal-view/src/main/java/com/termux/view/ImeTextEncoder.kt terminal-view/src/main/java/com/termux/view/TerminalView.kt terminal-view/src/main/java/com/termux/view/TerminalGeometry.kt terminal-view/src/main/java/com/termux/view/textselection/TextSelectionCursorController.kt terminal-view/src/test/java/com/termux/view/TerminalGestureHandlerTest.kt terminal-view/src/test/java/com/termux/view/ImeTextEncoderTest.java terminal-view/src/test/java/com/termux/view/TerminalGeometryTest.java terminal-view/src/test/java/com/termux/view/textselection/TextSelectionCursorControllerTest.java
git commit -m "Fixed(terminal-view): Harden input, selection bounds and cursor invalidation"
```

---

### Task 6: Cursor/placeholder invalidation and legacy terminal API compatibility

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalAnimator.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/PublicApiCompatibilityTest.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalRendererCursorTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/AnimationReconcileTest.java`

**Interfaces:**
- Produces: `@JvmField var mRows: Int`, `@JvmField var mColumns: Int`, explicit `getMRows()/getMColumns()`, `@JvmField val TERMINAL_CURSOR_STYLES_LIST`; shims `processCodePoint(int)`, `doDecSetOrReset(boolean,int)`, `clearDcsTypeVariables()`, `clearApcTypeVariables()`, `clearOscTypeVariables()`, `toString()`.
- Produces internal `TerminalView.cursorInvalidationColumns(oldCol: Float, newCol: Float): ClosedFloatingPointRange<Float>` and `needsFullImageInvalidation(placements: List<ImagePlacementInfo>): Boolean`.

- [ ] **Step 1: Write failing tests**

- `PublicApiCompatibilityTest` reflection checks:
  - `TerminalEmulator.class.getField("mRows")`, `getField("mColumns")`, `getField("TERMINAL_CURSOR_STYLES_LIST")`.
  - `getMethod("getMRows")`, `getMethod("getMColumns")`, `getMethod("processCodePoint", int.class)`, `getMethod("doDecSetOrReset", boolean.class, int.class)`, `getMethod("clearDcsTypeVariables")`, `getMethod("clearApcTypeVariables")`, `getMethod("clearOscTypeVariables")`, `getMethod("toString")`.
  - Call `processCodePoint('x')` and assert screen contains `x`; call `doDecSetOrReset(false, 2004)` and assert no throw; `toString()` contains `TerminalEmulator`.
- `TerminalRendererCursorTest`: wide glyph cursor invalidation range covers two cells (`cursorInvalidationColumns(4f, 4f)` spans at least `3f..6f` given font width 1? Define helper test with explicit font width axis).
- `AnimationReconcileTest`: `needsFullImageInvalidation(emptyList()) == true` and virtual placement true; normal placement false.

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.PublicApiCompatibilityTest"` and the two view test classes.
Expected: reflection failures (missing fields/methods) and helper failures.

- [ ] **Step 2: Implement compatibility and invalidation**

- Add `@JvmField var mRows`/`mColumns` initialized from `rows/columns`, updated after `resize`/`reset`; keep explicit `getMRows/getMColumns` for existing compiled callers. Change internal uses to fields.
- Make `TERMINAL_CURSOR_STYLES_LIST` an `@JvmField val`.
- Shims: `processCodePoint(b)` write one byte through `append`; `doDecSetOrReset(setting, externalBit)` append `ESC[?<bit>h/l`; clear* no-op with compatibility comment; `toString` return old-style dimensions string.
- `TerminalView.invalidateCursor` call new bounds helper; `TerminalAnimator.invalidateAnimatedImage` use `needsFullImageInvalidation(placements)` and call `host.invalidate()` when true.

- [ ] **Step 3: Run tests green and commit**

Run the three test classes, then `./gradlew :terminal-emulator:test :terminal-view:test`.
Commit:
```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt terminal-view/src/main/java/com/termux/view/TerminalAnimator.kt terminal-view/src/main/java/com/termux/view/TerminalView.kt terminal-emulator/src/test/java/com/termux/terminal/PublicApiCompatibilityTest.kt terminal-view/src/test/java/com/termux/view/TerminalRendererCursorTest.java terminal-view/src/test/java/com/termux/view/AnimationReconcileTest.java
git commit -m "Fixed(terminal): Keep legacy API and broaden cursor/image invalidation"
```

---

### Task 7: Preserve destination on failed copy/move

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/file/FileCopyMove.java`
- Test: `termux-shared/src/test/java/com/termux/shared/file/FileCopyMoveAtomicReplaceTest.java`

**Interfaces:**
- Consumes: existing `FileUtils.copyRegularFile(...)`, `FileUtils.moveRegularFile(...)`, `FileCopyMove.copyFileAtomically(...)`.
- Produces: regular-file copies do not pre-delete destination; only directory/symlink entries require pre-removal.

- [ ] **Step 1: Write failing test**

`FileCopyMoveAtomicReplaceTest.copyFailureKeepsExistingDestination`:
- Create source regular file and destination with `"old"`.
- Make source unreadable with `assumeTrue` (skip only if filesystem ignores mode).
- Call `FileCopyMove.copyRegularFile("test", src, dest, false)` and assert error is non-null and destination still exists with `"old"`.

Run: `./gradlew :termux-shared:test --tests "com.termux.shared.file.FileCopyMoveAtomicReplaceTest"`.
Expected: destination deleted/empty before fix.

- [ ] **Step 2: Implement pre-delete narrowing**

In `FileCopyMove.copyOrMoveFile`:
- Remove destination pre-delete for regular-file copy branch; let `copyFileAtomically` replace destination.
- Keep pre-delete only when source type is directory/symlink.
- Move path: avoid deleting destination before rename retry for regular files when rename can overwrite; if retry still fails and fallback copy runs, use atomic copy over existing destination instead of deleting first.

- [ ] **Step 3: Run tests green and commit**

Run new test then `./gradlew :termux-shared:test`.
Commit:
```bash
git add termux-shared/src/main/java/com/termux/shared/file/FileCopyMove.java termux-shared/src/test/java/com/termux/shared/file/FileCopyMoveAtomicReplaceTest.java
git commit -m "Fixed(shared): Preserve destination on failed file copies"
```

---

### Task 8: ReportActivity rotation must not delete serialized report

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/activities/ReportActivity.java`
- Test: `app/src/test/java/com/termux/shared/activities/ReportActivityRotationTest.kt` (app module already has Robolectric and depends on `:termux-shared`).

**Interfaces:**
- Produces: `onDestroy()` skips `deleteReportInfoFile` while `isChangingConfigurations()`; `onCreate()` prefers `savedInstanceState` when it contains the report object/path before falling back to intent extras; existing `ReportActivity.newInstance` file-backed path unchanged.

- [ ] **Step 1: Write failing rotation test**

`ReportActivityRotationTest` (Robolectric):
- Create a `ReportInfo` large enough for `ReportActivity.newInstance(context, info)` to serialize to `context.cacheDir/report_activity/report_info_*`; get `contentIntent`.
- Launch `ReportActivity` from intent with Robolectric (`buildActivity(ReportActivity::class.java, intent).setup()`), verify file exists.
- Trigger a configuration change (`ActivityController.configurationChange(...)` or equivalent) and assert the file still exists, recreated activity is not finishing, and report text displays; destroy a finishing instance and assert file is deleted.

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.shared.activities.ReportActivityRotationTest"`.
Expected: file deleted during rotation and recreated activity finishes/fails.

- [ ] **Step 2: Implement**

In `onDestroy()`:
```java
if (!isChangingConfigurations()) {
    deleteReportInfoFile(this, mReportInfoFilePath);
}
```
In `onCreate()` use `savedInstanceState` when it carries either `EXTRA_REPORT_INFO_OBJECT_FILE_PATH` or `EXTRA_REPORT_INFO_OBJECT`, otherwise use `getIntent().getExtras()`.

- [ ] **Step 3: Run tests green and commit**

Run new test then `./gradlew :termux-shared:test :app:testDebugUnitTest`.
Commit:
```bash
git add termux-shared/src/main/java/com/termux/shared/activities/ReportActivity.java app/src/test/java/com/termux/shared/activities/ReportActivityRotationTest.kt
git commit -m "Fixed(shared): Keep serialized report file across rotation"
```

---

### Task 9: Stop following internal symlinks and fix shared environment/notification defects

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/file/FileDelete.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/notification/TermuxNotificationUtils.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/settings/preferences/TermuxAppSharedPreferences.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/shell/command/environment/TermuxAppShellEnvironment.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/android/AndroidUtils.java`
- Test: `termux-shared/src/test/java/com/termux/shared/file/FileUtilsTest.java`
- Test: `termux-shared/src/test/java/com/termux/shared/termux/shell/command/environment/TermuxAppShellEnvironmentTest.java`
- Test: `app/src/test/java/com/termux/shared/termux/notification/TermuxNotificationUtilsTest.kt`

**Interfaces:**
- Produces: `FileDelete.collectFilesOlderThan` skips `FileType.SYMLINK` entries before descending; notification allocation uses `mMultiProcessSharedPreferences` + `commit`; `static String buildSeInfo(String seInfo, String seInfoUser)` omits null parts.

- [ ] **Step 1: Write failing tests**

- `FileUtilsTest`: create `root/sub/old.txt` with old mtime, symlink `root/link -> root/sub`; call `FileUtils.collectFilesOlderThan(root, now, file -> file.isDirectory(), collected)`; assert `old.txt` collected exactly once and no path starts with `root/link`.
- `TermuxAppShellEnvironmentTest`: `buildSeInfo(null, null)` is `""`/null, `buildSeInfo(null, "u:r") == "u:r"`, `buildSeInfo("default", "u:r") == "defaultu:r"` (matches old concatenation rule when both set); assert literal `"null"` never produced.
- `TermuxNotificationUtilsTest` (Robolectric): get `com.termux_preferences` multi-process instance, call `getNextNotificationId(context)`, assert the multi-process instance sees the committed increment immediately; two calls return distinct IDs.

Run: `./gradlew :termux-shared:test --tests "com.termux.shared.file.FileUtilsTest" --tests "com.termux.shared.termux.shell.command.environment.TermuxAppShellEnvironmentTest"` and `./gradlew :app:testDebugUnitTest --tests "com.termux.shared.termux.notification.TermuxNotificationUtilsTest"`.
Expected: new tests fail.

- [ ] **Step 2: Implement**

- `FileDelete.collectFilesOlderThan`: use `FileUtils.getFileType(file.getPath(), false)`; skip symlink entries (`continue`) before `isDirectory` recursion/collection.
- Notification: in `TermuxAppSharedPreferences`, make `getLastNotificationId`/`setLastNotificationId` use `mMultiProcessSharedPreferences` and `commit` (`setInt(..., true)`); in `TermuxNotificationUtils`, allocate via a synchronized multi-process increment helper (or existing `getAndIncrementInt` wrapper on the same preferences) so `apply` cannot lag across processes.
- SELinux: add `buildSeInfo` helper in `TermuxAppShellEnvironment`, use it in both env assembly and `AndroidUtils` report text; omit env when result empty.

- [ ] **Step 3: Run tests green and commit**

Run tests, then `./gradlew :termux-shared:test :app:testDebugUnitTest`.
Commit:
```bash
git add termux-shared/src/main/java/com/termux/shared/file/FileDelete.java termux-shared/src/main/java/com/termux/shared/termux/notification/TermuxNotificationUtils.java termux-shared/src/main/java/com/termux/shared/termux/settings/preferences/TermuxAppSharedPreferences.java termux-shared/src/main/java/com/termux/shared/termux/shell/command/environment/TermuxAppShellEnvironment.java termux-shared/src/main/java/com/termux/shared/android/AndroidUtils.java termux-shared/src/test/java/com/termux/shared/file/FileUtilsTest.java termux-shared/src/test/java/com/termux/shared/termux/shell/command/environment/TermuxAppShellEnvironmentTest.java app/src/test/java/com/termux/shared/termux/notification/TermuxNotificationUtilsTest.kt
git commit -m "Fixed(shared): Skip symlinks and harden notification and seInfo handling"
```

---

### Task 10: Restore background session finish callback and float service refresh

**Files:**
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionServiceClient.kt`
- Modify: `app/src/main/java/com/termux/app/ui/floating/FloatController.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxService.kt`
- Test: `app/src/test/java/com/termux/app/terminal/TermuxTerminalSessionServiceClientTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/floating/FloatControllerTest.kt`
- Test: `app/src/test/java/com/termux/app/TermuxServiceFloatLifecycleTest.kt`

**Interfaces:**
- Produces: `TermuxTerminalSessionServiceClient.onSessionFinished(TerminalSession)` calls `mService.getTermuxSessionForTerminalSession(finishedSession)?.finish()`.
- Produces: `FloatController(..., onSessionStateChanged: () -> Unit = {})`; invokes on create/show/stop/onSessionFinished. `TermuxService.getFloatController()` passes `{ updateNotification() }`; `refreshFloatBubbleSizeIfCreated()` no-ops when controller absent.

- [ ] **Step 1: Write failing tests**

- `TermuxTerminalSessionServiceClientTest`: build `TermuxService` with Robolectric, create a `TermuxSession` via `TermuxSession.execute`/reflection helper (see `FloatControllerTest.newTermuxSession()`), inject into service session list or set up service fake; invoke service client `onSessionFinished`; assert `TermuxSession.executionCommand` reaches finished/processed state and session removed via service callback. If full session requires too much Android, expose test seam on service to list/resolve session and pin callback wiring.
- `FloatControllerTest`: pass callback counter; assert callback fires on session finish and stop; existing tests compile with default callback.
- `TermuxServiceFloatLifecycleTest` (Robolectric): start service, call `ACTION_TOGGLE_FLOAT` with overlay permission denied; assert service stops/update notification path invoked (shadow stopped service or notification refresh); create float session and call finish; assert notification/stop check runs.

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.terminal.TermuxTerminalSessionServiceClientTest" --tests "com.termux.app.ui.floating.FloatControllerTest" --tests "com.termux.app.TermuxServiceFloatLifecycleTest"`.
Expected: callback/floating service tests fail.

- [ ] **Step 2: Implement**

- Override `onSessionFinished` in service client as above.
- Add `onSessionStateChanged` parameter to `FloatController`, call after `floatSession` changes in `showNewSession`, `stop`, `onSessionFinished`; keep existing positional callers via default parameter.
- In `TermuxService.getFloatController()` pass callback; add `fun refreshFloatBubbleSizeIfCreated()` used by `TermuxActivity.applyCustomLayoutIfChanged()` instead of `getFloatController()?.refreshBubbleSize()`; ensure failed `showNewSession`/`actionToggleFloat` still updates notification/stop decision.

- [ ] **Step 3: Run tests green and commit**

Run three classes, then `./gradlew :app:testDebugUnitTest`.
Commit:
```bash
git add app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionServiceClient.kt app/src/main/java/com/termux/app/ui/floating/FloatController.kt app/src/main/java/com/termux/app/TermuxService.kt app/src/test/java/com/termux/app/terminal/TermuxTerminalSessionServiceClientTest.kt app/src/test/java/com/termux/app/ui/floating/FloatControllerTest.kt app/src/test/java/com/termux/app/TermuxServiceFloatLifecycleTest.kt
git commit -m "Fixed(app): Finish background sessions and refresh float service state"
```

---

### Task 11: Fix app terminal/activity state and nullability

**Files:**
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalViewClient.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/TerminalBackgroundController.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt`
- Test: `app/src/test/java/com/termux/app/terminal/TermuxTerminalViewClientNullabilityTest.kt`
- Test: `app/src/test/java/com/termux/app/terminal/TerminalBackgroundControllerTest.kt`
- Test: `app/src/test/java/com/termux/app/TermuxActivitySessionStateTest.kt`

**Interfaces:**
- Produces: null-safe `onSingleTapUp`/`doPaste`; `TermuxActivity.syncTerminalBackground(forceReload = shouldUseWallpaperTerminalBackground())` on resume; unseen state cleared in `setCurrentSession`/session-change hook; tracker cleanup only on confirmed close; palette shortcut gated by `!getProperties().areHardwareKeyboardShortcutsDisabled()`.

- [ ] **Step 1: Write failing tests**

- Nullability: Robolectric `TermuxActivity` without session; `TermuxTerminalViewClient.onSingleTapUp` and `doPaste` do not throw.
- Background controller: existing `TerminalBackgroundControllerTest` add `wallpaperResumeReloadsExistingBitmap`; start state with bitmap, prefs wallpaper true; force reload clears and loads new wallpaper (before fix onResume calls false and keeps old).
- Session state: Robolectric activity test with two sessions; mark inactive unseen, switch via `switchToSession` / `setCurrentSession`, assert active session clears unseen state; close with confirmation Cancel leaves trackers intact; with disabled hardware shortcuts set palette Ctrl+Shift+K does not open palette.

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.terminal.TermuxTerminalViewClientNullabilityTest" --tests "com.termux.app.terminal.TerminalBackgroundControllerTest" --tests "com.termux.app.TermuxActivitySessionStateTest"`.
Expected: fail.

- [ ] **Step 2: Implement**

- Guard `getCurrentSession()?.getEmulator()` and use `pasteText(emulator, text)` helper in `doPaste`.
- `TermuxActivity.onResume`: call `syncTerminalBackground(true)` when wallpaper background mode active (retain false for custom image unless revision changed).
- Clear unseen tracker and sessions state in `setCurrentSession`/`onCurrentSessionChanged` for every switch path; make `recordSessionOutput` clear unseen if session is now active.
- Move `mSessionOutputTracker.remove`/`mSessionActivityTracker.remove` from `closeSessionById` before dialog into confirmed close callbacks only.
- Gate palette shortcut condition with `!getProperties().areHardwareKeyboardShortcutsDisabled()`.

- [ ] **Step 3: Run tests green and commit**

Run three classes, then `./gradlew :app:testDebugUnitTest`.
Commit:
```bash
git add app/src/main/java/com/termux/app/terminal/TermuxTerminalViewClient.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/java/com/termux/app/terminal/TerminalBackgroundController.kt app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt app/src/test/java/com/termux/app/terminal/TermuxTerminalViewClientNullabilityTest.kt app/src/test/java/com/termux/app/terminal/TerminalBackgroundControllerTest.kt app/src/test/java/com/termux/app/TermuxActivitySessionStateTest.kt
git commit -m "Fixed(app): Guard terminal view state and refresh session indicators"
```

---

### Task 12: Move installer retry off main thread and clean UI state leaks/mismatches

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxInstaller.kt`
- Modify: `app/src/main/java/com/termux/app/ui/background/BlurLayer.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellBackground.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceSavedStateCodec.kt`
- Modify: `app/src/main/java/com/termux/app/data/keys/ExtraKeysSourceReader.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Test: `app/src/test/java/com/termux/app/TermuxInstallerRetryTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/background/BlurLayerTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`
- Test: `app/src/test/java/com/termux/app/data/keys/ExtraKeysSourceReaderTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/studio/ExtraKeysEditorTest.kt`

**Interfaces:**
- Produces: `TermuxInstaller.clearPrefixForRetry(activity, listener, whenDone)` runs deletion on worker before calling `setupBootstrapIfNeeded`; `BlurLayer.release()` drops cached bitmap/RenderNode recording; `readDisplaySettings(null).marginEnabled == true`; `ExtraKeysSourceReader` source is PRESET/DEFAULT when `propertyPageError` true; label coroutine removes request id in `finally` and checks live id before writing.

- [ ] **Step 1: Write failing tests**

- `TermuxInstallerRetryTest`: assert retry deletion runs off main thread (worker latch / shadow looper) and calls setup after completion.
- `BlurLayerTest`: draw with bitmap, call `release()`, assert internal retained picture cleared and subsequent draw re-records.
- `AppearanceStateTest`: `readDisplaySettings(null).marginEnabled` is true; saved codec missing field falls back true matching `TermuxPreferenceConstants.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT`.
- `ExtraKeysSourceReaderTest` / `ExtraKeysEditorTest`: invalid/oversized property page with `propertyPageXError=true` resolves source to preset/default, not `PROPERTY`.

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxInstallerRetryTest" --tests "com.termux.app.ui.background.BlurLayerTest" --tests "com.termux.app.ui.appearance.AppearanceStateTest" --tests "com.termux.app.data.keys.ExtraKeysSourceReaderTest" --tests "com.termux.app.ui.studio.ExtraKeysEditorTest"`.
Expected: fail.

- [ ] **Step 2: Implement**

- `TermuxInstaller`: in positive retry button schedule deletion on a background executor/thread, then `runOnUiThread { setupBootstrapIfNeeded(...) }`; do not block dialog callback.
- `BlurLayer`: add `fun release()` clearing `recordedPicture`, `recordedWidth/Height`, `node?.discardDisplayList()` when supported; call from `ShellBackground` when `state.bitmap == null` (e.g. `LaunchedEffect(imageBitmap)`).
- `AppearanceState.readDisplaySettings`: use `preferences?.isMarginEnabled() ?: TermuxPreferenceConstants.TERMUX_APP.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT`; codec default same true.
- `ExtraKeysSourceReader.extraKeysSourceFor`: if property present but page error or parsed page null, fall through to preset/default.
- `TermuxActivity` label coroutine: `try { ... } finally { mSessionLabelRequests.remove(stableId) }`; before writing results verify session id still live.
- `TermuxActivity.applyCustomLayoutIfChanged`: call `mTermuxService?.refreshFloatBubbleSizeIfCreated()`.

- [ ] **Step 3: Run tests green and commit**

Run tests, then `./gradlew :app:testDebugUnitTest`.
Commit:
```bash
git add app/src/main/java/com/termux/app/TermuxInstaller.kt app/src/main/java/com/termux/app/ui/background/BlurLayer.kt app/src/main/java/com/termux/app/ui/ShellBackground.kt app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt app/src/main/java/com/termux/app/ui/appearance/AppearanceSavedStateCodec.kt app/src/main/java/com/termux/app/data/keys/ExtraKeysSourceReader.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/test/java/com/termux/app/TermuxInstallerRetryTest.kt app/src/test/java/com/termux/app/ui/background/BlurLayerTest.kt app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt app/src/test/java/com/termux/app/data/keys/ExtraKeysSourceReaderTest.kt app/src/test/java/com/termux/app/ui/studio/ExtraKeysEditorTest.kt
git commit -m "Fixed(app): Move retry work off main and release UI/state leaks"
```

---

### Task 13: Sync dependency verification metadata

**Files:**
- Modify: `gradle/verification-metadata.xml`
- Verify: `build.gradle:28` netty force `4.1.141.Final` and `gradle/verification-metadata.xml` netty entries match.

**Interfaces:**
- Consumes: ledger command `./gradlew --write-verification-metadata sha256 help test lint :app:assembleDebug :app:assembleRelease -PndkVersion=30.0.16248370` (adjust if release native host unsupported; resolve the same configuration that pulls netty).
- Produces: verification metadata containing checksums for forced netty 4.1.141.Final or a removed unused force if investigation proves no build configuration resolves it.

- [ ] **Step 1: Inspect netty resolution**

Run: `./gradlew dependencyInsight --dependency netty-buffer --configuration classpath` and check which build/lint/test configurations resolve `io.netty`.
Confirm whether forced `4.1.141.Final` is resolved anywhere; do not change security force blindly.

- [ ] **Step 2: Regenerate metadata**

Run the repository metadata regeneration command from `docs/ledger/outstanding-work.md:1015` (or a reduced task list resolving the configuration identified in Step 1). Ensure `grep "4.1.141.Final" gradle/verification-metadata.xml` finds each netty artifact resolved by build. If the force is dead across all configurations, remove the stale netty force and metadata mismatch; prefer updating metadata when force is active.

- [ ] **Step 3: Verify strict verification**

Run: `./gradlew test lint :app:assembleDebug`.
Expected: BUILD SUCCESSFUL; no dependency verification error.

- [ ] **Step 4: Commit**

```bash
git add gradle/verification-metadata.xml build.gradle
git commit -m "Fixed(build): Sync netty verification metadata"
```

---

### Task 14: Clear remaining non-backup lint warnings

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxInstaller.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/FontSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceComponents.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ChromeSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/StatusIndicatorTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/ConfirmDialog.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/ShellDialog.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionBarIcons.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `termux-shared/build.gradle`, `gradle/libs.versions.toml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt` and existing Compose tests.

**Interfaces:**
- Produces: `@SuppressLint("StaticFieldLeak")` justified on `TermuxInstaller.installState`; `LocalWindowInfo.current.containerSize` in `FontSection`; modifier parameter naming/order fixed; non-backup unused strings removed; `libs.commons.io` catalog alias; `Color.TRANSPARENT.toArgb().toDrawable()`; SVG path space between `z` and `m`; `mutableIntStateOf` in `Palette256Dialog`.

- [ ] **Step 1: Apply lint-list fixes without touching backup resources**

- `TermuxInstaller.kt:190`: annotate `installState` with `@SuppressLint("StaticFieldLeak")` and comment documenting `detach(activity)` clearing.
- `FontSection.kt:170`: compute preview cap from `LocalWindowInfo.current.containerSize.height` converted px→dp with `LocalDensity` instead of `LocalConfiguration.screenHeightDp`.
- Compose modifier warnings: make first optional `Modifier` parameter named `modifier` and first optional for internal composables; update call sites/tests: `AppearanceConfirmDialog`/`ShellConfirmDialog` rename `confirmModifier` to `modifier` while keeping `dismissModifier`; `AppearanceResetButton` move `modifier` before `enabled`; `AppThemePreview` move `modifier` before `customPresets`; `ColorRow` move `modifier` before `chevronTag`; `StatusIndicatorTab` move `modifier` before `legacyMasterOff`.
- Remove unused non-backup strings: `appearance_palette_open`, `appearance_unsaved_changes`, `appearance_layout_scale_summary`, `appearance_layout_corner_radius_summary`, `appearance_status_indicator_{max_width,text_size,padding_h,padding_v,opacity,corner_radius,border_width}_summary`, `error_termux_service_unsupported_execution_command_runner`. Leave `backup_directory_label` and `backup_restored_partial` untouched.
- Add `commonsIo = "2.22.0"` and `commons-io` library alias to `gradle/libs.versions.toml`; replace direct deps in `termux-shared/build.gradle` with `libs.commons.io`; keep root `force` line unchanged.
- `ShellDialog.kt:33`: use `Color.TRANSPARENT.toArgb().toDrawable()` with `androidx.core.graphics.drawable.toDrawable`.
- `SessionBarIcons.kt:90`: add separating space after `z` before `m` in SVG path string.
- `ColorSection.kt:203`: use `mutableIntStateOf(...)` for Int dialog state.

- [ ] **Step 2: Run lint + tests**

Run: `./gradlew :app:lintDebug :termux-shared:lintDebug :app:testDebugUnitTest :termux-shared:test`.
Expected: `:termux-shared:lint` 0 warnings; `:app:lintDebug` 0 errors and only 2 expected backup warnings (`backup_directory_label`, `backup_restored_partial`).

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java app/src/main/res/values/strings.xml termux-shared/build.gradle gradle/libs.versions.toml
git commit -m "Changed(app): Clear remaining non-backup lint warnings"
```

---

### Task 15: Reconcile non-backup docs and remove dead non-backup code

**Files:**
- Modify: `README.md` (snippet line only; leave backup section untouched)
- Modify: `docs/specs/2026-12-10-customization-design.md`
- Modify: `docs/specs/2026-12-13-app-shape-scale-and-keycaps-design.md`
- Modify: `docs/specs/2026-12-16-component-customization-design.md`
- Modify: `docs/specs/2026-12-18-session-indicator-design.md`
- Modify: `docs/ledger/outstanding-work.md` (non-backup header/Java/device-check statements only)
- Modify: `docs/ledger/manual-checks.md` (only if non-backup status statuses can be corrected without editing backup sections; otherwise leave backup rows untouched)
- Modify: `app/src/main/java/com/termux/app/data/ui/UiPreferences.kt`
- Modify: `app/src/main/java/com/termux/app/ui/studio/SessionBarStyleEditor.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (stale snippet comments only)
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt` and `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt` (optional: remove misplaced `leaf.layout.actions` search entry if no control owns it)
- Test: `app/src/test/java/com/termux/app/data/ui/UiPreferencesKeysTest.kt` (assert key set frozen to used keys only; compile covers references).
- **Do not modify**: `PRODUCT.md` backup references, `CHANGELOG.md` backup entry, `docs/ledger` backup sections, `scripts/termux-sync`, or any backup files.

**Interfaces:**
- Produces: README snippets description matches current palette/session-bar behavior; 4 shipped specs marked implemented/approved; `UiPreferenceKeys.TAB_SUBTITLES`/`COMMAND_PALETTE` removed; stale snippet-chip comments and unreachable `EXTRA_SNIPPET_CHIP` size-unit branch removed while keeping persisted `snippet_chip` codec field for backward compatibility.

- [ ] **Step 1: Update docs**

- README `75-76`: replace chip-row claim with “Snippets stored in Settings → Input → Snippets, available from the command palette and session-bar controls.”
- Specs: change `proposed`/`awaiting review` status lines to `approved`/`implemented` with shipped-date references where ledger/changelog confirms (customization, shape scale/keycaps, component customization, session indicator).
- `outstanding-work.md`: fix archive note actual current spec list, Java 17→21, and device-check statement to reference pending manual checks without changing backup entries.
- `manual-checks.md`: replace header's contradicted “all rows are closed” sentence with accurate status (pending D-61/D-63/D-64 and later sections); leave backup rows/history untouched.
- Leave backup-related docs/rows unchanged per scope.

- [ ] **Step 2: Remove dead non-backup code**

- Remove `TAB_SUBTITLES` and `COMMAND_PALETTE` constants from `UiPreferenceKeys`. Add `UiPreferencesKeysTest` pinning the surviving used keys.
- Update stale snippet comments in `TermuxActivity.kt:311,1085` to say snippet state feeds the command palette/session-bar actions, not a chip row.
- Remove unreachable `ComponentPart.EXTRA_SNIPPET_CHIP` branch from `SessionBarStyleEditor.sizeUnitRes`; leave `ExtraKeysStyle.snippetChip`/codec/resolver persisted schema untouched for old config compatibility and document `ExtraKeysPreset`/keyboard preset methods as legacy frozen preference API rather than removing them.
- Remove `leaf.layout.actions` from `LeafSettings` and its `TargetAnchor` from `LayoutSection` because no control edits `visibleSessionActions`; run catalog/search tests.

- [ ] **Step 3: Verify**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :termux-shared:lintDebug` and `rg -n "TAB_SUBTITLES|COMMAND_PALETTE|quick-insert chips" app README.md docs/specs`.
Expected: no stale references; only expected backup lint warnings remain.

- [ ] **Step 4: Commit**

```bash
git add README.md docs/specs/2026-12-10-customization-design.md docs/specs/2026-12-13-app-shape-scale-and-keycaps-design.md docs/specs/2026-12-16-component-customization-design.md docs/specs/2026-12-18-session-indicator-design.md docs/ledger/outstanding-work.md app/src/main/java/com/termux/app/data/ui/UiPreferences.kt app/src/main/java/com/termux/app/ui/studio/SessionBarStyleEditor.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt
git commit -m "Fixed(docs): Reconcile non-backup docs and remove dead UI keys"
```

---

### Final verification gate

- [ ] Run `./gradlew test lint`; expected BUILD SUCCESSFUL with only the 2 known backup lint warnings in `:app`.
- [ ] Run `./gradlew :app:assembleDebug`; expected BUILD SUCCESSFUL.
- [ ] Run `git diff --check`; expected clean.
- [ ] Review `git diff --stat` and confirm no file under `app/src/main/java/com/termux/app/{data,domain,ui}/backup`, `scripts/termux-sync`, or backup tests/strings changed.
- [ ] Run `rg -n "TERMINAL_CURSOR_STYLES_LIST|processCodePoint|mColumns|mRows"` and confirm compatibility shims compile.
- [ ] Stage/commit final remaining changes if any; do not amend previous task commits unless a later task fixes its own bug.
