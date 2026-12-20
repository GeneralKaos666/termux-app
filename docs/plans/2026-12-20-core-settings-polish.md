# Core Settings Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bring the main Settings hub, Keyboard, Advanced and companion-plugin screens into the Appearance visual language with clearer copy, live Keyboard/Advanced hub summaries, better search feedback and explicit action/unavailable states.

**Architecture:** Shared `SettingsComponents` carry the Appearance-aligned card system; `SettingsState` holds two Compose-observable summary strings refreshed by `SettingsActivity` from existing preference wrappers; screens stay immediate-save Compose views with no preference access. Search, catalog keys, destinations and stored preferences remain unchanged.

**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Robolectric Compose UI tests, Gradle 9, Android SDK 37.

**Spec:** `docs/specs/2026-12-20-core-settings-polish-design.md`

## Global Constraints

- Keep all stored preference keys, defaults, row keys, section order, destinations and search-index entries unchanged.
- Keyboard, Advanced and plugin screens continue to save immediately; no Apply model.
- UI layer must not import activities/services or touch `SharedPreferences`; `LayeringTest` must stay green.
- Scope is limited to Settings hub, Keyboard, Advanced and plugin settings; do not touch Appearance, Backup, Snippets, About or Donate screens.
- Use the exact copy from the spec.
- Every commit is GPG-signed (`git commit -S -m "..."`) and verified (`git verify-commit HEAD`).
- Repo commit types are capitalized: `Added`, `Changed`, `Fixed`, etc.

## Review Focus

- Returning from Keyboard or Advanced after changing a value must refresh the hub summary; stale summaries after `onResume` break the main value of the feature. Pinned by `SettingsActivityTest > returning to the activity refreshes hub summaries`.
- Whitespace-only search must behave like a blank query for list contents, while the clear button remains available. Pinned by `SettingsScreenTest > whitespace query keeps the grouped list and clear button`.
- Floating terminal must still be a direct action in search results, show `Toggle` rather than a chevron, and navigate/toggle once. Pinned by `SettingsScreenTest > floating terminal row is a toggle action`.
- A missing companion app must show the notice, keep the dimmed unavailable value and never open the picker. Pinned by `PluginSettingsScreenTest > missing companion shows notice and blocks the picker`.
- Clearing search must restore every grouped section and keep the field focused; clearing must not leave a hidden count or partial result list. Pinned by `SettingsScreenTest > clear button empties search and restores the grouped list`.

---

### Task 1: Restyle shared Settings components

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsComponents.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellIcons.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsComponentsTest.kt`

**Interfaces:**
- Consumes: existing `SettingsGroup`, `SettingsDivider`, `SettingsScrollColumn`, `SettingsSectionHeader`, `SettingsLinkRow`, `SettingsSwitchRow`, `SettingsRowText`.
- Produces:
  - `internal fun SettingsScreenIntro(text: String, modifier: Modifier = Modifier)`
  - `internal fun SettingsNotice(text: String, modifier: Modifier = Modifier)`
  - `SettingsLinkRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, summary: String = "", testTag: String, trailingAction: String? = null)`
  - `ShellIcons.Search: ImageVector`

- [ ] **Step 1: Write failing component tests**

Add to `SettingsComponentsTest.kt`:

```kotlin
@Test
fun `a link row with a trailing action replaces the chevron`() {
    var clicked = false
    compose.setContent {
        TermuxShellTheme {
            SettingsGroup {
                SettingsLinkRow(
                    title = "Floating terminal",
                    summary = "Open or close the floating terminal window.",
                    onClick = { clicked = true },
                    testTag = "action_row",
                    trailingAction = "Toggle",
                )
            }
        }
    }

    compose.onNodeWithTag("action_row").assertHasClickAction().performClick()
    assertTrue(clicked)
    compose.onNodeWithTag("action_row_action", useUnmergedTree = true).assertExists()
    compose.onNodeWithTag("action_row_chevron", useUnmergedTree = true).assertDoesNotExist()
}
```

Also add assertions that `SettingsScreenIntro("Intro copy")` renders `Intro copy` and `SettingsNotice("Termux:API is not installed.")` renders that text.

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsComponentsTest" --console=plain`
Expected: FAIL because `trailingAction`, `SettingsScreenIntro`, and `SettingsNotice` do not exist.

