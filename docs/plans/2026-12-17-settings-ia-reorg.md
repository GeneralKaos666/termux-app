# Settings IA Reorg Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove duplicate settings controls/rows, reorganize the settings pages into clear groups, and keep a pinned global Settings search.

**Architecture:** Retain the existing Compose settings sub-pages and preference contracts. Flatten duplicate entries (Backup row in Advanced, Key layouts preview), reorganize the Appearance tabs into Terminal/Interface/Layout with one Terminal spacing section, regroup main Settings sections, and keep the search field fixed above the scrollable main list.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Robolectric Compose tests, Gradle multi-project Android app.

**Spec:** `docs/specs/2026-12-17-settings-ia-reorg-design.md`

## Global Constraints

- Preserve every stored preference key/default and `SettingsDestination` navigation contract; no migration code.
- Keep `:app` layering: UI receives state/callbacks, never touches `SharedPreferences`.
- Keep companion-app package identity and `:termux-shared` behavior unchanged.
- No new dependencies; aarch64/arm64-v8a only remains unchanged.
- Commit messages use Conventional Commits with capitalized repo types, e.g. `Changed(settings): ...`, and every commit must be signed with `git commit -S`.
- Use `./gradlew :app:testDebugUnitTest --tests ...` for targeted tests; final gates are `./gradlew test` and `./gradlew :app:lintDebug`.

## Review Focus

- Search field stays pinned and visible while the section list scrolls; typing a query keeps it responsive.
- A search result for `leaf.layout.margins` opens the Appearance **Terminal** tab and reaches the Terminal spacing block, not Layout.
- Moving Terminal spacing does not lose staged edits when switching Terminal ↔ Interface ↔ Layout tabs.
- Removing `KeyLayoutGalleryActivity` leaves no manifest entry, launch intent, or stale keyboard row.
- Removing Backup from Advanced does not remove Backup from main Settings or global search results.

---

### Task 1: Reorganize Appearance tabs and Terminal spacing

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ChromeSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/DisplaySection.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceDisplayScreenTest.kt`

**Interfaces:**
- Produces: `enum class AppearanceTab { TERMINAL, INTERFACE, LAYOUT }`.
- Produces: `AppearanceTab.INTERFACE` label via `R.string.appearance_tab_chrome` with value `"Interface"` (resource key retained for compatibility).
- Produces: `TerminalTab` receives `layout: LayoutSettings` and `onLayoutChanged: (LayoutSettings) -> Unit`.
- Produces: Terminal spacing uses existing tags `AppearanceTags.DISPLAY_MARGIN`, `"layout_margin_horizontal"`, `"layout_margin_vertical"` and anchors `leaf.display.margin`, `leaf.layout.margins`.

- [ ] **Step 1: Write/adjust failing Compose tests for the new tab and spacing placement**

In `AppearanceHubTest`, update tab references from `"Chrome"` to `"Interface"` and `AppearanceTab.CHROME` to `AppearanceTab.INTERFACE`. Add assertions:

```kotlin
@Test
fun `terminal tab owns spacing and links controls`() {
    setScreen(controller(), initialTab = AppearanceTab.TERMINAL)
    compose.onNodeWithText("Terminal spacing").performScrollTo().assertExists()
    compose.onNodeWithText("Keyboard margin adjustment").performScrollTo().assertExists()
    compose.onNodeWithText("Ask before opening links").performScrollTo().assertExists()
    compose.onNodeWithText("Terminal padding").performScrollTo().assertExists()
}

@Test
fun `layout tab no longer owns terminal margins`() {
    setScreen(controller(), initialTab = AppearanceTab.LAYOUT)
    compose.onNodeWithText("Terminal padding").assertDoesNotExist()
    compose.onNodeWithText("Follow properties").assertDoesNotExist()
}
```

In `AppearanceDisplayScreenTest`, change the tab click from `"Chrome"` to `"Interface"`; keep existing transparency range assertions.

- [ ] **Step 2: Run the Appearance tests to verify the failures**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceHubTest" --tests "com.termux.app.ui.appearance.AppearanceDisplayScreenTest"`
Expected: FAIL because `AppearanceTab.INTERFACE` and the moved Terminal blocks do not exist yet.

- [ ] **Step 3: Implement the Appearance reorg**

