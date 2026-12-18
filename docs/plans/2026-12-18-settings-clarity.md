# Settings Clarity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Termux settings easier to understand: drop the duplicate Keyboard Extra keys section, make Appearance one staged editor across four tabs with one dirty-driven Apply bar, inline Studio as the Bar & keys tab, and give interactive rows/palettes clear touch affordances.

**Architecture:** Remove Extra keys UI from Keyboard while preserving stored preference keys. Expand Appearance into a single draft snapshot (terminal, display, chrome, layout, then component customization) owned by `AppearanceState`; a new `AppearanceCommitter` performs one all-or-nothing Apply write path. Embed the existing Studio editors in a new `BarKeysTab` composable and delete the Studio activity/screen shell. Add affordances to shared row/swatch components.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Robolectric + Compose UI tests, JUnit, Gradle `:app`, Android SharedPreferences/customization stores.

**Spec:** `docs/specs/2026-12-18-settings-clarity-design.md`

## Global Constraints

- No preference-key, default-value, component-store format or package-identity changes; no migration.
- No search UI/index/matching/result-row changes. Search stays pinned on main Settings only. Only remove leaf entries for deleted Keyboard controls; keep Studio leaf keys/titles and update summaries to drop "Studio".
- Keyboard screen shows Soft keyboard only; all Extra keys controls live in Appearance › Layout › Extra keys and Appearance › Bar & keys.
- Appearance has exactly four tabs: Terminal, App theme, Layout, Bar & keys. Bar & keys is the renamed Studio; no `StudioActivity`, Studio entry cards, Studio Save/Discard bar or second save model remain.
- All Appearance edits stage in one draft shared by all tabs; one bottom Discard/Apply bar, Apply/Discard disabled when clean, Apply enabled only when dirty and not busy. Nothing persists before Apply.
- Apply validates/materializes component draft with draft layout and extra-keys source snapshot; invalid validation blocks all writes and surfaces validation issues.
- Keep `LayeringTest` satisfied: UI does not read preferences directly; activities/data layer provide state/callbacks.
- Style per `.editorconfig`: 4-space indent, LF, final newline. No ktlint/detekt.
- Commits must be signed (`git commit -S`) and use Conventional Commits with capitalized types (`Changed`, `Fixed`, etc.). Tests run on JDK 21; gate is `./gradlew test` and `./gradlew :app:lintDebug`.
- Test commands in individual tasks: `./gradlew :app:testDebugUnitTest --tests "<fqcn>"` (debug variant).

## Review Focus

1. **Edit while Apply in flight:** a draft edit committed after Apply captures its snapshot must not be lost or silently finished; `publishApplied(..., keepDraft = true)` must leave the screen open and dirty. Pin with an `AppearanceStateTest` and an Activity/controller check.
2. **Invalid component draft must block everything:** empty extra-key row/control validation failure must make Apply return before `colors.properties`, display prefs or repositories are written; show issues in Bar & keys and surface failure message. Pin in `BarKeysTabTest`/`AppearanceCommitterTest`.
3. **Staged background/font candidate lifecycle:** Discard, Back confirm, replacing a candidate and screen destroy must delete staged files without touching the active background/font; only Apply commits the active path/file. Pin with `AppearanceControllerTest`/`AppearanceActivityTest`.
4. **Studio deep links:** `SettingsDestination.STUDIO_SESSION_BAR` and `STUDIO_EXTRA_KEYS` (including search leaf results) must open `AppearanceActivity` on `BAR_KEYS` with the matching Studio sub-tab and never reference deleted `StudioActivity`. Pin in `SettingsActivityTargetsTest` and `AppearanceActivityTest`.
5. **Affordance click semantics:** adding chevrons/outlines/check markers must not shrink touch targets below 48 dp or break existing row/tile clicks; gallery remove button must remain a separate 48 dp target. Pin in affordance Compose tests.

---

### Task 1: Remove Extra keys section from Keyboard screen

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/KeyboardState.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Delete if unused: `app/src/main/java/com/termux/app/ui/keys/PresetLabels.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/KeyboardScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/KeyboardStateTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsCatalogTest.kt` (if summary asserted)

**Interfaces:**
- Consumes: existing `KeyboardPreferences`, `ExtraKeysPreset` (keep unchanged).
- Produces: `KeyboardState` with only `softKeyboardEnabled`, `softKeyboardOnlyIfNoHardware`, `updateSoftKeyboardEnabled(Boolean)`, `updateSoftKeyboardOnlyIfNoHardware(Boolean)`; `KeyboardTags` only `BACK`, `SOFT_KEYBOARD`, `SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE`.

- [ ] **Step 1: Write failing tests**

Rewrite `KeyboardStateTest` to assert only soft-keyboard state:
```kotlin
@Test fun `initial soft keyboard values come from preferences`() {
    val state = KeyboardState(FakeKeyboardPreferences(softEnabled = true, onlyIfNoHardware = true))
    assertTrue(state.softKeyboardEnabled)
    assertTrue(state.softKeyboardOnlyIfNoHardware)
}
@Test fun `every setter persists immediately and stored extra-keys values stay untouched`() {
    val preferences = FakeKeyboardPreferences(extraKeysHandle = false, preset = "vim", preset2 = "function")
    val state = KeyboardState(preferences)
    state.updateSoftKeyboardEnabled(true)
    state.updateSoftKeyboardOnlyIfNoHardware(true)
    assertTrue(preferences.softEnabled)
    assertTrue(preferences.onlyIfNoHardware)
    assertFalse(preferences.extraKeysHandle)
    assertEquals("vim", preferences.preset)
    assertEquals("function", preferences.preset2)
}
```
In `KeyboardScreenTest`, remove the handle/preset tests and add:
```kotlin
@Test fun `extra keys controls are gone from the keyboard screen`() {
    compose.setContent { KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {}) }
    compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD).assertExists()
    compose.onNodeWithTag(KeyboardTags.SOFT_KEYBOARD_ONLY_IF_NO_HARDWARE).assertExists()
    compose.onNodeWithText("Extra keys").assertDoesNotExist()
    compose.onNodeWithText("Preset").assertDoesNotExist()
    compose.onNodeWithText("Show extra-keys chevron").assertDoesNotExist()
}
```
Update `LeafSettingsTest`: assert `leaf.keyboard.extra_keys` and `leaf.keyboard.extra_keys_handle` are absent and `leaf.keyboard.soft_keyboard*` remain. Update Settings catalog summary expectation to "On-screen keyboard".

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.KeyboardStateTest"`
Expected: FAIL — removed tags/fields still exist and new "Extra keys gone" assertion fails.

