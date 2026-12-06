# JohNan kmp-terminal-emulator Integration Design

Date: 2026-12-05
Status: Draft for review

## 1. Goal

Replace the in-house VT engine in `:terminal-emulator` (`TerminalEmulator` + `TerminalBuffer`,
~4.6k LOC) with the published Kotlin Multiplatform engine
`io.github.johnan:terminal-core-android:1.2.0`, while keeping the app's PTY/process layer, View
renderer, and public `com.termux.terminal.*` API stable so `:terminal-view`, `:app`, and companion
apps keep working.

### Non-goals
- Does NOT remove the NDK. `libtermux.so` (PTY bridge) stays.
- Does NOT change `targetSdkVersion` (stays 28) or `minSdkVersion`.
- Does NOT migrate the renderer to Compose (deferred; see Phase 3).
- Does NOT remove `:terminal-emulator` module; it becomes a thin compatibility facade.

## 2. Constraints
- JDK 17 source/target, Kotlin 2.4.21 (matches JohNan's Kotlin version).
- Compose BOM 2026.12.00; JohNan terminal-ui uses Compose 1.12.2 — not used in this phase to
  avoid version conflicts.
- GPG-signed commits; Conventional Commits capitalized types.
- Existing tests in `terminal-emulator/src/test` must be replaced, not deleted silently.
- Companion-app compatibility: package identity and `TermuxConstants` unchanged.

## 3. Approach: compatibility facade

Keep the public class names and method surface that consumers depend on, but implement them as
thin adapters over JohNan's `TerminalEmulator` / `TerminalScreenState` / `ScreenBuffer`.

```
com.termux.terminal.TerminalEmulator  (facade)
    └── delegates to com.johnan.terminal.core.TerminalEmulator
com.termux.terminal.TerminalBuffer    (read adapter over TerminalScreenState)
com.termux.terminal.TerminalColors    (wrapper over JohNan palette + dynamic overrides)
com.termux.terminal.TerminalSession   (unchanged PTY logic; uses facade emulator)
```

Rationale: TerminalView and app code reference `TerminalEmulator.mColumns`, `.mRows`, `.screen`,
`.cursorRow`, etc. A facade avoids touching the view layer in Phase 1.

## 4. Dependency changes

`terminal-emulator/build.gradle`:
- Add `implementation "io.github.johnan:terminal-core-android:1.2.0"`
- Keep `maven-publish`, ndkBuild (libtermux.so still built here? No — libtermux.so is built in
  `:app`? Actually it's in `:terminal-emulator/src/main/jni/termux.c`.) Keep ndkBuild.

`:terminal-emulator` still builds `libtermux.so` via ndkBuild because PTY JNI lives there.

## 5. Adapter mapping

| Old API | JohNan source | Notes |
|---|---|---|
| `TerminalEmulator(session, cols, rows, cellW, cellH, transcriptRows, client)` | `TerminalEmulator(TerminalConfig(initialRows=rows, initialCols=cols, maxScrollback=transcriptRows), onOsc52WriteRequested, logCallback, onTerminalResponse)` | Wire `onTerminalResponse` to `session.write` for terminal replies. |
| `append(bytes, len)` | `processOutputSync(bytes, len)` | Called by TerminalSession reader thread. |
| `resize(cols, rows, cellW, cellH)` | `resizeSync(cols, rows)` + `setCellDimensionsPx` | Returns boolean; ignore for compat. |
| `getTitle()` | `windowTitle.value` | StateFlow → string. |
| `cursorRow`, `cursorCol` | `screenState.value.cursorRow/Col` | |
| `cursorStyle`, `setCursorStyle` | `screenState.cursorShape` / setter | |
| `isMouseTrackingActive`, `isReverseVideo`, `isCursorEnabled`, `shouldCursorBeVisible` | `screenState.mouseTrackingMode` etc. | |
| `isAlternateBufferActive` | screenBuffer flag? JohNan tracks via screen state? Need to check; if absent, track via parser state. |
| `isAutoScrollDisabled`, `toggleAutoScrollDisabled` | Not in JohNan; keep local flag. |
| `topRow`, `setTopRow` | scrollback offset; JohNan uses scrollState in UI, not engine. Keep local topRow in adapter. |
| `scrollCounter`, `clearScrollCounter` | JohNan has no scroll counter; implement locally (increment on output). |
| `mColors` (TerminalColors) | JohNan `TerminalColorScheme` + dynamic overrides | See §6. |
| `mColumns`, `mRows` | `screenState.cols`, `terminalRows` | |
| `screen` (TerminalBuffer) | adapter over `screenState` | See §7. |
| `paste(text)` | `formatPaste`? JohNan has `formatPaste`; bracketed paste handling. Delegate. |
| `sendMouseEvent(...)` | JohNan has `encodeKeyEvent`; mouse events encoded in TerminalView. Keep Termux encoding (constants). |
| `clearScrollCounter` etc. | local | |
| `setCursorBlinkState`, `setCursorBlinkingEnabled` | `setCursorBlinking` | |

## 6. Colors

Termux `TerminalColors.mCurrentColors: IntArray` is indexed by color index and read by the renderer.
JohNan uses `TerminalColorScheme` (foreground/background/16 ANSI + 256 palette) plus dynamic
overrides (`dynamicForegroundRgb`, etc.).

Adapter strategy:
- Keep `TerminalColors` class with `mCurrentColors: IntArray` and `changeCounter`.
- On construction and on `reset()`, populate `mCurrentColors` from a `TerminalColorScheme` mapped
  from Termux's current color scheme + user palette.
- Apply dynamic overrides (`setDynamicPaletteColor`) by writing into `mCurrentColors` and
  bumping `changeCounter`.
- `TerminalSession` / app preferences continue to call `colors.reset()` etc. unchanged.

Color scheme source: Termux's `TerminalColorScheme` (app preferences) maps to JohNan's
`TerminalColorScheme`. A small mapper converts Termux's 16+256 palette into JohNan's format.
This is the main risk area; allocate time for color parity.

## 7. TerminalBuffer adapter

`TerminalView` uses only: `activeRows`, `activeTranscriptRows`, `getSelectedText`, `getLink`,
`getLinkIdAt`, `changeCounter`, `clearDirtyState`, `transcriptText`, `getSixelBitmap`,
`getSixelRect`.

Adapter `TerminalBuffer` wraps `TerminalScreenState`:
- `activeRows` = `screenState.terminalRows`
- `activeTranscriptRows` = `screenState.scrollback.size`
- `getSelectedText(x1,y1,x2,y2)` = iterate cells in absolute range, build string.
- `getLink(row, col)`, `getLinkIdAt(row, col)` = from cell hyperlink data.
- `changeCounter` = derived from `screenState` identity hash or a local counter bumped on
  `processOutputSync`.
- `clearDirtyState` = no-op (JohNan manages dirty via StateFlow).
- `transcriptText` = join scrollback+rows cells.
- `getSixelBitmap`/`getSixelRect` = Phase 1 best-effort: map from `screenState.imagePlacements`;
  if mapping is incomplete, return null (Sixel renders as nothing). Full Sixel parity deferred to
  Phase 3 (Compose renderer).

## 8. TerminalSession changes

- `initializeEmulator`: construct facade `TerminalEmulator(this, cols, rows, cellW, cellH,
  transcriptRows, mClient)`. Facade internally creates JohNan emulator with
  `onTerminalResponse = { text -> mTerminalToProcessIOQueue.write(...) }`? Actually terminal
  responses must be written to the PTY input. Termux currently: `mEmulator` calls
  `mSession.write(...)`? Let me verify: TerminalEmulator constructor takes TerminalOutput session;
  terminal responses call `session.write(bytes)`. In facade, `onTerminalResponse` should call
  `mSession.write(text.toByteArray())` (or the queue). Need to route through TerminalSession.
- Reader thread: `mEmulator.append(buffer, read)` → `mEmulator.append(buffer, read)` (facade
  calls `processOutputSync`).
- `updateSize`: `mEmulator.resize(...)` facade.
- `write`, `writeCodePoint`: unchanged (PTY output queue).
- `getTitle`: facade delegates to `windowTitle`.

## 9. Tests

- Delete `terminal-emulator/src/test` tests that assert on removed internals (most of them).
- Add:
  - `JohNanAdapterSmokeTest`: construct facade, process a few escape sequences, assert screen
    state via `getScreen()`/cursor.
  - `TerminalSessionIntegrationTest` (Robolectric? or unit with JNI stubs): PTY not available in
    unit tests; keep `unitTests.returnDefaultValues = true`.
  - Keep `TerminalTestCase`-based tests that can be ported cheaply (resize, colors).
- Target: build green + smoke tests; full parity is Phase 3.

## 10. Phases

Phase 1 (this spec): facade + adapter, dependency add, TerminalSession wiring, color mapper,
smoke tests. Goal: app builds and runs a shell with correct basic rendering.
Phase 2: color parity, Sixel mapping, search, scrollback, selection polish.
Phase 3 (optional, separate spec): migrate TerminalView → JohNan Compose `TerminalRenderer`,
remove facade's TerminalBuffer, delete dead code, drop more of `:terminal-emulator`.

## 11. Risks

- `isAlternateBufferActive`: JohNan may not expose; need to detect via screenBuffer state or
  track in facade.
- Color parity: Termux's 256-color + dynamic palette vs JohNan scheme; mapper must be correct or
  rendering looks wrong.
- Sixel: degraded in Phase 1.
- Performance: StateFlow snapshot on every output chunk; facade must cache `screenState` value
  and bump `changeCounter` without allocating per cell. Use `snapshotScreenState()` only when
  TerminalView polls; reader thread calls `processOutputSync` (no snapshot).
- Threading: JohNan is thread-safe internally (Mutex); Termux reader thread calls append from
  non-UI thread — OK. UI reads screenState on main thread.
- Test coverage drop: accepted for Phase 1.

## 12. Success criteria

- `./gradlew :terminal-emulator:compileKotlin :terminal-emulator:compileJava :app:compileDebugKotlinAndroid` green.
- `./gradlew test` green (rewritten tests).
- App launches on test device, shell runs, basic colors/cursor/resize work.
- No change to targetSdk/minSdk/package identity.

## 13. Open questions (resolved)

- Alternate-buffer state: yes — `ScreenBuffer.isUsingAlternateScreen()` (public). Facade delegates.
- `TerminalColors.reset()`: keep Termux palette as source of truth; mirror into JohNan dynamic
  overrides via `setDynamicPaletteColor`. JohNan's `TerminalColorScheme` is only used for
  effective foreground/background when Termux has no override.
- `onTerminalResponse` routing: facade holds a reference to `TerminalSession` and writes
  responses to `mTerminalToProcessIOQueue` (not the PTY directly), matching existing flow.
