# TerminalView View-bound split — design

**Date:** 2026-12-07
**Scope:** add Robolectric View/Handler infrastructure to `:terminal-view`, extract the
scroll/viewport state and the cursor blinker out of `TerminalView` (2,059 lines).
**Ledger item:** `outstanding-work.md` §3.2 `[open] TerminalView` View-bound half.
**Depends on:** `docs/specs/2026-11-04-terminalview-pure-seams-design.md` (the pure seams already
extracted; this cycle covers the first two View-bound ones).

## 1. Problem

`TerminalView` still owns gesture dispatch, scroll/viewport state, selection delegation, autofill,
the cursor blinker and session binding. The 2026-11-04 split deliberately stopped at pure seams
because `:terminal-view` has no Robolectric: the remaining code needs `View`/`Handler` infrastructure
to test. This cycle adds that infrastructure and extracts the two self-contained concerns with the
clearest state boundary: the scroll viewport and the cursor blinker.

## 2. Goals and non-goals

**Goals**

- Run JVM tests of `TerminalView` View-bound behaviour with Robolectric.
- Extract scroll/viewport state into a pure `TerminalViewport`.
- Extract cursor-animation state and the frame loop into `CursorBlinkController` with injected
  frame-scheduler and clock seams.
- Keep every public method and visual behaviour unchanged.

**Non-goals**

- Gesture dispatch, touch routing, selection delegation, autofill and session binding (later cycles).
- `:app`, `:terminal-emulator` or `:termux-shared` changes.
- Changing the blink/easing math, the animator-scale contract, or the renderer.

## 3. Robolectric infrastructure

- Add `testImplementation libs.robolectric` (4.18.1, the catalog version `:app` uses). No
  `androidx.test` artifact is needed: tests use `RuntimeEnvironment.getApplication()`.
- Set `testOptions.unitTests.includeAndroidResources = true`; keep `returnDefaultValues = true`.
- Tests construct `TerminalView(ApplicationProvider.getApplicationContext(), null)`, set `mEmulator`
  and `mRenderer` directly (they are `@JvmField`) against a `TerminalEmulator(FakeTerminalOutput(),
  ...)`, and provide a `FakeTerminalViewClient` where `updateSize` needs one. No PTY or
  `TerminalSession` is created.
- Robolectric config uses `sdk = 28`, the module's `targetSdkVersion`.

## 4. `TerminalViewport`

Pure class in `com.termux.view`, no `android.*` imports:

```kotlin
class TerminalViewport {
    var topRow: Int = 0
    fun clamp(requested: Int, transcriptRows: Int): Int
    fun scrollBy(rows: Int, transcriptRows: Int)
    fun scrollRange(activeRows: Int): Int
    fun scrollExtent(rows: Int): Int
    fun scrollOffset(activeRows: Int, rows: Int): Int
}
```

Rules, taken verbatim from today's code:

- `topRow` stays in `[-transcriptRows, 0]`.
- `scrollBy(+1)` moves towards the present, `-1` towards history; the existing `doScroll` loop calls
  it once per row and keeps its mouse-tracking and alternate-screen branches.
- Scrollbar metrics: range `activeRows` when bound (`1` without an emulator), extent `rows` when
  bound (`1` without one), offset `activeRows + topRow - rows` (`1` without one). These are the
  current values verbatim, including the no-emulator fallbacks.
- `setTopRow(topRow, updateEmulator)` keeps updating the emulator and the public overloads.

`TerminalView` holds one `mViewport`; `getTopRow`, `setTopRow`, `doScroll`, `onScreenUpdated`'s clamp
and `computeVerticalScroll*` delegate to it. `onScreenUpdated`'s selection/auto-scroll logic stays in
the view and reads `mViewport.topRow`.

## 5. `CursorBlinkController`

Owns every cursor-animation field now on the view: alpha, displayed row/column, easing flag,
blink-running, cursor-only-frame, blink rate and animator scale.

```kotlin
interface FrameScheduler {
    fun post(callback: () -> Unit)
    fun remove(callback: () -> Unit)
}

class CursorBlinkController(
    private val scheduler: FrameScheduler,      // Choreographer adapter in production
    private val clock: () -> Long,              // SystemClock.uptimeMillis in production
    private val requestDraw: (cursorOnly: Boolean) -> Unit,
) {
    var emulator: TerminalEmulator?
    var blinkRate: Int
    var animatorScale: Float
    val alpha: Float
    val displayRow: Float
    val displayCol: Float
    val easing: Boolean
    val blinkRunning: Boolean
    fun updateBeforeRender(isBlinkEnabled: Boolean, isEaseable: Boolean)
    fun stop()
    fun setAnimatorScale(scale: Float)
    fun reset()
    fun consumeCursorOnlyFrame(): Boolean
}
```

Pure math moves into `CursorBlink`:

```kotlin
object CursorBlink {
    fun envelopeAlpha(nowMs: Long, envelopeStartMs: Long, blinkRate: Int, scale: Float): Float
    fun glide(current: Float, target: Float, dtMs: Float, halfLifeMs: Float, scale: Float): Float
}
```

The scale-change rebasing (`0.5x → 2x` must not jump the fade) moves with it. `TerminalView` keeps
the animator-scale `ContentObserver`, the `Choreographer` adapter, `invalidate()`, the renderer
wiring and the cursor-style predicate. `onDraw`, `updateCursorAnimationBeforeRender`,
`onAnimatorScaleChanged`, `startCursorAnimationFrames`, `onScreenUpdated` and `attachSession`
delegate to the controller. A cursor-only frame is consumed exactly once, as today.

## 6. Testing

- `TerminalViewportTest` (plain JUnit): clamp both ends, `scrollBy` both directions, the three
  scrollbar metrics, no-emulator fallbacks.
- `CursorFxTest` (existing): alpha at envelope start/middle/end, glide convergence and zero scale.
- `CursorBlinkControllerTest` (plain JUnit, fake scheduler and clock): starts on a cursor move only
  when easing is allowed, stops when blink is disabled, zero animator scale keeps the cursor steady
  and opaque, first frame fully visible, scale rebasing keeps the phase, `reset()` keeps the loop
  alive, a null-emulator rebind gap keeps posting, `consumeCursorOnlyFrame` is one-shot.
- Robolectric `TerminalViewViewportIntegrationTest`: bind `mEmulator`/`mRenderer`, assert
  `setTopRow` and `computeVerticalScrollOffset` agree with `TerminalViewport`.
- Robolectric `TerminalViewCursorIntegrationTest`: `onDraw` uses the controller's alpha and display
  position; a frame requests one draw.
- Existing `CursorFxTest`, `TerminalRendererCursorTest`, `RenderBandTest`, `RowInvalidationTest`,
  `SearchScrollTest` stay green.

## 7. Risks

- Frame timing is non-deterministic; the scheduler and clock seams keep tests deterministic.
- The controller keeps the existing UI-thread contract; no lock is added.
- Robolectric 4.17 is proven on this host by `:app`; `:terminal-view` adds only View/Handler shadows.
- A mis-extracted viewport clamp would move the transcript on resize/output; the new unit and
  integration tests plus `RenderBandTest` cover both ends.
- Cursor smoothness stays visual and device-bound; this cycle does not change its math.

## 8. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green, including the new Robolectric tests.
- `TerminalView.kt` loses the viewport state and the cursor-animation state/loop; no public
  signature changes.
- No package identity or `:termux-shared` change.