- [ ] **Step 3: Implement removal**

- In `KeyboardScreen.kt`: keep `ScreenScaffold` + `SettingsScrollColumn` + Soft keyboard header/group only; remove Extra keys header/group, `PresetPicker`, preset note texts, extra imports (`FlowRow`, `FilterChip`, `ExperimentalLayoutApi`, `ExtraKeysPreset`, `extraKeysPresetLabelRes`).
- Remove tags `EXTRA_KEYS_HANDLE`, `PRESET_PAGE1`, `PRESET_PAGE2`, `presetChip`.
- In `KeyboardState.kt`: delete handle/preset properties, read helpers and setters; constructor stays `KeyboardState(private val preferences: KeyboardPreferences)`.
- In `LeafSettings.kt`: delete the two Extra keys leaf entries for Keyboard.
- In `strings.xml`: change `termux_keyboard_preferences_summary` to `On-screen keyboard`; delete strings only referenced by removed UI (`termux_keyboard_extra_keys_header`, `termux_extra_keys_handle_title/off/on`, `termux_terminal_view_extra_keys_preset_title`, `termux_terminal_view_extra_keys_preset_entry_*` if no longer used, page2 title, preset note title/summary). Check with `grep -rn` before deleting; keep any string still used by Studio/tests. Delete `PresetLabels.kt` only if `grep -rn "extraKeysPresetLabelRes\|PresetLabels"` shows no remaining references.
- Keep `KeyboardPreferences` interface, `TermuxKeyboardPreferences`, `ExtraKeysPreset`, `ExtraKeysPreset` keys and `KeyboardPreferenceKeysTest` untouched.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.KeyboardStateTest" --tests "com.termux.app.settings.LeafSettingsTest" --tests "com.termux.app.settings.KeyboardPreferenceKeysTest" --tests "com.termux.app.ui.settings.SettingsCatalogTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -S -m "Changed(settings): Remove extra keys from keyboard screen"
```

---

### Task 2: Touch affordances in settings sub-screens

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/LogLevelControl.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt` (ColorRow call sites)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ChromeSection.kt` (accent ColorRow call site)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt` (outline ColorRow call site)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/ColorSectionTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/AdvancedScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/PluginSettingsScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/ThemeGalleryTest.kt` (or existing gallery test)

**Interfaces:**
- Consumes: existing theme tokens, `QuickActionIcons.ChevronRight`, `ShellIcons.Check`.
- Produces:
  - `ColorRow` adds `chevronTag: String? = null`; row uses `heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)`, trailing `Icon(QuickActionIcons.ChevronRight, contentDescription = null, tint = onSurfaceVariant)` with `Modifier.testTag(chevronTag)` when non-null.
  - `LogLevelRow` trailing chevron with tag `"${rowTestTag}_chevron"`.
  - `PaletteSwatch`: resting 1 dp `outlineVariant` border; selected 2 dp `primary` border.
  - `AnsiSwatches` reads `appearance_extended_hint` text below/above swatches ("Tap a swatch to edit it").
  - `PresetCard`: selected state shows `Icon(ShellIcons.Check, contentDescription = null, tint = primary)` with tag `"appearance_theme_selected_${preset.name}"` (or internal helper tag constant; avoid hardcoded localized name in UI test by using a stable test tag `appearance_theme_selected_marker`).
  - `BackgroundGalleryRow`: tile `Box`/`Image` has border (`outlineVariant`), `clickable(role = Role.Button)` and semantics content description from new string `appearance_gallery_use_description` ("Use picture %1$s"); add hint string `appearance_gallery_use_hint` ("Tap a picture to use it"); remove button remains separate 48 dp `IconButton`.

- [ ] **Step 1: Write failing affordance tests**

Add Compose tests with existing harnesses:
- `ColorSectionTest`: `ColorRow` is clickable, has `Role.Button`, min touch height `>= 48.dp` (use `getUnclippedBoundsInRoot()`/density), renders chevron tag, click invokes callback.
- `AdvancedScreenTest`: `onNodeWithTag("${AdvancedTags.LOG_LEVEL}_chevron").assertExists()`; `PluginSettingsScreenTest`: `onNodeWithTag("${PluginSettingsTags.LOG_LEVEL}_chevron").assertExists()`.
- `AppearanceDisplayScreenTest` or `ColorSectionTest`: ANSI hint text exists; `appearance_theme_selected_marker` exists only for selected `PresetCard` (accessibility press/select test); `BackgroundGalleryRow` hint text and use-picture content description exist, clicking tile invokes `onSelect`, clicking remove invokes `onRemove`.
- Assert existing pickers/dialogs still open (ColorRow click opens color picker via screen test or callback test).

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorSectionTest" --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.PluginSettingsScreenTest"`
Expected: FAIL — chevron tags, hint, selected marker, border semantics absent.

- [ ] **Step 2: Implement affordances**

