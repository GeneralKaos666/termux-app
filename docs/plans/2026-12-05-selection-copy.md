# Selection Copy Correctness Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restore old-engine copy semantics in the facade: inclusive `x2`, trimmed trailing spaces, joined soft-wrapped rows, wide-character correctness and transcript clamping.

**Architecture:** Replace the naive row loop in `TerminalBuffer.getSelectedText` with the old algorithm adapted to `TerminalScreenState`, add the old overloads, and route the transcript helpers through them.

**Tech Stack:** Kotlin 2.4.21, Java 21 target, JUnit 4, JohNan terminal-core 1.2.0.

**Spec:** `docs/specs/2026-12-05-selection-copy-design.md`

## Global Constraints

- Java 21 target; GPG-signed commits; Conventional Commits capitalized types.
- No engine types outside `:terminal-emulator`.
- Test commands use `:terminal-emulator:testDebugUnitTest` and `:terminal-view:testDebugUnitTest`.

## Review Focus

- The last selected column must be copied (`x2` inclusive).
- A soft-wrapped token must copy with no newline.
- A hard newline must survive.
- Trailing padding must not appear in copied text.
- Selection above the oldest transcript row or below the screen must clamp, not throw.

---

### Task 1: Old `getSelectedText` contract

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/SelectionCopyTest.kt`

**Interfaces:**
- Produces: three `getSelectedText` overloads from spec §4; `TerminalEmulator.getSelectedText`
  unchanged as the 4-argument delegate.

- [ ] **Step 1: Write failing tests**

Cases: `"abc"` with `(0,0,0,0)` → `"a"`, `(0,0,2,0)` → `"abc"`; `"ab"` → `"ab"` (no trailing
spaces); 10 columns, token `"abcdefghijklmno"` selected across rows 0..1 → the token with no newline;
`"ab\r\ncd"` fully selected → `"ab\ncd"`; `joinBackLines=false` on the wrapped token keeps the
newline; wide character selection returns the glyph once; `y1 = -1000` clamps to the oldest
transcript row; `y2 = 1000` clamps to the last screen row.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.SelectionCopyTest"`

Expected: FAIL — `(0,0,0,0)` returns `""` because `x2` is currently exclusive.

- [ ] **Step 3: Replace the implementation**

Add clamped `y1/y2`, compute `x1/x2` inclusive per row, walk cells skipping `isWideSpacer`, track the
last non-space index, keep trailing content when the row is wrapped and the selection reaches the
end, append per the join rules. Use helper `isRowWrapped(externalRow)`:

```kotlin
private fun isRowWrapped(externalRow: Int): Boolean {
    val state = emulator.johNan.screenState.value
    val abs = state.scrollback.size + externalRow
    return if (abs < state.scrollback.size) {
        emulator.johNan.getScreenBuffer().isScrollbackRowWrapped(abs)
    } else {
        emulator.johNan.getScreenBuffer().isRowWrapped(abs - state.scrollback.size)
    }
}
```

Add the three overloads; the four-argument one calls with `joinBackLines = true`.

- [ ] **Step 4: Run the tests**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.SelectionCopyTest"`

Expected: PASS. `JohNanFacadeBehaviorTest.selectionReturnsVisibleText` keeps
`getSelectedText(0, 0, 3, 0) == "abc"`: column 3 is the trailing space and trimming removes it.

- [ ] **Step 5: Run the module and commit**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/test/java/com/termux/terminal/SelectionCopyTest.kt \
        terminal-emulator/src/test/java/com/termux/terminal/JohNanFacadeBehaviorTest.kt
git commit -S -m "Fixed(terminal): Restore inclusive selection and wrapped-line copy"
```

---

### Task 2: Transcript helper differentiation

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Modify: `terminal-emulator/src/test/java/com/termux/terminal/SelectionCopyTest.kt`

**Interfaces:**
- Produces: `getTranscriptText()`, `getTranscriptTextWithoutJoinedLines()`,
  `getTranscriptTextWithFullLinesJoined()` using the spec overloads.

- [ ] **Step 1: Add failing tests**

Write a wrapped token and a full-width non-wrapped row. Assert:
`getTranscriptTextWithoutJoinedLines()` contains a newline between the wrapped rows;
`getTranscriptTextWithFullLinesJoined()` does not; `getTranscriptText()` matches the default
(`joinBackLines = true, joinFullLines = false`).

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.SelectionCopyTest"`

Expected: FAIL — the two helpers currently return the same text.

- [ ] **Step 3: Implement the helpers**

Delegate to `getSelectedText(0, -activeTranscriptRows, columns, rows - 1, ...)` and trim, per spec
§4. Add `getTranscriptText()` default.

- [ ] **Step 4: Run the tests and the gate**

Run: `./gradlew test`

Expected: PASS, including `TextSelectionCursorControllerTest`.

- [ ] **Step 5: Commit**

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/test/java/com/termux/terminal/SelectionCopyTest.kt
git commit -S -m "Fixed(terminal): Differentiate transcript join modes"
```

---

### Task 3: Device check and close

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-47)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: selection copy fixed)

- [ ] **Step 1: Add D-47** with the three device steps from spec §5.

- [ ] **Step 2: Update §2.6** and note the copy fix.

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`

Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record selection copy parity and its device check"
```
