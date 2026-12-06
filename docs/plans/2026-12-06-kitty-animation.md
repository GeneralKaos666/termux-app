# Kitty Animation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Play animated kitty images with per-frame gaps, loop policy, pause/resume and rect-only repaints.

**Architecture:** The facade exposes animation metadata and decodes arbitrary frames; a pure `KittyAnimationClock` owns timing/loop rules; `TerminalView` runs a per-image due-time Handler ticker and invalidates only placement rects; the renderer resolves the active frame from a map.

**Tech Stack:** Kotlin 2.4.21, Android View/Handler/SystemClock, JUnit 4, JohNan terminal-core 1.2.0.

**Spec:** `docs/specs/2026-12-06-kitty-animation-design.md`

## Global Constraints

- Java 21 source/target; Temurin 21 CI; no engine types in `:terminal-view`.
- GPG-signed commits, Conventional Commits capitalized types.
- Test commands: `:terminal-emulator:testDebugUnitTest`, `:terminal-view:testDebugUnitTest --tests`.
- No full-view invalidate per animation frame.

## Review Focus

- A finite `loopCount > 1` animation must stop on the last frame, not wrap once more.
- An infinite (`loopCount == 1`) animation never stops from loop counting.
- A stopped animation must keep showing the last frame, not jump to frame 0.
- Ticker must stop when the view is detached/not visible and resume without resetting frames.
- Only the animated placement rects are invalidated; a large terminal must not repaint fully.

---

### Task 1: Facade animation metadata and frame bitmaps

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/ImageBitmapCache.kt`
- Create: `terminal-emulator/src/main/kotlin/com/termux/terminal/ImageAnimationInfo.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/ImageAnimationInfoTest.kt`
- Modify: `terminal-emulator/src/test/java/com/termux/terminal/ImageBitmapCacheTest.kt`

**Interfaces:**
- Produces: `ImageAnimationInfo` (spec §3), `TerminalBuffer.getAnimatedImages()`,
  `TerminalBuffer.getImageBitmap(imageId, frameIndex)`, and a cache keyed by image/version/frame.

- [ ] **Step 1: Write failing facade tests**

Use the kitty animation escape from the engine tests: transmit a 2-frame image with
`a=T,f=32,s=2,v=2,i=7,q=2` root then `a=f,i=7,f=32,s=2,v=2,z=1,q=2` frame 2 and `a=a,i=7,q=2`.
Assert `getAnimatedImages()` returns one entry with `frameCount == 2`, `running == true`,
`loopCount` from `v=`, and `frameGapsMs.size == 2`. A static image is excluded. Assert
`getImageBitmap(7, 0)` and `(7, 1)` use distinct cache keys by calling twice and checking the
metadata path does not throw in the JVM stub.

**Eventual assertion:** `frameCount` is 1 for a single-frame image even if `a=a` was sent.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ImageAnimationInfoTest"`

Expected: FAIL — `getAnimatedImages` unresolved.

- [ ] **Step 3: Implement metadata, frame decode and cache keys**

Create `ImageAnimationInfo` and `getAnimatedImages()`:

```kotlin
val state = emulator.johNan.screenState.value
state.images.values
    .filter { it.animationState == KittyAnimationState.RUNNING || it.totalFrameCount > 1 }
    .map { img -> ImageAnimationInfo(img.id, img.totalFrameCount, img.currentFrameIndex,
        img.loopCount, img.animationState == KittyAnimationState.RUNNING,
        IntArray(img.totalFrameCount) { img.getFrameGapMs(it) }) }
```

`getImageBitmap(imageId, frameIndex)` clamps the frame, uses
`TerminalImage.getFrameRgbaBytes(frame)` for the pixel source, the root width/height for
`canDecodeImage`, the PNG fast path only for frame 0, and key `ImageFrameKey(imageId, version, frame)`.

Refactor `ImageBitmapCache` to generic keys and versions:

```kotlin
internal class ImageBitmapCache<K, V>(maxEntries: Int = 8, maxBytes: Long = 64L * 1024 * 1024) {
    fun get(key: K): V?
    fun put(imageId: Int, version: Long, key: K, bytes: Long, value: V) // drops other versions of imageId
    val size: Int
}
```

Update `getImageBitmap(imageId)` to delegate to `currentFrameIndex`, and update the existing cache
tests to pass a version and Long keys.

- [ ] **Step 4: Run tests and commit**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/ImageAnimationInfo.kt \
        terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/main/kotlin/com/termux/terminal/ImageBitmapCache.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ImageAnimationInfoTest.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ImageBitmapCacheTest.kt
git commit -S -m "Added(terminal): Expose kitty animation frames through the facade"
```

---

### Task 2: Pure animation clock

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/KittyAnimationClock.kt`
- Test: `terminal-view/src/test/java/com/termux/view/KittyAnimationClockTest.java`

**Interfaces:**
- Produces:

```kotlin
object KittyAnimationClock {
    class Step(@JvmField val frameIndex: Int, @JvmField val delayMs: Long,
               @JvmField val loopsCompleted: Int, @JvmField val stop: Boolean)
    @JvmStatic fun start(info: ImageAnimationInfo): Step
    @JvmStatic fun advance(info: ImageAnimationInfo, frameIndex: Int, loopsCompleted: Int): Step
}
```

- [ ] **Step 1: Write failing clock tests**

Build `ImageAnimationInfo` directly (no Android). Cases: 3 frames gaps `[40,40,40]`, start at 1 →
`Step(1,40,0,false)`; advance 1 with 0 loops → frame 2, 40 ms; advance 2 → frame 0, loops 1;
loopCount 3 → advancing to the second wrap returns `stop=true` keeping frame 2; loopCount 1
(infinite) never stops; loopCount 0 never stops; a stopped info (`running=false`) returns
`stop=true` immediately; gap 1 clamps to 16.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.KittyAnimationClockTest"`

Expected: FAIL — class missing.

- [ ] **Step 3: Implement the clock**

Follow spec §4 exactly. `loopsCompleted` is incremented when the next frame is 0. Finite stop keeps
`frameIndex` (the last frame shown), not the wrapped frame, and returns delay 16.

- [ ] **Step 4: Run tests and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.KittyAnimationClockTest"`

```bash
git add terminal-view/src/main/java/com/termux/view/KittyAnimationClock.kt \
        terminal-view/src/test/java/com/termux/view/KittyAnimationClockTest.java
git commit -S -m "Added(terminal-view): Add the kitty animation clock"
```

---

### Task 3: View ticker and renderer frame selection

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/RenderFrames.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Test: `terminal-view/src/test/java/com/termux/view/RenderFramesTest.java`

**Interfaces:**
- Consumes: Task 1 metadata/frame bitmaps, Task 2 clock.
- Produces: `RenderFrames.frameFor(imageId, frames: Map<Int,Int>, current: Int): Int`;
  `TerminalRenderer.setAnimationFrames(frames)`; `TerminalView` ticker.

- [ ] **Step 1: Write the failing frame-resolution test**

`frameFor(7, mapOf(7 to 2), 0) == 2`; `frameFor(8, mapOf(7 to 2), 1) == 1`; a map value below 0 is
clamped to 0.

- [ ] **Step 2: Implement the helper and renderer wiring**

`RenderFrames` is a tiny object. `TerminalRenderer` gains
`private var mAnimationFrames: Map<Int, Int> = emptyMap()`, `fun setAnimationFrames(...)`, and in
`drawImagePlacements` uses `val frame = RenderFrames.frameFor(placement.imageId, mAnimationFrames, 0)`
then `screen.getImageBitmap(placement.imageId, frame)`.

- [ ] **Step 3: Implement the ticker**

In `TerminalView`:

- `private val mAnimationFrames = HashMap<Int, Int>()`
- `private val mAnimationLoops = HashMap<Int, Int>()`
- `private val mAnimationDue = HashMap<Int, Long>()`
- `private val mAnimationHandler = Handler(Looper.getMainLooper())`
- `private val mAnimationRunnable = Runnable { onAnimationTick() }`

`reconcileAnimations()` reads `emulator.screen.getAnimatedImages()`:

- drop map/loops/due entries for ids no longer returned;
- clamp frames to `frameCount - 1`;
- for running entries without a due time, set
  `due = SystemClock.uptimeMillis() + KittyAnimationClock.start(info).delayMs`;
- schedule the handler at the minimum due time.

`onAnimationTick()`: `now = uptimeMillis`; for each running info whose `due <= now`:
`step = KittyAnimationClock.advance(info, frame, loops)`; store frame/loops; if `step.stop` remove the
due entry; else set `due = now + step.delayMs` and `invalidateAnimatedImage(id)`. Reschedule at the
next due time if any. `invalidateAnimatedImage` maps each placement of that image through
`ImageViewport.destination` for the full visible band and calls
`invalidate(left, top, right, bottom)` clipped to the view; skip empty rects.

Call `reconcileAnimations()` from `onScreenUpdated` (end), `attachSession` (after clearing state),
`onAttachedToWindow`, and `onWindowVisibilityChanged`; remove callbacks in `onDetachedFromWindow`.
Before `mRenderer!!.render` in `onDraw`, call
`mRenderer!!.setAnimationFrames(mAnimationFrames)`.

- [ ] **Step 4: Run tests and compile**

Run: `./gradlew :terminal-view:testDebugUnitTest :app:compileDebugKotlin`

Expected: PASS/SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/RenderFrames.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt \
        terminal-view/src/test/java/com/termux/view/RenderFramesTest.java
git commit -S -m "Added(terminal-view): Play kitty animation frames"
```

---

### Task 4: Device check, docs, gate

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-48)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: animation done; placeholders and under-bg remain)

- [ ] **Step 1: Add D-48** with: 3-frame animation cycles; finite loop stops on the last frame;
      background/resume pauses and continues; two different gaps stay smooth; scroll off-screen and
      back keeps the animation alive.

- [ ] **Step 2: Update §2.6**

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record kitty animation support and its device check"
```