- `ColorRow`: wrap trailing swatch + chevron; keep label/hex; `clickable(role = Role.Button, onClick = onClick)`; `heightIn(min = 48.dp)`; set `chevronTag` at every call site (`appearance_color_background_chevron`, `appearance_color_foreground_chevron`, `appearance_color_cursor_chevron`, `appearance_background_tint_chevron`, `appearance_layout_outline_chevron`, `appearance_chrome_accent_chevron`).
- `LogLevelRow`: add trailing `Icon(QuickActionIcons.ChevronRight, contentDescription = null)` inside the existing Row, tag `${rowTestTag}_chevron`, tint `onSurfaceVariant`.
- `ColorSection.PaletteSwatch`: border always rendered (`if (isSelected == true) 2.dp primary else 1.dp outlineVariant`), preserve 48 dp size/clickable/Role.Button/selected semantics; add hint Text in `AnsiSwatches` reusing `R.string.appearance_extended_hint`.
- `ThemeGallery.PresetCard`: add check icon in a small trailing/top badge when selected; keep existing border, `Role.RadioButton`, selected semantics, spoken contentDescription; add tag `appearance_theme_selected_marker`.
- `BackgroundSection.BackgroundGalleryRow`: wrap each tile in bordered clickable Box/Image; semantic contentDescription `stringResource(R.string.appearance_gallery_use_description, file.name)`; role Button; add hint Text above `LazyRow` using `R.string.appearance_gallery_use_hint`; keep remove `IconButton` size 48.dp with its own contentDescription. Add both strings to `strings.xml`.
- Do not change non-clickable headings/previews.

- [ ] **Step 3: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorSectionTest" --tests "com.termux.app.ui.appearance.AppearanceDisplayScreenTest" --tests "com.termux.app.ui.appearance.ThemeGalleryTest" --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.PluginSettingsScreenTest"`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -S -m "Changed(appearance): Make settings rows and palettes look touchable"
```

---

### Task 3: Unified staged Appearance editor for Terminal / App theme / Layout

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt` (`AppearanceController`, `AppearanceScreen`, `TerminalTab`, `AppearanceTags`, `AppearanceTab`)
- Create: `app/src/main/java/com/termux/app/ui/appearance/AppearanceCommitter.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceComponents.kt` (shared `AppearanceApplyBar` helper if convenient)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/DisplaySection.kt` (remove/replace old `ActionBar` usage)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ChromeSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt` (if image staging UI needs callbacks; keep signatures compatible)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceControllerTest.kt`
- Create: `app/src/test/java/com/termux/app/ui/appearance/AppearanceCommitterTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceActivityTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/BackgroundPreviewDecodeTest.kt` (signature updates)
- Test: `app/src/test/java/com/termux/app/ui/appearance/LayoutSectionHandlesTest.kt` (signature updates)

**Interfaces:**
- Consumes: existing `AppearanceStore`, `DisplayPreferences`, `DisplaySettings`, `ChromeThemeSettings`, `LayoutSettings`, `CustomizationRepository`, `BackgroundImageStore`, `PendingFontFile`.
- Produces:
```kotlin
internal data class AppearanceSnapshot(
    val terminal: TerminalAppearance,
    val display: DisplaySettings,
    val chrome: ChromeThemeSettings,
    val layout: LayoutSettings,
)

class AppearanceState(initial: AppearanceSnapshot) {
    var draft: TerminalAppearance; private set
    var display: DisplaySettings; private set   // draft display, incl. staged image path
    var chrome: ChromeThemeSettings; private set
    var layout: LayoutSettings; private set
    var pendingFontSource: File?; private set
    var removeInstalledFont: Boolean; private set
    var pendingBackgroundImage: File?; private set
    var removeBackgroundImagePending: Boolean; private set
    val applied: AppearanceSnapshot
    val isDirty: Boolean                        // draft sections + pending font/image/removal flags
    var busy: Boolean; private set
    fun markBusy(value: Boolean)
    fun setDisplay(settings: DisplaySettings)
    fun setChrome(settings: ChromeThemeSettings)
    fun setLayout(settings: LayoutSettings)
    // existing terminal setters keep names: setForeground/Background/CursorColor/AnsiColor/Colors/FontPath/FontSize/CursorStyle/CursorBlinkRate/Ligatures/FontWeight
    fun setPendingFont(source: File?)
    fun setRemoveInstalledFont(value: Boolean)
    fun setPendingBackgroundImage(candidate: File?)
    fun setRemoveBackgroundImagePending(value: Boolean)
    fun resetColoursAndCursor()
    fun resetAppTheme()
    fun resetLayout()
    fun setImagePresent(present: Boolean)
    fun snapshot(): AppearanceSnapshot
    fun discard()                               // restores all drafts from applied; clears pending fields
    fun publishApplied(applied: AppearanceSnapshot, keepDraft: Boolean)
}
internal fun readDisplaySettings(preferences: DisplayPreferences?): DisplaySettings

class AppearanceController(
    private val store: AppearanceStore,
    private val displayPreferences: DisplayPreferences? = null,
    initialChrome: ChromeThemeSettings = ChromeThemeSettings(),
    initialLayout: LayoutSettings = LayoutSettings(),
) {
    val state: AppearanceState
    val hasUnsavedChanges: Boolean              // state.isDirty
    val previewFontFile: File?
    val previewCursorStyle: CursorStyle
    fun chooseFont(source: File)                // replaces/deletes old candidate; state.setPendingFont(source)
    fun removeFont()                            // clears pending candidate; marks removal if applied font exists
    fun stageBackgroundImage(candidate: File)   // deletes old candidate; display imagePath=candidate, mode=IMAGE, imagePresent=true
    fun removeBackgroundImage()                 // deletes candidate; display solid/null; marks remove if applied path exists
    fun discard()                               // deletes pending candidates, state.discard()
    fun publishApplied(applied: AppearanceSnapshot, keepDraft: Boolean) // clears candidates, state.publishApplied
}

internal interface AppearanceCustomizationWriter {
    fun writeChrome(settings: ChromeThemeSettings)
    fun writeLayout(settings: LayoutSettings)
    fun writeInterfaceTransparency(percent: Int)
}

internal class AppearanceCommitter(
    private val store: AppearanceStore,
    private val displayPreferences: DisplayPreferences?,
    private val writer: AppearanceCustomizationWriter,
    private val backgroundImageStore: BackgroundImageStore,
    private val isDecodableImage: (File) -> Boolean,
) {
    data class Request(
        val snapshot: AppearanceSnapshot,
        val fontSource: File?,
        val removeInstalledFont: Boolean,
        val pendingBackgroundImage: File?,
        val removeBackgroundImage: Boolean,
        val previousImagePath: String?,
    )
    fun commit(request: Request): AppearanceSnapshot?  // null = failure, no partial success reporting
}
```
`AppearanceScreen` signature changes: remove `onDisplayChanged`, `onChromeChanged`, `onLayoutChanged`, `onDiscard`, `chrome`, `layout` parameters; keep `controller`, file picker/import/export callbacks, `gallery`, `customPresets`, `onApply`, `onBack`, `initialTab`, `initialTargetKey`, and temporary `onOpenStudio` until Task 4. Screen reads/writes `controller.state` draft fields through its setters. Add `AppearanceTags.ACTION_DISCARD`, `ACTION_APPLY`, `UNSAVED_CHANGES`.

