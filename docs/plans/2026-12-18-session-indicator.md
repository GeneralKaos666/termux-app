# Session Indicator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Termux's fixed session-change Android toast with a configurable Compose indicator covering triggers, template content, position, look, and preview, edited from Appearance → Indicator.

**Architecture:** Pure `domain/customization/indicator` models own settings, sanitization, template rendering, and placement math. `AndroidCustomizationStore`/`CustomizationRepository` persist indicator JSON in the existing app-private appearance preferences. The activity emits event payloads through `SessionIndicatorState` to a Compose overlay hosted by the terminal shell; the Appearance tab stages edits through the existing `AppearanceState` Apply/Discard flow.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Robolectric Compose tests, org.json, Gradle Android `:app` module.

**Spec:** `docs/specs/2026-12-18-session-indicator-design.md`

## Global Constraints

- Work only in `:app`; do not change `:terminal-emulator`, `:terminal-view`, `:termux-shared`, package identity, or companion-app behavior.
- 4-space Kotlin indent, LF, final newline. Domain package must have no Android/AndroidX imports (`LayeringTest`).
- Commit messages use the repository's capitalized Conventional Commit types (`Added`, `Changed`, `Fixed`); every commit is GPG-signed with `git commit -S` and verified.
- Respect `disable-terminal-session-change-toast=true` in `~/.termux/termux.properties` as the legacy master off switch.
- Keep unrelated system toasts (terminal reset, errors) as Android `Toast`.
- All persisted values clamp to the ranges in the spec; malformed stored JSON falls back to `IndicatorSettings()`.
- Defaults: enabled, template `"[{index}] {name}"`, anchor `TOP_CENTER`, offsets `0`, max width `90%`, text `14 sp`, padding `16/8 dp`, opacity `100%`, corner radius `24 dp`, border `0 dp`, shadow on, duration `2000 ms`, animate on, icon/glyph/multiline on; triggers `switch`, `exited`, `titleChanged` on, `created`, `closed`, `bell` off.

## Review Focus

- Removed/empty tokens (`{name}`, `{title}`, `{cwd}` null/blank) with surrounding spaces, and unknown tokens such as `{bogus}`: spacing must collapse, unknown token stays literal, no crash.
- `multiline = false` plus 300-char/multi-line templates: output must be one line where required and clamped to 4 lines / 256 chars.
- Every anchor with offsets beyond the screen edge (especially bottom/end anchors and negative offsets): card must stay inside safe insets.
- `disable-terminal-session-change-toast=true`: no overlay appears even when UI triggers are enabled, and Appearance → Indicator shows the disabled notice.
- Explicit close of a running background session: only `CLOSED` fires, the later `EXITED` is suppressed; overlay over the terminal must not consume touches.

---

### Task 1: Indicator settings domain model and trigger gate

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/indicator/IndicatorSettings.kt`
- Modify: `app/src/main/java/com/termux/app/domain/customization/CustomizationModel.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/indicator/IndicatorSettingsTest.kt`
- Modify: `app/src/test/java/com/termux/app/domain/customization/CustomizationModelTest.kt`

**Interfaces:**
- Consumes: none.
- Produces:
```kotlin
package com.termux.app.domain.customization.indicator