- [ ] **Step 3: Implement shared component restyle**

In `SettingsComponents.kt`:
- `SettingsScrollColumn`: horizontal padding `12.dp`, vertical `8.dp`.
- `SettingsGroup`: shape `MaterialTheme.shapes.medium`, container `surfaceContainerLow`, 1 dp `outlineVariant` border, remove Column horizontal padding.
- `SettingsDivider`: `HorizontalDivider(color = outlineVariant, modifier = Modifier.padding(horizontal = 12.dp))`.
- `SettingsSectionHeader`: `padding(top = 20.dp, bottom = 8.dp, start = 4.dp)`, keep `titleSmall` and `onSurfaceVariant`.
- Add `SettingsScreenIntro`: `Text` style `bodySmall`, color `onSurfaceVariant`, padding start/end `4.dp`, top `4.dp`, bottom `8.dp`.
- Add `SettingsNotice`: `Surface` with `fillMaxWidth`, `padding(top = 8.dp)`, `shapes.medium`, `errorContainer` / `onErrorContainer`, 1 dp `outlineVariant` border, `Text(text, style = bodyMedium, modifier = Modifier.padding(12.dp))`.
- `SettingsLinkRow`: add `trailingAction: String? = null`; when non-null, render `Text(trailingAction, style = labelLarge, color = primary, modifier = Modifier.testTag("${testTag}_action"))` instead of the chevron; keep chevron path tagged `"${testTag}_chevron"`. Add horizontal padding `12.dp` to the row; keep minimum `56.dp`.
- `SettingsSwitchRow`: add horizontal padding `12.dp`; keep full-row toggleable and minimum `56.dp`.
- `SettingsRowText`: title `bodyLarge`, summary `bodyMedium` on `onSurfaceVariant`; keep current spacing.

In `ShellIcons.kt`, add:

```kotlin
val Search: ImageVector = materialIcon(
    "Search",
    "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
)
```

- [ ] **Step 4: Run component tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsComponentsTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/SettingsComponents.kt app/src/main/java/com/termux/app/ui/ShellIcons.kt app/src/test/java/com/termux/app/ui/settings/SettingsComponentsTest.kt
git commit -S -m "Changed(settings): Restyle shared settings components"
git verify-commit HEAD
```

---

### Task 2: Add live hub summaries and activity refresh

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/settings/SettingsSummaries.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsState.kt`
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`
- Create: `app/src/test/java/com/termux/app/ui/settings/SettingsSummariesTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/SettingsActivityTest.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `KeyboardState`, `AdvancedState`, existing `TermuxKeyboardPreferences`, `TermuxAdvancedPreferences`, `TermuxAppSharedPreferences`, `Logger.getLogLevelLabel`.
- Produces:
  - `internal data class SettingsSummaries(val keyboard: String?, val advanced: String?)`
  - `internal fun keyboardSummaryRes(softKeyboardEnabled: Boolean, onlyIfNoHardware: Boolean): Int`
  - `internal fun buildSettingsSummaries(softKeyboardEnabled: Boolean?, onlyIfNoHardware: Boolean?, logLevel: Int?, formatKeyboard: (Int) -> String, formatLogLevel: (Int) -> String, formatAdvanced: (String) -> String): SettingsSummaries`
  - `SettingsState.keyboardSummary: String?`, `SettingsState.advancedSummary: String?`
  - `SettingsState.updateSummaries(summaries: SettingsSummaries)`
  - `SettingsState.displaySummary(key: String, fallback: String): String`
  - `SettingsActivity.settingsState: SettingsState` (internal lateinit)

- [ ] **Step 1: Write failing summary and activity tests**

Create `SettingsSummariesTest.kt`:

```kotlin
class SettingsSummariesTest {
    @Test
    fun `keyboard summary maps all three outcomes`() {
        assertEquals(R.string.settings_keyboard_summary_off, keyboardSummaryRes(false, false))
        assertEquals(R.string.settings_keyboard_summary_off, keyboardSummaryRes(false, true))
        assertEquals(R.string.settings_keyboard_summary_only_no_hardware, keyboardSummaryRes(true, true))
        assertEquals(R.string.settings_keyboard_summary_on, keyboardSummaryRes(true, false))
    }

    @Test
    fun `build summaries formats keyboard and advanced values`() {
        val summaries = buildSettingsSummaries(
            softKeyboardEnabled = true,
            onlyIfNoHardware = true,
            logLevel = 3,
            formatKeyboard = { "K:$it" },
            formatLogLevel = { "L:$it" },
            formatAdvanced = { "A:$it" },
        )
        assertEquals("K:${R.string.settings_keyboard_summary_only_no_hardware}", summaries.keyboard)
        assertEquals("A:L:3", summaries.advanced)
    }

    @Test
    fun `null inputs keep static fallback summaries`() {
        val summaries = buildSettingsSummaries(
            softKeyboardEnabled = null,
            onlyIfNoHardware = null,
            logLevel = null,
            formatKeyboard = { "unused" },
            formatLogLevel = { "unused" },
            formatAdvanced = { "unused" },
        )
        assertNull(summaries.keyboard)
        assertNull(summaries.advanced)
    }
}
```

Add to `SettingsActivityTest.kt`:

```kotlin
@Test
fun `returning to the activity refreshes hub summaries`() {
    val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
    val activity = controller.get()
    activity.settingsState.updateSummaries(SettingsSummaries("stale", "stale"))

    controller.pause().resume()

    assertNotEquals("stale", activity.settingsState.keyboardSummary)
    assertNotEquals("stale", activity.settingsState.advancedSummary)
}
```

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsSummariesTest" --tests "com.termux.app.activities.SettingsActivityTest" --console=plain`
Expected: FAIL because summary helpers, strings and `SettingsActivity.settingsState` do not exist.

- [ ] **Step 3: Implement summaries, state and refresh**

Add strings:
- `settings_keyboard_summary_off` = `On-screen keyboard off`
- `settings_keyboard_summary_only_no_hardware` = `Only without a hardware keyboard`
- `settings_keyboard_summary_on` = `On-screen keyboard on`
- `settings_advanced_summary_log_level` = `Log level: %1$s`

Create `SettingsSummaries.kt` with the data class and pure helpers above. `keyboardSummaryRes` returns off when `!softKeyboardEnabled`, only-no-hardware when `softKeyboardEnabled && onlyIfNoHardware`, otherwise on. `buildSettingsSummaries` returns null fields for null inputs and calls the format lambdas otherwise.

Update `SettingsState`:
- Constructor adds optional `keyboardSummary: String? = null`, `advancedSummary: String? = null` after existing params.
- Add Compose-observable `var keyboardSummary` and `var advancedSummary` with `private set`.
- Add `updateSummaries(summaries: SettingsSummaries)` assigning both.
- Add `displaySummary(key: String, fallback: String)` returning `keyboardSummary` for `key`, `advancedSummary` for `advanced`, otherwise `fallback`.

Update `SettingsActivity`:
- Add `internal lateinit var settingsState: SettingsState`.
- Replace local `val state` with `settingsState = SettingsState(..., keyboardSummary = summaries.keyboard, advancedSummary = summaries.advanced)` where `val summaries = loadSummaries()` runs before `setContent`.
- Keep local `val state = settingsState` for existing composition callbacks.
- Add `override fun onResume() { super.onResume(); refreshSummaries() }`.
- `internal fun refreshSummaries()` returns if `settingsState` is uninitialized, otherwise calls `settingsState.updateSummaries(loadSummaries())`.
- `private fun loadSummaries(): SettingsSummaries` builds `TermuxAppSharedPreferences.build(this) ?: return SettingsSummaries(null, null)`, creates `KeyboardState(TermuxKeyboardPreferences(preferences))` and `AdvancedState(TermuxAdvancedPreferences(applicationContext, preferences))`, and returns `buildSettingsSummaries(...)` using `getString`, `Logger.getLogLevelLabel(this, level, true)`, and `getString(R.string.settings_advanced_summary_log_level, label)`.