- Rename enum value `CHROME` to `INTERFACE`; update `AppearanceTab.labelRes()` and `AppearanceScreen` branch.
- In `AppearanceScreen.TerminalTab`, add `layout`/`onLayoutChanged` parameters and pass them from `AppearanceScreen`.
- Move the margin block from `LayoutSection` (from `TargetAnchor(targetKey, "leaf.layout.margins")` through the horizontal/vertical sliders) into `TerminalTab` after the Background controls. Add `SectionTitle(stringResource(R.string.appearance_terminal_spacing))`, keep `MarginRow` tagging `DISPLAY_MARGIN`, and keep the padding selector/sliders.
- Move the LinkActionSheet `ToggleRow` from the bottom of `AppearanceScreen` into `TerminalTab` under `SectionTitle(stringResource(R.string.appearance_links))`, with `TargetAnchor(targetKey, "leaf.display.links")`.
- Remove the old Terminal bottom `Display` and `Layout` section headings and their controls.
- In `ChromeSection`, change the transparency section heading from `R.string.termux_display_preferences_title` to `R.string.appearance_tab_interface`.
- In `LayoutSection`, remove the moved margin block, its `leaf.layout.margins` anchor, and now-unused `MarginMode`/imports.
- In `strings.xml`: set `appearance_tab_chrome` = `Interface`, `termux_display_preferences_title` = `Appearance`, `title_activity_appearance` = `Appearance`, `termux_display_preferences_summary` = `Colours, font, background, interface and layout`, `appearance_chrome_reset` = `Reset interface`, add `appearance_terminal_spacing` = `Terminal spacing`, `appearance_links` = `Links`, and rename the margin title/descriptions to “Keyboard margin adjustment” wording.

- [ ] **Step 4: Run the Appearance tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/appearance app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/appearance
git commit -S -m "Changed(settings): Reorganize appearance tabs and terminal spacing"
```

---

### Task 2: Remove duplicate Keyboard Key layouts preview

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt`
- Modify: `app/src/main/java/com/termux/app/activities/KeyboardActivity.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Delete: `app/src/main/java/com/termux/app/ui/keys/KeyLayoutGallery.kt`
- Delete: `app/src/main/java/com/termux/app/ui/keys/KeyLayoutGalleryActivity.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/KeyboardScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`

**Interfaces:**
- Produces: `KeyboardScreen(state: KeyboardState, onBack: () -> Unit)` with no `onOpenKeyLayouts`.
- Produces: `KeyboardTags.KEY_LAYOUTS`, `KeyboardTags.presetChip(page, value)`, `PRESET_PAGE1`, `PRESET_PAGE2`; `KEY_LAYOUTS` removed.
- Removes: `KeyLayoutGalleryActivity` and its manifest declaration.
- Search: `LEAF_SETTINGS` no longer contains `leaf.keyboard.key_layouts`; inline page-1/page-2 chips remain searchable through catalog/keyboard leaf entries if any.

- [ ] **Step 1: Update tests to prove the duplicate preview is gone**

In `KeyboardScreenTest`, update `KeyboardScreen(...)` calls to omit `onOpenKeyLayouts`; keep the inline page-one preset persistence test. Replace the key-layouts callback test with:

```kotlin
@Test
fun `key layouts preview row is gone`() {
    compose.setContent {
        KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {})
    }
    compose.onNodeWithText("Key layouts").assertDoesNotExist()
}
```

In `LeafSettingsTest`, add:

```kotlin
@Test
fun `key layouts leaf entry is removed`() {
    assertFalse(LEAF_SETTINGS.any { it.key == "leaf.keyboard.key_layouts" })
}
```

- [ ] **Step 2: Run targeted tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: FAIL due to removed parameter/row not yet implemented.

- [ ] **Step 3: Implement removal**

- Remove the Key layouts `SettingsLinkRow`, preceding `SettingsDivider`, `KeyboardTags.KEY_LAYOUTS`, and `onOpenKeyLayouts` parameter from `KeyboardScreen`.
- Update `KeyboardActivity` to call `KeyboardScreen(state = state, onBack = { finish() })`; remove `Intent`, `KeyLayoutGalleryActivity` imports and gallery launch; remove unused `keyboardState`/resume refresh if no longer referenced.
- Delete `KeyLayoutGallery.kt` and `KeyLayoutGalleryActivity.kt`.
- Remove the `KeyLayoutGalleryActivity` `<activity>` block from `AndroidManifest.xml`.
- Remove obsolete strings `title_activity_key_layouts`, `key_gallery_title`, `key_gallery_body`, `key_gallery_in_use`, `termux_keyboard_key_layouts_title`, `termux_keyboard_key_layouts_summary`.
- Remove `leaf.keyboard.key_layouts` from `LEAF_SETTINGS` and unused imports in `LeafSettings.kt`.

- [ ] **Step 4: Run keyboard/settings tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.KeyboardStateTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt app/src/main/java/com/termux/app/activities/KeyboardActivity.kt app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/main/AndroidManifest.xml app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/KeyboardScreenTest.kt app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt
git rm app/src/main/java/com/termux/app/ui/keys/KeyLayoutGallery.kt app/src/main/java/com/termux/app/ui/keys/KeyLayoutGalleryActivity.kt
git commit -S -m "Removed(settings): Remove duplicate keyboard layout preview"
```

