# Graphics (Sixel + Kitty) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Render the engine's static sixel and kitty image placements in `TerminalRenderer` through a bounded facade API.

**Architecture:** `TerminalBuffer` snapshots placements and owns an LRU bitmap cache; `TerminalRenderer` draws negative-z placements before the row loop and non-negative-z placements after it. A pure `ImageViewport` object owns rect math so JVM tests cover geometry without Android bitmaps.

**Tech Stack:** Kotlin 2.4.21, Java 21 target, Android Canvas/Bitmap, JUnit 4, JohNan terminal-core-android 1.2.0.

**Spec:** `docs/specs/2026-12-05-graphics-images-design.md`

## Global Constraints

- Java 21 source/target; CI and toolchains use Temurin 21; Gradle may launch on 17 and forks 21.
- No engine (`com.johnan.*`) types in `:terminal-view`; facade types only.
- No reflection for images; placements/images are public engine API.
- GPG-signed commits, Conventional Commits with capitalized types.
- Test commands: `./gradlew :terminal-emulator:testDebugUnitTest --tests "<class>"`,
  `./gradlew :terminal-view:testDebugUnitTest --tests "<class>"`.

## Review Focus

- Image memory: a hostile `widthPx * heightPx` must be rejected before a bitmap allocation.
- Placement rows outside the visible band must not be drawn and must not throw.
- A `zIndex < 0` image must not be painted over text; a `zIndex >= 0` image must cover it.
- Source rectangles extending past the image edges must clamp, not crash.
- Sixel cursor advance and placement anchor must match after scrolling.

---

### Task 1: Facade placements and image cache

**Files:**
- Create: `terminal-emulator/src/main/kotlin/com/termux/terminal/ImagePlacementInfo.kt`
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ImagePlacementTest.kt`

**Interfaces:**
- Consumes: engine `screenState.value.imagePlacements: List<TerminalImagePlacement>`,
  `screenState.value.images: Map<Int, TerminalImage>`, `TerminalImage.rgbaBytes`,
  `TerminalImage.version`.
- Produces: `data class ImagePlacementInfo(...)` (fields in spec §3);
  `TerminalBuffer.getImagePlacements(): List<ImagePlacementInfo>`;
  `TerminalBuffer.getImageBitmap(imageId: Int): Bitmap?`.

- [ ] **Step 1: Write failing placement tests**

Test sixel creates a placement and advances the cursor:

```kotlin
@Test fun sixelCreatesPlacementAtCursor() {
    val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, null)
    val bytes = "\u001BPq\"1;1;20;40#0;2;100;0;0#0BB\u001B\\".toByteArray()
    emu.append(bytes, bytes.size)
    val placements = emu.screen.getImagePlacements()
    assertEquals(1, placements.size)
    val p = placements.single()
    assertEquals(0, p.zIndex)
    assertEquals(2, p.columns)
    assertEquals(2, p.rows)
    assertEquals("the image anchors where the cursor was", 0, p.anchorLine)
    assertEquals("the cursor moves below a two-row image", 1, emu.cursorRow)
}
```

Also: a kitty PNG transfer with `a=T,f=100,i=7` creates one placement and
`getImageBitmap(7) != null` is **not** asserted in JVM tests (Android Bitmap stub returns null);
assert the placement only. Assert virtual placements are filtered by inserting an engine placement
with `isVirtual = true` directly through `emu.johNan.getScreenBuffer().addPlacement(...)`.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ImagePlacementTest"`

Expected: FAIL — `getImagePlacements` unresolved.

- [ ] **Step 3: Add `ImagePlacementInfo` and the facade methods**

Create the data class with the exact fields from the spec. In `TerminalBuffer`:

```kotlin
fun getImagePlacements(): List<ImagePlacementInfo> {
    val state = emulator.johNan.screenState.value
    return state.imagePlacements
        .filterNot { it.isVirtual }
        .map { p -> ImagePlacementInfo(p.imageId, p.anchorLine, p.col, p.cols, p.rows,
            p.srcX, p.srcY, p.srcWidth, p.srcHeight, p.cellOffsetX, p.cellOffsetY, p.zIndex) }
}
```

Bitmap cache: `LinkedHashMap<Long, Bitmap>(16, 0.75f, true)` keyed
`(imageId.toLong() shl 32) or version`. `getImageBitmap` validates
`widthPx > 0 && heightPx > 0 && rgbaBytes.size >= widthPx * heightPx * 4`, converts to `IntArray`
(`a shl 24 or r shl 16 or g shl 8 or b`), calls `Bitmap.createBitmap`, evicts the eldest above 8
entries. Cache the most recent version per image id; a miss returns `null`.

