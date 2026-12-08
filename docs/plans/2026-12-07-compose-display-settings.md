# Compose Display Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Move the terminal background and margin controls into the Compose appearance screen and delete the XML Display screen.

**Architecture:** `AppearanceState` gains a `display` block backed by `AndroidUiPreferences`; `AppearanceScreen` renders Background and Display sections; `AppearanceActivity` owns the image picker and reuses `AppearanceStyling.bumpRevision`. The hub opens `AppearanceActivity` directly.

**Tech Stack:** Kotlin, Compose, Preference keys, Robolectric 4.18.1, JUnit 4.

**Spec:** `docs/specs/2026-12-07-compose-display-settings-design.md`

## Global Constraints

- Never rename or drop these keys: `terminal_background`, `terminal_background_choose_image`,
  `terminal_background_dim`, `terminal_background_blur`, `terminal_background_opacity`,
  `terminal_margin_adjustment`.
- Reuse the existing `termux_terminal_view_terminal_background_*` / `margin_*` strings.
- Keep `:termux-shared`, plugin XMLs and the Settings hub's other entries untouched.
- GPG-signed commits, capitalized Conventional Commit types.

## Review Focus

- A renamed key silently resets existing users' background/margin.
- A failed image copy must keep the previous image and mode.
- Removing only the XML Display screen must not remove plugin-shared strings.
- Mode `image` without a file must not produce a blank terminal background.
- Background changes must trigger the terminal reload, not just persist.

---

### Task 1: Display values in `AppearanceState`

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt`
- Modify: `app/src/main/java/com/termux/app/data/ui/AndroidUiPreferences.kt` (only if an accessor is missing)
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayStateTest.kt`

**Interfaces:**
- Produces `data class DisplaySettings(mode, imagePresent, dim, blur, opacity, marginEnabled)` and in
  `AppearanceState`: `display: DisplaySettings`, `fun updateDisplay(settings)`, plus load on init.

- [x] **Step 1: Write the failing round-trip test**

```kotlin
@Test fun displayValuesRoundTrip() {
    val prefs = AndroidUiPreferences(context)
    prefs.setTerminalBackground("image")
    prefs.setTerminalBackgroundDim(70)
    prefs.setTerminalBackgroundBlur(10)
    prefs.setTerminalBackgroundOpacity(80)
    prefs.setTerminalMarginAdjustment(true)
    val state = AppearanceState(TerminalAppearance.default())
    assertEquals("image", state.display.mode)
    assertEquals(70, state.display.dim)
    assertEquals(10, state.display.blur)
    assertEquals(80, state.display.opacity)
    assertTrue(state.display.marginEnabled)
}
```

Use the real `AndroidUiPreferences` accessors; add the missing ones with the existing key constants.

- [x] **Step 2: Run it and confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceDisplayStateTest"`
Expected: FAIL — `display`/`DisplaySettings` unresolved.

- [x] **Step 3: Implement**

Add the data class and load it in `AppearanceState` init from `AndroidUiPreferences`; `updateDisplay`
writes each value back through the same accessors. Keep the existing appearance fields untouched.

- [x] **Step 4: Run and commit**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceDisplayStateTest"`
Expected: PASS.

```bash
git add app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt \
        app/src/main/java/com/termux/app/data/ui/AndroidUiPreferences.kt \
        app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayStateTest.kt
git commit -S -m "Added(app): Load display settings into the appearance state"
```

---

### Task 2: Background and Display sections

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayScreenTest.kt`

**Interfaces:**
- `AppearanceScreen` gains `onPickBackgroundImage`, `onRemoveBackgroundImage`,
  `onDisplayChanged: (DisplaySettings) -> Unit`.
- `AppearanceActivity` registers `OpenDocument` (`image/*`) and copies to
  `files/backgrounds/terminal_background.jpg`, then calls the state update and
  `AppearanceStyling.bumpRevision(this)`.

- [x] **Step 1: Failing screen test**

Robolectric: with `mode = solid`, the choose/remove controls are absent; with `image` they are
present; slider ranges are 0–90 (dim), 0–25 (blur), 10–100 (opacity); the margin switch reflects the
state. Assert via test tags/content descriptions.

- [x] **Step 2: Run and confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceDisplayScreenTest"`
Expected: FAIL — controls missing.

- [x] **Step 3: Implement the sections**

Add a Background section (mode selector, choose/remove image, three sliders) and a Display section
(margin switch) after Style. Mode `image` without a file falls back to `solid` in the UI and shows
the existing summary. Every change calls `onDisplayChanged`, which writes through `updateDisplay`
and bumps the styling revision.

- [x] **Step 4: Implement the picker**

Move the fragment's copy logic into `AppearanceActivity`: open the document, copy to
`TerminalConstants.TERMUX_HOME_DIR/terminal_background.jpg`, and on success set mode `image`, update
the state and bump the revision. On failure keep the old image and show the existing toast string;
removing deletes the file and clears the mode to `solid`.

- [x] **Step 5: Run and commit**

Run: `./gradlew :app:testDebugUnitTest :app:compileDebugKotlin`
Expected: PASS.

```bash
git add app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt \
        app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt \
        app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayScreenTest.kt
git commit -S -m "Added(app): Render background and margin settings in Compose"
```

---

### Task 3: Retire the XML Display screen

**Files:**
- Delete: `app/src/main/java/com/termux/app/fragments/settings/termux/DisplayPreferencesFragment.kt`
- Delete: `app/src/main/res/xml/termux_display_preferences.xml`
- Modify: `app/src/main/res/xml/termux_preferences.xml` (hub Display entry → intent to
  `AppearanceActivity`)
- Modify: `app/src/main/java/com/termux/app/fragments/settings/termux/TermuxPreferencesFragment.kt`
  (or the class that binds the hub entry)
- Modify: `app/src/test/java/com/termux/app/settings/SettingsPreferencesXmlTest.kt`
- Modify: `docs/ledger/manual-checks.md` (D-52), `docs/ledger/outstanding-work.md` (§3.2)

- [x] **Step 1: Update tests first**

Remove the Display XML assertions and add: the hub Display entry targets `AppearanceActivity`; the
exactly-once key audit still contains the six display keys once (now owned by the Compose path);
plugin XMLs still reference the shared strings.

- [x] **Step 2: Run and confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.settings.SettingsPreferencesXmlTest"`
Expected: FAIL until the hub is rewired.

- [x] **Step 3: Rewire and delete**

Point the hub entry at `AppearanceActivity`, delete the fragment and XML file, and remove dead
references in `TermuxPreferencesFragment`. Do not delete any string resource.

- [x] **Step 4: Add D-52 and update the ledger**

Record: change mode, pick/remove image, adjust dim/blur/opacity, toggle margin, return to the
terminal; the shell updates and values survive a restart; a failed pick keeps the old background.

- [x] **Step 5: Gate and commit**

Run: `./gradlew test lint assembleDebug`
Expected: BUILD SUCCESSFUL.

```bash
git add -A app/src/main/java/com/termux/app/fragments/settings app/src/main/res/xml \
        app/src/test/java/com/termux/app/settings docs/ledger
git commit -S -m "Changed(app): Move display settings ownership to Compose"
```
