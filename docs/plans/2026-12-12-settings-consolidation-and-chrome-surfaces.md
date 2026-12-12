# Settings Consolidation and Chrome Surfaces Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the two-level XML settings stack with one Compose Settings screen and make every remaining legacy surface follow the chrome palette instead of fixed black.

**Architecture:** `SettingsActivity` becomes a Compose composition root that renders a declarative catalog (`domain/settings/SettingsCatalog.kt`), hosts plugin screens in-process, and maps `SettingsTarget` to intents. A new additive `:termux-shared` theme bridge (`TermuxThemeProvider`) lets `ReportActivity`, `TextIOActivity` and framework dialogs receive the runtime chrome palette. Secondary screens paint `surfaceContainerHigh` instead of the raw scheme background.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Robolectric + Compose UI test, JUnit 4, `:termux-shared` Java (published, `enableKotlin = false`), Gradle.

**Spec:** `docs/specs/2026-12-12-settings-consolidation-and-chrome-surfaces-design.md`

## Global Constraints

- JDK 21 for all Gradle commands; do not change the toolchain pins.
- aarch64 only; never add another ABI.
- Commit messages use the capitalized Conventional Commit types (`Added`, `Changed`, `Removed`, `Fixed`, `Security`); every commit is GPG-signed (`git commit -S`, verify with `git verify-commit HEAD`).
- `LayeringTest` rules: `domain` may not import `android.`, `androidx.`, `com.termux.app.ui.`, `com.termux.app.data.`, `com.termux.app.terminal.`, `com.termux.app.activities.`; `ui` may not import `com.termux.app.settings.`, `com.termux.app.activities.`, `com.termux.app.terminal.`, `TermuxAppSharedPreferences`, or call `getSharedPreferences(`; `data` may not import Compose.
- `:termux-shared` is published and has Kotlin disabled: new shared code is Java, additive only, and existing method signatures stay unchanged.
- Frozen preference keys keep resolving; no migration code, no package identity change, no ABI change.
- Settings rows keep the 2026-12-11 dialog rule: local selection, OK commits, Cancel reverts.
- Gate before finishing: `./gradlew test`, `./gradlew :app:lintDebug`, `./gradlew :app:assembleDebug`.

## Review Focus

1. Report opened while chrome is in light mode: body, code blocks, links and toolbar must be readable. Pinned in Task 5.
2. Palette changes while a report is open: repaint on resume, no crash or stale white-on-white. Pinned in Task 5.
3. Companion app missing or its preferences unavailable: plugin row hidden and an open plugin screen stays disabled instead of crashing. Pinned in Tasks 2 and 3.
4. Settings search: blank query, case differences, and rows hidden by availability must behave; results must navigate with the Appearance tab extra. Pinned in Task 3.
5. “Save file” dialog under light chrome: surface, input text and buttons readable. Pinned in Task 5.

---

### Task 1: Domain catalog and search model

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/settings/SettingsIndex.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Create: `app/src/main/java/com/termux/app/domain/settings/SettingsCatalog.kt`
- Test: `app/src/test/java/com/termux/app/domain/settings/SettingsIndexTest.kt`
- Test: `app/src/test/java/com/termux/app/domain/settings/SettingsCatalogTest.kt`

**Interfaces:**
- Consumes: existing `filterSettings(entries, query)`.
- Produces:
  ```kotlin
  enum class PluginKind { API, TASKER, WIDGET }
  enum class SettingsDestination { APPEARANCE, SNIPPETS, KEYBOARD, ADVANCED, BACKUP, FLOAT, ABOUT, DONATE }
  sealed interface SettingsTarget {
      data class Activity(val type: Class<*>) : SettingsTarget
      data class Destination(val kind: SettingsDestination) : SettingsTarget
      data class Plugin(val kind: PluginKind) : SettingsTarget
  }
  data class SettingsEntry(val key: String, val title: String, val summary: String, val target: SettingsTarget? = null)
  data class SettingsCatalogRow(val key: String, val titleRes: Int, val summaryRes: Int, val target: SettingsTarget?)
  data class SettingsSection(val headerRes: Int, val rows: List<SettingsCatalogRow>)
  fun settingsCatalog(plugins: Set<PluginKind>): List<SettingsSection>
  ```

- [ ] **Step 1: Write the failing catalog test**

