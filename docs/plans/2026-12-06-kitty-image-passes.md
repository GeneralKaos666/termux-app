# Kitty Image Pass Order Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Paint kitty placements in the engine's three z-order buckets by splitting cell backgrounds and glyphs into separate renderer passes.

**Architecture:** `ImageViewport` gains a pure pass classifier. `TerminalRenderer` collects text runs once per render instead of painting them inline, then paints backgrounds, placeholder slices, under-text placements and glyphs in that order, with under-background placements before the row walk and over-text placements after it.

**Tech Stack:** Kotlin 2.4.21, Android Canvas/Bitmap, JUnit 4, JohNan terminal-core 1.2.0.

**Spec:** `docs/specs/2026-12-06-kitty-image-passes-design.md`

## Global Constraints

- Java 21 target; no `com.johnan.*` imports in `:terminal-view`.
- GPG-signed commits, Conventional Commits with capitalized types.
- Test commands: `:terminal-view:testDebugUnitTest --tests`, `:app:compileDebugKotlin`.
- `:terminal-view` has no Robolectric; image decoding cannot be unit-tested there.

## Review Focus

- A placement at `z=-1` must be visible over a non-default cell background; `z=-2^30-1` must stay hidden under it. Device D-50.
- Block-cursor fading must blend the same background and foreground values after the split. `TerminalRendererCursorTest`.
- Selection must still reverse only glyph colours, not backgrounds. `TerminalRendererColorTest`.
- A partial render band must paint backgrounds, placeholders and under-text placements only for its rows. New order test.
- Placeholder slices must sit above cell backgrounds and below under-text placements. Device D-50 plus the new order test for the background/glyph split.

---