- [ ] **Step 4: Run tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsSummariesTest" --tests "com.termux.app.activities.SettingsActivityTest" --tests "com.termux.app.LayeringTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/SettingsSummaries.kt app/src/main/java/com/termux/app/ui/settings/SettingsState.kt app/src/main/java/com/termux/app/activities/SettingsActivity.kt app/src/test/java/com/termux/app/ui/settings/SettingsSummariesTest.kt app/src/test/java/com/termux/app/activities/SettingsActivityTest.kt app/src/main/res/values/strings.xml
git commit -S -m "Changed(settings): Show live hub summaries"
git verify-commit HEAD
```

---

### Task 3: Polish Settings hub search, action row and summary display

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `SettingsLinkRow(..., trailingAction)`, Task 2 `SettingsState.displaySummary(key, fallback)` and `updateSummaries`.
- Produces:
  - `SettingsTags.SEARCH_CLEAR = "settings_search_clear"`
  - `SettingsTags.SEARCH_RESULT_COUNT = "settings_search_result_count"`
  - `SettingsTags.SEARCH_NO_RESULTS_HINT = "settings_search_no_results_hint"`

- [ ] **Step 1: Write failing hub tests**

Add to `SettingsScreenTest.kt`:

```kotlin
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed

@Test
fun `clear button empties search and restores the grouped list`() {
    screen(state())
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")
    compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).performClick()

    compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.SEARCH).assertIsFocused()
    compose.onNodeWithTag(SettingsTags.row("display")).assertExists()
    compose.onNodeWithText("Input").assertExists()
}

@Test
fun `result count and no results hint update`() {
    screen(state())
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("font")
    compose.onNodeWithText("1 result").assertIsDisplayed()

    compose.onNodeWithTag(SettingsTags.SEARCH).performTextClearance()
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("zzzzz")
    compose.onNodeWithText("0 results").assertExists()
    compose.onNodeWithText("No settings match").assertExists()
    compose.onNodeWithText("Try a setting, screen or feature name.").assertExists()
}

@Test
fun `whitespace query keeps the grouped list and clear button`() {
    screen(state())
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("   ")

    compose.onNodeWithTag(SettingsTags.SEARCH_CLEAR).assertExists()
    compose.onNodeWithTag(SettingsTags.row("display")).assertExists()
    compose.onNodeWithTag(SettingsTags.SEARCH_RESULT_COUNT).assertDoesNotExist()
}

@Test
fun `live summaries override hub and search rows`() {
    val state = state()
    state.updateSummaries(SettingsSummaries("On-screen keyboard off", "Log level: Debug"))
    screen(state)

    compose.onNodeWithText("On-screen keyboard off").assertExists()
    compose.onNodeWithText("Log level: Debug").assertExists()
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("keyboard")
    compose.onNodeWithText("On-screen keyboard off").assertIsDisplayed()
}

@Test
fun `floating terminal row is a toggle action`() {
    var navigated: SettingsTarget? = null
    screen(state(), onNavigate = { target, _ -> navigated = target })

    compose.onNodeWithTag(SettingsTags.row("termux_float")).performScrollTo()
    compose.onNodeWithTag("settings_row_termux_float_action", useUnmergedTree = true).assertExists()
    compose.onNodeWithTag("settings_row_termux_float_chevron", useUnmergedTree = true).assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.row("termux_float")).performClick()
    assertEquals(SettingsTarget.Destination(SettingsDestination.FLOAT), navigated)
}

@Test
fun `floating terminal keeps its toggle cue in search results`() {
    var navigated: SettingsTarget? = null
    screen(state(), onNavigate = { target, _ -> navigated = target })
    compose.onNodeWithTag(SettingsTags.SEARCH).performTextInput("floating")

    compose.onNodeWithTag("settings_row_termux_float_action", useUnmergedTree = true).assertExists()
    compose.onNodeWithTag("settings_row_termux_float_chevron", useUnmergedTree = true).assertDoesNotExist()
    compose.onNodeWithTag(SettingsTags.row("termux_float")).performClick()
    assertEquals(SettingsTarget.Destination(SettingsDestination.FLOAT), navigated)
}
```

- [ ] **Step 2: Run tests to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsScreenTest" --console=plain`
Expected: FAIL for missing clear tag/count/hint/action.

- [ ] **Step 3: Implement hub changes**

Add strings:
- `settings_action_toggle` = `Toggle`
- `settings_search_clear` = `Clear search`
- `settings_search_no_results_hint` = `Try a setting, screen or feature name.`
- plurals `settings_search_results`: `%1$d result` / `%1$d results`

