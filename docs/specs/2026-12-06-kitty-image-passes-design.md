# Kitty image z-order passes — design

**Date:** 2026-12-06
**Phase:** JohNan engine integration, Phase 2c, graphics sub-project 3 of 3
**Depends on:** `docs/specs/2026-12-05-graphics-images-design.md`,
`docs/specs/2026-12-06-kitty-animation-design.md`,
`docs/specs/2026-12-06-kitty-placeholders-design.md`

## 1. Problem

The renderer draws every kitty image placement with `zIndex < 0` before the row loop, then each
row paints its background and glyphs in one pass. Kitty defines three buckets: images with
`zIndex < -2^30` are drawn below cell backgrounds, `-2^30 <= zIndex < 0` above backgrounds but
below glyphs, and `zIndex >= 0` above text. Today the middle bucket is covered by any cell with a
non-default background, and the below-background bucket is only accidentally correct.

## 2. Goals and non-goals

**Goals**

- Classify placements into the engine's three buckets.
- Paint cell backgrounds and glyphs in separate passes so the middle bucket can sit between them.
- Keep placeholders, selection, search, cursor and animation behaviour unchanged except for pass
  position.

**Non-goals**

- Sixel/iTerm2 placement geometry (already shared) or new image payload support.
- Parent/relative kitty placements.
- Pixel tests; `:terminal-view` has no Robolectric and needs the Android bitmap decoder.

## 3. Pass model

Pure, in `ImageViewport`:

```kotlin
enum class Pass { UNDER_BG, UNDER_TEXT, OVER_TEXT }

/** -2^30 is the engine's below-background cut. */
@JvmStatic
fun passFor(zIndex: Int): Pass = when {
    zIndex < -1_073_741_824 -> Pass.UNDER_BG
    zIndex < 0 -> Pass.UNDER_TEXT
    else -> Pass.OVER_TEXT
}
```

`isNegativeZ` is removed; the renderer and its tests use `passFor`.

## 4. Renderer structure

`TerminalRenderer.render` order:

1. reverse-video canvas fill; cursor halo.
2. `UNDER_BG` placements.
3. Row walk over `[firstScreenRow, lastScreenRowExclusive)`: snapshot each row once, collect its
   text runs and its placeholder cells.
4. Background pass over the collected runs: non-default cell backgrounds and opaque block-cursor
   rects.
5. Placeholder slices.
6. `UNDER_TEXT` placements.
7. Glyph pass over the same runs: glyphs, custom underlines, conceal/dim.
8. Search highlights; eased bar/underline cursor.
9. `OVER_TEXT` placements.

The halo and `OVER_TEXT` placement positions are unchanged from today, so cursor effects and
over-text images keep their existing ordering.

## 5. Text run collection

The row loop already flushes a text run at style, cursor, selection, link, font-mismatch and
placeholder boundaries. Instead of painting at the flush, it appends a `TextRun`:

```kotlin
private data class TextRun(
    val y: Float,
    val text: CharArray,
    val startColumn: Int,
    val widthColumns: Int,
    val startCharIndex: Int,
    val widthChars: Int,
    val cursor: Int,
    val textStyle: Long,
    val reverseVideo: Boolean,
    val invertCursorTextColor: Boolean,
    val linkId: Int,
    val underlineColor: Int,
)
```

The list is a reusable renderer field cleared at render start, so a steady-state redraw allocates
only the descriptors for that frame's runs. `drawTextRun` takes the run plus a `backgroundPass`
flag. It resolves colours exactly as today and then either paints the background and opaque block
cursor rect or draws the glyphs, dim/conceal and underlines. The colour resolution runs twice per
run; no logic is duplicated.

Block-cursor fading blends the cell background in the background pass and the foreground in the
glyph pass, using the same `mCursorAlpha` inputs, so a fading block looks unchanged.

## 6. Placeholders, selection and search

- Placeholder slices are drawn after the background pass and before `UNDER_TEXT` placements, as the
  engine does. Their source/destination math is unchanged, including virtual placement spans and
  the animation frame.
- Selection still reverses glyph colours only; it is evaluated when the run is collected.
- Search highlights stay over glyphs and below `OVER_TEXT` images.
- The eased bar/underline cursor stays after the glyph pass.

## 7. Invalidation

The z bucket does not change dirty geometry. Normal placements keep the rect-only animation
invalidation; an animated image with virtual placements keeps the full `invalidate()` fallback;
placements/deletions keep the `graphicsVersion` repaint.

## 8. Testing

- `ImageViewportTest`: `passFor` returns `UNDER_BG` at `-2^30 - 1`, `UNDER_TEXT` at `-2^30` and
  `-1`, and `OVER_TEXT` at `0` and `1`.
- New order test with an event-recording canvas: two rows with non-default backgrounds draw every
  background rect before the first glyph, draw the block-cursor rect before its glyph, and a
  partial render band still touches only its rows.
- Existing `TerminalRendererColorTest`, `TerminalRendererCursorTest` and `RenderBandTest` are the
  regression gate for the split.
- Device `D-50`: one transmitted image with three placements at `z=-1073741825`, `z=-1` and `z=1`
  over a red cell background and a glyph. Expect the first hidden by the background, the second
  visible on it, the third covering the glyph. The recipe is recorded in `manual-checks.md`; the
  row stays open if the device is offline.
- Gate: `./gradlew test lint assembleDebug`.

## 9. Risks

- Colour resolution twice per run: cheap, no duplicated logic.
- Per-frame run descriptors: bounded by the number of style changes on visible rows, list reused.
- A split mistake shows as cursor-fade or selection-colour regressions; the call-sequence suites
  cover both.
- Hardware z-order is verified only through D-50.

## 10. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Backgrounds precede glyphs for every run, and negative-z placement rects are classified by the
  engine's cut.
- Normal placements, placeholders and animation keep their tests green.
- No package identity or `:termux-shared` change.
