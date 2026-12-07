# TerminalView gesture and selection split — design

**Date:** 2026-12-07
**Scope:** extract touch/mouse gesture dispatch and the selection lifecycle out of `TerminalView`.
**Ledger item:** `outstanding-work.md` §3.2 `[open] TerminalView` View-bound remainder.
**Depends on:** `docs/specs/2026-12-07-terminalview-view-bound-design.md` (Robolectric infra,
`TerminalViewport`, `CursorBlinkController`).

## 1. Problem

`TerminalView` still builds the `GestureAndScaleRecognizer.Listener` inline (about 130 lines),
keeps the fling `Scroller` and scroll remainder, and owns the text-selection lifecycle around
`TextSelectionCursorController` (lazy creation, observer registration, start/stop, copy-mode
notifications, action mode, floating toolbar, handle tint, stored selection). Both are View-bound
and now testable with the Robolectric infrastructure added in the previous cycle.

## 2. Goals and non-goals

**Goals**

- Move gesture dispatch and fling handling into `TerminalGestureHandler`.
- Move the selection lifecycle into `TextSelectionDelegate`.
- Keep every public method, the recognizer field and the visual/behavioural contract unchanged.
- Pin the moved behaviour with Robolectric tests.

**Non-goals**

- Autofill/`InputConnection` and session binding (`attachSession`/`updateSize`).
- Changes to `GestureAndScaleRecognizer`, `TextSelectionCursorController`, the renderer or the
  emulator.
- New public API.

## 3. `TerminalGestureHandler`

Owns the recognizer, `Scroller`, `scrollRemainder` and the listener body. Talks to the view through:

```kotlin
interface Host {
    val emulator: TerminalEmulator?
    val client: TerminalViewClient
    val cellHeight: Int
    val viewportTopRow: Int
    var scaleFactor: Float
    fun isSelectingText(): Boolean
    fun stopTextSelection()
    fun startTextSelection(event: MotionEvent)
    fun requestViewFocus(): Boolean
    fun columnAndRow(event: MotionEvent, relativeToScroll: Boolean): IntArray
    fun linkAt(row: Int, column: Int): String?
    fun sendMouseEvent(event: MotionEvent, button: Int, pressed: Boolean)
    fun scroll(event: MotionEvent, rows: Int)
    fun showContextMenu()
    fun pasteFromClipboard()
    fun post(action: Runnable)
}
```

Behaviour moves verbatim:

- `onUp`: reset the scroll remainder; quick press/release in mouse tracking.
- `onSingleTapUp`: stop selection, request focus, open a link (consumes the tap) or call the client.
- `onScroll`: mouse-move reporting vs finger scroll, with the row remainder.
- `onScale`: client scale callback, suppressed while selecting.
- `onFling`: `Scroller` bounds for mouse tracking vs transcript, own `MotionEvent` copy, `FlingLoop`.
- `onDown`/`onDoubleTap`: unchanged `false` returns.
- `onLongPress`: recognizer-in-progress check, client veto, haptics, selection start.

`TerminalView.onGenericMotionEvent`/`onTouchEvent` keep the selection-mode bypass and route mouse
buttons (scroll, secondary/tertiary, clipboard paste, mouse reporting) through the handler, which
then feeds the recognizer. `mGestureRecognizer` stays a public field of the view.

## 4. `TextSelectionDelegate`

```kotlin
class TextSelectionDelegate(
    private val view: TerminalView,
    private val client: () -> TerminalViewClient,
) {
    fun controller(): TextSelectionCursorController
    fun render()
    fun isSelecting(): Boolean
    fun selectedText(): String?
    fun storedSelectedText(): String?; fun unsetStoredSelectedText()
    fun start(event: MotionEvent): Boolean
    fun stop(): Boolean
    fun actionMode(): ActionMode?
    fun hideFloatingToolbarAfterDelay()
    fun onContextMenuClosed(menu: Menu)
    var handleTint: Int
    fun decrementCursors(decrement: Int)
    fun updateFloatingToolbarVisibility(event: MotionEvent)
}
```

It keeps the lazy controller and `ViewTreeObserver.OnTouchModeChangeListener`, the stored selection,
the tint, and the toolbar/action-mode glue. `TerminalView` delegates its public selection methods;
`getTextSelectionCursorController()` returns the controller unchanged.

## 5. Testing

- `TerminalGestureHandlerTest` (Robolectric, fake host): single tap → link or client callback; tap
  while selecting stops selection; drag scroll accumulates the remainder and calls `scroll` with
  row counts; mouse tracking routes button events; a client vetoed long-press does not start
  selection; a confirmed long-press does; fling posts until `FlingLoop` ends.
- `TextSelectionDelegateTest` (Robolectric, fake client, real view): start/stop notify
  `copyModeChanged` once each and invalidate; stored text and tint round-trip; toolbar visibility
  hides on the expected transitions.
- Existing `CursorFxTest`, `TerminalRendererCursorTest`, `RenderBandTest`, `TerminalViewportTest`,
  `TerminalViewCursorIntegrationTest` stay green.

## 6. Risks

- The selection controller is bound to the concrete view; this is an ownership/routing extraction,
  so the tests pin transitions rather than internals.
- Gesture timing is hard to drive; tests call the recognizer listener through real `MotionEvent`
  sequences and keep assertions on host callbacks, not on recognizer internals.
- A missed delegation would break tap-to-click or selection start; the new tests plus a device
  smoke check cover it.

## 7. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- `TerminalView.kt` loses the listener body, fling state and selection lifecycle; no public
  signature changes.
- No package identity or `:termux-shared` change.
