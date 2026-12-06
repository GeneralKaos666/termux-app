# Scrollback selection copy — design

**Date:** 2026-12-05
**Phase:** JohNan engine integration, Phase 2, sub-project 4 of 4

## 1. Problem

The facade's `TerminalBuffer.getSelectedText(x1, y1, x2, y2)` is not behavior-compatible with the
old engine:

1. **`x2` is exclusive.** The old contract treated `x2` as inclusive and clipped `x2 + 1` to the
   column count. `TextSelectionCursorController` passes handle columns as inclusive
   (`getSelectedText(mSelX1, mSelY1, mSelX2, mSelY2)`), so copied text loses the last column.
2. **Trailing spaces are kept.** Every selected row is padded to the full width, so copied text has
   long space runs. The old engine trimmed trailing spaces unless a soft-wrapped row filled the
   width.
3. **Soft-wrapped rows get hard newlines.** The old engine joined a wrapped row with the next one by
   default (`joinBackLines = true`), preserving hard newlines only between logical lines.
4. **Full-line transcript helpers ignore wrapping.** `getTranscriptTextWithoutJoinedLines()` and
   `getTranscriptTextWithFullLinesJoined()` return the same string, while the old API produced
   different text for each.

## 2. Goals and non-goals

**Goals**

- Restore the old `getSelectedText` contract: inclusive `x2`; trailing-space trimming; wrapped-row
  joining; hard newlines between logical lines; full-width-row preservation; wide-character
  handling; transcript bounds clamping.
- Reinstate the old overloads:
  `getSelectedText(x1,y1,x2,y2)`, `(…, joinBackLines)`, `(…, joinBackLines, joinFullLines)`.
- Make the two transcript helpers use the matching overloads.

**Non-goals**

- Replacing Termux's selection handles, menus or touch gestures.
- Engine copy-mode / `SelectionState` adoption.
- New clipboard UI or sharing.

## 3. Algorithm

For each row from `y1..y2` (clamped to `-activeTranscriptRows .. rows-1`):

1. `x1` is 0 for rows after the first; `x2` is the inclusive end column, clamped to `columns - 1`
   for rows before the last, and `columns - 1` for the last row.
2. Walk the row's cells (skipping `isWideSpacer`) from `x1` to `x2` inclusive, tracking the last
   non-space cell.
3. If the row is soft-wrapped into the next row **and** the selection reaches the row end, keep the
   trailing content to the end (a wrapped row's trailing space is real content, matching the old
   engine's `lineFillsWidth` rule).
4. Append the trimmed slice.
5. Append `'\n'` between rows when the next row must start a new logical line:
   - `joinBackLines` (default `true`) and this row is soft-wrapped → no newline;
   - `joinFullLines` and the row is full width → no newline;
   - otherwise, when not the last selected row, append `'\n'`.

Soft-wrap comes from `ScreenBuffer.isScrollbackRowWrapped(absRow)` for transcript rows and
`isRowWrapped(screenRow)` for screen rows, where `absRow = activeTranscriptRows + externalRow`.

## 4. API

```kotlin
fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int): String =
    getSelectedText(x1, y1, x2, y2, joinBackLines = true)

fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int, joinBackLines: Boolean): String =
    getSelectedText(x1, y1, x2, y2, joinBackLines, joinFullLines = false)

fun getSelectedText(x1: Int, y1: Int, x2: Int, y2: Int, joinBackLines: Boolean, joinFullLines: Boolean): String
```

`TerminalEmulator.getSelectedText(...)` keeps delegating to the four-argument form.

Transcript helpers:

- `getTranscriptTextWithoutJoinedLines()` → `getSelectedText(0, -activeTranscriptRows, columns, rows - 1, false)`
  then trim; `columns` relies on the inclusive clamp.
- `getTranscriptTextWithFullLinesJoined()` → same range with `(true, true)` then trim.
- All overloads trim trailing newlines and trailing spaces, so a selection never copies blank
  padding at its end.
- The `transcriptText` property (Java `getTranscriptText()`) uses the four-argument default.

## 5. Testing

Facade (`terminal-emulator/src/test/.../SelectionCopyTest.kt`):

- `x2` inclusive: selecting columns 0..0 of `abc` returns `a`; 0..2 returns `abc`.
- Trailing spaces trimmed: a row written with `"ab"` returns `"ab"`, not `"ab                "`.
- Soft-wrapped row: 10 columns, write a 15-character token; selecting the two rows returns the token
  with no newline.
- Hard newline: `"ab\r\ncd"` returns `ab\ncd` when both rows are fully selected.
- `joinBackLines = false` keeps the newline on a wrapped line.
- `joinFullLines = true` also joins a full-width non-wrapped row.
- Wide character: selecting either half returns the glyph once; no spacer.
- Transcript bounds: selecting above the oldest transcript row clamps; selecting below the screen
  clamps.
- The two transcript helpers differ on wrapped content.
- Select-all path: `getSelectedText(0, -transcript, columns, rows - 1)` matches the old intent.

View test: `TextSelectionCursorControllerTest` word expansion still sees single-column text.

Device `D-47`: select across a wrapped line, copy, paste elsewhere; copy a transcript block with no
trailing spaces; verify the last handle column is included.

## 6. Risks

- Wide characters can start/end a selection at a spacer; skipping spacer content but keeping the
  width is the old behavior.
- The inclusive `x2` change affects every current caller; the only in-repo callers are the selection
  controller and the select-all path, both matched to the old contract.
- No engine API change; `getSelectedText` remains a facade method over `screenState`.

## 7. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Copied text has no trailing padding and no newline inside a wrapped token.
- `TextSelectionCursorControllerTest` and `JohNanFacadeBehaviorTest` still pass.