```kotlin
class SettingsCatalogTest {
    @Test fun `sections are appearance input advanced data companions about`() = Unit
    @Test fun `plugin rows follow the installed set`() = Unit
    @Test fun `every catalog key is unique`() = Unit
}
```
Fill assertions: section header order `[R.string.settings_section_appearance, R.string.settings_section_input, R.string.settings_section_advanced, R.string.settings_section_data, R.string.settings_section_companions, R.string.settings_section_about]`; row keys per section `display, snippets | keyboard | advanced | backup | termux_api… | about, donate`; `settingsCatalog(setOf(PluginKind.API))` contains only `termux_api`; `settingsCatalog(emptySet())` has no companion row; all emitted keys distinct.

- [ ] **Step 2: Run it to fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.settings.SettingsCatalogTest"`
Expected: FAIL/compile error — `settingsCatalog` unresolved.

- [ ] **Step 3: Implement the model**

Add `PluginKind`, `SettingsDestination`, the two new `SettingsTarget` variants, `SettingsCatalogRow`, `SettingsSection`, and `settingsCatalog` in `SettingsCatalog.kt`. Remove `fragment` from `SettingsEntry` and update `LeafSettings.leafSettings` to construct entries without it.

- [ ] **Step 4: Update existing search tests**

Remove the `fragment =` arguments from `SettingsIndexTest.kt`; keep the six matching assertions unchanged. Search must still match title and summary case-insensitively and return every row for a blank query.

- [ ] **Step 5: Run the domain tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.settings.*" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/settings app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/test/java/com/termux/app/domain/settings
git commit -S -m "Added(settings): Add the declarative settings catalog"
```

---

### Task 2: Plugin preferences, plugin screen, shared log-level control

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/settings/PluginPreferences.kt`
- Create: `app/src/main/java/com/termux/app/data/settings/AndroidPluginPreferences.kt`
- Create: `app/src/main/java/com/termux/app/ui/settings/PluginSettingsState.kt`
- Create: `app/src/main/java/com/termux/app/ui/settings/LogLevelControl.kt`
- Create: `app/src/main/java/com/termux/app/ui/settings/PluginSettingsScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt`
- Test: `app/src/test/java/com/termux/app/domain/settings/FakePluginPreferences.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/PluginSettingsStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/PluginSettingsScreenTest.kt`

**Interfaces:**
- Consumes: `PluginKind`, `LogLevels` (`VALUES`, `DEFAULT`), `Logger.getLogLevelLabel`.
- Produces:
  ```kotlin
  interface PluginPreferences { fun getLogLevel(): Int; fun setLogLevel(level: Int) }

  class AndroidPluginPreferences(context: Context) {
      fun available(): Set<PluginKind>
      fun preferences(kind: PluginKind): PluginPreferences?
  }

  class PluginSettingsState(kind: PluginKind, private val preferences: PluginPreferences?) {
      var logLevel: Int          // Compose state, private set
      fun chooseLogLevel(value: Int)
  }

  @Composable internal fun PluginSettingsScreen(state: PluginSettingsState, onBack: () -> Unit)
  @Composable internal fun LogLevelRow(value: Int, label: (Int) -> String, onClick: () -> Unit, modifier: Modifier = Modifier)
  @Composable internal fun LogLevelDialog(selected: Int, label: (Int) -> String, onConfirm: (Int) -> Unit, onDismiss: () -> Unit)
  object PluginSettingsTags { const val BACK = "plugin_settings_back"; const val LOG_LEVEL = "plugin_settings_log_level"; fun option(value: Int) = "plugin_settings_log_level_$value" }
  ```

- [ ] **Step 1: Write failing state tests**

```kotlin
@Test fun `a null preferences object reports the default level and ignores writes`() {
    val state = PluginSettingsState(PluginKind.API, null)
    assertEquals(LogLevels.DEFAULT, state.logLevel)
    state.chooseLogLevel(LogLevels.VALUES.last())
    assertEquals(LogLevels.DEFAULT, state.logLevel)
}
@Test fun `choosing a level writes through`() {
    val prefs = FakePluginPreferences(level = LogLevels.DEFAULT)
    val state = PluginSettingsState(PluginKind.API, prefs)
    state.chooseLogLevel(LogLevels.VALUES.last())
    assertEquals(LogLevels.VALUES.last(), state.logLevel)
    assertEquals(LogLevels.VALUES.last(), prefs.written)
}
```