- [ ] **Step 1: Write failing state/controller/committer tests**

Rewrite `AppearanceStateTest` around `AppearanceSnapshot`:
```kotlin
@Test fun `edits in every section mark one shared draft dirty`() {
    val state = state()
    state.setForeground(0xff112233.toInt())
    state.setDisplay(state.display.copy(interfaceTransparency = 70))
    state.setChrome(state.chrome.copy(accent = 0xff00ff00.toInt()))
    state.setLayout(state.layout.copy(cornerRadiusDp = 4))
    assertTrue(state.isDirty)
    assertEquals(0xff112233.toInt(), state.draft.colors.foreground)
    assertEquals(70, state.display.interfaceTransparency)
    assertEquals(0xff00ff00.toInt(), state.chrome.accent)
    assertEquals(4, state.layout.cornerRadiusDp)
}
@Test fun `discard restores all four draft sections from applied`() {
    val state = state(); state.setForeground(1); state.setDisplay(state.display.copy(dim = 10))
    state.setChrome(state.chrome.copy(accent = 2)); state.setLayout(state.layout.copy(cornerRadiusDp = 3))
    state.discard()
    assertEquals(state.applied.terminal, state.draft)
    assertEquals(state.applied.display, state.display)
    assertEquals(state.applied.chrome, state.chrome)
    assertEquals(state.applied.layout, state.layout)
    assertFalse(state.isDirty)
}
@Test fun `publishApplied keeps a later edit dirty when keepDraft is true`() {
    val state = state(); state.setForeground(1)
    val committed = state.snapshot().copy(terminal = state.draft.copy(foreground = 1))
    state.setFontSize(30)
    state.publishApplied(committed, keepDraft = true)
    assertTrue(state.isDirty); assertEquals(30, state.draft.fontSize)
    assertEquals(1, state.applied.terminal.colors.foreground)
}
@Test fun `scoped resets stage defaults without touching other scopes`() { /* resetAppTheme resets chrome + transparency only; resetLayout resets layout + margins only; resetColoursAndCursor leaves font/background/spacing/links */ }
```
`AppearanceControllerTest`: preview font/cursor tests remain; add candidate replacement/discard deletion tests using temp files (`temp.newFile()`), dirty after `chooseFont`/`stageBackgroundImage`/`removeBackgroundImage`, `discard` deletes candidate and restores display.
`AppearanceCommitterTest` with a fake store/prefs/writer/background store: `commit` writes colors/font + display prefs + chrome/layout/transparency and returns final snapshot with installed image path; `commit` returns null and preserves previous state on writer/IO failure; removing background deletes previous stored file; pending candidate copies through `backgroundImageStore.copyFrom`.

- [ ] **Step 2: Run new tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceStateTest" --tests "com.termux.app.ui.appearance.AppearanceCommitterTest"`
Expected: FAIL (new APIs absent).

- [ ] **Step 3: Implement `AppearanceState`, `AppearanceController`, `AppearanceCommitter`**

- Rewrite `AppearanceState` with `AppearanceSnapshot`; remove old `loaded`/`updateDisplay` immediate writes/`apply`/`publishApplied(terminal)` APIs. Add top-level `internal fun readDisplaySettings(preferences: DisplayPreferences?): DisplaySettings` and use it in `AppearanceController` to build the initial snapshot.
- Implement `AppearanceController` staging APIs and candidate cleanup (delete previous staged candidate when replaced; delete pending candidates in `discard`); keep `previewFontFile`, `previewCursorStyle` reading staged state (cursor default from store).
- Activity reads pending values from `controller.state.pendingFontSource`, `controller.state.removeInstalledFont`, `controller.state.pendingBackgroundImage`, `controller.state.removeBackgroundImagePending` when building the committer request.
- Implement `AppearanceCommitter.commit`:
  - if `removeBackgroundImage` call `backgroundImageStore.remove(previousImagePath)` and clear path;
  - if `pendingBackgroundImage != null` copy via `inputStream().use { backgroundImageStore.copyFrom(it, isDecodableImage) }`; null -> return null;
  - if `removeInstalledFont && fontSource == null` call `store.removeFont()`;
  - call `store.write(snapshot.terminal, fontSource)`; `fontError != null` -> return null;
  - write every field on `displayPreferences` (mode, imagePath=committed path, dim, blur, opacity, marginEnabled, linkActionSheet, interfaceTransparency, fit, tintColor, tintAlpha);
  - writer.writeChrome(snapshot.chrome.sanitized()); writer.writeLayout(snapshot.layout.sanitized()); writer.writeInterfaceTransparency(snapshot.display.interfaceTransparency);
  - return final snapshot using `store.read()` terminal, sanitized chrome/layout, committed display path/imagePresent.
  - Wrap IO/writer exceptions and return null.
- Remove `AppearanceController.apply`, `applyStaged`, `applyAndPublish`, `completeApply`, `shouldRemoveInstalledFont`, `pendingFont`; adapt tests.

- [ ] **Step 4: Run state/controller/committer tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceStateTest" --tests "com.termux.app.ui.appearance.AppearanceControllerTest" --tests "com.termux.app.ui.appearance.AppearanceCommitterTest"`
Expected: PASS.