---

### Task 3: Remove duplicate Backup row from Advanced

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt`
- Modify: `app/src/main/java/com/termux/app/activities/AdvancedActivity.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/AdvancedScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`

**Interfaces:**
- Produces: `AdvancedScreen(state: AdvancedState, onBack: () -> Unit)` (no `onOpenBackup`).
- Removes: `AdvancedTags.BACKUP` and the Backup card from Advanced.
- Search: `LEAF_SETTINGS` no longer contains duplicate `leaf.advanced.backup`.

- [ ] **Step 1: Update Advanced tests for the removed duplicate**

In `AdvancedScreenTest`, remove the `onOpenBackup` parameter and Backup assertions; add:

```kotlin
@Test
fun `backup row is gone from advanced`() {
    screen()
    compose.onNodeWithText("Backup & restore").assertDoesNotExist()
}
```

In `LeafSettingsTest`, add:

```kotlin
@Test
fun `backup duplicate leaf entry is removed`() {
    assertFalse(LEAF_SETTINGS.any { it.key == "leaf.advanced.backup" })
}
```

- [ ] **Step 2: Run targeted tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: FAIL while the Backup row/callback still exist.

- [ ] **Step 3: Implement removal**

- Remove `onOpenBackup` from `AdvancedScreen` and the Backup `SettingsGroup`/`SettingsLinkRow` block; remove `AdvancedTags.BACKUP` and now-unused imports/`onOpenBackup` plumbing in `AdvancedActivity`.
- Remove `leaf.advanced.backup` from `LEAF_SETTINGS` and unused `BackupActivity` import.
- Update `termux_advanced_preferences_summary` to `Logging and notifications`.

- [ ] **Step 4: Run Advanced tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.AdvancedStateTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt app/src/main/java/com/termux/app/activities/AdvancedActivity.kt app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/AdvancedScreenTest.kt app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt
git commit -S -m "Changed(settings): Remove duplicate backup entry from advanced"
```

---

