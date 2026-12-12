# UI Motion and Consistency Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make every screen, overlay and screen-to-screen transition use one motion contract, and fix the 24 UI defects found in the audit.

**Architecture:** Keep the multi-activity structure. Centralise motion in `ui/theme/Motion.kt`, add one `ShellDialog` and one `ScreenScaffold`, use theme-level activity animations, then fix each screen against those shared pieces.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, AppCompat, XML themes/animations, Robolectric/JUnit.

**Spec:** `docs/specs/2026-12-11-ui-motion-consistency-design.md`

## Global Constraints

- `LocalShellAnimationsEnabled = false` disables every new animation.
- No new dependency.
- Keep `targetSdk 28`, `minSdk 28`, arm64-v8a only.
- Existing public APIs stay stable.
- `./gradlew test`, `:app:lintDebug`, `:app:assembleDebug` must pass.

## Review Focus

- Reduced motion must not flash or delay.
- Back from any secondary screen must work from the first frame.
- Exit animations must finish before composables/state disappear.
- Insets must keep dialogs off cutouts and above the IME.
- Bottom bar placement must not cover the extra keys.

---

### Task 1: Motion tokens, `ShellDialog`, activity animations

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/theme/Motion.kt`
- Create: `app/src/main/java/com/termux/app/ui/theme/ShellDialog.kt` (extends the existing dialog tint helper)
- Create: `app/src/main/res/anim/termux_slide_in_end.xml`, `termux_slide_out_start.xml`, `termux_fade_in.xml`, `termux_fade_out.xml`
- Modify: `app/src/main/res/values/themes.xml`, `values-night/themes.xml`
- Test: `app/src/test/java/com/termux/app/ui/theme/MotionTest.kt`

**Interfaces:**
- `ShellMotion.shortMs = 120`, `mediumMs = 200`, `longMs = 300`
- `shellEnterExit(): Pair<EnterTransition, ExitTransition>`
- `ShellDialog(visible: Boolean, onDismissRequest: () -> Unit, content: @Composable () -> Unit)`

- [ ] Write failing token/duration/reduced-motion tests.
- [ ] Add tokens and transition helpers.
- [ ] Add the dialog wrapper with scale/fade enter and exit.
- [ ] Add XML window animations and attach to secondary/Settings themes.
- [ ] Run tests; commit.

### Task 2: `ScreenScaffold`, back handling, predictive back

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/ScreenScaffold.kt`
- Modify: Keyboard, Advanced, Appearance, Snippets, Backup, Key Gallery activities/screens
- Modify: `AndroidManifest.xml`, `TermuxActivity.kt`, `HelpActivity.kt`
- Test: `app/src/test/java/com/termux/app/ui/ScreenScaffoldTest.kt`

- [ ] Test back action and title rendering.
- [ ] Implement fixed top app bar.
- [ ] Apply to all secondary Compose screens.
- [ ] Migrate back overrides to `OnBackPressedDispatcher`; enable predictive back.
- [ ] Run tests; commit.

### Task 3: Overlay/dialog transitions and insets

**Files:**
- Modify: `ShellOverlays.kt`, `CommandPalette.kt`, `SearchBar.kt`, `TerminalActions.kt`, `FirstRunOverlay.kt`, `LinkActions.kt`
- Test: `app/src/test/java/com/termux/app/ui/OverlayMotionTest.kt`

- [ ] Test visible/hidden states survive exit.
- [ ] Wrap palette, search, More and first-run in `ShellDialog`; insets via safe drawing + IME.
- [ ] Skip splash while first-run is visible; fade first-run out.
- [ ] Make link sheet wait for `hide()`.
- [ ] Remove manual palette scrim/double dim.
- [ ] Run tests; commit.

### Task 4: Chrome, extra keys, handles, chips, state dots

**Files:**
- Modify: `ShellChrome.kt`, `ExtraKeysBar.kt`, `SessionsBar.kt`, `TerminalPane.kt`, `SessionStateDot.kt`, `SnippetChipsRow.kt`
- Test: `app/src/test/java/com/termux/app/ui/ChromeMotionTest.kt`

- [ ] Test extra-keys collapse delay and handle placement.
- [ ] Fade content then collapse height once.
- [ ] Fade both handles; fix chevron direction and bottom placement overlap.
- [ ] Animate snippet chips and state dot/halo.
- [ ] Run tests; commit.

### Task 5: Appearance tabs and Settings search routing

**Files:**
- Modify: `AppearanceActivity.kt`, `AppearanceScreen.kt`, `LeafSettings.kt`, `SettingsIndex.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceTabRoutingTest.kt`

- [ ] Test Chrome/Layout leaf targets open the matching tab and scroll target.
- [ ] Add tab/target extras and map leaf settings.
- [ ] Use `AnimatedContent` + `SaveableStateHolder`.
- [ ] Run tests; commit.

### Task 6: Advanced dialog, key gallery, list motion

**Files:**
- Modify: `AdvancedScreen.kt`, `KeyLayoutGalleryActivity.kt`, `KeyLayoutGallery.kt`, `SnippetsScreen.kt`, `BackupScreen.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/LogLevelCommitTest.kt`

- [ ] Test log-level Cancel leaves value unchanged.
- [ ] Make dialog local; OK commits.
- [ ] Show key-gallery selection briefly; add back control.
- [ ] Add `animateItem` to snippets/backup rows.
- [ ] Run tests; commit.

### Task 7: Float transitions and secondary backgrounds

**Files:**
- Modify: `FloatController.kt`, `FloatingWindow.kt`, `SnippetsScreen.kt`, `BackupScreen.kt`, `AppearanceScreen.kt`
- Test: `app/src/test/java/com/termux/app/ui/floating/FloatTransitionTest.kt`

- [ ] Test bubble position comes from the collapsed window.
- [ ] Animate window out; place bubble at the window position.
- [ ] Add scrim/fade to float close panel.
- [ ] Make secondary backgrounds opaque.
- [ ] Run tests; commit.

### Task 8: File Receiver, docs, full verification

**Files:**
- Modify: `AndroidManifest.xml`, `themes.xml`, `docs/ledger/outstanding-work.md`, `docs/ledger/manual-checks.md`
- Test: full gate

- [ ] Add dark secondary theme to File Receiver.
- [ ] Update drifted docs/checks.
- [ ] Run `./gradlew test`, `:app:lintDebug`, `:app:assembleDebug`.
- [ ] Commit and push.
