# JohNan Terminal Engine Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Replace the in-house VT engine in `:terminal-emulator` with `io.github.johnan:terminal-core-android:1.2.0` behind a compatibility facade, keeping PTY, renderer, and public API stable.

**Architecture:** `com.termux.terminal.TerminalEmulator` becomes a Kotlin facade over JohNan's `TerminalEmulator`; `TerminalBuffer` becomes a read adapter over `TerminalScreenState`; `TerminalColors` mirrors Termux's palette. `TerminalSession` keeps PTY logic and calls the facade. `libtermux.so` and `targetSdk` unchanged.

**Tech Stack:** Kotlin 2.4.21, AGP 9.5.3, Gradle 9.9.3, JohNan terminal-core-android 1.2.0.

**Spec:** docs/specs/2026-12-05-johnan-terminal-engine-integration-design.md

## Global Constraints

- `targetSdkVersion=28`, `minSdkVersion=28`, `compileSdkVersion=37` (minor 1), `ndkVersion=30.0.16248370` — unchanged.
- Package identity `com.termux` and `TermuxConstants` unchanged.
- All commits GPG-signed (`-S`); verify with `git verify-commit HEAD`.
- Conventional Commits capitalized types: `Added`, `Changed`, `Fixed`, etc.
- Java/Kotlin source-target 17; core library desugaring.
- No app data cleared on test device without reason.
- Test device only: serial `FY233281031C` (10.0.0.169:33293); never touch emulator-5554.

## Review Focus

- Alternate-screen tracking must not silently drop scrollback/state when apps switch buffers.
- Color parity: Termux's 256-color + dynamic palette must render identically after migration.
- Threading: reader thread calls `processOutputSync` off the UI thread; JohNan is internally synchronized, but facade must not cache stale `ScreenState` across threads.
- Sixel: Phase 1 returns null bitmaps; TerminalView must not crash when Sixel cell encountered.
- `topRow`/scrollback offset semantics must match old `TerminalBuffer` so scroll gestures keep working.

---

### Task 0: Enable Kotlin in :terminal-emulator

**Files:**
- Modify: `terminal-emulator/build.gradle:3`

**Interfaces:** none.

- [x] **Step 1: Change `enableKotlin = false` to `enableKotlin = true`**

- [x] **Step 2: Add dependency on JohNan core**

In `terminal-emulator/build.gradle` dependencies block, add:
`implementation "io.github.johnan:terminal-core-android:1.2.0"`

- [x] **Step 3: Verify resolution**

Run: `./gradlew :terminal-emulator:dependencies --configuration debugRuntimeClasspath | grep johnan`
Expected: terminal-core-android 1.2.0 listed.

- [x] **Step 4: Commit**

`git commit -S -m "Changed(terminal): Enable Kotlin and add JohNan terminal-core dependency"`

---

### Task 1: Create JohNanTerminalEmulator facade (constructor + append + resize + basic props)

**Files:**
- Create: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt` (rename old .java to .bak? Keep old file temporarily as `TerminalEmulatorLegacy.java`? Decision: replace in place; old Java file deleted in this task.)
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalEmulator.java` → delete
- Test: `terminal-emulator/src/test/java/com/termux/terminal/JohNanFacadeSmokeTest.kt`

**Interfaces:**
- Consumes: `TerminalOutput` (session), `TerminalSessionClient`.
- Produces: `TerminalEmulator(session, columns, rows, cellWidthPixels, cellHeightPixels, transcriptRows, client)` constructor; `append(buffer, length)`; `resize(columns, rows, cellWidth, cellHeight)`; `getTitle(): String?`; `cursorRow`, `cursorCol: Int` (properties); `mColumns`, `mRows: Int`; `isAlternateBufferActive: Boolean`; `screen: TerminalBuffer`; `mColors: TerminalColors`; `processOutputSync` internal.

- [x] **Step 1: Write failing smoke test**

```kotlin
class JohNanFacadeSmokeTest {
    @Test
    fun constructAndAppend() {
        val session = FakeTerminalOutput()
        val emu = TerminalEmulator(session, 80, 24, 10, 20, 1000, null)
        emu.append("hello".toByteArray(), 5)
        assertEquals(0, emu.cursorRow) // or appropriate
        assertEquals(80, emu.mColumns)
    }
}
```

- [x] **Step 2: Run test, verify FAIL (class missing)**

Run: `./gradlew :terminal-emulator:test --tests "com.termux.terminal.JohNanFacadeSmokeTest"`
Expected: FAIL.

- [x] **Step 3: Implement facade**

Constructor creates JohNan `TerminalEmulator(TerminalConfig(initialRows=rows, initialCols=columns, maxScrollback=transcriptRows), onOsc52WriteRequested = { text, onConfirm -> session.write(text); onConfirm() }, logCallback = null, onTerminalResponse = { text -> session.write(text.toByteArray()) })`. Note: TerminalOutput.write takes byte[]; convert.

Store `cellWidthPixels`, `cellHeightPixels`, call `setCellDimensionsPx`. `append` calls `processOutputSync(buffer, length)` (JohNan). `resize` calls `resizeSync` + `setCellDimensionsPx`. `cursorRow/Col` read from `johNan.screenState.value`. `mColumns/mRows` from screenState. `isAlternateBufferActive` from `johNan.getScreenBuffer().isUsingAlternateScreen()`. `getTitle()` from `johNan.windowTitle.value`. `screen` returns TerminalBuffer adapter (Task 3). `mColors` (Task 2).

