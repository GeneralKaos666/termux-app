# Color parity for the JohNan facade — design

**Date:** 2026-12-05
**Status:** approved design, implementation plan not yet written
**Phase:** JohNan engine integration, Phase 2, sub-project 1 of 4
**Depends on:** `docs/specs/2026-12-05-johnan-terminal-engine-integration-design.md`

## 1. Problem

Phase 1 moved VT processing to `io.github.johnan:terminal-core-android:1.2.0` and mirrored
dynamic colors into `TerminalColors` incrementally. Three defects remain:

1. **Resets never restore defaults.** `syncColors()` only writes an override while the engine
   reports one. When `OSC 104` (palette), `OSC 110` (foreground), `OSC 111` (background) or
   `OSC 112` (cursor) removes the override, `mCurrentColors` keeps the stale value.
2. **`onColorsChanged` is dead.** The old engine called `TerminalOutput.onColorsChanged()` after
   every color change. The facade never does, so `TermuxTerminalSessionActivityClient` never
   repaints the window background after an OSC 10/11 change, and
   `TerminalView.onPaletteChanged()` never runs while a wallpaper or custom image background is
   active.
3. **Theme reloads keep engine overrides.** Reloading `~/.termux/colors.properties` calls
   `mColors.reset()`, but the engine still holds OSC overrides. Any later reconciliation would
   resurrect colors the user just replaced. The old engine kept overrides only in
   `TerminalColors`, so `reset()` dropped them.

There is no regression gate for indexed, 256-color, 24-bit or dynamic colors in either
`:terminal-emulator` or `:terminal-view`.

## 2. Goals and non-goals

**Goals**

- SGR indexed colors (`30-37`, `90-97`, `39`, `40-47`, `100-107`, `49`), 256-color
  (`38;5;n`, `48;5;n`) and 24-bit (`38;2;r;g;b`, `48;2;r;g;b`) reach `TextStyle` with the same
  index, effect and truecolor encoding the old engine produced.
- `OSC 4`, `OSC 10`, `OSC 11`, `OSC 12` update `TerminalColors`; `OSC 104`, `OSC 110`,
  `OSC 111`, `OSC 112` restore the scheme defaults.
- Every actual color change reaches `TerminalOutput.onColorsChanged()` exactly once per output
  chunk.
- Reloading the color scheme clears engine-side OSC overrides, matching the old engine.
- Renderer color behavior (bold-bright, dim, inverse, truecolor, colored underline, default
  background) is pinned by tests.

**Non-goals**

- No new palette UI or color features; `TerminalColorScheme` defaults unchanged.
- No sixel, kitty, search or selection work (other Phase 2 sub-projects).
- No change to how `TermColors` files are parsed or to the appearance screen.
- No facade-side OSC parsing; the engine remains the only parser.

## 3. Color model

`TerminalColors` becomes a projection of engine state, not an incremental log:

| Index | Desired value |
|---|---|
| `0..255` | `screenState.dynamicPaletteOverrides[i]` if present, else `COLOR_SCHEME.mDefaultColors[i]` |
| 256 foreground | `screenState.dynamicForegroundRgb` if present, else `COLOR_SCHEME.mDefaultColors[256]` |
| 257 background | `screenState.dynamicBackgroundRgb` if present, else `COLOR_SCHEME.mDefaultColors[257]` |
| 258 cursor | `screenState.dynamicCursorRgb` if present, else `COLOR_SCHEME.mDefaultColors[258]` |

RGB values from the engine are `0xRRGGBB`; the projection sets the alpha byte to `0xff`.

`syncColors(state)` runs once per `append()` after `processOutputSync` (it already does). It
compares all 259 entries, writes only differences, and collects a single `changed` flag:

- if changed: `mColors.bumpChangeCounter()` and one `session.onColorsChanged()`;
- if not changed: no counter bump and no callback.

This makes resets correct by construction: a removed override yields the scheme value, which is
what `OSC 104/110/111/112` must show. It also means a theme change applied to
`COLOR_SCHEME` is picked up by every session on its next output chunk, not only the session that
was current during the reload.

## 4. Theme reload

Add `TerminalEmulator.reloadColorScheme()`:

1. Feed the engine its own reset control sequences with `processOutputSync`:
   `OSC 104 ST`, `OSC 110 ST`, `OSC 111 ST`, `OSC 112 ST`. The engine's parser calls its internal
   reset methods; using the public VT path avoids reflection into name-mangled internal API.
