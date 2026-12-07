# Kitty unicode placeholders — design

**Date:** 2026-12-06
**Phase:** JohNan engine integration, Phase 2c, graphics sub-project 2 of 3
**Depends on:** `docs/specs/2026-12-05-graphics-images-design.md`

## 1. Problem

Kitty's unicode placeholder protocol draws an image through ordinary cells: the terminal prints
`U+10EEEE` cells whose colors/info encode an image id, placement id and slice indexes. The engine
parses and stores those cells and virtual placements, but the facade drops virtual placements
(`getImagePlacements` filters them) and `RowSnapshot` exposes no placeholder metadata, so the
placeholder cells render as nothing (or tofu).

## 2. Goals and non-goals

**Goals**

- Render placeholder cells with slices of the referenced image, across rows and scrollback.
- Honor placement-provided span (`cols`/`rows`/source rect) and intrinsic image sizing.
- Follow the active animation frame for animated placeholder images.
- Keep normal placement rendering unchanged.

**Non-goals**

- Parent/relative placements (`P=`/`Q=`/`H=`/`V=`) — separate sub-project.
- A distinct under-background pass.
- Placeholder editing/deletion protocol beyond what the engine already handles.
- Selection/clipboard treatment of placeholder cells.

## 3. Facade data

`ImagePlacementInfo` gains `val isVirtual: Boolean`. `getImagePlacements()` returns virtual
placements too; the renderer's image passes filter `!isVirtual`.

`TerminalBuffer.RowSnapshot` gains three parallel arrays, sized `cols`, filled only for cells whose
codepoint is `U+10EEEE`:

```kotlin
@JvmField val placeholderImageId: IntArray   // 0 = not a placeholder
@JvmField val placeholderPlacementId: IntArray
@JvmField val placeholderInfo: IntArray      // raw kittyPlaceholderInfo
```

Resolution uses the engine helpers and stays inside `:terminal-emulator`:

```kotlin
KittyUnicodePlaceholders.resolveImageId(cell.foregroundColor, cell.kittyPlaceholderInfo)
KittyUnicodePlaceholders.resolvePlacementId(cell.underlineColor)
```

`TerminalBuffer` also exposes two small wrappers for tests and future consumers:

```kotlin
fun resolvePlaceholderImageId(foreground: TerminalColor, info: Int): Int
fun resolvePlaceholderId(underline: TerminalColor): Int
```

## 4. Slice geometry

Pure `PlaceholderSlices` in `:terminal-view`:

```kotlin
object PlaceholderSlices {
    fun placementFor(imageId: Int, placementId: Int, placements: List<ImagePlacementInfo>): ImagePlacementInfo?
    fun columnCount(placement: ImagePlacementInfo?, bitmapWidth: Int, cellWidth: Float): Int
    fun rowCount(placement: ImagePlacementInfo?, bitmapHeight: Int, cellHeight: Float): Int
    fun sourceRect(rowIndex: Int, colIndex: Int, placement: ImagePlacementInfo?,
                   bitmapWidth: Int, bitmapHeight: Int,
                   totalCols: Int, totalRows: Int): ImageViewport.IntRect?
}
```

- `placementFor` prefers a virtual placement with the same `imageId` and, when
  `placementId != 0`, the same placement id; otherwise the first virtual placement for the image.
- Column/row counts come from the placement (`columns`/`rows`) when present, else
  `ceil(bitmapSize / cellSize)`, at least 1.
- The source rect is `base + index * effective / total` for each side, clamped to the bitmap;
  rows/cols outside the span return null. Missing info indexes (`-1`) are treated as 0.

## 5. Renderer

- During the row loop, a placeholder cell is collected as
  `PlaceholderCell(row, column, imageId, placementId, infoRow, infoCol)` instead of appending its
  base codepoint to the text run. Consecutive placeholders of the same image/placement advance the
  column index when the cell carries no explicit index (upstream behaviour).
- After the row loop, before the eased cursor, each slice is drawn into its own cell:
  destination = cell at `(column, row)`, source = `sourceRect` for the active animation frame's
  bitmap. Placeholders are skipped when the image/placement/bitmap is missing.
- Matching virtual placements are computed once per frame and cached in a small map.
- Placeholders are treated as one cell wide. They draw over their own cell text after the text
  pass, which is a documented approximation for `zIndex < 0` virtual placements.

## 6. Invalidation

- Static placeholders repaint with normal row dirty tracking.
- An animated image that owns virtual placements invalidates the full view on frame change, because
  its pixels are in arbitrary placeholder cells; normal placements keep the rect-only path.

## 7. Testing

- `PlaceholderSlicesTest`: placement vs intrinsic span, slice math, clamping, out-of-span null,
  missing-index zero.
- `ImagePlacementTest`: virtual placements are returned with `isVirtual = true`.
- Facade resolution wrappers: `Rgb`, `Palette256`, `Standard`, `Default` foreground/underline
  inputs map to the expected image and placement ids.
- Device `D-49`: a 4×2 `U+10EEEE` image with row/col diacritics renders across four columns and two
  rows, no tofu, survives scrolling; animated placeholder cycles if the payload can be scripted.
  If the payload cannot be generated on the device, the row stays open with the recipe recorded.

## 8. Risks

- Placeholder cells are one cell wide even if the image is larger; slices match upstream.
- Virtual `zIndex < 0` drawing over cell text is an approximation.
- Animated placeholder images full-invalidate; rare and bounded.
- Diacritic payloads are error-prone; geometry and id resolution are unit-tested first.

## 9. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Placeholder payload renders without tofu on device (D-49, or recorded open).
- Normal image z-order/animation tests stay green.
- No package identity or `:termux-shared` change.