enum class IndicatorAnchor { TOP_START, TOP_CENTER, TOP_END, CENTER_START, CENTER, CENTER_END, BOTTOM_START, BOTTOM_CENTER, BOTTOM_END }
enum class IndicatorEvent { SWITCH, CREATED, CLOSED, EXITED, TITLE_CHANGED, BELL }
data class IndicatorTriggers(val switch: Boolean = true, val created: Boolean = false, val closed: Boolean = false, val exited: Boolean = true, val titleChanged: Boolean = true, val bell: Boolean = false)
data class IndicatorSettings(/* exact properties from spec section Domain model, exact defaults */)
data class IndicatorPayload(val index: Int, val id: Int, val count: Int, val name: String?, val title: String?, val cwd: String?, val event: IndicatorEvent, val timestampMs: Long)
object IndicatorLimits {
    const val MAX_TEMPLATE_LENGTH = 256
    const val MIN_OFFSET_DP = -64; const val MAX_OFFSET_DP = 64
    const val MIN_MAX_WIDTH_PERCENT = 50; const val MAX_MAX_WIDTH_PERCENT = 100
    const val MIN_TEXT_SIZE_SP = 11; const val MAX_TEXT_SIZE_SP = 24
    const val MIN_PADDING_DP = 4; const val MAX_PADDING_DP = 32
    const val MIN_OPACITY_PERCENT = 20; const val MAX_OPACITY_PERCENT = 100
    const val MIN_CORNER_RADIUS_DP = 0; const val MAX_CORNER_RADIUS_DP = 32
    const val MIN_BORDER_WIDTH_DP = 0; const val MAX_BORDER_WIDTH_DP = 4
    const val MIN_DURATION_MS = 500; const val MAX_DURATION_MS = 8000
    const val OUTPUT_MAX_LINES = 4; const val OUTPUT_MAX_CHARS = 256
    const val RESTING_INSET_DP = 12
}
fun IndicatorTriggers.allows(event: IndicatorEvent): Boolean
fun IndicatorSettings.sanitized(): IndicatorSettings
fun shouldShowIndicator(event: IndicatorEvent, settings: IndicatorSettings, legacyDisabled: Boolean): Boolean
```
- Modify `AppCustomization` to add `val indicator: IndicatorSettings = IndicatorSettings()` and include `indicator = indicator.sanitized()` in `AppCustomization.sanitized()`.

- [ ] **Step 1: Write failing tests.** In `IndicatorSettingsTest.kt` add tests named:
  `defaults match the approved model`, `sanitized clamps every numeric range and template length`, `sanitized forces custom colors opaque while keeping null theme colors`, `allows maps each event trigger flag`, `shouldShowIndicator requires enabled event trigger and no legacy master off`. Assert exact default values from Global Constraints; clamp e.g. `offsetXdp = 999` -> 64, `durationMs = 1` -> 500, `template = "x".repeat(300)` -> length 256, color `0x00112233` -> `0xFF112233`, null stays null. In `CustomizationModelTest` assert `AppCustomization().sanitized().indicator == IndicatorSettings()`.
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.indicator.IndicatorSettingsTest" --tests "com.termux.app.domain.customization.CustomizationModelTest"`
  Expected: compilation failure for missing `IndicatorSettings`.
- [ ] **Step 3: Implement the model, limits, `allows`, `sanitized`, and `shouldShowIndicator`.** `shouldShowIndicator` returns `!legacyDisabled && settings.enabled && settings.triggers.allows(event)`.
- [ ] **Step 4: Run the focused tests to verify PASS.**
- [ ] **Step 5: Commit.** `git add` the four files and `git commit -S -m "Added(indicator): Add indicator settings model"`; verify `git verify-commit HEAD`.

---