### Task 4: Reorganize main Settings, pin global search, and update tab routing

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsCatalog.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsCatalogTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`

**Interfaces:**
- Produces: `settingsCatalog(plugins)` section order `Appearance, Input, System, Data, Companion apps, About`.
- Produces: `appearanceTabFor(key)` maps `leaf.chrome.*` → `AppearanceTab.INTERFACE`, `leaf.layout.margins` → `AppearanceTab.TERMINAL`, other `leaf.layout.*` → `AppearanceTab.LAYOUT`, default → `TERMINAL`.
- Produces: `SettingsScreen` renders `OutlinedTextField` with tag `SettingsTags.SEARCH` outside the scrollable list, pinned above the sections/results.
- Produces: `LEAF_SETTINGS` drops `leaf.display.snippets` and adds `leaf.display.links`.

- [ ] **Step 1: Update failure tests**

Update `SettingsCatalogTest` expected section headers and row keys:

```kotlin
listOf(
    R.string.settings_section_appearance,
    R.string.settings_section_input,
    R.string.settings_section_system,
    R.string.settings_section_data,
    R.string.settings_section_companions,
    R.string.settings_section_about,
)
```

and assert rows: `[display]`, `[keyboard, snippets]`, `[termux_float, advanced]`, `[backup]`, `[about, donate]`.

In `SettingsScreenTest`, update row-tag list to the new order and add:

```kotlin
@Test
fun `search stays pinned above the scrolling list`() {
    screen(state())
    val searchBottom = compose.onNodeWithTag(SettingsTags.SEARCH).getUnclippedBoundsInRoot().bottom
    val firstRowTop = compose.onNodeWithTag(SettingsTags.row("display")).getUnclippedBoundsInRoot().top
    assertTrue(searchBottom <= firstRowTop)
    compose.onNodeWithTag(SettingsTags.row("donate")).performScrollTo()
    compose.onNodeWithTag(SettingsTags.SEARCH).assertIsDisplayed()
}
```

In `SettingsActivityTargetsTest`, assert `appearanceTabFor("leaf.chrome.mode") == AppearanceTab.INTERFACE`, `appearanceTabFor("leaf.layout.margins") == AppearanceTab.TERMINAL`, and `leaf.display.font_size`/`leaf.display.links` → `TERMINAL`.

In `LeafSettingsTest`, assert `leaf.display.snippets` is absent and `leaf.display.links` is present with target `AppearanceActivity` / summary Appearance.

- [ ] **Step 2: Run targeted tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsCatalogTest" --tests "com.termux.app.ui.settings.SettingsScreenTest" --tests "com.termux.app.activities.SettingsActivityTargetsTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: FAIL.

- [ ] **Step 3: Implement main Settings reorg**

- In `SettingsCatalog.kt`, build sections in the new order and move `snippets` to Input, `termux_float` to System, remove no-longer-duplicated placement; add string `settings_section_system` = `System`.
- In `SettingsScreen.kt`, wrap content in a non-scrolling `Column` with the search `OutlinedTextField` first, then `SettingsScrollColumn(Modifier.weight(1f))` for results/sections. Preserve query `rememberSaveable` and existing result group/section tags.
- In `LeafSettings.kt`, remove `leaf.display.snippets`, add `leaf.display.links` using `R.string.termux_terminal_view_link_action_sheet_title`, and update summaries to the renamed Appearance title.
- In `SettingsActivity.kt`, update `appearanceTabFor(key)` for `leaf.layout.margins` special case and `leaf.chrome.*` → `AppearanceTab.INTERFACE`.
- Add `settings_section_system` = `System` in `strings.xml`; the Task 1 Appearance titles/summaries remain as implemented.

- [ ] **Step 4: Run settings/search tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.*" --tests "com.termux.app.activities.SettingsActivityTargetsTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/SettingsCatalog.kt app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/main/java/com/termux/app/activities/SettingsActivity.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/SettingsCatalogTest.kt app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt
git commit -S -m "Changed(settings): Reorganize main settings and pin global search"
```

---

### Task 5: Final docs, full verification, and commit

**Files:**
- Modify: `docs/specs/2026-12-17-settings-ia-reorg-design.md` (mark reviewed/approved)
- Modify: `docs/specs/2026-12-12-settings-consolidation-and-chrome-surfaces-design.md` (note IA supersession by new spec)
- Add: `docs/plans/2026-12-17-settings-ia-reorg.md` (this plan)

**Interfaces:**
- Consumes all prior tasks; produces no new runtime interfaces.

- [ ] **Step 1: Update spec statuses**

Update the new spec status to approved and add a status note to the 2026-12-12 spec that its settings IA section is superseded while chrome surfaces remain.

- [ ] **Step 2: Run full unit tests**

Run: `./gradlew test --console=plain`
Expected: `BUILD SUCCESSFUL` for all four modules.

- [ ] **Step 3: Run app lint**

Run: `./gradlew :app:lintDebug --console=plain`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit docs**

```bash
git add docs/specs/2026-12-17-settings-ia-reorg-design.md docs/specs/2026-12-12-settings-consolidation-and-chrome-surfaces-design.md docs/plans/2026-12-17-settings-ia-reorg.md
git commit -S -m "Changed(settings): Document settings IA reorganization"
```

- [ ] **Step 5: Verify working tree and signature**

Run: `git status --porcelain`, `git diff --check`, `git log -1 --show-signature --format='%h %G?'`.
Expected: clean tree after commit; signature `G`.
