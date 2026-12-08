# TerminalView Gesture and Selection Split Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move gesture dispatch/fling and the text-selection lifecycle out of `TerminalView` into two collaborators, with Robolectric tests pinning the transitions.

**Architecture:** `TerminalGestureHandler` owns the recognizer, fling scroller and listener body behind a `Host` interface; `TextSelectionDelegate` owns the cursor controller, action-mode/toolbar glue and stored selection. `TerminalView` keeps its public methods and delegates.

**Tech Stack:** Kotlin 2.4.21, Android View, Robolectric 4.18.1, JUnit 4.

**Spec:** `docs/specs/2026-12-07-terminalview-gesture-selection-design.md`

## Global Constraints

- No public `TerminalView` signature or field changes (`mGestureRecognizer` stays).
- Robolectric tests use `@ConscryptMode(ConscryptMode.Mode.OFF)`.
- GPG-signed commits, Conventional Commits capitalized types.
- Gate: `./gradlew test lint assembleDebug`.

## Review Focus

- A single tap on a link opens it and does not also reach `client.onSingleTapUp`.
- A tap while selecting stops selection and does not click through.
- Finger drag scrolls by whole rows with the remainder carried between events.
- Mouse tracking routes button/move events instead of scrolling.
- A client-vetoed long-press must not start selection; an accepted one must.

---

### Task 1: `TerminalGestureHandler`

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/TerminalGestureHandler.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalGestureHandlerTest.kt`

**Interfaces:**
- Produces `TerminalGestureHandler(context, host)` with `val recognizer: GestureAndScaleRecognizer`, `fun onTouchEvent(event): Boolean`, `fun onGenericMotionEvent(event): Boolean`, `fun abortFling()`.
- Produces `TerminalGestureHandler.Host` exactly as the spec §3 lists.

- [ ] **Step 1: Write the failing tap test**

Create `TerminalGestureHandlerTest.kt` (Robolectric, `@ConscryptMode(OFF)`, sdk 28) with a fake
host recording callbacks and a real `GestureAndScaleRecognizer`. Assertions:

```kotlin
@Test fun linkTapConsumesTheGesture() {
    host.link = "https://example.com"
    tap(handler, 100f, 100f)
    assertEquals(listOf("link:https://example.com"), host.events)
}
@Test fun plainTapReachesTheClient() {
    host.link = null
    tap(handler, 100f, 100f)
    assertEquals(listOf("tap"), host.events)
}
@Test fun tapWhileSelectingStopsSelection() {
    host.selecting = true
    tap(handler, 100f, 100f)
    assertEquals(listOf("stopSelection"), host.events)
}
```

`tap` sends `ACTION_DOWN`, advances the Robolectric looper past the tap timeout, then `ACTION_UP`.
Fake host values: emulator null unless a case needs it; `client` records `onSingleTapUp`.

- [ ] **Step 2: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalGestureHandlerTest"`
Expected: FAIL — `TerminalGestureHandler` unresolved.

- [ ] **Step 3: Implement the handler**

Move the anonymous `GestureAndScaleRecognizer.Listener` body and the fling runnable verbatim into
`TerminalGestureHandler`, replacing view field reads with `host`. Own `Scroller`, scroll remainder
and scale factor writes. Mouse buttons move into `onTouchEvent`:

- `ACTION_SCROLL` → `onGenericMotionEvent` uses `host.scroll(event, ±3)`.
- Secondary → `host.showContextMenu` via a new host method `showContextMenu(): Unit`.
- Tertiary → `host.pasteFromClipboard(): Unit` (new host method).
- Primary while mouse tracking → `host.sendMouseEvent(...)`.
- Everything else → `recognizer.onTouchEvent(event)`.

Add `showContextMenu()` and `pasteFromClipboard()` to `Host`.

- [ ] **Step 4: Write the failing drag/fling tests**