In `SettingsScreen.kt`:
- Add the three tags to `SettingsTags`.
- Add `val focusRequester = remember { FocusRequester() }`.
- OutlinedTextField:
  - keep pinned; padding horizontal `12.dp`, top `8.dp`, bottom `4.dp`; shape `MaterialTheme.shapes.medium`.
  - add `.focusRequester(focusRequester)`.
  - `leadingIcon = { Icon(ShellIcons.Search, contentDescription = null) }`.
  - `trailingIcon` only when `query.isNotEmpty()`: `IconButton(onClick = { query = ""; focusRequester.requestFocus() }, modifier = Modifier.testTag(SettingsTags.SEARCH_CLEAR)) { Icon(ShellIcons.Close, contentDescription = stringResource(R.string.settings_search_clear)) }`.
- Compute `val matches = if (query.isNotBlank()) state.matches(query) else emptyList()`.
- Show result count text when `query.isNotBlank()`: `pluralStringResource(R.plurals.settings_search_results, matches.size, matches.size)`, `bodySmall`, `onSurfaceVariant`, padding start `20.dp`, end `12.dp`, bottom `4.dp`, tag `SEARCH_RESULT_COUNT`.
- While `query.isNotBlank()` and `matches.isEmpty()`: `SettingsGroup(Modifier.testTag(SettingsTags.SEARCH_RESULTS_GROUP))` with padding `16.dp`, `No settings match` (`bodyLarge`), and hint (`bodyMedium`, `onSurfaceVariant`, tag `SEARCH_NO_RESULTS_HINT`).
- Normal result rows and catalog rows use `SettingsRow` with summary resolved through `state.displaySummary(key, fallback)`.
- `SettingsRow`: compute `trailingAction = if (target is SettingsTarget.Destination && target.kind == SettingsDestination.FLOAT) stringResource(R.string.settings_action_toggle) else null` and pass to `SettingsLinkRow`.
- Update `termux_display_preferences_summary` to `Terminal colours, font, background, app theme and layout`.

- [ ] **Step 4: Run hub tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsScreenTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt
git commit -S -m "Changed(settings): Improve hub search and action affordances"
git verify-commit HEAD
```

---

### Task 4: Polish Keyboard copy

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/KeyboardScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `SettingsScreenIntro(text)`.
- Produces: no new APIs; visible copy and screen intro.

- [ ] **Step 1: Write failing Keyboard copy test**

Add to `KeyboardScreenTest.kt`:

```kotlin
@Test
fun `keyboard screen shows clearer intro and toggle copy`() {
    compose.setContent { KeyboardScreen(state = KeyboardState(ScreenKeyboardPreferences()), onBack = {}) }

    compose.onNodeWithText("Choose when the on-screen keyboard appears in terminal sessions.").assertExists()
    compose.onNodeWithText("On-screen keyboard").assertExists()
    compose.onNodeWithText("Soft keyboard").assertExists()
    compose.onNodeWithText("Only without a hardware keyboard").assertExists()
    compose.onNodeWithText("Keep the on-screen keyboard hidden.").assertExists()
    compose.onNodeWithText("Show it even when a physical keyboard is connected. (Default)").assertExists()
}
```

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --console=plain`
Expected: FAIL because old copy is shown.

- [ ] **Step 3: Implement copy and intro**

Strings:
- `termux_keyboard_soft_keyboard_header` = `On-screen keyboard`
- `termux_soft_keyboard_enabled_title` = `Soft keyboard`
- `termux_soft_keyboard_enabled_off` = `Keep the on-screen keyboard hidden.`
- `termux_soft_keyboard_enabled_on` = `Show the on-screen keyboard. (Default)`
- `termux_soft_keyboard_enabled_only_if_no_hardware_title` = `Only without a hardware keyboard`
- `termux_soft_keyboard_enabled_only_if_no_hardware_off` = `Show it even when a physical keyboard is connected. (Default)`
- `termux_soft_keyboard_enabled_only_if_no_hardware_on` = `Show it only when no physical keyboard is connected.`
- add `settings_keyboard_intro` = `Choose when the on-screen keyboard appears in terminal sessions.`