- [ ] **Step 2: Run to fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.PluginSettingsStateTest"`
Expected: FAIL — unresolved `PluginSettingsState`.

- [ ] **Step 3: Implement prefs, state, and the moved log-level controls**

`AndroidPluginPreferences.available()` returns the kinds whose `TermuxAPI/Tasker/WidgetAppSharedPreferences.build(context, false)` is non-null. `preferences(kind)` wraps the same instance and surfaces `getLogLevel()` / `setLogLevel(level)`. Move `LogLevelRow` and `LogLevelDialog` out of `AdvancedScreen.kt` unchanged in behavior; `AdvancedScreen` imports them and keeps `AdvancedTags.logLevelOption` for its tests.

- [ ] **Step 4: Write the failing screen test**

```kotlin
@Test fun `plugin screen shows the title, level row and back`() {
    compose.setContent {
        PluginSettingsScreen(PluginSettingsState(PluginKind.API, FakePluginPreferences()), onBack = {})
    }
    compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).assertExists()
    compose.onNodeWithTag(PluginSettingsTags.BACK).assertExists()
}
@Test fun `cancel keeps the old level and ok commits`() { /* open dialog, cancel -> level unchanged; reopen, pick last option, ok -> level written */ }
```

- [ ] **Step 5: Implement `PluginSettingsScreen`**

`ScreenScaffold` title comes from a per-kind string (`termux_api_preferences_title`, `termux_tasker_preferences_title`, `termux_widget_preferences_title`), plus the Logging header and the log-level row. The dialog is the moved `LogLevelDialog`; OK commits, Cancel reverts, and a null preferences object renders the row but `chooseLogLevel` is a no-op.

- [ ] **Step 6: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.PluginSettings*" --tests "com.termux.app.ui.settings.AdvancedScreenTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/settings/PluginPreferences.kt app/src/main/java/com/termux/app/data/settings/AndroidPluginPreferences.kt app/src/main/java/com/termux/app/ui/settings app/src/test/java/com/termux/app/ui/settings app/src/test/java/com/termux/app/domain/settings/FakePluginPreferences.kt
git commit -S -m "Added(settings): Add Compose plugin settings screens"
```

---

### Task 3: Compose Settings screen, host, and XML removal

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/settings/SettingsState.kt`
- Create: `app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Delete: the eight `res/xml` preference files, `res/layout/activity_settings.xml`, the five fragment classes, three debug fragments and their data stores, `LogLevelPreference.kt`, `LogLevelPreferenceDataStore.kt`, `ThemedPreferenceFragment.kt`, `PreferenceTheming.kt`, `settings/SettingsIndexBuilder.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/SettingsActivityTest.kt` (replaces `SettingsActivityThemeTest`)
- Delete tests: `PreferenceThemingTest.kt`, `SettingsIndexBuilderTest.kt`, `SettingsPreferencesXmlTest.kt`, `LogLevelPreferenceTest.kt`

**Interfaces:**
- Consumes: Task 1 catalog, Task 2 `AndroidPluginPreferences`/`PluginSettingsScreen`/`PluginSettingsState`, `ShellDialogTheming`, `shellColors`.
- Produces:
  ```kotlin
  class SettingsState(
      val plugins: Set<PluginKind>,
      val showDonate: Boolean,
      val searchEntries: List<SettingsEntry>,
  ) {
      var query: String            // Compose state
      fun matches(): List<SettingsEntry>  // filterSettings(searchEntries, query)
  }

  @Composable internal fun SettingsScreen(
      state: SettingsState,
      sections: List<SettingsSection>,
      onNavigate: (SettingsTarget) -> Unit,
      onBack: () -> Unit,
  )
  object SettingsTags { const val SEARCH = "settings_search"; const val BACK = "settings_back"; fun row(key: String) = "settings_row_$key" }
  ```

- [ ] **Step 1: Add section strings**

In `values/strings.xml`: `settings_section_appearance` = “Appearance”, `settings_section_input` = “Input”, `settings_section_advanced` = “Advanced”, `settings_section_data` = “Data”, `settings_section_companions` = “Companion apps”, `settings_section_about` = “About”.

- [ ] **Step 2: Write the failing screen tests**

```kotlin
@Test fun `main list renders every section and row`() { /* assert node text for Display, Snippets, Keyboard, Advanced, Backup, About, Donate */ }
@Test fun `an absent plugin contributes no row`() { /* plugins = emptySet(), assert no Termux:API row */ }
@Test fun `search narrows to matching rows and blank restores every row`() { /* type "font", assert a leaf row; clear, assert Display returns */ }
@Test fun `clicking a row carries its target`() { /* onNavigate captures SettingsTarget.Destination(APPEARANCE) and SettingsTarget.Plugin(API) */ }
@Test fun `donate row is hidden when showDonate is false`() = Unit
```

- [ ] **Step 3: Run to fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsScreenTest"`
Expected: FAIL — unresolved `SettingsScreen`/`SettingsState`.

