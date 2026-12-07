# Kitty Unicode Placeholders Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Draw `U+10EEEE` placeholder cells as slices of their referenced kitty image.

**Architecture:** The facade exposes virtual placements and per-cell placeholder metadata; a pure `PlaceholderSlices` object computes slice rects; the renderer collects placeholder cells during its row pass and draws them after the text pass. Animated placeholder images fall back to a full invalidate.

**Tech Stack:** Kotlin 2.4.21, Android Canvas/Bitmap, JUnit 4, JohNan terminal-core 1.2.0.

**Spec:** `docs/specs/2026-12-06-kitty-placeholders-design.md`

## Global Constraints

- Java 21 target; no engine types in `:terminal-view`.
- GPG-signed commits, Conventional Commits capitalized types.
- Test commands: `:terminal-emulator:testDebugUnitTest`, `:terminal-view:testDebugUnitTest --tests`.

## Review Focus

- A placeholder cell must never draw the raw `U+10EEEE` glyph.
- Slices must use the placement span when present, intrinsic sizing otherwise.
- Consecutive placeholders without explicit indexes must advance columns, not draw the same slice.
- Missing images/placements/bitmaps must skip silently.
- Normal images must keep their existing z-order and rect-only animation invalidation.

---

### Task 1: Facade virtual placements and placeholder cell data

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/ImagePlacementInfo.kt`
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ImagePlacementTest.kt`

**Interfaces:**
- `ImagePlacementInfo` gains `isVirtual: Boolean = false` with `@JvmOverloads` so existing Java
  constructors still compile.
- `RowSnapshot` gains `placeholderImageId`, `placeholderPlacementId`, `placeholderInfo` (`IntArray`).
- `TerminalBuffer.resolvePlaceholderImageId(foreground: TerminalColor, info: Int)` and
  `resolvePlaceholderId(underline: TerminalColor)` are `internal`.

- [ ] **Step 1: Write failing facade tests**

Replace `virtualPlacementsAreFilteredOut` with `virtualPlacementsAreReturned`: add a virtual
placement through the engine as today, then assert `getImagePlacements().single().isVirtual` is
true. Add `placeholderColorsResolveIds`:

```kotlin
assertEquals(7, emu.screen.resolvePlaceholderImageId(TerminalColor.Rgb(0, 0, 7), 0))
assertEquals(9, emu.screen.resolvePlaceholderId(TerminalColor.Rgb(0, 0, 9)))
```

Also assert a normal placement has `isVirtual == false`.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ImagePlacementTest"`

Expected: FAIL — `isVirtual`/wrappers unresolved.

- [ ] **Step 3: Implement metadata**

In `getImagePlacements`, drop `.filterNot { it.isVirtual }` and pass `isVirtual = p.isVirtual`. In
`snapshotRow`, while iterating cells:

```kotlin
if (cell.codepoint == 0x10EEEE) {
    placeholderImageId[c] = resolvePlaceholderImageId(cell.foregroundColor, cell.kittyPlaceholderInfo)
    placeholderPlacementId[c] = resolvePlaceholderId(cell.underlineColor)
    placeholderInfo[c] = cell.kittyPlaceholderInfo
}
```

Wrappers call the engine `KittyUnicodePlaceholders` helpers.

- [ ] **Step 4: Run tests and commit**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/ImagePlacementInfo.kt \
        terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ImagePlacementTest.kt
git commit -S -m "Added(terminal): Expose kitty placeholder cells through the facade"
```

---

### Task 2: Slice geometry

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/PlaceholderSlices.kt`
- Test: `terminal-view/src/test/java/com/termux/view/PlaceholderSlicesTest.java`

**Interfaces:**
- Produces the four functions in spec §4, using `ImageViewport.IntRect`.

- [ ] **Step 1: Write failing geometry tests**

Placement 4×2 over a 40×20 bitmap with cell 10×10: total cols 4, rows 2; slice `(0,3)` → source
`x = 3*40/4 = 30`, `y = 0`, `width = 10`, `height = 10`; slice `(1,3)` → y 10. Intrinsic fallback:
no placement, bitmap 25×35, cell 10×10 → cols 3, rows 4. Out-of-span `(2,0)` returns null on a 2-row
placement. Missing index `-1` is treated as 0. Clamping: a placement srcX 5, srcWidth 30 over a 40 px
bitmap yields slices inside 5..35.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.PlaceholderSlicesTest"`

Expected: FAIL — class missing.

- [ ] **Step 3: Implement `PlaceholderSlices`**

Follow spec §4; use `ceil` for intrinsic division, `coerceIn` for clamps, and return null when the
computed slice width/height is not positive.

- [ ] **Step 4: Run tests and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.PlaceholderSlicesTest"`

```bash
git add terminal-view/src/main/java/com/termux/view/PlaceholderSlices.kt \
        terminal-view/src/test/java/com/termux/view/PlaceholderSlicesTest.java
git commit -S -m "Added(terminal-view): Add placeholder slice geometry"
```

---

### Task 3: Renderer collection and drawing

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`

**Interfaces:**
- Consumes Tasks 1–2 and the animation frame map.
- Normal image passes filter `!placement.isVirtual`.

- [ ] **Step 1: Collect placeholder cells in the row loop**

After reading `underlineColor`, insert before the run logic:

```kotlin
val placeholderImage = rowSnapshot.placeholderImageId[column]
if (placeholderImage != 0) {
    flushPendingRunIfAny() // the existing drawTextRun block
    mPlaceholderCells.add(PlaceholderCell(row, column, placeholderImage,
        rowSnapshot.placeholderPlacementId[column], rowSnapshot.placeholderInfo[column]))
    column += 1
    currentCharIndex += 1
    lastRunStartColumn = column
    lastRunStartIndex = currentCharIndex
    continue
}
```

Use a per-render `ArrayList<PlaceholderCell>` (not a field) and clear it at render start. The
placeholder codepoint must never reach a text run.

- [ ] **Step 2: Draw the slices after the row loop**

Before the eased cursor:

```kotlin
drawPlaceholderCells(canvas, screen, mPlaceholderCells, mAnimationFrames,
    transcriptRows, topRow, firstScreenRow, lastScreenRowExclusive)
```

`drawPlaceholderCells` caches virtual placements by image id, advances column indexes for
consecutive placeholders of the same image/placement when the info col is `-1`, gets the frame
bitmap via `screen.getImageBitmap(imageId, frame)`, computes `sourceRect`, and draws into the cell
rect `(column * fontWidth, origin + (row - topRow) * spacing, +fontWidth, +spacing)`.

- [ ] **Step 3: Invalidate animated placeholder images fully**

In `TerminalView.invalidateAnimatedImage`, if any placement for the image is virtual, call
`invalidate()` and return; otherwise keep the rect path.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS/SUCCESS; existing image and cursor tests green.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt
git commit -S -m "Added(terminal-view): Draw unicode placeholder image slices"
```

---

### Task 4: Device check, docs, gate

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-49)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: placeholders done, under-bg remains)

- [ ] **Step 1: Add D-49** with the payload recipe: image id 7 (foreground rgb 0,0,7), virtual
  placement `U=1,i=7,c=4,r=2`, four-by-two `U+10EEEE` cells with row/col diacritics; verify no tofu,
  correct slices, scroll, and (if scriptable) animation.

- [ ] **Step 2: Update §2.6**

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record unicode placeholder support and its device check"
```