```kotlin
@Test fun dragScrollsWholeRowsAndCarriesTheRemainder() {
    host.cellHeight = 20
    drag(handler, fromDp = 0f, toDp = 45f)   // 2.25 rows
    assertEquals(listOf(2, 0, 0, 0), host.scrollRows)  // 2 rows, remainder 5px, then 0s
}
@Test fun mouseTrackingRoutesButtonEventsInsteadOfScrolling() {
    host.mouseTracking = true
    drag(handler, 0f, 40f)
    assertTrue(host.events.all { it.startsWith("mouse") })
}
@Test fun longPressStartsSelectionOnlyWhenTheClientAccepts() {
    host.clientAcceptsLongPress = false
    longPress(handler)
    assertFalse(host.startedSelection)
    host.clientAcceptsLongPress = true
    longPress(handler)
    assertTrue(host.startedSelection)
}
```

Adjust the drag assertions to the real event sequences after the first run; the invariant is
`sum(scrollRows) == floor(distance / cellHeight)`.

- [ ] **Step 5: Wire the view**

In `TerminalView.init`, build `mGestureHandler = TerminalGestureHandler(context, thisHost)` and set
`mGestureRecognizer = mGestureHandler.recognizer`; delete the anonymous listener, `mScroller`,
`mScrollRemainder` and fling fields. Implement the host inline against existing view methods.
`onTouchEvent` keeps the selection bypass and delegates; `onGenericMotionEvent` delegates.

- [ ] **Step 6: Run tests and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS, including `FlingLoopTest`.

```bash
git add terminal-view/src/main/java/com/termux/view/TerminalGestureHandler.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/test/java/com/termux/view/TerminalGestureHandlerTest.kt
git commit -S -m "Added(terminal-view): Extract the gesture handler"
```

---

### Task 2: `TextSelectionDelegate`

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/TextSelectionDelegate.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TextSelectionDelegateTest.kt`

**Interfaces:**
- Produces the class and methods in spec §4; `TerminalView.getTextSelectionCursorController()`
  returns `delegate.controller()`.

- [ ] **Step 1: Write the failing selection tests**

```kotlin
@Test fun startAndStopNotifyCopyModeOnce() {
    assertTrue(delegate.start(event))
    assertTrue(delegate.stop())
    assertEquals(listOf(true, false), client.copyModeChanges)
    assertTrue(view.invalidations > 0)
}
@Test fun storedSelectionAndTintRoundTrip() {
    delegate.controller().setStoredSelectedText("abc")   // existing controller API, adapt as needed
    assertEquals("abc", delegate.storedSelectedText())
    delegate.handleTint = 0xFF00FF
    assertEquals(0xFF00FF, delegate.handleTint)
}
@Test fun toolbarHidesOnFocusLoss() { ... }   // assert action mode hide(0) via fake
```

- [ ] **Step 2: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TextSelectionDelegateTest"`
Expected: FAIL — `TextSelectionDelegate` unresolved.

- [ ] **Step 3: Implement the delegate and wire the view**

Move the controller lazy-init and observer registration, start/stop, selected/stored text, action
mode, floating toolbar runnable/hide, context-menu close, tint, cursor decrement and
`updateFloatingToolbarVisibility` into the delegate. `TerminalView` public methods delegate;
`renderTextSelection()` in `onDraw` calls `delegate.render()`.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/TextSelectionDelegate.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/test/java/com/termux/view/TextSelectionDelegateTest.kt
git commit -S -m "Added(terminal-view): Extract the selection delegate"
```

---

### Task 3: Ledger and gate

**Files:**
- Modify: `docs/ledger/outstanding-work.md` (§3.2)

- [ ] **Step 1: Narrow the remaining item**

Record gesture dispatch and selection delegation as done; leave autofill and session binding open
with the Robolectric infrastructure note.

- [ ] **Step 2: Run the gate**

Run: `./gradlew test lint assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record the gesture and selection split"
```
