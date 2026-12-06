# Kitty animation frames — design

**Date:** 2026-12-06
**Phase:** JohNan engine integration, Phase 2b, graphics sub-project 1 of 3
**Depends on:** `docs/specs/2026-12-05-graphics-images-design.md`

## 1. Problem

Static sixel/kitty images render, but the engine also stores animated kitty images
(`TerminalImage.frames`, `rootGapMs`, `loopCount`, `animationState`). The facade and renderer ignore
all of it: only `currentFrameIndex` is drawn and nothing advances it, so animated images appear
frozen on their first frame.

## 2. Goals and non-goals

**Goals**

- Play kitty animations whose engine state is `RUNNING` with more than one frame.
- Honor per-frame gaps, loop policy, protocol stop and image deletion.
- Repaint only the animated placements' viewport rects, never the full view.
- Pause when the terminal is not visible/attached; resume without jumping to frame 0.

**Non-goals**

- Decoding/animating sixel sequences (sixel has no animation).
- Virtual/unicode placeholder drawing and the under-background pass (separate sub-projects).
- Pre-decoding frames ahead of time or background frame decoding.
- Animation controls in the UI (play/pause buttons); protocol state is the source of truth.

## 3. Facade API

```kotlin
data class ImageAnimationInfo(
    val imageId: Int,
    val frameCount: Int,        // total frames incl. root
    val currentFrameIndex: Int,
    val loopCount: Int,         // 0 default, 1 infinite, N>1 => N-1 loops
    val running: Boolean,
    val frameGapsMs: IntArray,  // getFrameGapMs(0..frameCount-1)
)

// TerminalBuffer
// Includes running images and multi-frame images that are stopped, so the view can keep showing
// the last frame; only entries with running == true are scheduled.
fun getAnimatedImages(): List<ImageAnimationInfo>
fun getImageBitmap(imageId: Int, frameIndex: Int): Bitmap?
fun getImageBitmap(imageId: Int): Bitmap? = getImageBitmap(imageId, image.currentFrameIndex)
```

`getImageBitmap(imageId, frameIndex)` validates with the existing `canDecodeImage` and converts
`TerminalImage.getFrameRgbaBytes(frameIndex)` (RGBA → ARGB). PNG fast path applies to frame 0 only;
other frames are raw RGBA.

Cache keys change from `(imageId, version)` to `(imageId, version, frameIndex)`. The existing access-ordered cache grows to 32 entries (64 MB byte budget) so multi-frame images
fit; a new version still drops that image's older entries on insert.

## 4. Animation clock (pure)

New `KittyAnimationClock` object, Android-free:

```kotlin
data class Step(val frameIndex: Int, val delayMs: Long, val stop: Boolean)

fun start(info: ImageAnimationInfo): Step       // current frame, gap clamped to >= 16 ms
fun advance(info: ImageAnimationInfo, frameIndex: Int, loopsCompleted: Int): Step
```

Rules mirror upstream:

- next frame `(frameIndex + 1) % frameCount`;
- a completed loop is counted when the next frame is 0;
- `loopCount > 1` and `loopsCompleted + 1 >= loopCount - 1` → `stop = true`, keep the last frame;
- `loopCount == 1` (infinite) and `loopCount == 0` (default) never stop from loop count;
- delay is `max(16, frameGapsMs[nextFrame])`.

## 5. View ticker

`TerminalView` owns:

- `activeAnimationFrames: MutableMap<Int, Int>` (image id → frame);
- `animationLoops: MutableMap<Int, Int>`;
- a `Handler` tick and a `Runnable` that runs on the main thread.

Flow:

1. `reconcileAnimations()` on `onScreenUpdated`, `attachSession`, and when window visibility
   becomes visible: read `screen.getAnimatedImages()`; drop entries for missing images, clamp
   frames to the new frame count, add newly running images, and start/stop the ticker.
2. Each tick: for every running image, `KittyAnimationClock.advance`; update the frame map; collect
   the image's placements from `screen.getImagePlacements()` and invalidate each visible
   destination rect (`ImageViewport.destination`) individually. Schedule the next tick from the
   smallest delay that is still pending.
3. Stopped animations keep their last frame in the map; deleted images are removed.
4. `onDetachedFromWindow` / non-visible window stop the ticker but keep the frame map; resuming
   reconciles and continues from the shown frames.
5. Renderer: `setAnimationFrames(map)`; `drawImagePlacements` uses
   `animationFrames[imageId] ?: image.currentFrameIndex` and requests that frame's bitmap.

No full `invalidate()`; the clip-based `RenderBand` limits drawing to the invalidated rects.

## 6. Testing

- `KittyAnimationClockTest`: wrap, finite loop stop, infinite loop, stopped state, 16 ms clamp.
- `ImageAnimationInfoTest`: facade exposes frame count/gaps/loop count/running; a static image is
  excluded; frame 0 and frame 1 bitmaps are distinct cache keys (metadata-level, JVM).
- `ImageBitmapCacheTest`: frame entries coexist; a version bump drops older frames; byte budget
  eviction still holds.
- Renderer helper: animation map value wins over `currentFrameIndex`.
- Device `D-48`: 3-frame animation cycles; finite loop stops on the last frame; backgrounding pauses
  and resuming continues; two animations with different gaps stay smooth.

## 7. Risks

- Loop-count off-by-one: pinned by the pure clock tests and the device finite-loop check.
- Ticker wiring is View/Handler code with no Robolectric infrastructure; device-verified.
- Frame cache memory: shared byte budget; a new version evicts old frames.
- Frame decode on the draw thread: accepted for typical kitty frame sizes; pre-decode is a later
  optimization if measured.

## 8. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Animated kitty image plays, loops and stops per protocol; off-screen pauses; no full-screen
  invalidation per frame (code inspection plus device smoothness).
- No change to package identity or `:termux-shared`.
