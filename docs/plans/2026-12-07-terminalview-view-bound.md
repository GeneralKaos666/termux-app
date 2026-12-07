# TerminalView View-Bound Split Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add Robolectric View support to `:terminal-view` and extract the scroll viewport and cursor blinker state out of `TerminalView`.

**Architecture:** A pure `TerminalViewport` owns `topRow` and the scrollbar math. `CursorBlink` holds the envelope/glide math, `CursorBlinkController` owns the animation state and frame loop behind injected scheduler/clock seams, and `TerminalView` keeps only Android glue and delegation. Robolectric tests bind `mEmulator`/`mRenderer` directly.

**Tech Stack:** Kotlin 2.4.21, Android View, Robolectric 4.18.1, JUnit 4, JohNan terminal-core 1.2.0.

**Spec:** `docs/specs/2026-12-07-terminalview-view-bound-design.md`

## Global Constraints

- Java 21 target; no `com.johnan.*` imports in `:terminal-view`.
- GPG-signed commits, Conventional Commits with capitalized types.
- No public `TerminalView` signature changes.
- Test commands: `:terminal-view:testDebugUnitTest --tests`, then `./gradlew test lint assembleDebug`.

## Review Focus

- `topRow` must clamp at `-transcriptRows` and `0`; resizing/output must not scroll past either end.
- The scrollbar range/extent/offset fallbacks without an emulator must stay `1`.
- The blink envelope must stay fully visible on the first frame and not jump when the animator scale changes.
- A cursor-only frame must be consumed exactly once, so the next screen update still clears dirty state.
- Easing must start only for bar/underline cursors when animations are enabled.

---

### Task 1: Robolectric infrastructure and `TerminalViewport`

**Files:**
- Modify: `terminal-view/build.gradle`
- Create: `terminal-view/src/main/java/com/termux/view/TerminalViewport.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalViewportTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalViewViewportIntegrationTest.kt`

**Interfaces:**
- Produces `TerminalViewport` with `topRow`, `clamp`, `scrollBy`, `scrollRange`, `scrollExtent`, `scrollOffset`.
- Produces a Robolectric test setup other tasks reuse: `RuntimeEnvironment.getApplication()`, `mEmulator`/`mRenderer` assignment.

- [ ] **Step 1: Write the failing pure viewport test**

Create `TerminalViewportTest.java` with assertions:

```java
@Test public void clampsToTranscriptAndTop() {
    TerminalViewport viewport = new TerminalViewport();
    assertEquals(0, viewport.clamp(5, 3).intValue());
    assertEquals(-3, viewport.clamp(-9, 3).intValue());
    assertEquals(-2, viewport.clamp(-2, 3).intValue());
}
@Test public void scrollByMovesOneRowPerDirection() {
    TerminalViewport viewport = new TerminalViewport();
    viewport.scrollBy(-1, 3);
    assertEquals(-1, viewport.getTopRow());
    viewport.scrollBy(1, 3);
    assertEquals(0, viewport.getTopRow());
}
@Test public void scrollbarMetricsMatchTheView() {
    TerminalViewport viewport = new TerminalViewport();
    viewport.setTopRow(-2);
    assertEquals(10, viewport.scrollRange(10));
    assertEquals(4, viewport.scrollExtent(4));
    assertEquals(4, viewport.scrollOffset(10, 4));
}
```

Kotlin getters appear to Java as `getTopRow()`/`setTopRow()`.

- [ ] **Step 2: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalViewportTest"`
Expected: FAIL — `TerminalViewport` unresolved.

- [ ] **Step 3: Add the Robolectric dependency and implement `TerminalViewport`**

In `terminal-view/build.gradle`, add `testImplementation libs.robolectric` and
`unitTests.includeAndroidResources = true` next to `returnDefaultValues`.

Implement `TerminalViewport` in `com.termux.view` with no `android.*` imports:

```kotlin
class TerminalViewport {
    var topRow: Int = 0
    fun clamp(requested: Int, transcriptRows: Int): Int =
        requested.coerceIn(-transcriptRows, 0)
    fun scrollBy(rows: Int, transcriptRows: Int) { topRow = clamp(topRow + rows, transcriptRows) }
    fun scrollRange(activeRows: Int): Int = activeRows.coerceAtLeast(1)
    fun scrollExtent(rows: Int): Int = rows.coerceAtLeast(1)
    fun scrollOffset(activeRows: Int, rows: Int): Int = activeRows + topRow - rows
}
```

- [ ] **Step 4: Write the failing Robolectric integration test**

Create `TerminalViewViewportIntegrationTest.kt`:

```kotlin
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TerminalViewViewportIntegrationTest {
    @Test fun scrollMetricsAgreeWithTheViewport() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        view.mEmulator = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 0, null)
        view.setTopRow(-2)
        assertEquals(6, view.computeVerticalScrollRange())
        assertEquals(6, view.computeVerticalScrollExtent())
        assertEquals(-2, view.computeVerticalScrollOffset())
        assertEquals(-2, view.topRow)
    }
}
```

Define a local `TerminalOutput` subclass in the test file (the same stub shape the existing
`TerminalRenderer*Test` classes use); do not depend on `:terminal-emulator` test sources.

- [ ] **Step 5: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalViewViewportIntegrationTest"`
Expected: FAIL — `topRow` is not a viewport, so `computeVerticalScrollOffset` still returns a view value, or the Robolectric test setup is missing; fix the setup until the assertion fails for the expected reason.

- [ ] **Step 6: Wire the viewport into `TerminalView`**

Add `private val mViewport = TerminalViewport()`. Replace the `mTopRow` field reads/writes with
`mViewport.topRow`; `setTopRow(topRow, updateEmulator)` sets it and updates the emulator;
`getTopRow()` returns it; `doScroll`'s transcript branch calls
`mViewport.scrollBy(if (up) -1 else 1, emulator.screen.activeTranscriptRows)`; the
`computeVerticalScroll*` overrides delegate to `mViewport` with the emulator's `mRows`/`activeRows`
and the no-emulator `1` fallbacks; `onScreenUpdated`'s clamp uses
`mViewport.clamp(mViewport.topRow, rowsInHistory)`.

- [ ] **Step 7: Run both tests and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest`
Expected: PASS.

```bash
git add terminal-view/build.gradle terminal-view/src/main/java/com/termux/view/TerminalViewport.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/test/java/com/termux/view/TerminalViewportTest.java \
        terminal-view/src/test/java/com/termux/view/TerminalViewViewportIntegrationTest.kt
git commit -S -m "Added(terminal-view): Extract the scroll viewport and add Robolectric"
```

---

### Task 2: Cursor math and controller

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/CursorBlink.kt`
- Create: `terminal-view/src/main/java/com/termux/view/CursorBlinkController.kt`
- Test: `terminal-view/src/test/java/com/termux/view/CursorBlinkTest.java`
- Test: `terminal-view/src/test/java/com/termux/view/CursorBlinkControllerTest.java`

**Interfaces:**
- Produces `CursorBlink.envelopeAlpha(nowMs, envelopeStartMs, blinkRate, scale)` and
  `CursorBlink.glide(current, target, dtMs, halfLifeMs, scale)`.
- Produces `FrameScheduler { post(callback); remove(callback) }` and `CursorBlinkController`.

- [ ] **Step 1: Write the failing math test**

```java
@Test public void envelopeStartsFullyVisible() {
    assertEquals(1f, CursorBlink.envelopeAlpha(1000, 1000, 500, 1f), 0.001f);
}
@Test public void envelopeFadesAtMidPeriod() {
    assertEquals(0f, CursorBlink.envelopeAlpha(1500, 1000, 500, 1f), 0.001f);
}
@Test public void zeroScaleIsSteady() {
    assertEquals(1f, CursorBlink.envelopeAlpha(9999, 1000, 500, 0f), 0.001f);
}
@Test public void glideConvergesTowardsTheTarget() {
    float next = CursorBlink.glide(0f, 10f, 26f, 26f, 1f);
    assertTrue(next > 0f && next < 10f);
}
```

- [ ] **Step 2: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.CursorBlinkTest"`
Expected: FAIL — `CursorBlink` unresolved.

- [ ] **Step 3: Implement `CursorBlink`**

Port the existing math verbatim: the envelope is a triangle wave over
`2 * blinkRate * scale` with the envelope start at full opacity; scale rebasing preserves the phase;
glide halves the remaining distance every `halfLifeMs`, floor-rounded to whole pixels; `scale <= 0`
returns full opacity and the target position.

- [ ] **Step 4: Write the failing controller test**

Create a fake scheduler/clock and assert:

```java
// emulator: TerminalEmulator(new StubOutput(), 20, 6, 10, 20, 0, null)
// controller.emulator = emulator; controller.updateBeforeRender(true, true);
// emulator.append("\r\n".getBytes(), 2); controller.updateBeforeRender(true, true);
@Test public void cursorMoveStartsEasingOnlyWhenAllowed() {
    assertTrue(controller.getEasing());
}
@Test public void removeAnimationsKeepsTheCursorSteady() {
    controller.setAnimatorScale(0f);
    controller.updateBeforeRender(true, true);
    assertFalse(controller.getBlinkRunning());
    assertEquals(1f, controller.getAlpha(), 0.001f);
}
@Test public void framesRequestDrawAndStopWhenCancelled() {
    controller.updateBeforeRender(true, true);
    fakeScheduler.tick();
    assertTrue(controller.getBlinkRunning());
    controller.stop();
    int posts = fakeScheduler.postCount;
    fakeScheduler.tick();
    assertEquals(posts, fakeScheduler.postCount);
}
```