In `KeyboardScreen`, add `SettingsScreenIntro(stringResource(R.string.settings_keyboard_intro))` before the section header. Keep toggles/tags/persistence unchanged.

- [ ] **Step 4: Run Keyboard tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.KeyboardStateTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/KeyboardScreenTest.kt
git commit -S -m "Changed(settings): Clarify keyboard settings copy"
git verify-commit HEAD
```

---

### Task 5: Polish Advanced copy

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/AdvancedScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `SettingsScreenIntro(text)`.
- Produces: no new APIs; visible copy and screen intro.

- [ ] **Step 1: Write failing Advanced copy test**

Add to `AdvancedScreenTest.kt`:

```kotlin
@Test
fun `advanced screen shows clearer intro and toggle copy`() {
    screen()

    compose.onNodeWithText("Diagnostics, logging and notifications for the Termux app.").assertExists()
    compose.onNodeWithText("Log level").assertExists()
    compose.onNodeWithText("Terminal view key logging").assertExists()
    compose.onNodeWithText("Do not log terminal view keys. (Default)").assertExists()
    compose.onNodeWithText("Plugin error notifications").assertExists()
    compose.onNodeWithText("Show flashes and notifications when a companion app reports an error. (Default)").assertExists()
    compose.onNodeWithText("Crash report notifications").assertExists()
    compose.onNodeWithText("Notify when Termux or a companion app crashes. (Default)").assertExists()
}
```

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.AdvancedScreenTest" --console=plain`
Expected: FAIL because old copy is shown.

- [ ] **Step 3: Implement copy and intro**

Strings:
- `termux_log_level_title` = `Log level`
- `termux_terminal_view_key_logging_enabled_title` = `Terminal view key logging`
- `termux_terminal_view_key_logging_enabled_off` = `Do not log terminal view keys. (Default)`
- `termux_terminal_view_key_logging_enabled_on` = `Write every terminal key to logcat. Verbose; can slow the terminal.`
- `termux_plugin_error_notifications_enabled_title` = `Plugin error notifications`
- `termux_plugin_error_notifications_enabled_off` = `Hide companion app error flashes and notifications.`
- `termux_plugin_error_notifications_enabled_on` = `Show flashes and notifications when a companion app reports an error. (Default)`
- `termux_crash_report_notifications_enabled_title` = `Crash report notifications`
- `termux_crash_report_notifications_enabled_off` = `Do not notify when a crash report is created.`
- `termux_crash_report_notifications_enabled_on` = `Notify when Termux or a companion app crashes. (Default)`
- add `settings_advanced_intro` = `Diagnostics, logging and notifications for the Termux app.`

In `AdvancedScreen`, add `SettingsScreenIntro(stringResource(R.string.settings_advanced_intro))` before the Logging header. Keep tags, dialogs and persistence unchanged.

- [ ] **Step 4: Run Advanced tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.AdvancedStateTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/AdvancedScreenTest.kt
git commit -S -m "Changed(settings): Clarify advanced settings copy"
git verify-commit HEAD
```

---

### Task 6: Explain missing companion app and finish plugin copy

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/PluginSettingsScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/LogLevelControl.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/settings/PluginSettingsScreenTest.kt`

**Interfaces:**
- Consumes: Task 1 `SettingsScreenIntro(text)`, `SettingsNotice(text)`; `LogLevelSetting`.
- Produces:
  - `LogLevelRow` applies reduced alpha when `enabled == false`; signature unchanged.
  - Plugin screen intro/notice and unavailable secondary value.

- [ ] **Step 1: Write failing plugin tests**

Add to `PluginSettingsScreenTest.kt`:

```kotlin
@Test
fun `available companion shows logging intro`() {
    screen()
    compose.onNodeWithText("Logging for Termux:API.").assertExists()
}

@Test
fun `missing companion shows notice and blocks the picker`() {
    compose.setContent {
        PluginSettingsScreen(PluginSettingsState(PluginKind.API, null), onBack = {})
    }

    compose.onNodeWithText(
        "Termux:API is not installed. Install the companion app to change its log level.",
    ).assertExists()
    compose.onNodeWithText("Companion app not installed").assertExists()
    compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).performClick()
    compose.onNodeWithTag(PluginSettingsTags.option(LogLevels.VALUES.last())).assertDoesNotExist()
}
```