2. `mColors.reset()` (scheme defaults).
3. `syncColors(johNan.screenState.value)` (nothing left to override, so this is a no-op after
   `reset()` unless another thread changed colors).
4. One `session.onColorsChanged()`.

The reset sequence produces no terminal response and writes nothing to the PTY. It is a constant
in `TerminalEmulator`.

`TermuxTerminalSessionActivityClient.checkForFontAndColors()` replaces
`session.emulator.mColors.reset()` with `session.emulator.reloadColorScheme()`.
`mColors.reset()` stays public for callers that only want scheme defaults.

## 5. Threading

`syncColors` runs inside `append()`, which `TerminalSession.MainThreadHandler` invokes on the main
thread (`TerminalSession.java`, `MainThreadHandler.handleMessage`). `onColorsChanged` therefore
fires on the main thread, like the old engine's OSC path. The callback consumer,
`TermuxTerminalSessionActivityClient.onColorsChanged()`, guards `isVisible()` and calls
`updateBackgroundColor()`. No new thread handoff is introduced.

## 6. Testing

### Facade (`terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt`)

A `CountingOutput : TerminalOutput` records `onColorsChanged` calls. Tests:

- SGR 31 → foreground index 1; 91 → 9; 39 → 256.
- SGR 41 → background index 2; 101 → 10; 49 → 257.
- SGR 38;5;196 → 196; 48;5;21 → background index 21.
- SGR 38;2;10;20;30 → truecolor `0xff0a141e` (via `TextStyle.decodeForeColor`).
- SGR 1;31 → foreground index 1 and the bold effect bit.
- OSC 4;1;#ff0000 → `mCurrentColors[1] == 0xffff0000`, one callback, counter incremented.
- OSC 104;1 → index 1 back to `COLOR_SCHEME.mDefaultColors[1]`, callback fired.
- OSC 104 (no argument) → all 256 entries back to the scheme.
- OSC 10/11/12 with `rgb:` values → indices 256/257/258; OSC 110/111/112 restore each default.
- Writing the same override twice → one callback, one counter bump.
- `reloadColorScheme()` after OSC 4 and OSC 10 → overrides gone, scheme values present, one
  callback.
- Scheme mutation test: `COLOR_SCHEME.updateWith(props)` changes a palette entry, then output
  triggers the projection and the new value appears without an explicit reset.

The static `COLOR_SCHEME` is restored in `@After` with `updateWith(Properties())`, and tests
assert against `COLOR_SCHEME.mDefaultColors` rather than hardcoding scheme values.

### Renderer (`terminal-view/src/test/java/com/termux/view/TerminalRendererColorTest.java`)

Reuses the recorded canvas/paint pattern from `TerminalRendererCursorTest`:

- bold red (`SGR 1;31`) resolves to the bright red palette entry (index 9);
- dim foreground matches the existing xterm/libvte blend formula;
- `SGR 7` swaps foreground and background;
- 24-bit foreground is drawn without palette lookup;
- colored underline (`SGR 58;2;...`) draws the underline with the underline color;
- a default-background cell draws no background rectangle.

### Device check

New row `D-44` in `docs/ledger/manual-checks.md`:

1. print a 16-color strip, a 256-color gradient and a truecolor gradient;
2. run OSC 10/11 set and reset, confirming the window background follows both;
3. reload `~/.termux/colors.properties` while an OSC 4/10 override is active and confirm the
   override is cleared and the new theme applies.

## 7. Risks

- **Static scheme across sessions.** A reload during a session now propagates to other sessions on
  their next append. This is closer to correct than the old per-session reset; recorded as an
  intentional behavior change.
- **Callback cost.** One call per output chunk only when a value changed, not per append.
- **Engine reset path.** The reset behavior is engine parser behavior, not internal API. If a
  future engine stops honoring OSC 104/110/111/112, `ColorParityTest` fails before the device
  check.
- **Lint.** No external-enum properties are added to the facade (known lint analysis crash).

## 8. Acceptance criteria

- `./gradlew test` green, including the new facade and renderer tests.
- `./gradlew lint` and `./gradlew assembleDebug` green.
- Existing `JohNanFacadeBehaviorTest` and `TerminalRendererCursorTest` still pass.
- D-44 passes on the test device.
- No change to package identity, `TermuxConstants`, or the `:termux-shared` API.