### Task 2: Template rendering and placement geometry

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/indicator/IndicatorTemplate.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/indicator/IndicatorGeometry.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/indicator/IndicatorTemplateTest.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/indicator/IndicatorGeometryTest.kt`

**Interfaces:**
- Consumes: `IndicatorPayload`, `IndicatorAnchor`, `IndicatorLimits`.
- Produces:
```kotlin
fun indicatorTimeLabel(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String
fun renderIndicatorTemplate(
    template: String,
    payload: IndicatorPayload,
    eventLabel: String,
    multiline: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
): String
data class IndicatorPlacement(val leftPx: Int, val topPx: Int)
fun placeIndicator(
    containerWidthPx: Int,
    containerHeightPx: Int,
    indicatorWidthPx: Int,
    indicatorHeightPx: Int,
    safeLeftPx: Int,
    safeTopPx: Int,
    safeRightInsetPx: Int,
    safeBottomInsetPx: Int,
    anchor: IndicatorAnchor,
    offsetXDp: Int,
    offsetYDp: Int,
    density: Float,
): IndicatorPlacement
```

- [ ] **Step 1: Write failing tests.**
  `IndicatorTemplateTest.kt`:
  - `all tokens render`: timestamp `0L`, `ZoneOffset.UTC`, payload index 1 id 7 name "shell" title "title" cwd "/home" count 3 event SWITCH; template `"[{index}] {id} {name} {title} {cwd} {count} {event} {time}"` -> `"[1] 7 shell title /home 3 switch 00:00"`.
  - `empty tokens collapse spacing and unknown tokens stay literal`: name null, title "shell", template `"[{index}] {name} {title} {bogus}"` -> `"[1] shell {bogus}"`.
  - `multiline false joins lines and drops blank lines`: template `"[{index}]\n\n  {name}  "` with multiline false -> `"[1] shell"`.
  - `output clamps to four lines and 256 characters`: oversized template -> `output.length <= 256` (and equals 256 for the oversized input) and `output.lines().size <= 4`.
  - `multiline true preserves one newline between content lines`: template `"[{index}]\n{name}"` -> `"[1]\nshell"`.
  `IndicatorGeometryTest.kt`:
  - `top center uses resting inset and signed offsets`: container 1000x2000, card 200x100, safe top 50, density 2f, offset 10dp/5dp, TOP_CENTER -> left 420, top 84.
  - `bottom end anchors to safe bottom right`: BOTTOM_END, no insets/offsets, density 2f -> left 776, top 1876.
  - `offsets clamp inside safe bounds`: TOP_START with offset -100dp and safe left 20 -> left 20; BOTTOM_END with offset +100dp -> stays inside right/bottom safe bounds.
  - `center anchor centers without resting inset`: CENTER, density 1f -> left 400, top 950.
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.indicator.IndicatorTemplateTest" --tests "com.termux.app.domain.customization.indicator.IndicatorGeometryTest"`
- [ ] **Step 3: Implement renderer and geometry.** Replace `\r\n`/`\r`/`\n` with spaces when `multiline=false`; trim line ends, collapse repeated spaces/tabs after token replacement, drop blank lines, join lines with `\n` or single space, truncate to 4 lines then 256 chars. Geometry computes each axis independently from the safe rectangle (`safeStart = inset`, `safeEnd = containerSize - farInset`): base for START/TOP = `safeStart + restingInsetPx`, CENTER = `safeStart + (safeSize - size) / 2` (no resting inset), END/BOTTOM = `safeEnd - size - restingInsetPx`; then add `offset * density`, then clamp to `[safeStart, max(safeStart, safeEnd - size)]`.
- [ ] **Step 4: Run focused tests to verify PASS.**
- [ ] **Step 5: Commit.** `git commit -S -m "Added(indicator): Add indicator template and placement math"`; verify signature.

---

### Task 3: Persistence and repository

**Files:**
- Create: `app/src/main/java/com/termux/app/data/customization/IndicatorCodec.kt`
- Modify: `app/src/main/java/com/termux/app/data/customization/AndroidCustomizationStore.kt`
- Modify: `app/src/main/java/com/termux/app/data/customization/CustomizationRepository.kt`
- Modify test fakes implementing `CustomizationStore`: `app/src/test/java/com/termux/app/data/customization/CustomizationRepositoryTest.kt`, `app/src/test/java/com/termux/app/api/file/FileReceiverThemeTest.kt`, `app/src/test/java/com/termux/app/ui/theme/ShellDialogThemingTest.kt`, `app/src/test/java/com/termux/app/ui/theme/TermuxShellThemeTest.kt`, `app/src/test/java/com/termux/app/ui/theme/TermuxThemeBridgeTest.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/IndicatorCodecTest.kt`
- Modify: `app/src/test/java/com/termux/app/data/customization/AndroidCustomizationStoreTest.kt`
- Modify: `app/src/test/java/com/termux/app/data/customization/CustomizationRepositoryTest.kt`

**Interfaces:**
- Consumes: `IndicatorSettings`, `IndicatorTriggers`, enums from Task 1.
- Produces:
```kotlin
interface CustomizationStore {
    fun load(defaultMode: AppearanceMode): AppCustomization
    fun saveChrome(settings: ChromeThemeSettings)
    fun saveLayout(settings: LayoutSettings)
    fun saveIndicator(settings: IndicatorSettings)
}
object IndicatorCodec {
    fun encode(settings: IndicatorSettings): String
    fun decode(json: String?): IndicatorSettings
}
class CustomizationRepository {
    fun updateIndicator(settings: IndicatorSettings)
}
```
`AppearanceMode` import remains; `AppCustomization` gets `indicator` from `load`.

- [ ] **Step 1: Write failing tests.**
  - `IndicatorCodecTest`: `missing or malformed json falls back to defaults` (`decode(null)`, `decode("not-json")`, `decode("{}")` all equal `IndicatorSettings()`); `encode and decode roundtrip every field` with custom background/text/border colors, triggers, anchor, offsets, template; `decode clamps invalid ranges and forces opaque colors` (JSON `{"opacity_percent":999,"duration_ms":1,"background_argb":255,"anchor":"nope"}` -> opacity 100, duration 500, background `0xFF0000FF`, anchor `TOP_CENTER`).
  - `AndroidCustomizationStoreTest`: `indicator settings roundtrip and absent key defaults` (save custom settings, `load` returns it; clear prefs -> defaults); `corrupt indicator preference uses defaults` (write key `"indicator"` = `"{bad"` -> defaults).
  - `CustomizationRepositoryTest`: `update indicator sanitizes before persisting` (`durationMs = 99999` -> emitted and saved duration 8000).
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.IndicatorCodecTest" --tests "com.termux.app.data.customization.AndroidCustomizationStoreTest" --tests "com.termux.app.data.customization.CustomizationRepositoryTest"`
- [ ] **Step 3: Implement codec/store/repository.** `KEY_INDICATOR = "indicator"` in `AppearancePreferenceKeys.PREFERENCES_FILE`; `IndicatorCodec` uses snake_case JSON keys (`enabled`, `template`, `triggers` object, `anchor`, `offset_x_dp`, etc.), calls `sanitized()` on encode and decode. `CustomizationRepository.updateIndicator` writes sanitized value first, then `_state.update { it.copy(indicator = sanitized) }`. Add `override fun saveIndicator` to all fake stores.
- [ ] **Step 4: Run all affected tests to verify PASS.**
- [ ] **Step 5: Commit.** `git commit -S -m "Added(indicator): Persist session indicator settings"`; verify signature.

---

### Task 4: Indicator state, card renderer, overlay, and event labels

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/indicator/SessionIndicatorState.kt`
- Create: `app/src/main/java/com/termux/app/ui/indicator/IndicatorColors.kt`
- Create: `app/src/main/java/com/termux/app/ui/indicator/SessionIndicatorCard.kt`
- Create: `app/src/main/java/com/termux/app/ui/indicator/SessionIndicatorOverlay.kt`
- Modify: `app/src/main/res/values/strings.xml` (event labels: `indicator_event_switch`, `indicator_event_created`, `indicator_event_closed`, `indicator_event_exited`, `indicator_event_title_changed`, `indicator_event_bell`).
- Test: `app/src/test/java/com/termux/app/ui/indicator/SessionIndicatorStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/indicator/IndicatorColorsTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/indicator/SessionIndicatorOverlayTest.kt`

**Interfaces:**
- Consumes: `IndicatorSettings`, `IndicatorPayload`, `IndicatorEvent`, `renderIndicatorTemplate`, `placeIndicator`.
- Produces:
```kotlin
class SessionIndicatorState {
    var payload: IndicatorPayload? by mutableStateOf(null); private set
    var sequence by mutableIntStateOf(0); private set
    fun show(payload: IndicatorPayload)
    fun clear()
}
data class IndicatorResolvedColors(val background: Color, val text: Color, val border: Color?)
fun resolveIndicatorColors(settings: IndicatorSettings, themeSurface: Color, themeOnSurface: Color): IndicatorResolvedColors
@Composable internal fun SessionIndicatorCard(payload: IndicatorPayload, settings: IndicatorSettings, modifier: Modifier = Modifier)
@Composable internal fun SessionIndicatorOverlay(
    state: SessionIndicatorState,
    modifier: Modifier = Modifier,
    settings: IndicatorSettings = LocalAppCustomization.current.indicator,
    animationsEnabled: Boolean = LocalShellAnimationsEnabled.current,
    suppressed: () -> Boolean = { false },
    autoDismiss: Boolean = true,
)
object SessionIndicatorTags { const val ROOT = "session_indicator_overlay"; const val CARD = "session_indicator_card"; const val ICON = "session_indicator_icon"; const val EVENT_GLYPH = "session_indicator_event_glyph" }
```
- [ ] **Step 1: Write failing tests.**
  - `SessionIndicatorStateTest`: `show replaces payload and bumps sequence` (show A -> seq 1, show B -> seq 2 + payload B); `clear removes payload without resetting sequence`.
  - `IndicatorColorsTest`: `theme colors follow surface and on surface with full text alpha`; `custom colors override theme and opacity applies only to fill and border` (e.g. opacity 50 -> background alpha 0.5, border alpha 0.5, text alpha 1.0); `null border stays null`.
  - `SessionIndicatorOverlayTest` using `TermuxShellTheme` and a `320x240dp` root:
    `hidden without payload`, `disabled settings hide the overlay`, `renders template text and optional icon and event glyph` (toggle `showIcon=false` -> `ICON` absent; `showEventGlyph=false` -> `EVENT_GLYPH` absent), `anchor changes card bounds relative to root` (TOP_END card right near root right; BOTTOM_START near root bottom/left), `offsets move the card and clamp inside root`, `auto dismiss hides after duration` (with `animationsEnabled=false`, `compose.mainClock.advanceTimeBy(duration + 100)` -> CARD absent), `new event restarts the dismiss timer`, `autoDismiss false keeps card visible` (preview mode), `overlay does not consume clicks on underlying content` (root Box with fill-size clickable Box tagged `under`, overlay above; `performTouchInput { click(center) }` on `under` increments count).
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.indicator.*"`
- [ ] **Step 3: Implement state, colors, card, overlay.** Card uses `MaterialTheme.colorScheme.surfaceContainerHigh/onSurface` fallback, `RoundedCornerShape`, optional border/shadow, padding, `sp` text size, `FontFamily.Monospace`, event glyph mapping from existing bundled icons (bell/close/add/swap/edit fallback terminal), `liveRegion = LiveRegionMode.Polite` semantics, no pointer input. Overlay caps card width at `settings.maxWidthPercent` of the safe width (plus `widthIn`), uses `BoxWithConstraints`/`Layout`, `placeIndicator` with density and safe insets, enter/exit animation only when `animationsEnabled && settings.animate`, `LaunchedEffect(state.sequence)` visibility + delay, and clears local visibility after delay without clearing payload state. Event label lookup maps `IndicatorEvent` to the six string resources.
- [ ] **Step 4: Run focused tests to verify PASS.**
- [ ] **Step 5: Commit.** `git commit -S -m "Added(indicator): Add session indicator overlay"`; verify signature.

---

### Task 5: Wire events and overlay into the shell

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/indicator/SessionIndicatorRules.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/indicator/SessionIndicatorRulesTest.kt`

**Interfaces:**
- Consumes: `SessionIndicatorState`, `SessionIndicatorOverlay`, `shouldShowIndicator`, `IndicatorPayload`, `IndicatorEvent`.
- Produces:
```kotlin
object SessionIndicatorRules {
    fun shouldEmitCreated(hadSessionsBefore: Boolean): Boolean = hadSessionsBefore
    fun shouldEmitExited(isCurrent: Boolean, explicitlyClosed: Boolean): Boolean = !isCurrent && !explicitlyClosed
}
fun installTerminalShellHost(/* existing params */, indicatorState: SessionIndicatorState, /* remaining params */)
```
`TermuxActivity` gains:
```kotlin
fun showSessionIndicator(event: IndicatorEvent, session: TerminalSession?)
```
and field `private var mSessionIndicatorState: SessionIndicatorState? = null`; `TerminalShellHost` param `indicatorState: SessionIndicatorState`.

- [ ] **Step 1: Write failing tests.** `SessionIndicatorRulesTest`: `initial session does not emit created`, `later session emits created`, `current session finish does not emit exited`, `background natural exit emits exited`, `explicit close suppresses exited`.
- [ ] **Step 2: Run test to verify it fails.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.indicator.SessionIndicatorRulesTest"`
- [ ] **Step 3: Implement wiring.**
  - `TermuxActivity`: store created `FirstRunState` in `mFirstRunState`; create `SessionIndicatorState` in `setTermuxTerminalViewAndClients`; pass to `installTerminalShellHost`. `showSessionIndicator`: return if session null, `!isVisible()`, `mShellChromeState?.splashVisible == true`, or `mFirstRunState?.visible == true`; read `indicator` from `(application as TermuxApplication).customizationRepository.state.value`; check `shouldShowIndicator(event, settings, getProperties().areTerminalSessionChangeToastsDisabled())`; get service, session index (`< 0` return), count; guard `runCatching { session.cwd }.getOrNull()`; post payload with `index = index + 1`, `id = mSessionIds.idFor(session)`, `name = session.mSessionName`, `title = session.title`, `timestampMs = System.currentTimeMillis()`.
  - `TerminalShellHost`/`installTerminalShellHost`: add `indicatorState`; inside `ShellBackground` content after `ShellOverlays` add `SessionIndicatorOverlay(state = indicatorState, suppressed = { firstRunOverlayVisible() || shellChromeState.splashVisible }, modifier = Modifier.matchParentSize())` (read `firstRunOverlayVisible()` inside the overlay's composition, not in `TerminalShellHost`'s own scope, so session list changes do not recompose the terminal).
  - `TermuxActivity.showBellFlash()`: keep flash/snackbar and add `showSessionIndicator(IndicatorEvent.BELL, getCurrentSession())`.
  - `TermuxTerminalSessionActivityClient`:
    - `notifyOfSessionChange()`: replace toast gate/call with `mActivity.showSessionIndicator(IndicatorEvent.SWITCH, mActivity.getCurrentSession())`.
    - `onTitleChanged`: non-current session -> `mActivity.showSessionIndicator(IndicatorEvent.TITLE_CHANGED, updatedSession)` replacing toast.
    - `onSessionFinished`: capture `val explicitlyClosed = mSessionHandlesToRemoveOnExit.contains(finishedSession.mHandle)` before the branch that removes it; when `index >= 0 && SessionIndicatorRules.shouldEmitExited(finishedSession === mActivity.getCurrentSession(), explicitlyClosed)` -> `showSessionIndicator(IndicatorEvent.EXITED, finishedSession)` replacing toast.
    - `closeSession(session)`: emit `mActivity.showSessionIndicator(IndicatorEvent.CLOSED, session)` once at start.
    - `addNewSession`: capture `val hadSessions = service.getTermuxSessionsSize() > 0` before creating; after `setCurrentSession(newTerminalSession)`, if `SessionIndicatorRules.shouldEmitCreated(hadSessions)` -> `showSessionIndicator(IndicatorEvent.CREATED, newTerminalSession)`.
  - Keep generic `showToast`, `toToastTitle`, and all unrelated toasts unchanged.
- [ ] **Step 4: Run focused test plus compile/tests.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.indicator.SessionIndicatorRulesTest" --tests "com.termux.app.ui.indicator.*"`
- [ ] **Step 5: Commit.** `git commit -S -m "Changed(session): Route session events to indicator overlay"`; verify signature.

---

### Task 6: Appearance staging and commit plumbing

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt` (`AppearanceController` args)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceCommitter.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceCommitterTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceControllerTest.kt`

**Interfaces:**
- Consumes: `IndicatorSettings`, `IndicatorSettings.sanitized()`, `CustomizationRepository.updateIndicator`.
- Produces:
```kotlin
data class AppearanceSnapshot(
    /* existing fields */,
    val showExtraKeysHandle: Boolean = true,
    val indicator: IndicatorSettings = IndicatorSettings(),
)
class AppearanceController(
    /* existing params */,
    initialShowExtraKeysHandle: Boolean = true,
    initialIndicator: IndicatorSettings = IndicatorSettings(),
    val legacyIndicatorMasterOff: Boolean = false,
)
class AppearanceState {
    var indicator: IndicatorSettings by mutableStateOf(initial.indicator)
    fun resetIndicator()
}
interface AppearanceCustomizationWriter {
    fun writeIndicator(settings: IndicatorSettings)
}
```

- [ ] **Step 1: Write failing tests.**
  - `AppearanceStateTest`: `editing indicator marks dirty and discard restores applied`; `resetLayout does not change indicator`; `resetIndicator resets only indicator`; `publishApplied copies indicator only when keepDraft is false`.
  - `AppearanceCommitterTest`: update `FakeWriter` with `writeIndicator`; `commit writes sanitized indicator and returns sanitized snapshot` (input `durationMs = 99999` -> writer sees 8000, returned snapshot indicator duration 8000); existing failure test still returns null on writer failure.
  - `AppearanceControllerTest`: `initial indicator and legacy master flag are exposed` (controller with custom indicator and `legacyIndicatorMasterOff = true`).
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceStateTest" --tests "com.termux.app.ui.appearance.AppearanceCommitterTest" --tests "com.termux.app.ui.appearance.AppearanceControllerTest"`
- [ ] **Step 3: Implement staging/write plumbing.**
  - Add indicator field to `AppearanceSnapshot`, `AppearanceState` (dirty, snapshot, discard, publishApplied, resetIndicator).
  - `AppearanceCommitter.commit`: `val indicator = request.snapshot.indicator.sanitized()`; call `writer.writeIndicator(indicator)`; return snapshot with `indicator = indicator`.
  - `AppearanceActivity`: writer override calls `repository.updateIndicator(settings)`; read `initialIndicator = repository.state.value.indicator`; compute `legacyIndicatorMasterOff` from `TermuxAppSharedProperties.getProperties().areTerminalSessionChangeToastsDisabled()` guarded with `runCatching`; pass both to `AppearanceController`.
- [ ] **Step 4: Run focused tests to verify PASS.**
- [ ] **Step 5: Commit.** `git commit -S -m "Changed(appearance): Stage indicator settings in Appearance"`; verify signature.

---

### Task 7: Indicator settings tab and settings navigation

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/appearance/IndicatorTab.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/IndicatorTabTest.kt`
- Modify: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`
- Modify: `app/src/test/java/com/termux/app/ui/appearance/AppearanceActivityTest.kt`
- Modify: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt`

**Interfaces:**
- Consumes: `IndicatorSettings`, `SessionIndicatorOverlay`/`SessionIndicatorState`, `SessionIndicatorCard`, `ColorPickerDialog`, existing Appearance helpers `LabeledSlider`, `ChoiceChip`, `AppearanceResetButton`, `AppearanceConfirmDialog`.
- Produces:
```kotlin
enum class AppearanceTab { TERMINAL, INTERFACE, LAYOUT, INDICATOR, BAR_KEYS }
object IndicatorTags {
    const val PREVIEW = "indicator_preview"
    const val SHOW = "indicator_show"
    const val LEGACY_OFF = "indicator_legacy_off"
    const val TEMPLATE = "indicator_template"
    const val TOKEN_PREFIX = "indicator_token_"
    const val TRIGGER_PREFIX = "indicator_trigger_"
    const val ANCHOR_PREFIX = "indicator_anchor_"
    const val OFFSET_X = "indicator_offset_x"
    const val OFFSET_Y = "indicator_offset_y"
    const val MAX_WIDTH = "indicator_max_width"
    const val TEXT_SIZE = "indicator_text_size"
    const val PADDING_H = "indicator_padding_h"
    const val PADDING_V = "indicator_padding_v"
    const val OPACITY = "indicator_opacity"
    const val CORNER_RADIUS = "indicator_corner_radius"
    const val BORDER_WIDTH = "indicator_border_width"
    const val DURATION = "indicator_duration"
    const val BACKGROUND_FOLLOW = "indicator_background_follow"
    const val BACKGROUND_CUSTOM = "indicator_background_custom"
    const val TEXT_FOLLOW = "indicator_text_follow"
    const val TEXT_CUSTOM = "indicator_text_custom"
    const val BORDER_COLOR = "indicator_border_color"
    const val SHADOW = "indicator_shadow"
    const val ANIMATE = "indicator_animate"
    const val RESET = "indicator_reset"
}
@Composable internal fun IndicatorTab(
    settings: IndicatorSettings,
    onChange: (IndicatorSettings) -> Unit,
    legacyMasterOff: Boolean = false,
    modifier: Modifier = Modifier,
)
```
`appearanceTabFor("leaf.appearance.indicator") == AppearanceTab.INDICATOR`; `LeafSettings` adds `leaf.appearance.indicator` targeting `AppearanceActivity`.

- [ ] **Step 1: Write failing tests.**
  - `IndicatorTabTest`: `preview renders staged template` (settings template `"[{index}]"` -> preview shows `[1]`, update settings template -> shows new text); `token chip appends token to template` (initial `"[{index}] "`, click `indicator_token_cwd` -> template `"[{index}] {cwd}"`); `trigger toggles update settings` (click `indicator_trigger_bell` -> bell true); `legacy master off shows notice and disables controls` (`legacyMasterOff=true` -> `indicator_legacy_off` displayed, `indicator_show` not enabled); `anchor picker selects bottom end`; `reset asks confirmation and restores defaults` (confirm dialog -> `IndicatorSettings()`); `custom background picker confirms custom color` (click background custom, confirm dialog -> `backgroundArgb != null`).
  - `AppearanceHubTest`: `indicator tab appears after layout and stages edits` (tab text "Indicator" exists; click it; changing show switch enables Apply; switching tabs preserves staged template).
  - `AppearanceActivityTest`: `deep link extra opens indicator tab` with `EXTRA_INITIAL_TAB = AppearanceTab.INDICATOR.name` -> `parsedInitialTab == AppearanceTab.INDICATOR`.
  - `LeafSettingsTest`: `indicator leaf entry targets Appearance` key `leaf.appearance.indicator` target `Activity(AppearanceActivity::class.java)`.
  - `SettingsActivityTargetsTest`: `indicator leaf key routes to indicator tab` and intent extra equals `AppearanceTab.INDICATOR.name`.
- [ ] **Step 2: Run tests to verify they fail.**
  Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.IndicatorTabTest" --tests "com.termux.app.ui.appearance.AppearanceHubTest" --tests "com.termux.app.ui.appearance.AppearanceActivityTest" --tests "com.termux.app.settings.LeafSettingsTest" --tests "com.termux.app.activities.SettingsActivityTargetsTest"`
- [ ] **Step 3: Implement strings, `IndicatorTab`, tab route, and search entry.**
  - Strings: add `appearance_tab_indicator` ("Indicator"), section headings, all control labels, token labels, 9 anchor labels, reset title/message, legacy notice; reuse `appearance_action_cancel`, `appearance_action_confirm`, `appearance_reset_confirm`, `appearance_unit_dp`.
  - `IndicatorTab`: preview `Box` height 160dp with black/shell background and `SessionIndicatorOverlay` seeded with sample payload (`index=1,id=1,count=2,name="shell",title="~/project",cwd="/data/data/com.termux/files/home",event=SWITCH`) using `autoDismiss = false`; sections and controls exactly as spec (including border color color-row, shadow switch, animate switch, and duration/max-width/offset sliders); anchor picker uses 3×3 grid with `IndicatorAnchor` entries and accessible labels; offsets use `LabeledSlider` range `-64..64`; all controls call `onChange(settings.copy(...))`; when `legacyMasterOff`, show notice and pass `enabled=false` to controls; reset confirmation uses `AppearanceConfirmDialog` and calls `onChange(IndicatorSettings())`.
  - `AppearanceScreen`: add `INDICATOR` enum after `LAYOUT`; add label and `when` branch rendering `IndicatorTab(settings = state.indicator, onChange = { state.indicator = it }, legacyMasterOff = controller.legacyIndicatorMasterOff)` inside `AppearanceScrollableTab`.
  - `LeafSettings`/`SettingsActivity`: add leaf entry and `key == "leaf.appearance.indicator" -> AppearanceTab.INDICATOR`.
- [ ] **Step 4: Run focused tests to verify PASS.**
- [ ] **Step 5: Commit.** `git commit -S -m "Added(appearance): Add indicator settings tab"`; verify signature.

---

### Task 8: Ledger updates and full verification

**Files:**
- Modify: `docs/ledger/outstanding-work.md`
- Modify: `docs/ledger/manual-checks.md`

**Interfaces:**
- Consumes: completed feature + spec/plan paths.
- Produces: manual-check rows for indicator; outstanding-work entry marked `[check]` (not done until device checks pass).

- [ ] **Step 1: Update `docs/ledger/manual-checks.md`.** Add a session-indicator section/rows: all 9 anchors with status/nav insets; offsets/clamping; follow-theme vs custom colors, opacity, border, shadow, font scale; each trigger toggle; no overlap with bars/snackbars/dialogs/splash; touch pass-through to terminal; rotation drops in-flight card; reduced motion; TalkBack polite announcement. Include `disable-terminal-session-change-toast=true` suppresses overlay.
- [ ] **Step 2: Update `docs/ledger/outstanding-work.md`.** Add one entry under the sessions/shell area referencing `docs/specs/2026-12-18-session-indicator-design.md` and this plan as `[check]` with those manual checks outstanding; do not mark complete.
- [ ] **Step 3: Run full gates.**
  Run: `./gradlew test`
  Expected: PASS. Run: `./gradlew :app:lintDebug`
  Expected: PASS. If a failure is unrelated to this feature, record it; otherwise fix before committing.
- [ ] **Step 4: Commit.** `git add docs/ledger/outstanding-work.md docs/ledger/manual-checks.md` and `git commit -S -m "Changed(indicator): Record indicator manual checks"`; verify signature.

---

## Self-review notes

- Spec coverage: all model fields, template tokens/extras, triggers, geometry, colors/opacity, motion, staging/Apply/Discard, search, compatibility, and manual checks map to Tasks 1–8.
- `IndicatorSettings` is the only settings type crossing all layers; names match across `AppCustomization.indicator`, `CustomizationRepository.updateIndicator`, `AppearanceSnapshot.indicator`, `IndicatorTab`, and `SessionIndicatorOverlay`.
- Tests pin each Review Focus input in its owning task: empty/unknown tokens and clamping (Task 2), geometry clamping (Task 2/4), legacy master off (Task 1/7), explicit-close suppression and touch pass-through (Task 5/4).