Need `FakeTerminalOutput` for tests: a minimal `TerminalOutput` subclass. Add to test sources.

- [x] **Step 4: Run test, verify PASS**

- [x] **Step 5: Commit**

`git commit -S -m "Added(terminal): Add JohNan-backed TerminalEmulator facade"`

---

### Task 2: TerminalColors adapter

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalColors.java` → convert to Kotlin `TerminalColors.kt` wrapping JohNan palette + Termux palette.
- Test: add color assertions to smoke test.

**Interfaces:**
- Produces: `TerminalColors` with `mCurrentColors: IntArray` (size 256+), `changeCounter: Int`, `reset()`.

- [x] **Step 1: Write failing color test** (assert reset populates mCurrentColors[0..15] with default ANSI).

- [x] **Step 2: Implement**: keep old TerminalColors structure but `reset()` populates from a default palette (unchanged behavior). JohNan dynamic overrides applied via a `applyDynamic(index, rgb)` method. For Phase 1, mirror Termux palette as-is (no JohNan coupling) to avoid color regressions; wire JohNan dynamic colors in Phase 2.

- [x] **Step 3: Run tests PASS.**

- [x] **Step 4: Commit.**

---

### Task 3: TerminalBuffer read adapter

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalBuffer.java` → convert to Kotlin adapter class wrapping `TerminalScreenState`.
- Test: add to smoke test (activeRows, getSelectedText).

**Interfaces:**
- Produces: `TerminalBuffer` with `activeRows`, `activeTranscriptRows: Int`, `getSelectedText(x1,y1,x2,y2): String`, `getLink(row,col): String?`, `getLinkIdAt(row,col): Int`, `changeCounter: Int`, `clearDirtyState()`, `transcriptText: String`, `getSixelBitmap(style): Bitmap?` (returns null in Phase 1), `getSixelRect(style): Rect?` (returns null).

- [x] **Step 1: Write failing test** for activeRows/getSelectedText.

- [x] **Step 2: Implement adapter** reading from `emulator.screenState.value`. Need reference to facade; constructor takes `TerminalEmulator` (facade). `activeRows = screenState.terminalRows`, `activeTranscriptRows = screenState.scrollback.size`. `getSelectedText` iterates cells. `changeCounter` delegates to facade's local counter bumped in `append`.

- [x] **Step 3: Run tests PASS.**

- [x] **Step 4: Commit.**

---

### Task 4: Wire TerminalSession to facade

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java` (minimal: constructor call already matches; ensure `mEmulator.updateTerminalSessionClient`, `resize`, `append` work).

**Interfaces:** none new.

- [x] **Step 1: Build module to find compile errors** from facade API mismatches.

Run: `./gradlew :terminal-emulator:compileKotlin`
Expected: errors listing missing methods; fix iteratively.

- [x] **Step 2: Fix mismatches** (add any missing facade methods discovered: `updateTerminalSessionClient`, `getScreen`, etc.).

- [x] **Step 3: Run `./gradlew :terminal-emulator:test`** — expect old tests to fail; that's Task 6.

- [x] **Step 4: Commit.**

---

### Task 5: Port escape-sequence tests (smoke level)

**Files:**
- Delete obsolete tests in `terminal-emulator/src/test` that reference removed internals (list in commit).
- Keep: `ResizeTest`, `TerminalColorSchemeTest`, `KeyHandlerTest` if still compiling; port others as smoke.

**Interfaces:** none.

- [x] **Step 1: Remove tests that won't compile** (TerminalEmulator-specific internals). Keep a backup list in commit message.

- [x] **Step 2: Add `JohNanEscapeSmokeTest`** processing CSI color, cursor move, clear screen, assert cursor position.

- [x] **Step 3: Run `./gradlew :terminal-emulator:test`** Expected: PASS.

- [x] **Step 4: Commit.**

---

### Task 6: Build app module

**Files:**
- Modify: none expected; verify.

- [x] **Step 1: `./gradlew :app:compileDebugKotlin`** — fix any API mismatches.

- [x] **Step 2: `./gradlew :app:testDebugUnitTest`** — fix.

- [x] **Step 3: Commit any fixes.**

---

### Task 7: Device smoke test

**Files:** none (manual). Still open; the facade changes in this plan are verified by unit tests only.

- [ ] **Step 1: Build debug APK** `./gradlew assembleDebug`.

- [ ] **Step 2: Install to test device** (serial FY233281031C) via adb.

- [ ] **Step 3: Launch, run shell commands, verify colors/cursor/resize/scrollback.**

- [ ] **Step 4: Record in docs/ledger/manual-checks.md.**

---

## Self-review notes

- Spec coverage: all §5 adapter methods mapped to Tasks 1-3. §6 colors Task 2. §7 buffer Task 3. §8 session Task 4. §9 tests Task 5. §10 phases reflected. §11 risks in Review Focus.
- Type consistency: facade property names match old API (`mColumns`, `mRows`, `cursorRow`, etc.) so consumers unchanged.
- Proportion: plan is shorter than a full transcript; bodies left to implementer.