- [ ] **Step 4: Run the facade tests**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ImagePlacementTest"`

Expected: PASS. If the sixel payload is rejected, print the engine's `imagePlacements` emptiness and
use a payload from `terminal-core`'s `SixelDecoderTest`; keep the assertions unchanged.

- [ ] **Step 5: Run the module and commit**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/ImagePlacementInfo.kt \
        terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ImagePlacementTest.kt
git commit -S -m "Added(terminal): Expose JohNan image placements through the facade"
```

---

### Task 2: Viewport geometry and renderer drawing

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/ImageViewport.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Test: `terminal-view/src/test/java/com/termux/view/ImageViewportTest.java`

**Interfaces:**
- Consumes: Task 1's `ImagePlacementInfo`, `TerminalBuffer.getImagePlacements()`,
  `getImageBitmap()`, `screen.activeTranscriptRows`.
- Produces: `ImageViewport.Rect(left, top, right, bottom: Float)` and
  `ImageViewport.destination(placement, topRow, transcriptRows, origin, cellWidth, cellHeight): Rect?`,
  `source(placement, bitmapWidth, bitmapHeight): Rect?`, `isNegativeZ(placement): Boolean`,
  plus `TerminalRenderer.renderPlacements(canvas, emulator, topRow, firstRow, lastRowExclusive, pass: Boolean)`.

- [ ] **Step 1: Write failing geometry tests**

Cases: two-row screen row 3 with `topRow = 0`, `transcriptRows = 5`, placement `anchorLine = 6`,
`column = 2`, `columns = 3`, `rows = 2`, cell 10×20, origin 4 → destination
`(20, 4 + (1 - 0) * 20 = 24, 50, 64)`. Off-screen `anchorLine = 20` → `null`.
Source clamp: `srcX = 90, srcY = 0, srcWidth = 50` on a 100×40 bitmap → `(90, 0, 100, 40)`.
Negative z predicate: `z = -1` true, `0` false.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.ImageViewportTest"`

Expected: FAIL — class missing.

- [ ] **Step 3: Implement `ImageViewport` and wire the renderer**

`destination`: external = `anchorLine - transcriptRows`; if
`external + rows <= firstRow || external >= lastRowExclusive` return null; x/y/width/height per
spec §3. `source`: clamp `srcX/srcY`, default `srcWidth/srcHeight` to the remainder, return null on
empty.

In `TerminalRenderer.render(...)`, after the halo and before the row loop, call
`renderPlacements(..., negative = true)`; after the row loop call `renderPlacements(..., negative = false)`.
Each call iterates `mEmulator.screen.getImagePlacements()` filtered by the z predicate, sorted by
`zIndex`, skips a null bitmap, converts `Rect` to `RectF`, and calls
`canvas.drawBitmap(bitmap, srcRect, dstRect, mImagePaint)` where `mImagePaint` is a `Paint` with
`isFilterBitmap = true`. Reuse one paint field.

Remove the dead `TextStyle.isTerminalBitmap` branch and the `getSixelBitmap`/`getSixelRect` calls
from the renderer; remove those two stub methods from `TerminalBuffer`.

- [ ] **Step 4: Run the view tests and the world**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.ImageViewportTest"`

Expected: PASS.

Run: `./gradlew test`

Expected: PASS (`TerminalRendererCursorTest` and `TerminalRendererColorTest` included).

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/ImageViewport.kt \
        terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt \
        terminal-view/src/test/java/com/termux/view/ImageViewportTest.java \
        terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt
git commit -S -m "Added(terminal-view): Draw static sixel and kitty placements"
```

---

### Task 3: Device check and close the sub-project

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-45 row + section)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: graphics landed, animation/virtual deferred)

- [ ] **Step 1: Add D-45**

Row and a section with the four checks from spec §6: sixel at the prompt, cursor below, text
alignment both sides, kitty PNG sizing, `z=-1` vs `z=1`, scroll and keyboard resize.

- [ ] **Step 2: Update §2.6**

Replace the "Graphics are read-only stubs" bullet with: static placements render, bitmap LRU 8,
two z passes; animation frames, virtual/unicode placeholders and under-background pass remain
deferred; D-45 open.

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`

Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record static graphics support and its device check"
```