### Task 1: Pure pass classification

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/ImageViewport.kt`
- Test: `terminal-view/src/test/java/com/termux/view/ImageViewportTest.java`

**Interfaces:**
- Produces:
  - `enum class Pass { UNDER_BG, UNDER_TEXT, OVER_TEXT }` nested in `ImageViewport`.
  - `fun passFor(zIndex: Int): Pass` with `@JvmStatic`.
- `isNegativeZ` stays for now; Task 2 removes it.

- [ ] **Step 1: Write the failing test**

Add to `ImageViewportTest`:

```java
@Test
public void passForUsesKittyZBuckets() {
    assertEquals(ImageViewport.Pass.UNDER_BG,
            ImageViewport.passFor(-1_073_741_825));
    assertEquals(ImageViewport.Pass.UNDER_TEXT,
            ImageViewport.passFor(-1_073_741_824));
    assertEquals(ImageViewport.Pass.UNDER_TEXT, ImageViewport.passFor(-1));
    assertEquals(ImageViewport.Pass.OVER_TEXT, ImageViewport.passFor(0));
    assertEquals(ImageViewport.Pass.OVER_TEXT, ImageViewport.passFor(1));
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.ImageViewportTest"`
Expected: FAIL — `Pass`/`passFor` unresolved.

- [ ] **Step 3: Implement the classifier**

In `ImageViewport`, add the enum and:

```kotlin
/**
 * -2^30 is the engine's cut for images drawn below cell backgrounds. Values in
 * [-2^30, 0) draw above backgrounds but below glyphs; zero and up draw over text.
 */
@JvmStatic
fun passFor(zIndex: Int): Pass = when {
    zIndex < -1_073_741_824 -> Pass.UNDER_BG
    zIndex < 0 -> Pass.UNDER_TEXT
    else -> Pass.OVER_TEXT
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.ImageViewportTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/ImageViewport.kt \
        terminal-view/src/test/java/com/termux/view/ImageViewportTest.java
git commit -S -m "Added(terminal-view): Classify image placements by kitty z pass"
```

---

### Task 2: Split backgrounds from glyphs and wire the passes

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/ImageViewport.kt` (remove `isNegativeZ`)
- Modify: `terminal-view/src/test/java/com/termux/view/ImageViewportTest.java` (remove its `isNegativeZ` test)
- Test: `terminal-view/src/test/java/com/termux/view/TerminalRendererPassTest.java`

**Interfaces:**
- Consumes: `ImageViewport.Pass`, `ImageViewport.passFor`.
- Produces (private, renderer):
  - `data class TextRun(y, text, startColumn, widthColumns, startCharIndex, widthChars, cursor, textStyle, reverseVideo, invertCursorTextColor, linkId, underlineColor)`.
  - `drawTextRun(canvas, run, palette, cursorShape, backgroundPass: Boolean)`.
  - `drawImagePlacements(..., pass: ImageViewport.Pass)`.

- [ ] **Step 1: Write the failing order test**

Create `TerminalRendererPassTest.java`, reusing `TerminalRendererColorTest`'s `StubOutput` and recording-paint pattern. The canvas records an ordered `List<String>`: `drawRect` → `"rect:<top>"`, `drawText`/`drawTextRun` → `"glyph:<y>"`, `drawLine` → `"line"`.

```java
@Test
public void everyBackgroundPrecedesEveryGlyph() {
    enter("\033[41mA\033[42mB\r\n\033[43mC");
    render();
    int lastRect = indexOfLastPrefix("rect:");
    int firstGlyph = indexOfFirstPrefix("glyph:");
    assertTrue("row backgrounds must all be painted before the glyph pass",
            lastRect >= 0 && firstGlyph >= 0 && lastRect < firstGlyph);
}

@Test
public void cursorRectPrecedesTheGlyphs() {
    enter("X");
    render();
    assertTrue(indexOfFirstPrefix("glyph:") > indexOfFirstPrefix("rect:"));
}

@Test
public void partialBandDrawsOnlyItsRows() {
    enter("\033[?25lA\r\n\033[41mB");
    render(1, 2);
    assertEquals(1, countPrefix("rect:"));
    assertEquals(1, countPrefix("glyph:"));
}
```

`render()` calls `renderer.render(mTerminal, canvas, 0, -1, -1, -1, -1, 0, 3, 0f, 0f, -1f, -1f)`; the band overload passes `1, 2`.

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalRendererPassTest"`
Expected: FAIL — a later row's background is not before the first glyph, because rows paint background and glyphs together.

- [ ] **Step 3: Collect runs and split `drawTextRun`**

In `TerminalRenderer`:

1. Add the `TextRun` data class and `private val mTextRuns = ArrayList<TextRun>()`; clear it at the start of `render`.
2. In the row loop, replace both `drawTextRun(...)` calls (the style-boundary flush and the end-of-row flush) with
   `mTextRuns.add(TextRun(heightOffset, line, lastRunStartColumn, column - lastRunStartColumn, lastRunStartIndex, currentCharIndex - lastRunStartIndex, cursorColor, lastRunStyle, reverseVideo || lastRunInsideSelection, invertCursorTextColor, lastRunLinkId, lastRunUnderlineColor))`.
3. Change `drawTextRun` to `drawTextRun(canvas, run: TextRun, palette: IntArray, cursorShape: Int, backgroundPass: Boolean)`. Keep the existing colour resolution. After computing `left`, `right`, `runRight` and `fadingBlockCursor`:
   - If `backgroundPass`: paint the non-default `backColor` rect and the block cursor rect (when `cursor != 0 && !mEaseActive && !fadingBlockCursor`), then return.
   - Otherwise set `mTextPaint.alpha = 255`, then run the existing dim/conceal, glyph, underline code.
4. Replace the per-row drawing with:
   ```kotlin
   for (run in mTextRuns) drawTextRun(canvas, run, palette, cursorShape, backgroundPass = true)
   drawPlaceholderCells(canvas, screen, imagePlacements, placeholderCells, topRow)
   drawImagePlacements(canvas, screen, imagePlacements, transcriptRows, topRow, firstScreenRow, lastScreenRowExclusive, ImageViewport.Pass.UNDER_TEXT)
   for (run in mTextRuns) drawTextRun(canvas, run, palette, cursorShape, backgroundPass = false)
   ```
5. `drawImagePlacements` takes a `pass` instead of `negative` and filters `!it.isVirtual && ImageViewport.passFor(it.zIndex) == pass`.
6. Call `UNDER_BG` before the row walk and `OVER_TEXT` where the old second call sits (after the eased cursor).
7. Remove `ImageViewport.isNegativeZ` and its assertions in `ImageViewportTest`.

- [ ] **Step 4: Run the tests and compile**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS; `TerminalRendererColorTest`, `TerminalRendererCursorTest`, `RenderBandTest`, `PlaceholderSlicesTest` and the new order test are green.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt \
        terminal-view/src/main/java/com/termux/view/ImageViewport.kt \
        terminal-view/src/test/java/com/termux/view/TerminalRendererPassTest.java \
        terminal-view/src/test/java/com/termux/view/ImageViewportTest.java
git commit -S -m "Changed(terminal-view): Paint image placements in three z-order passes"
```

---

### Task 3: Device check, docs, gate

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-50 row and §36)
- Modify: `docs/ledger/outstanding-work.md` (§2.6)

**Interfaces:**
- Consumes the renderer from Task 2; no code changes.

- [ ] **Step 1: Record D-50**

Add a table row after D-49: `| D-50 | Kitty z-order passes: under-background, under-text, over-text | **open** | §36 below |`.

Add `## 36. D-50 — kitty z-order passes (2026-12-06)` with this recipe and checks:

```python
import base64
px = bytes([0, 255, 0, 255]) * 2
b64 = base64.b64encode(px).decode()
place = lambda z: f"\x1b_Ga=p,i=8,c=2,r=1,z={z}\x1b\\"
out = "\x1b_Ga=t,f=32,s=2,v=1,i=8;" + b64 + "\x1b\\"
out += "\x1b[41m" + " " * 12 + "\x1b[0m\r\n"
out += "\x1b[H" + place(-1073741825) + "\x1b[3C" + place(-1)
out += "\x1b[3C" + "XY" + "\x1b[2D" + place(1)
print(out, end="")
```

- [ ] **Under background.** Cells 0–1 are plain red; the green image is hidden.
- [ ] **Under text.** Cells 3–4 show the green image on the red background.
- [ ] **Over text.** Cells 6–7 show the green image covering `XY`.
- [ ] **Animation.** Repeat with the D-48 multi-frame payload; each bucket keeps its z-order while cycling.

- [ ] **Step 2: Update `outstanding-work.md` §2.6**

- Static placements paragraph: `Animation frames, virtual/unicode placeholders are done (below); a distinct under-background pass remains deferred.` becomes `Animation frames, virtual/unicode placeholders and the three z-order passes are done (below).`
- Add a bullet after the placeholder bullet: **Kitty z-order passes — done 2026-12-06.** `ImageViewport.passFor` classifies `z < -2^30` below backgrounds, `[-2^30, 0)` above backgrounds and below glyphs, `>= 0` above text; the renderer collects text runs once and paints backgrounds, placeholder slices, under-text placements and glyphs in order. Covered by `ImageViewportTest` and `TerminalRendererPassTest`; device D-50 is open with its recipe.
- The placeholder bullet's closing sentence becomes `Parent/relative placements (`P=`/`Q=`/`H=`/`V=`) remain the only graphics gap.`

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record kitty z-order passes and their device check"
```