- [ ] **Step 5: Write failing screen/activity tests**

Update `AppearanceHubTest`/`AppearanceDisplayScreenTest` helpers to new signature (construct `AppearanceController` with display prefs; `AppearanceScreen` no callback args):
- Replace `terminal tab shows apply while app theme tab does not` with:
```kotlin
@Test fun `shared apply bar is on every tab and disabled while clean`() {
    setScreen(controller())
    compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsNotEnabled()
    compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertIsNotEnabled()
    compose.onNodeWithText("App theme").performClick()
    compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertExists().assertIsNotEnabled()
    compose.onNodeWithText("Layout").performClick()
    compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertExists().assertIsNotEnabled()
}
@Test fun `editing a control enables apply and discard without writing`() {
    val controller = controller(); setScreen(controller)
    controller.state.setForeground(0xFF123456.toInt())
    compose.onNodeWithTag(AppearanceTags.ACTION_APPLY).assertIsEnabled()
    compose.onNodeWithTag(AppearanceTags.ACTION_DISCARD).assertIsEnabled()
    compose.onNodeWithText("Unsaved changes").assertExists()
    assertTrue(controller.hasUnsavedChanges)
}
```
- Replace `changing the source writes immediately` with staged assertion: selecting Bundled updates `controller.state.chrome.source` and makes dirty, repository not called (fake writer or screen callback absent).
- Add resets stage tests: clicking scoped reset confirm changes draft to defaults and keeps dirty/writes nothing; right reset only affects its scope; reset button titles/messages assert new strings.
- Update `AppearanceDisplayScreenTest` background tests: picking image or selecting gallery updates `state.display.imagePath` and marks dirty but writes no prefs; removing image stages null/solid without deleting file; `ActionBar`/Apply absence/presence assertions.
- Update `AppearanceActivityTest`: remove old immediate `updateChrome` test; add Apply commit via UI/controller? Keep activity open/render test and add Robolectric test that setting state draft + invoking internal apply commits all values and bumps revision once (make Activity expose `internal fun applyChanges()` or test through Compose onNodeWithText("Apply").performClick with looper idle).

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceHubTest" --tests "com.termux.app.ui.appearance.AppearanceDisplayScreenTest" --tests "com.termux.app.ui.appearance.AppearanceActivityTest"`
Expected: FAIL (old APIs/UI behavior).

- [ ] **Step 6: Implement screen/activity wiring**

- `AppearanceScreen`:
  - Hold `val state = controller.state`, use `state.display`, `state.chrome`, `state.layout`, `state.draft`.
  - Add shared bottom `AppearanceApplyBar(hasChanges = controller.hasUnsavedChanges, busy = state.busy, onDiscard = controller::discard, onApply = onApply)` below `AnimatedContent` on every tab. Bar includes "Unsaved changes" visible when dirty, Discard and Apply buttons both `enabled = hasChanges && !busy`; Apply primary button.
  - Remove `ActionBar` from `TerminalTab`; add scoped reset button `Reset colours and cursor` inside Terminal content calling `state.resetColoursAndCursor()` after confirm.
  - Update `ChromeSection` reset to call `state.resetAppTheme()`; update `LayoutSection` reset to `state.resetLayout()`; replace generic confirm strings with new scoped strings in `strings.xml`:
    - `appearance_reset_terminal_button` "Reset colours and cursor", `appearance_reset_terminal_title` "Reset colours and cursor?", `appearance_reset_terminal_message` ...
    - `appearance_reset_theme_title` "Reset app theme?", `appearance_reset_theme_message` ...
    - `appearance_reset_layout_title` "Reset layout?", `appearance_reset_layout_message` ...
    - include "Tap Apply to save." in each message per spec table.
  - Back handling: `BackHandler(enabled = controller.hasUnsavedChanges && !state.busy) { confirmDiscard = true }`; confirm dialog calls `controller.discard(); onBack()`; `onBack` direct when clean. Cancel keeps draft.
  - Screen's `state.initially` uses `initialTab`/`initialTargetKey`; keep all tab `SaveableStateHolder` behavior.
  - Update callbacks inside terminal/displays/chrome/layout to `state::setDisplay`, `state::setChrome`, `state::setLayout`.
  - Remove old background notice `appearance_display_applies_immediately` text (or keep string unused removed) and `ActionBar` composable if now unused; remove `onDiscard` etc.
  - `AppearanceActivity`:
    - Load initial values: `store.read()`, display read from `TermuxDisplayPreferences` (via helper), `repository.state.value.chrome`, `repository.state.value.layout`; construct `AppearanceController(store, display, chrome, layout)`.
    - Pick background: copy `OpenDocument` stream to a unique cache candidate file under `cacheDir` with 32 MiB max and `isDecodableImage` validation (reuse bounded copy helpers); add candidate to `backgroundGalleryStore` after staging? Add to gallery immediately as spec; refresh `galleryEntries`; call `controller.stageBackgroundImage(candidate)`. On failure toast existing `appearance_background_image_error`.
    - Gallery select: copy gallery file to a cache candidate (validated), stage; on failure toast.
    - Remove background: `controller.removeBackgroundImage()` (no file delete yet).
    - Font pick: keep copy/validate; `pendingFontCandidate.replace(candidate)` then `controller.chooseFont(candidate)`; if replacing candidate ensure previous candidate cleanup via PendingFontFile.
    - Apply: `internal fun applyChanges(onDone: () -> Unit = {})` / private; capture snapshot & pending inputs; `state.markBusy(true)`; launch IO coroutine; build committer with writer adapter:
```kotlin
private val writer = object : AppearanceCustomizationWriter {
    override fun writeChrome(settings: ChromeThemeSettings) = repository.updateChrome(settings)
    override fun writeLayout(settings: LayoutSettings) = repository.updateLayout(settings)
    override fun writeInterfaceTransparency(percent: Int) = repository.updateChromeTransparency(percent)
}
```
    - On IO return non-null snapshot: determine `keepDraft = controller.state.snapshot() != snapshot || controller has changed pending flags` (capture expected pending fields; simplest compare snapshot plus pending fields); main thread: `controller.publishApplied(committed, keepDraft)`, `pendingFontCandidate.clear()`, clear pending background candidate file, bump `AppearanceStyling.bumpRevision(this)` once, `repository.refreshTerminalColors()`, `state.markBusy(false)`, finish if `!keepDraft || isFinishing`? Use existing `if (!keepDraft && !isFinishing && !isDestroyed) finish()`.
    - On failure: toast `appearance_apply_error`, `markBusy(false)`, keep draft.
    - Guard `applyInFlight`; ignore second Apply while true.
    - `onDestroy`: if `!applyInFlight` clear pending font candidate and delete `controller.pendingBackgroundImage` (if any); don't delete applied files.
  - Update background `verifyBackgroundImage`: verify applied stored path off-main and call `state.setImagePresent` only for applied/draft path matching (do not overwrite staged candidate path).
  - Remove `updateChrome`, `updateDisplay` methods; update Activity tests that called them.

- [ ] **Step 7: Run appearance tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.*"`
Expected: PASS. Fix any compile/test stragglers (`BackgroundPreviewDecodeTest`, `LayoutSectionHandlesTest`, `AppearanceDisplayStateTest`, `AppearanceControlLabelsTest`, `ColorPickerTest`, `ColorSectionTest`, `ThemeGalleryPresetsTest`, `AppearanceStateTest`, etc.) by updating constructor/screen params, not by reintroducing immediate writes.

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -S -m "Changed(appearance): Stage all appearance edits behind one apply bar"
```

---

### Task 4: Inline Studio as the Bar & keys Appearance tab

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt` (add `components` to snapshot + `val studio: StudioState`, delegate component resets/cleared pages, dirty/discard/publish)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceCommitter.kt` (Request adds `components: ComponentCustomization`; writer adds `writeComponents(customization: ComponentCustomization): Boolean`; commit sanitizes/writes components and returns final snapshot)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt` (add `BAR_KEYS` tab, `initialStudioTab`, `studioSnippets`, `extraKeysSourceSnapshot`; remove `onOpenStudio`)
- Create: `app/src/main/java/com/termux/app/ui/appearance/BarKeysTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt` (remove Studio cards/onOpenStudio/StudioEntryTags)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt` (load component repository, snippets, source snapshot; apply validation/commit components; route initial Studio tab)
- Modify: `app/src/main/java/com/termux/app/ui/studio/StudioState.kt` (pure draft holder + materialize/markApplied; remove save/outcome/message flow)
- Delete: `app/src/main/java/com/termux/app/ui/studio/StudioActivity.kt`
- Modify/delete: `app/src/main/java/com/termux/app/ui/studio/StudioScreen.kt` (remove shell/Save/Discard/Back/validation-save flow; keep only reusable pieces moved into `BarKeysTab`)
- Modify: `app/src/main/AndroidManifest.xml` (remove StudioActivity entry)
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt` (`studioTabFor` routes `STUDIO_*` to `AppearanceActivity` with `BAR_KEYS` + sub-tab extra)
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt` (update Studio leaf summaries; keep keys/titles)
- Modify: `app/src/main/res/values/strings.xml` (`appearance_tab_bar_keys` = "Bar & keys"; scoped Bar & keys reset strings; remove Studio title/save/discard/entry-card descriptions no longer referenced; update Studio leaf summary strings)
- Test: `app/src/test/java/com/termux/app/ui/appearance/BarKeysTabTest.kt` (new)
- Test: `app/src/test/java/com/termux/app/ui/studio/StudioActivityTest.kt` (delete/replace; update editor test hosts)
- Test: `app/src/test/java/com/termux/app/ui/studio/StudioStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/studio/ExtraKeysEditorTest.kt`, `SessionBarEditorTest.kt`, `StudioPreviewTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`, `AppearanceActivityTest.kt`, `AppearanceStateTest.kt`, `AppearanceCommitterTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt`, `SettingsActivityTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`

**Interfaces:**
- Consumes: existing `StudioState` draft API used by editors (`draft`, `update`, `resetSessionBar`, `resetExtraKeys`, `clearExtraKeysPage`, `markExtraKeysPageEdited`, `isDirty`, `restoreExplicitlyClearedExtraKeysPages`), `SessionBarEditor`, `ExtraKeysEditor`, `StudioPreview`, `validateComponentCustomization`, `ComponentCustomizationRepository.replace`, `ExtraKeysSourceReader`, `SnippetStore`.
- Produces:
```kotlin
internal data class AppearanceSnapshot(
    val terminal: TerminalAppearance,
    val display: DisplaySettings,
    val chrome: ChromeThemeSettings,
    val layout: LayoutSettings,
    val components: ComponentCustomization,
)

// AppearanceState additions/delegations:
val studio: StudioState
fun resetSessionBar()
fun resetExtraKeys()
fun clearExtraKeysPage(page: Int)
fun markExtraKeysPageEdited(page: Int)
fun restoreClearedExtraKeysPages(pages: Set<Int>)

// StudioState additions/replacements:
internal class StudioState(saved: ComponentCustomization) {
    // existing draft/update/reset/clear/mark/discard/isDirty/restore kept
    fun materialize(layout: LayoutSettings, sourceSnapshot: ExtraKeysSourceSnapshot): ComponentCustomization
    fun markApplied(clean: ComponentCustomization, keepDraft: Boolean = false)
}
// make ComponentCustomization.sanitized internal/public extension is existing in ComponentSanitizer.kt

internal interface AppearanceCustomizationWriter {
    fun writeChrome(settings: ChromeThemeSettings)
    fun writeLayout(settings: LayoutSettings)
    fun writeInterfaceTransparency(percent: Int)
    fun writeComponents(customization: ComponentCustomization): Boolean
}