- [ ] **Step 4: Implement `SettingsState` and `SettingsScreen`**

`SettingsScreen` renders `ScreenScaffold(title = R.string.termux_settings, onBack)` with a `TextField` carrying `SettingsTags.SEARCH`, then sections from `sections` unless `state.query` is non-blank, in which case it renders `state.matches()` as one list. Rows call `onNavigate(row.target)`; a row with a null target is not clickable. Each row carries `SettingsTags.row(key)`; each section header uses its `headerRes`.

- [ ] **Step 5: Rewrite `SettingsActivity`**

Composition root work only:
1. Build `AndroidPluginPreferences(this)`, `SettingsState(plugins, showDonate, searchEntries)`. `searchEntries` = catalog rows resolved with `getString` plus `leafSettings { getString(it) }`.
2. `showDonate` = existing `PackageUtils.getSigningCertificateSHA256DigestForPackage` + `TermuxUtils.getAPKRelease` check.
3. `setContent { TermuxShellTheme { ... } }`, internal `var pluginScreen by remember { mutableStateOf<PluginKind?>(null) }`.
4. Map targets: `Destination` to the corresponding activity intent (`About` builds the existing `ReportInfo` and calls `ReportActivity.startReportActivity`, `Donate` calls `ShareUtils.openUrl`, `Float` starts `TermuxService.ACTION_TOGGLE_FLOAT`); `Plugin` sets `pluginScreen`; `Activity` starts the intent and forwards `AppearanceActivity.EXTRA_INITIAL_TAB` for keys starting `leaf.chrome.`/`leaf.layout.`.
5. Back: `OnBackPressedDispatcher` pops `pluginScreen` before finishing.
6. Remove the fragment transaction, toolbar helper, `applyShellBackground`, and `R.layout.activity_settings`.

- [ ] **Step 6: Delete the XML stack and update the manifest**

Delete every file listed under Files above. Change `SettingsActivity`'s manifest theme to `@style/Theme.TermuxSecondaryActivity`. Remove the `Theme.TermuxSettingsActivity` style if nothing else uses it.

- [ ] **Step 7: Write the failing activity test**

```kotlin
@Test fun `activity installs the Compose settings host`() {
    val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
    shadowOf(Looper.getMainLooper()).idle()
    val content = controller.get().findViewById<ViewGroup>(android.R.id.content)
    assertTrue(content.getChildAt(0) is ComposeView)
}
@Test fun `the old xml screens are gone`() { /* resource identifiers for root/hub/plugin xml must be 0 */ }
```

