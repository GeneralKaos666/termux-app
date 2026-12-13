# App-wide shape scale and keycap treatments — design

**Date:** 2026-12-13
**Status:** approved in chat; spec awaiting review
**Scope:** `:app` Compose shell and Appearance screen; `:termux-shared` `ExtraKeysView` (additive)

## Context

The corner setting (style, radius, outline, transparency) shipped for the floating restore handles, the
sessions-bar controls and the session tab only: `cornerShape()` has three call sites. Every other Compose
surface uses the fixed `TermuxShapes` scale (`4/6/8/12/16 dp`, `ui/theme/Shape.kt`), so a user who sets
Cut or 0 dp still sees rounded cards, dialogs, chips and menus.

The extra keys already offer Flat / Outlined / Elevated (`KeycapStyle`, `ExtraKeysView.KEYCAP_STYLE_*`),
but:

- `KEYCAP_STYLE_OUTLINED` is declared and labelled, and never rendered — selecting Outlined looks exactly
  like Flat.
- Elevated is a 20 %-alpha rounded fill with no raise, so it does not read as a button.
- No style separates neighbouring keys; the grid draws keys edge to edge with zero margins.

## Goal

1. The Appearance corner style and radius drive the whole Material shape scale, so one setting gives the
   app one corner language.
2. The extra keys can read as physical buttons: a real raised cap, a stroke that exists, and a divided
   variant with hairline separators.

Success: at 0 dp every Material container, chip and menu is square and the handles are square; at 12 dp
they are 12 dp rounded (or chamfered); the same for Cut. All four keycap styles are visibly distinct in
Appearance and in the bar, and stay applied across a restart.

## Decisions taken (chat)

- **Shape scope:** the Material shape scale and the existing corner controls only. Extra-key corner radius
  stays 4 dp; it does not follow the slider.
- **Shape rule:** 1:1 with the slider. Every `Shapes` role receives the slider radius (Rounded or Chamfer).
  Compose clamps a radius to half the control's shorter side, so chips and buttons become pills instead of
  breaking; no extra rule is needed.
- **Keycaps:** keep Flat / Outlined / Elevated, implement Outlined, give Elevated a real 1 dp raise, and add
  a fourth Divided style.
- **Ripple:** the style's own background replaces the Material ripple on Outlined, Elevated and Divided.
  Accepted: the pressed-background swap still shows the key going down, and losing the ripple is the price
  of a real resting shape.
- **Sessions-bar gap:** the collapse chevron and the first session pill currently share an edge (a 48 dp box
  followed immediately by the strip), so the two rounded surfaces read as one overlapping shape. Carry a
  fix in this work: an 8 dp gap between the chevron and the strip.

## Design

### 1. Shape scale

`ui/theme/Shape.kt` replaces the constant:

```kotlin
internal fun termuxShapes(style: CornerStyle, radiusDp: Int): Shapes {
    val shape = cornerShape(style, radiusDp)
    return Shapes(extraSmall = shape, small = shape, medium = shape, large = shape, extraLarge = shape)
}
```

`TermuxShellTheme` (`ui/theme/Theme.kt`) already reads `customization` before building the theme; it
remembers the shapes on `layout.cornerStyle` and `layout.cornerRadiusDp` and passes them to
`MaterialTheme(shapes = ...)`. Every consumer of `MaterialTheme.shapes` follows with no per-screen change:
cards, dialogs, menus, chips, search bar, palette, settings rows, floating window.

**Default consequence, accepted:** `LayoutSettings.cornerRadiusDp` defaults to 24 dp, so the default look
becomes 24 dp on every shape — cards and menus rounder than today and text fields near-pill. This is the
price of a literal 1:1 slider; the setting is one swipe away. `TermuxShellThemeTest` must assert the new
default (24 dp) instead of 12 dp.

Circles stay circles: `SessionStateDot` (48 dp target plus the inner dot), `FloatingBubble`, the snippet
dot and the extra-keys semantics dot keep `CircleShape`. They are not corners.

### 2. Keycap styles

`KeycapStyle` gains `DIVIDED` (appended; stored by lowercase name). `:termux-shared` gains
`public static final int KEYCAP_STYLE_DIVIDED = 3;` — appended, existing numbers untouched.

`ExtraKeysView.reload()` branches once on `mKeycapStyle` when a normal key is created:

| Style | Rendering |
|---|---|
| `FLAT` | unchanged: stock `buttonBarButtonStyle` background and ripple |
| `OUTLINED` | transparent `GradientDrawable`, 4 dp radius, 1 dp stroke `darken(mButtonActiveBackgroundColor, 0.72f)` |
| `ELEVATED` | 20 %-alpha fill of the active colour (as today), 4 dp radius, `setElevation(dpToPx(1f))`; the pressed background already replaces the cap, which reads as the key going down |
| `DIVIDED` | 20 %-alpha fill of the active colour, 4 dp radius, and 1 dp right/bottom `GridLayout` margins so the bar surface shows through as a hairline separator between keys |

Every style keeps the existing press behaviour: the touch listener saves and restores the stock background
and tint, and paints `pressedBackground()` while down. A style replaces the resting background only; the
press path is unchanged.