- [ ] **Step 2: Run test to confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.PluginSettingsScreenTest" --console=plain`
Expected: FAIL because intro, notice and unavailable value do not exist.

- [ ] **Step 3: Implement plugin clarity and copy**

Strings:
- `plugin_settings_intro` = `Logging for %1$s.`
- `plugin_settings_unavailable` = `%1$s is not installed. Install the companion app to change its log level.`
- `plugin_settings_unavailable_value` = `Companion app not installed`
- `termux_api_preferences_summary` = `Logging level for &TERMUX_API_APP_NAME;`
- `termux_tasker_preferences_summary` = `Logging level for &TERMUX_TASKER_APP_NAME;`
- `termux_widget_preferences_summary` = `Logging level for &TERMUX_WIDGET_APP_NAME;`

In `LogLevelControl.kt`, add `Modifier.alpha(if (enabled) 1f else 0.5f)` to `LogLevelRow`'s Row modifier; keep clickable semantics and tags.

In `PluginSettingsScreen`:
- Resolve `val pluginName = stringResource(titleRes(state.kind))`.
- If `state.enabled`, add `SettingsScreenIntro(stringResource(R.string.plugin_settings_intro, pluginName))`.
- Else add `SettingsNotice(stringResource(R.string.plugin_settings_unavailable, pluginName))` before the Logging header.
- Resolve `val availableLabel = rememberLogLevelLabel()` once and
  `val unavailableValue = stringResource(R.string.plugin_settings_unavailable_value)`; pass
  `label = if (state.enabled) availableLabel else { { unavailableValue } }` to `LogLevelSetting`.
- Keep `enabled = state.enabled`, tags and routing unchanged.

- [ ] **Step 4: Run plugin tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.PluginSettingsScreenTest" --tests "com.termux.app.ui.settings.PluginSettingsStateTest" --console=plain`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/PluginSettingsScreen.kt app/src/main/java/com/termux/app/ui/settings/LogLevelControl.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/settings/PluginSettingsScreenTest.kt
git commit -S -m "Changed(settings): Explain missing companion logging settings"
git verify-commit HEAD
```

---

### Task 7: Ledger check and full verification

**Files:**
- Modify: `docs/ledger/manual-checks.md`

**Interfaces:**
- Consumes: completed Tasks 1–6.
- Produces: manual check D-64 and final verified working tree.

- [ ] **Step 1: Add manual check row and section**

Add after the D-63 row in the Status table:

`| D-64 | Core settings polish: search clear/count/no-results, live Keyboard/Advanced hub summaries, Floating terminal Toggle cue, plugin notice | **pending**; run §64 on the next debug build | §64 below |`

Append at end of file:

```markdown
## 64. Core settings polish (2026-12-20) — pending

- [ ] **Search feedback.** From Settings search `font`: a result count shows, the clear button
      appears and restores the full grouped list; search `zzzzz` shows `No settings match` and
      `Try a setting, screen or feature name.`; clearing keeps the field focused.
- [ ] **Live hub summaries.** Change soft keyboard settings and log level, then return to
      Settings: Keyboard shows `On-screen keyboard off` (or the applicable on/only-without-hardware
      wording) and Advanced shows `Log level: <current label>`. Kill and reopen Settings: summaries
      still match stored values.
- [ ] **Floating terminal action.** The Floating terminal row shows `Toggle` instead of a chevron
      in the hub and in search results; tapping it still toggles the floating terminal exactly once.
- [ ] **Missing companion notice.** With a companion app unavailable (or its preferences absent),
      the plugin screen shows the install notice, dims the log-level row, shows
      `Companion app not installed`, and tapping the row opens no picker.
```

- [ ] **Step 2: Run the full gates**

Run:

```bash
./gradlew test --console=plain
./gradlew :app:lintDebug --console=plain
git diff --check
```

Expected: all tests pass, lint passes, no whitespace errors.

- [ ] **Step 3: Commit ledger update**

```bash
git add docs/ledger/manual-checks.md
git commit -S -m "Changed(settings): Add core settings polish manual checks"
git verify-commit HEAD
```

- [ ] **Step 4: Report final state**

Report passing gate commands, commit range, and that device check D-64 remains pending.