- [ ] **Step 8: Run the settings tests and the layering test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsScreenTest" --tests "com.termux.app.activities.SettingsActivityTest" --tests "com.termux.app.LayeringTest"`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add -A app/src/main app/src/test
git commit -S -m "Changed(settings): Replace the XML settings stack with one Compose screen"
```

---

### Task 4: Shared theme bridge and app registration

**Files:**
- Create: `termux-shared/src/main/java/com/termux/shared/theme/TermuxThemeColors.java`
- Create: `termux-shared/src/main/java/com/termux/shared/theme/TermuxThemeProvider.java`
- Create: `app/src/main/java/com/termux/app/ui/theme/TermuxThemeBridge.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt` (add `surfaceVariant` to `ShellColors`)
- Modify: `app/src/main/java/com/termux/app/TermuxApplication.kt`
- Test: `termux-shared/src/test/java/com/termux/shared/theme/TermuxThemeProviderTest.java`
- Test: `app/src/test/java/com/termux/app/ui/theme/TermuxThemeBridgeTest.kt`

**Interfaces:**
- Consumes: `ShellColors` and `CustomizationRepository.state` in `:app`.
- Produces:
  ```java
  public final class TermuxThemeColors {
      public final int background, surface, surfaceContainerHigh, onBackground, onSurface, onSurfaceVariant, primary;
      public TermuxThemeColors(int background, int surface, int surfaceContainerHigh, int onBackground,
                               int onSurface, int onSurfaceVariant, int primary);
  }
  public final class TermuxThemeProvider {
      public interface Listener { void onTermuxThemeChanged(TermuxThemeColors colors); }
      public static void setColors(TermuxThemeColors colors);   // thread-safe
      public static TermuxThemeColors getColors();               // null until registered
      public static void addListener(Listener listener);
      public static void removeListener(Listener listener);
  }
  ```
  Kotlin app-side: `fun TermuxThemeColors(colors: ShellColors): TermuxThemeColors`, `fun installTermuxThemeBridge(repository: CustomizationRepository)`.

- [ ] **Step 1: Write the failing shared provider test**

```java
@Test public void colorsDefaultToNull() { assertNull(TermuxThemeProvider.getColors()); }
@Test public void listenersReceiveTheNewColorsAndCanBeRemoved() { /* one listener sees the color once; after remove, next setColors does not call it */ }
```

- [ ] **Step 2: Run it to fail**

Run: `./gradlew :termux-shared:test --tests "com.termux.shared.theme.TermuxThemeProviderTest"`
Expected: FAIL — unresolved classes.

- [ ] **Step 3: Implement the Java bridge**

Immutable colors, `synchronized` static setter that copies the listener list before dispatch, listener add/remove, and no Android imports in `TermuxThemeProvider`. Keep the old `ThemeUtils` untouched.

- [ ] **Step 4: Implement the app adapter and register it**

`TermuxThemeBridge.kt` converts `ShellColors` (`surfaceVariant` becomes `surfaceContainerHigh`) and installs a collector on `repository.state` with `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`. Call `installTermuxThemeBridge(customizationRepository)` from `TermuxApplication.onCreate` immediately after `CustomizationProvider.repository = customizationRepository`; the first emission must set colors before the first activity starts.

- [ ] **Step 5: Write the failing mapping test**

```kotlin
@Test fun `shell colors map every role into the shared palette`() { /* assert each field equals the ShellColors input */ }
```

- [ ] **Step 6: Run the bridge tests**

Run: `./gradlew :termux-shared:test --tests "com.termux.shared.theme.*"` and `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.TermuxThemeBridgeTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add termux-shared/src/main/java/com/termux/shared/theme termux-shared/src/test/java/com/termux/shared/theme app/src/main/java/com/termux/app/ui/theme/TermuxThemeBridge.kt app/src/main/java/com/termux/app/TermuxApplication.kt app/src/test/java/com/termux/app/ui/theme/TermuxThemeBridgeTest.kt
git commit -S -m "Added(theme): Share the chrome palette with termux-shared activities"
```

---

### Task 5: Report, TextIO and FileReceiver surfaces

**Files:**
- Create: `termux-shared/src/main/java/com/termux/shared/theme/TermuxActivityTheming.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/activities/ReportActivity.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/activities/TextIOActivity.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/markdown/MarkdownUtils.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/interact/MessageDialogUtils.java`
- Modify: `app/src/main/java/com/termux/app/api/file/FileReceiverActivity.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxInstaller.kt`
- Test: `app/src/test/java/com/termux/app/activities/ReportActivityThemeTest.kt`
- Test: `app/src/test/java/com/termux/app/api/file/FileReceiverThemeTest.kt`

**Interfaces:**
- Consumes: `TermuxThemeProvider` (Task 4), `ShellDialogTheming.apply(dialog, colors, flatBackground = true)`, `shellColors`.
- Produces: `TermuxActivityTheming.apply(Activity activity, Toolbar toolbar, TermuxThemeColors colors)` and `TermuxActivityTheming.applyDialog(Dialog dialog, TermuxThemeColors colors)`; `MarkdownUtils.getRecyclerMarkwonBuilder(Context context, Integer linkColor)` (old one-arg method delegates with `null`).

- [ ] **Step 1: Write the failing ReportActivity test**

```kotlin
@Test fun `report window and toolbar follow the registered palette`() {
    val colors = TermuxThemeColors(0xFF101820.toInt(), 0xFF16212B.toInt(), 0xFF1C2A36.toInt(),
        0xFFE6EDF3.toInt(), 0xFFE6EDF3.toInt(), 0xFFAAB6C0.toInt(), 0xFF7AA2F7.toInt())
    TermuxThemeProvider.setColors(colors)
    val controller = Robolectric.buildActivity(ReportActivity::class.java,
        ReportActivity.newInstance(context, ReportInfo("About", "Hello")).contentIntent.also { it.setClass(context, ReportActivity::class.java) }).setup()
    shadowOf(Looper.getMainLooper()).idle()
    val activity = controller.get()
    assertEquals(colors.background, shadowOf(activity.window).background?.let { (it as ColorDrawable).color })
}
```
Use the actual `ReportInfo` constructor available in this repo; assert window background plus toolbar title color.

- [ ] **Step 2: Run to fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.ReportActivityThemeTest"`
Expected: FAIL — background stays the theme black.