`dpToPx`, `darken` and `pressedBackground()` already exist in the class and are reused. The gutter is
computed by a small pure helper (`keycapGutterPx(style, density)`), so the divided rule is testable without
a view.

App wiring:

- `TermuxActivity.keycapStyleConstant` maps `DIVIDED` to the new constant.
- `LayoutSection` enumerates `KeycapStyle.entries` already; `labelRes()` gains `DIVIDED` and
  `strings.xml` gains `appearance_layout_keycap_divided` (`Divided`).
- `ShellChromeController` compares the integer style; no change.

### 3. Sessions-bar gap

The bar is a `Row` of the 48 dp collapse control and the tab strip (`SessionsBar.kt:216-280`). They are
adjacent siblings with no spacing, so at every radius the chevron's rounded right edge meets the first
pill's rounded left edge and the two read as one merged shape — the "slight overlap" seen on device.

Fix: an 8 dp spacer between the collapse control and the strip, matching the 8 dp `Arrangement.spacedBy`
already used between tabs. The strip keeps its own weight and its edge-fade drawing; only its start moves.
The drag-to-reorder lift (1.04×) can still cross the gap while a tab is held, which is intended.

Regression test: a Compose test on `SessionsBar` asserting the first tab's left bound is 8 dp past the
collapse control's right bound.

### 4. Persistence and compatibility

- The store writes `keycapStyle.name.lowercase()` and reads by name with a default fallback
  (`AndroidCustomizationStore`), so `divided` needs no migration. An older build reading `divided` falls
  back to Flat instead of crashing.
- The new shared constant is additive. Existing constant values, package identity, ABI and the published
  API stay unchanged; companion apps are unaffected.
- No schema change for the shape scale: it reads the existing `cornerStyle` and `cornerRadiusDp`.

### 5. Testing

Unit/Compose:

- `termuxShapes`: Rounded 24 → `RoundedCornerShape(24.dp)` in all five roles; Cut 8 → `ChamferCornerShape(8)`;
  0 → square (`RoundedCornerShape(0.dp)` / chamfer of 0).
- `TermuxShellTheme` inside a customization with radius 12: `MaterialTheme.shapes.large` is
  `RoundedCornerShape(12.dp)`; with Cut it is `ChamferCornerShape(12)`; the default theme asserts 24 dp.
- `keycapGutterPx`: Divided returns 1 dp in px at the rail density, other styles return 0.
- Robolectric `ExtraKeysView` test with a one-row `ExtraKeysInfo`: Elevated sets `elevation > 0`; Divided
  sets a 1 px right margin on the child; Outlined's background is a `GradientDrawable` with a non-zero
  stroke width. If constructing `ExtraKeysInfo` in a unit test proves impractical, the Robolectric case can
  assert through a package-visible styling helper instead, and the gap is recorded in the ledger.

Manual (`docs/ledger/manual-checks.md`):

- Shape slider at 0, 12 and 24: a settings card, a dialog, a chip row and the command palette all change;
  Cut shows straight diagonals; circles (state dot, bubble) stay round.
- All four keycap styles: Flat unchanged, Outlined shows a stroke, Elevated shows a lift that flattens when
  pressed, Divided shows hairline separators between keys.
- Style and radius survive a restart; a stored `divided` from this build is honoured.
- The collapse chevron and the first session pill show an 8 dp gap at radius 0, 12 and 24, in both
  Rounded and Cut; a drag-lift still crosses it while a tab is held.

### 6. Non-goals

- XML/AppCompat surfaces: the report activity, the text-input dialog and the file-save dialog keep their
  Material defaults. They cannot read Compose shapes, and pushing a radius into resources is a separate
  change.
- The custom outline colour stays on the corner controls; cards and dialogs keep the theme's own borders.
- Extra-key corner radius stays 4 dp and does not follow the slider.
- No new colour, motion or typography tokens.

## Risks

- The default look changes materially at 24 dp. Accepted in chat; the spec records it so a later review
  does not read it as a regression.
- `GradientDrawable` fills replace the Material ripple in Outlined/Elevated/Divided. Accepted in chat: the
  press path paints its own pressed background, so the visible feedback survives; only the ripple animation
  is lost.
- Elevation needs a background with an outline; the style's own `GradientDrawable` supplies it. If a vendor
  skin ignores it, the fill still distinguishes the style.

## Acceptance

- All five `Shapes` roles equal `cornerShape(style, radiusDp)` under the shell theme; the old fixed scale is
  deleted.
- `CornerStyle.CUT` at any radius is a chamfer, never a diamond (existing `ChamferCornerShape` rule).
- `KEYCAP_STYLE_OUTLINED` renders a stroke; `KEYCAP_STYLE_ELEVATED` renders with elevation;
  `KEYCAP_STYLE_DIVIDED` renders 1 dp separators; all four are selectable and persist.
- The collapse chevron and the first session pill are separated by 8 dp, asserted by a Compose test.
- `./gradlew test` passes; the manual checks above are listed as pending.
- `:termux-shared` remains source- and binary-compatible for published callers.