@Composable
internal fun BarKeysTab(
    state: AppearanceState,
    tab: StudioTab,
    onTabChange: (StudioTab) -> Unit,
    snippets: List<Snippet> = emptyList(),
    sourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot,
)
```
`AppearanceTab.BAR_KEYS` added with label `R.string.appearance_tab_bar_keys`; `AppearanceActivity` extra `EXTRA_INITIAL_STUDIO_TAB = "com.termux.app.extra.INITIAL_STUDIO_TAB"`.

- [ ] **Step 1: Write failing Bar & keys / routing tests**

Create `BarKeysTabTest`:
```kotlin
@Test fun `bar and keys tab shows session bar and extra keys sub-tabs and live editor`() {
    val state = appearanceStateWithComponentDraft()
    compose.setContent { TermuxShellTheme { BarKeysTab(state, StudioTab.SESSION_BAR, {}) } }
    compose.onNodeWithText("Session bar").assertExists()
    compose.onNodeWithText("Extra keys").assertExists()
    compose.onNodeWithTag(StudioTags.RESET).assertExists()
    compose.onNodeWithText("Save").assertDoesNotExist()
    compose.onNodeWithText("Discard").assertDoesNotExist()
}
@Test fun `component edits stage into appearance draft and dirty state`() {
    val state = appearanceStateWithComponentDraft()
    state.studio.update { it.copy(sessionBar = it.sessionBar.copy(style = it.sessionBar.style.copy(bar = ...))) }
    assertTrue(state.isDirty)
}
@Test fun `reset session bar stages defaults and requires confirmation`() { ... click RESET/RESET_CONFIRM, assert studio.draft reset, isDirty, no repository write ... }
@Test fun `validation issues show in tab and block apply`() { /* invalid empty row; issues text shown; Activity/committer sees Invalid/no writes */ }
```
Update `SettingsActivityTargetsTest`:
```kotlin
@Test fun `studio destinations route to appearance bar and keys tab`() {
    val session = appearanceStudioIntent(context, StudioTab.SESSION_BAR)
    assertEquals(AppearanceActivity::class.java.name, session.component?.className)
    assertEquals(AppearanceTab.BAR_KEYS.name, session.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB))
    assertEquals(StudioTab.SESSION_BAR.name, session.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB))
    // same for EXTRA_KEYS
}
```
Update `AppearanceHubTest`: four tabs order; Layout has no Studio entry cards (`layout_entry_session_bar` absent, no text "Session bar" card? verify tags); clicking Bar & keys shows editor; Apply bar remains shared on Bar & keys; switching sub-tabs preserves draft; Apply persists components once via committer/writer; invalid block writes none.

Update `StudioStateTest` for new `materialize`/`markApplied`, remove `saveWithOutcome` tests (move validation tests to materialize + `validateComponentCustomization`).

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.BarKeysTabTest" --tests "com.termux.app.activities.SettingsActivityTargetsTest" --tests "com.termux.app.ui.appearance.AppearanceHubTest"`
Expected: FAIL — new tab/enum/route/API absent.

- [ ] **Step 2: Implement draft integration and committer extension**

- Extend `AppearanceSnapshot` with `components: ComponentCustomization`; `AppearanceState` constructor creates `val studio = StudioState(initial.components)`; `isDirty` includes `studio.isDirty`; `discard()` calls `studio.discard()`; `resetSessionBar()`/`resetExtraKeys()` delegate to studio; cleared-page helpers delegate; `publishApplied(applied, keepDraft)` calls `studio.markApplied(applied.components)` (when keepDraft maybe leave draft components; careful: only mark applied saved while draft preserved if keepDraft—`StudioState.markApplied` can set saved=clean, draft=clean unless keepDraft variant; add `markApplied(clean, keepDraft = false)` or handle in state).
- `StudioState`: make `materialize(layout, sourceSnapshot)` return the same resolved draft previously built in `saveWithOutcome` (materialize session bar controls from `layout`, pages from snapshot, preserve `explicitlyClearedExtraKeysPages`); remove `StudioSaveOutcome`, `save`, `saveWithOutcome`, `message`, `reportMessage`, `clearMessage`; `markApplied(clean, keepDraft)` sets `saved = clean` and `draft = clean` unless keepDraft (then preserve draft but update saved baseline; isDirty stays true).
- `AppearanceCommitter`: add `components` to Request and `writeComponents` to writer; commit calls `if (!writer.writeComponents(snapshot.components.sanitized())) return null`; include sanitized components in returned snapshot.
- Update unit tests accordingly; `AppearanceCommitterTest` add component failure returns null and previous sections not considered success.

- [ ] **Step 3: Implement Bar & keys tab and remove Studio screen/activity**

- Create `BarKeysTab.kt` in `ui/appearance`:
  - Uses `state.studio`, `state.layout`, `state.chrome`; `val draft = state.studio.draft`; `val issues = validateComponentCustomization(draft)`; `val resolved = remember(chromePalette, state.layout, draft) { resolveComponentStyles(chromePalette, state.layout, draft) }`.
  - Wrap content in `CompositionLocalProvider(LocalComponentCustomization provides draft, LocalResolvedComponentStyles provides resolved, LocalAppCustomization provides LocalAppCustomization.current.copy(layout = state.layout))` so preview/editors read draft layout.
  - Column: `SecondaryTabRow` for `StudioTab` values with tags `StudioTags.TAB_SESSION_BAR`/`TAB_EXTRA_KEYS`; reset action button (`StudioTags.RESET`, label scoped "Reset session bar"/"Reset extra keys") on right or below tabs; `StudioPreview(...)`; `HorizontalDivider`; scrollable body with validation heading/issue rows (if issues) + `SessionBarEditor`/`ExtraKeysEditor` using `state.studio`, `onPickColor` and page state `rememberSaveable`; `StudioPreview` uses page count `extraKeysPageCount(state.layout)`; include color picker dialog host.
  - Reset confirm dialog scoped titles/messages: strings `appearance_reset_session_bar_title/message`, `appearance_reset_extra_keys_title/message`, confirm `appearance_reset_confirm`; on confirm call `state.resetSessionBar()` / `state.resetExtraKeys()` (draft only).
  - No ScreenScaffold/top bar/back/Save/Discard/BackHandler/discard dialog/snackbar/save callback.