- [ ] **Step 3: Implement activity theming and apply it**

`TermuxActivityTheming.apply` sets the window background, `android:statusBarColor`, toolbar background/title/nav/overflow tints, and `android:textColorPrimary`/`Secondary` through the theme where possible. `applyDialog(Dialog, TermuxThemeColors)` is the shared-module equivalent of `ShellDialogTheming.apply(..., flatBackground = true)`. `ReportActivity` and `TextIOActivity` call it in `onCreate` and `onResume` when `getColors() != null`, and add/remove a `TermuxThemeProvider.Listener` in `onStart`/`onStop` that repaints the attached views. `ReportActivity` also tints every `TextView` attached to its `RecyclerView` with `onBackground` (child attach listener) and passes `primary` as the Markwon link color via the new overload. `MessageDialogUtils.showMessage` applies `applyDialog` to the dialog it creates, so crash/bootstrap messages follow the palette.

Add a second failing test in `ReportActivityThemeTest`: set palette A, launch the report, resume with palette B, and assert the toolbar title and body text colors changed without the activity finishing. Run it alongside the first test before implementing, so both fail.

- [ ] **Step 4: Write the failing FileReceiver dialog test**

```kotlin
@Test fun `save file dialog uses the chrome surface`() {
    val colors = TermuxThemeColors(0xFF101820.toInt(), 0xFF16212B.toInt(), 0xFF1C2A36.toInt(),
        0xFFE6EDF3.toInt(), 0xFFE6EDF3.toInt(), 0xFFAAB6C0.toInt(), 0xFF7AA2F7.toInt())
    TermuxThemeProvider.setColors(colors)
    val controller = Robolectric.buildActivity(FileReceiverActivity::class.java).setup()
    controller.get().promptNameAndSave(ByteArrayInputStream(ByteArray(1)), "a.txt")
    shadowOf(Looper.getMainLooper()).idle()
    val dialog = ShadowDialog.getLatestDialog()
    assertEquals(colors.surface, (dialog.window!!.decorView.background as ColorDrawable).color)
}
```

- [ ] **Step 5: Theme the dialogs and activity**

In `FileReceiverActivity`, theme the window from `shellColors(this)` before showing content and pass each `TextInputDialogUtils.textInputDialog` result through `ShellDialogTheming.apply(dialog, shellColors(this), flatBackground = true)`. Theme the bootstrap-error `MaterialAlertDialogBuilder` in `TermuxInstaller.kt` the same way.

- [ ] **Step 6: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.ReportActivityThemeTest" --tests "com.termux.app.api.file.FileReceiverThemeTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add termux-shared/src/main/java/com/termux/shared app/src/main/java/com/termux/app/api/file/FileReceiverActivity.kt app/src/test/java/com/termux/app
git commit -S -m "Fixed(ui): Theme the report, text and file-receiver surfaces"
```

---

### Task 6: Lifted backdrop and neutral fallback themes

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/ScreenScaffold.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt` (repaint the activity window with `surfaceContainerHigh`)
- Modify: `app/src/main/res/values/themes.xml`
- Test: `app/src/test/java/com/termux/app/ui/ScreenScaffoldBackdropTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/ThemeFallbackTest.kt`

