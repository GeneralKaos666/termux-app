# Graphics (sixel and kitty) for the JohNan facade — design

**Date:** 2026-12-05
**Phase:** JohNan engine integration, Phase 2, sub-project 2 of 4
**Depends on:** `docs/specs/2026-12-05-johnan-terminal-engine-integration-design.md`

## 1. Problem

The engine decodes sixel and kitty graphics into `ScreenBuffer.images` and
`ScreenBuffer.placements`, but the facade exposes none of it:
`TerminalBuffer.getSixelBitmap()` / `getSixelRect()` return `null`, `TerminalRenderer` still calls
them, and the old `TERMINAL_BITMAP` cell path can never trigger because the facade never encodes
that style. Images therefore render as nothing, a regression from the pre-migration engine.

## 2. Goals and non-goals

**Goals**

- Sixel images produced by `DCS` display at the cursor cell and advance the cursor exactly as the
  engine's placement says.
- Static kitty images (RGBA and PNG payloads, `a=t`/`a=T`, `c`/`r`/`C`/`R` sizing) display at their
  placement.
- Placement source rectangles, destination cell spans, cell pixel offsets, and `zIndex` order are
  honored.
- Bitmaps are cached by image id and version and bounded in memory.

**Non-goals**

- Animation frames (`a=f`, `a=a`) — Phase 2b.
- Virtual placements and unicode placeholder cells (`U=1`) — Phase 2c.
- A separate under-background pass. `zIndex < 0` images draw before the text/background loop; cell
  backgrounds painted there may cover them. This is recorded in the ledger.
- Image editing/deletion UI.
- Sixel transparency semantics beyond what `SixelDecoder` returns.

## 3. Facade API

New immutable types in `com.termux.terminal` (no engine types leak into `:terminal-view`):

```kotlin
data class ImagePlacementInfo(
    val imageId: Int,
    val anchorLine: Int,   // absolute: scrollback rows + screen row
    val column: Int,
    val columns: Int,
    val rows: Int,
    val srcX: Int, val srcY: Int,
    val srcWidth: Int, val srcHeight: Int,
    val cellOffsetX: Int, val cellOffsetY: Int,
    val zIndex: Int,
)
```

`TerminalBuffer` gains:

- `getImagePlacements(): List<ImagePlacementInfo>` — one snapshot of
  `screenState.imagePlacements`, skipping `isVirtual`, preserving list order (the engine appends in
  paint order; the renderer additionally sorts by `zIndex`).
- `getImageBitmap(imageId: Int): Bitmap?` — builds an ARGB_8888 bitmap from
  `TerminalImage.rgbaBytes` (`a<<24 | r<<16 | g<<8 | b` per pixel, upstream parity), guarded by
  `widthPx * heightPx * 4 <= rgbaBytes.size`. An LRU of 8 entries keyed `(id, version)`; a new
  version replaces the entry.
- Remove the sixel stub methods and the `getSixelBitmap`/`getSixelRect` calls in the renderer,
  plus the dead `TextStyle.isTerminalBitmap` branch.

`TerminalRenderer` computes absolute→viewport as `externalRow = anchorLine - screen.activeTranscriptRows`
and draws in two passes:

- pass A (`zIndex < 0`): before the row loop;
- pass B (`zIndex >= 0`): after the row loop and search highlights.

Destination rect: `x = column * fontWidth + cellOffsetX`,
`y = origin + (externalRow - topRow) * lineSpacing + cellOffsetY`,
`width = columns * fontWidth`, `height = rows * lineSpacing`. Source rect clamps
`srcX/srcY` to the bitmap and defaults `srcWidth/srcHeight` to the remainder, exactly like the
upstream `drawKittyPlacement`.

A pure `ImageViewport` object owns the visibility test and both rect calculations so it can be
tested without Android graphics:

```kotlin
object ImageViewport {
    fun destination(placement: ImagePlacementInfo, topRow: Int, transcriptRows: Int,
                    origin: Int, cellWidth: Int, cellHeight: Int): RectF? // null when off-screen
    fun source(placement: ImagePlacementInfo, bitmapWidth: Int, bitmapHeight: Int): Rect?
}
```

## 4. Rendering details

- One `Paint` with `FILTER_BITMAP_FLAG` for scaling; alpha 255.
- Placements are sorted by `zIndex` ascending inside each pass; equal `zIndex` keeps engine order.
- A placement is drawn when its anchor range intersects `[firstScreenRow, lastScreenRowExclusive)`;
  canvas clipping handles partial rows.
- Bitmap decode failures return `null` and skip that placement; never throw into `onDraw`.
- Images are not cells: text under a `zIndex >= 0` placement is covered, matching the upstream
  renderer and the old sixel behavior.

## 5. Testing

Facade (`terminal-emulator/src/test/.../ImagePlacementTest.kt`):

- A minimal sixel DCS creates one placement with `zIndex == 0`, expected `columns`/`rows` for the
  configured cell size, and `anchorLine == transcriptRows + cursorRow`.
- A kitty PNG transfer (`a=T,f=100`) creates a placement with the right cell span and image id; a
  second chunked transfer still produces one image.
- Virtual placements are filtered out.
- `getImagePlacements` snapshots: a later output chunk changes the returned list only on the next
  call.

Renderer (`terminal-view/src/test/.../ImageViewportTest.java`):

- destination rect maps rows through `transcriptRows` and `topRow`;
- off-screen placements return `null`;
- source rect clamps out-of-range `srcX/srcY/srcWidth/srcHeight`;
- negative and non-negative `zIndex` are split by the pass predicate (test the predicate helper).

Bitmap creation and actual pixels are device-only because JVM unit tests have Android stubs.

## 6. Device check

New `D-45` in `docs/ledger/manual-checks.md`:

- sixel image (`img2sixel` or a prepared DCS payload) renders at the prompt and the cursor lands
  below it;
- text before and after the image is not shifted or doubled (re-run the old D-28/D-29 intent);
- static kitty PNG renders, `C=1`/`c=..,r=..` sizing looks correct;
- `z=-1` image sits under text, `z=1` sits over text;
- scrolling the transcript and resizing the keyboard keep placements aligned to their rows.

## 7. Risks

- **Memory:** engine caps images at 32 MB; the facade LRU adds at most 8 bitmaps. A deformed
  `widthPx * heightPx` is rejected before allocation.
- **Reflection-free:** placements and images are public engine API; no new reflection.
- **Threading:** `getImagePlacements` reads the immutable `screenState` snapshot on the UI thread,
  like `snapshotRow`.
- **Two-pass approximation:** under-background placements can be covered by cell backgrounds;
  documented, revisit only if a real workload hits it.

## 8. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Old sixel tests' intent restored by new facade tests and D-45.
- No engine types in `:terminal-view`; no change to package identity or `:termux-shared`.