- [ ] **Step 5: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.CursorBlinkControllerTest"`
Expected: FAIL — controller unresolved.

- [ ] **Step 6: Implement `FrameScheduler` and `CursorBlinkController`**

The controller owns alpha, display row/column, easing, blink-running, cursor-only-frame, blink rate
and animator scale. `updateBeforeRender(blinkEnabled, easeable)` mirrors the view method: snap and
clear easing when hidden/non-easeable; snap on first render; start easing and frames when the cell
changed and animations are on. Frames update alpha and glide the display position, then call
`requestDraw(cursorOnly)`. `stop()` cancels without re-posting; `reset()` snaps and clears.

- [ ] **Step 7: Run the tests and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest`
Expected: PASS.

```bash
git add terminal-view/src/main/java/com/termux/view/CursorBlink.kt \
        terminal-view/src/main/java/com/termux/view/CursorBlinkController.kt \
        terminal-view/src/test/java/com/termux/view/CursorBlinkTest.java \
        terminal-view/src/test/java/com/termux/view/CursorBlinkControllerTest.java
git commit -S -m "Added(terminal-view): Extract cursor blink math and controller"
```

---

### Task 3: Wire the controller, integration test, docs, gate

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Test: `terminal-view/src/test/java/com/termux/view/TerminalViewCursorIntegrationTest.kt`
- Modify: `docs/ledger/outstanding-work.md` (§3.2)

**Interfaces:**
- Consumes `CursorBlinkController` and `CursorBlink`.
- Produces no new public API.

- [ ] **Step 1: Write the failing Robolectric cursor test**

```kotlin
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TerminalViewCursorIntegrationTest {
    @Test fun drawUsesTheControllerAlphaAndPosition() {
        val view = TerminalView(RuntimeEnvironment.getApplication(), null)
        view.mEmulator = TerminalEmulator(localOutput(), 20, 6, 10, 20, 0, null)
        view.mRenderer = TerminalRenderer(14, Typeface.MONOSPACE)
        view.setTerminalViewClient(noOpClient())
        val canvas = Canvas(Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888))
        view.onDraw(canvas)
        view.mEmulator!!.append("\r\n".toByteArray(), 2)
        view.onDraw(canvas)
        assertTrue("a bar/underline cursor move starts easing", view.cursorBlink.easing)
    }
}
```

- [ ] **Step 2: Run it and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalViewCursorIntegrationTest"`
Expected: FAIL — the view still owns the state/no controller seam.

- [ ] **Step 3: Replace the view fields and methods**

Delete `mCursorAlpha`, `mDisplayCursorRow`, `mDisplayCursorCol`, `mCursorEasing`,
`mCursorBlinkRunning`, `mCursorOnlyFrame`, `mAnimatorDurationScale`, `mChoreographer`,
`mTerminalCursorBlinkerRunnable`, `mTerminalCursorBlinkerRate` and the inner
`TerminalCursorBlinkerRunnable`. Construct one `CursorBlinkController` with a `Choreographer`
adapter, `SystemClock::uptimeMillis` and `{ cursorOnly -> ...invalidate... }`. `onDraw` reads
`alpha`/`displayRow`/`displayCol`/`easing` and calls `consumeCursorOnlyFrame()`; the blinker-state
methods, `onAnimatorScaleChanged`, `updateCursorAnimationBeforeRender`, `startCursorAnimationFrames`
and `resetDirtyRepaintState` delegate; the `ContentObserver` stays in the view. Declare the
controller `internal val cursorBlink` so the module's tests can read its state.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS; `CursorFxTest`, `TerminalRendererCursorTest`, `RenderBandTest` green.

- [ ] **Step 5: Update the ledger**

In `docs/ledger/outstanding-work.md` §3.2, record the Robolectric infrastructure and the two
extractions as done, and narrow the remaining `TerminalView` item to gesture dispatch, selection
delegation, autofill and session binding.

- [ ] **Step 6: Run the gate and commit**

Run: `./gradlew test lint assembleDebug`
Expected: BUILD SUCCESSFUL.

```bash
git add terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/test/java/com/termux/view/TerminalViewCursorIntegrationTest.kt \
        docs/ledger/outstanding-work.md
git commit -S -m "Changed(terminal-view): Use the cursor controller and viewport"
```