**Interfaces:**
- Consumes: Task 4 bridge, `shellColors`.
- Produces: no new public API; `ScreenScaffold` page color becomes `MaterialTheme.colorScheme.surfaceContainerHigh`.

- [ ] **Step 1: Write the failing backdrop test**

```kotlin
@Test fun `the scaffold page uses the lifted container role`() {
    var page: Color? = null
    compose.setContent { MaterialTheme { page = MaterialTheme.colorScheme.surfaceContainerHigh } }
    // Build the same scheme ChromeScheme produces, then assert ScreenScaffold's background role
    // via a test-only Box that reports the color it receives from the shared helper.
}
```
Introduce `internal fun secondaryScreenBackdrop(scheme: ColorScheme): Color = scheme.surfaceContainerHigh` in `ScreenScaffold.kt` and assert the helper returns `surfaceContainerHigh`, not `background`.

- [ ] **Step 2: Run to fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.ScreenScaffoldBackdropTest"`
Expected: FAIL — helper unresolved.

- [ ] **Step 3: Implement the backdrop**

Change `ScreenScaffold`'s `.background(MaterialTheme.colorScheme.background)` to `secondaryScreenBackdrop(MaterialTheme.colorScheme)`. In `TermuxShellTheme`, after the scheme is built, set the activity window background to `scheme.surfaceContainerHigh.toArgb()` and keep status-bar icons light.

- [ ] **Step 4: Write the failing fallback test**

```kotlin
@Test fun `report and dialog fallbacks are not pure black`() {
    val context = RuntimeEnvironment.getApplication()
    val report = context.obtainStyledAttributes(R.style.Theme_TermuxReportActivity, intArrayOf(android.R.attr.windowBackground))
    assertNotEquals(Color.BLACK, report.getColor(0, Color.BLACK))
}
```
Repeat for `Theme.TermuxDialog.Framework`.

- [ ] **Step 5: Change the fallback themes**

`Theme.TermuxReportActivity`: window background `#101014`, text `#ECECEC`, secondary `#BDBDBD`. `Theme.TermuxDialog.Framework`: window background `#1A1A1E`, text `#ECECEC`. Leave the runtime palette as the final authority.

- [ ] **Step 6: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.ScreenScaffold*" --tests "com.termux.app.activities.ThemeFallbackTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/ui app/src/main/res/values/themes.xml app/src/test/java/com/termux/app
git commit -S -m "Changed(ui): Lift secondary screens onto the chrome surface"
```

---

### Task 7: Docs, ledger, full verification

**Files:**
- Modify: `docs/specs/2026-12-09-settings-consolidation-design.md` (status: superseded)
- Modify: `docs/specs/2026-12-10-customization-design.md` (XML settings host is gone)
- Modify: `docs/ledger/outstanding-work.md`
- Modify: `docs/ledger/manual-checks.md`

**Interfaces:** none.

- [ ] **Step 1: Update the specs and ledger**

Mark the 2026-12-09 spec superseded. Replace the customization spec’s “XML Settings host” acceptance with “the Compose Settings screen and the theme bridge”. Add a done entry with the commit range and the new spec/plan links to `outstanding-work.md`; add a manual-check entry for fresh install under Tokyo Night, dynamic colour and light mode covering Settings, plugin screens, search, About/Report, Save file, rename, every secondary screen and predictive back.

- [ ] **Step 2: Run the full gate**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL, all four modules.

Run: `./gradlew :app:lintDebug`
Expected: BUILD SUCCESSFUL, no new errors.

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/termux-app_apt-android-7-debug_arm64-v8a.apk` exists.

- [ ] **Step 3: Verify no XML preference stack remains**

Run: `find app/src/main -path "*fragments/settings*" -o -name "*preferences.xml" -o -name "activity_settings.xml"`
Expected: no output.

Run: `grep -rn "settingsIndex(\|ThemedPreferenceFragment\|PreferenceTheming" app/src/main app/src/test`
Expected: no output.

- [ ] **Step 4: Commit the docs**

```bash
git add docs
git commit -S -m "Changed(docs): Record the settings consolidation and chrome surfaces"
```