- `AppearanceScreen`:
  - `AppearanceTab` enum add `BAR_KEYS`; label res `appearance_tab_bar_keys`; tab row renders 4 tabs.
  - Add params `initialStudioTab: StudioTab = StudioTab.SESSION_BAR`, `studioSnippets: List<Snippet> = emptyList()`, `extraKeysSourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot`.
  - State `var studioTab by rememberSaveable { mutableIntStateOf(initialStudioTab.ordinal) }`; in `AnimatedContent` add BAR_KEYS branch `BarKeysTab(state, StudioTab.entries[studioTab], { studioTab = it.ordinal }, studioSnippets, extraKeysSourceSnapshot)`.
  - Remove `onOpenStudio` param/plumbing; remove imports StudioActivity.
- `LayoutSection`: delete `StudioEntryCard` composable, `StudioEntryTags`, `onOpenStudio` param and both cards; keep sections + layout reset.
- Delete `StudioActivity.kt`, remove manifest `<activity>`; remove `StudioScreen.kt` if all shell replaced (keep validation location helpers in other files; do not delete `StudioValidationMessages`, `StudioPreview`, editors).
- `AppearanceActivity`:
  - Load `SourceSnapshot = ExtraKeysSourceReader(this).snapshot()` and `snippets = SnippetStore(AndroidUiPreferences(this)).load()`; initial components `CustomizationProvider.componentRepository?.state?.value ?: ComponentCustomization()`.
  - Construct controller with components initial; after committer success update component repo via writer `writeComponents = { repo.replace(it) }` (returns bool); on Apply: materialize `state.studio.materialize(state.layout, sourceSnapshot)`, validate with `validateComponentCustomization`; if issues non-empty: toast `R.string.studio_validation_failed`, do not write; else pass `sanitized()` to committer; on success state.publishApplied; writer failure returns null -> apply error toast/draft kept.
  - Determine initial tab from intent; if `BAR_KEYS`, read `EXTRA_INITIAL_STUDIO_TAB` to set initial StudioTab. `appearanceIntent` for leaf search keys: route studio keys or keep appearance key handling.
- `SettingsActivity`:
  - `handleDestination`: `STUDIO_SESSION_BAR`/`STUDIO_EXTRA_KEYS` -> start `appearanceStudioIntent(this, studioTab)`; keep `studioTabFor`.
  - Add helper `internal fun appearanceStudioIntent(context: Context, tab: StudioTab): Intent` in `SettingsActivity.kt` (or AppearanceActivity companion) that sets `EXTRA_INITIAL_TAB = BAR_KEYS.name`, `EXTRA_INITIAL_STUDIO_TAB = tab.name`. Update targets tests.
  - `LeafSettings.kt`: update `studio_session_bar_summary`/`studio_extra_keys_summary` strings to drop "Studio" (keys/titles unchanged). Search behavior unchanged.
- `strings.xml`: add `appearance_tab_bar_keys` "Bar & keys", `appearance_reset_session_bar_*`, `appearance_reset_extra_keys_*`; remove `studio_title`, `studio_reset*`, `studio_discard*`, `studio_save*`, `studio_save_failed` only when unused; keep `studio_session_bar_title`, `studio_extra_keys_title`, `studio_tab_*`, validation strings, style strings.

- [ ] **Step 4: Update Studio editor tests and Activity tests**

- Update `SessionBarEditorTest`, `ExtraKeysEditorTest`, `StudioPreviewTest`: replace `StudioScreen(...)` harness with `BarKeysTab(state = AppearanceState(...studio...), tab = ..., onTabChange = ...)` or a local test wrapper; replace Save button checks with shared Apply bar/validation assertions where the test exercised Save enablement; keep editor interaction tests.
- Delete `StudioActivityTest`; replace with `BarKeysTabTest` coverage listed above.
- Update `AppearanceHubTest`/`AppearanceActivityTest`/`AppearanceStateTest`/`AppearanceCommitterTest` for four tabs/components/invalidation; add `AppearanceActivityTest` assertion that an invalid component draft (empty extra-key row) blocks Apply before any color/display/repository write and shows validation issues.
- Update `SettingsActivityTargetsTest` and `SettingsActivityTest` for new route; delete StudioActivity imports.

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.*" --tests "com.termux.app.ui.studio.*" --tests "com.termux.app.activities.SettingsActivityTargetsTest" --tests "com.termux.app.activities.SettingsActivityTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -S -m "Changed(appearance): Inline studio as bar and keys tab"
```

---

### Task 5: Final verification and manual-check ledger

**Files:**
- Modify: `docs/ledger/manual-checks.md` (add device row for appearance staged Apply across four tabs, Bar & keys validation/reset, touch affordances)

**Interfaces:**
- Consumes: all prior tasks.
- Produces: passing full gates and a manual-check row.

- [ ] **Step 1: Run full unit test suite**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL, 0 failures (all modules).

- [ ] **Step 2: Run app lint**

Run: `./gradlew :app:lintDebug`
Expected: BUILD SUCCESSFUL, no new errors/warnings (watch `UnusedResources` for removed Studio/Extra-keys strings; delete dead resources).

- [ ] **Step 3: Add manual-check row**

Append a row to `docs/ledger/manual-checks.md` under the settings checks for: Keyboard screen shows soft keyboard only; Appearance four tabs; staged edits across tabs enable shared Apply, nothing persists until Apply; invalid Bar & keys edit blocks Apply and shows issues; Discard/Back confirm restores drafts; scoped reset dialogs; touch affordances (chevrons, swatch outlines, selected check, gallery hint/border), search leaf result opens Appearance › Bar & keys matching sub-tab.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -S -m "Changed(settings): Record settings clarity manual checks"
```
