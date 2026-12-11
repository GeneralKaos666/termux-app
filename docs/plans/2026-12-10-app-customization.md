# App Customization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add user-facing chrome themes, layout controls, and terminal appearance extensions to the Termux fork.

**Architecture:** A pure-Kotlin customization model and palette builder feed a repository backed by `termux_appearance` preferences. `TermuxShellTheme` consumes the repository and exposes the resolved Material 3 scheme plus a `LocalAppCustomization` composition local. The Appearance activity becomes a three-tab hub; terminal appearance keeps its existing staged store and Apply flow.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, SharedPreferences, Robolectric, JUnit 4, Gradle.

**Spec:** `docs/specs/2026-12-10-customization-design.md`

## Global Constraints

- Target/compile SDK 28 modules; `abiFilters` stay `arm64-v8a`; no package-identity changes.
- `domain` may not import Android, AndroidX, Compose, `ui`, or `data`; `data` may not import Compose or `ui`; `ui` may not touch `SharedPreferences` except the `AppearanceActivity`/`BackupActivity` composition roots.
- No new dependencies.
- All user-facing strings go to `res/values/strings.xml`.
- Terminal colors stay in `colors.properties`; terminal settings stay in `AppearanceStore` and its existing prefs.
- Chrome/layout settings live in the existing `termux_appearance` preferences file.
- Commit style: `Added|Changed|Deprecated|Removed|Fixed|Security(<scope>): <Capitalized description>`.
- Every task ends with targeted tests and a signed commit.

## Review Focus

1. Follow-terminal with a light terminal scheme and forced dark chrome: neutrals must rebuild, not reuse a light background; test in Task 2.
2. First run and upgrade with absent/invalid prefs: no crash, migration from `night-mode`, exact defaults; test in Task 3.
3. Missing or unreadable `colors.properties`: follow-terminal falls back dynamic → bundled Termux, keeps last good palette; test in Task 4.
4. Low-contrast ANSI accent or foreground: guard adjusts to 4.5:1 body / 3:1 non-text; test in Task 2.
5. Rotation while on the Chrome or Layout tab: selected tab and instant settings survive; Compose test in Task 6.

---

## Phase 1 — Theme Foundation

### Task 1: Customization domain model

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/CustomizationModel.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/CustomizationModelTest.kt`

**Interfaces:**
- Produces: `ChromeThemeSource`, `AppearanceMode`, `SessionBarPlacement`, `SessionBarDensity`, `KeycapStyle`, `MarginMode`, `PaletteTrigger`, `BubbleSize`, `SessionAction`, `ChromeThemeSettings`, `LayoutSettings`, `AppCustomization`, `LayoutLimits`.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.termux.app.domain.customization

import org.junit.Assert.assertEquals
import org.junit.Test

class CustomizationModelTest {
    @Test
    fun `defaults are follow-terminal dark with two extra-key pages`() {
        val customization = AppCustomization()
        assertEquals(ChromeThemeSource.FOLLOW_TERMINAL, customization.chrome.source)
        assertEquals(AppearanceMode.DARK, customization.chrome.mode)
        assertEquals(100, customization.layout.extraKeysScalePercent)
        assertEquals(2, customization.layout.extraKeysPages)
    }

    @Test
    fun `layout sanitizes out-of-range values`() {
        val layout = LayoutSettings(
            extraKeysScalePercent = 500,
            extraKeysPages = 9,
            marginHorizontalDp = 999,
        ).sanitized()
        assertEquals(LayoutLimits.MAX_EXTRA_KEYS_SCALE, layout.extraKeysScalePercent)
        assertEquals(2, layout.extraKeysPages)
        assertEquals(LayoutLimits.MAX_MARGIN_DP, layout.marginHorizontalDp)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.CustomizationModelTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 3: Implement the model**

Create the enums and data classes exactly as in the spec. Add:

```kotlin
object LayoutLimits {
    const val MIN_EXTRA_KEYS_SCALE = 80
    const val MAX_EXTRA_KEYS_SCALE = 140
    const val MAX_MARGIN_DP = 64
}

fun LayoutSettings.sanitized(): LayoutSettings = copy(
    extraKeysScalePercent = extraKeysScalePercent.coerceIn(
        LayoutLimits.MIN_EXTRA_KEYS_SCALE, LayoutLimits.MAX_EXTRA_KEYS_SCALE,
    ),
    extraKeysPages = extraKeysPages.coerceIn(1, 2),
    marginHorizontalDp = marginHorizontalDp?.coerceIn(0, LayoutLimits.MAX_MARGIN_DP),
    marginVerticalDp = marginVerticalDp?.coerceIn(0, LayoutLimits.MAX_MARGIN_DP),
)

fun ChromeThemeSettings.sanitized(): ChromeThemeSettings = copy(
    accent = accent?.let { it or 0xFF000000.toInt() },
)
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.CustomizationModelTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization app/src/test/java/com/termux/app/domain/customization
git commit -m "Added(customization): Add theme and layout domain model"
```

### Task 2: Palette engine and contrast guard

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/ColorMath.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/ChromePalette.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/ThemePalette.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/ThemePaletteTest.kt`

**Interfaces:**
- Consumes: `ChromeThemeSettings`, `AppearanceMode`, `TerminalColorSet`, `ColorSchemes`.
- Produces: `ChromePalette`, `ColorMath.relativeLuminance(Int): Double`, `ColorMath.contrastRatio(Int, Int): Double`, `ThemePalette.build(settings: ChromeThemeSettings, terminalColors: TerminalColorSet, dark: Boolean): ChromePalette`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `follow terminal dark uses the terminal background`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL, mode = AppearanceMode.DARK),
        ColorSchemes.NORD.colors, dark = true,
    )
    assertEquals(ColorSchemes.NORD.colors.background, palette.background)
    assertTrue(ColorMath.contrastRatio(palette.onBackground, palette.background) >= 4.5)
}

@Test fun `forced light rebuilds neutrals from a dark terminal scheme`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL, mode = AppearanceMode.LIGHT),
        ColorSchemes.NORD.colors, dark = false,
    )
    assertTrue(ColorMath.relativeLuminance(palette.background) > 0.5)
    assertTrue(ColorMath.contrastRatio(palette.onBackground, palette.background) >= 4.5)
}

@Test fun `low contrast accent is adjusted to three to one against background`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(source = ChromeThemeSource.BUNDLED, accent = 0xFF000000.toInt()),
        ColorSchemes.TERMUX_DEFAULT.colors, dark = true,
    )
    assertTrue(ColorMath.contrastRatio(palette.primary, palette.background) >= 3.0)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 3: Implement color math**

`relativeLuminance` and `contrastRatio` move from `ui/appearance/ThemeGallery.kt` into this pure file. Provide `blend(a, b, ratio)`, `onColor(background)`, `ensureContrast(foreground, background, minimum)`, and `withLightness` using HSL. `ensureContrast` steps lightness by 2% until the ratio passes or the color reaches black/white.

- [ ] **Step 4: Implement `ChromePalette` and `ThemePalette`**

`ChromePalette` holds ARGB `Int` roles: background, onBackground, surface, onSurface, surfaceVariant, onSurfaceVariant, primary, onPrimary, primaryContainer, onPrimaryContainer, secondary, onSecondary, tertiary, onTertiary, error, onError, outline.

`ThemePalette.build`:
- Select source colors: follow-terminal uses the argument; bundled uses `ColorSchemes.byName(settings.presetName) ?: TERMUX_DEFAULT`.
- Match mode: if `dark == sourceIsDark`, reuse source foreground/background; otherwise rebuild neutrals at HSL lightness 4–10% (dark) or 94–98% (light).
- Map roles per spec; accent only for `BUNDLED`.
- Apply `ensureContrast` to every `on*` pair.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization app/src/test/java/com/termux/app/domain/customization
git commit -m "Added(customization): Add palette engine with contrast guard"
```

### Task 3: Preferences store and migration

**Files:**
- Create: `app/src/main/java/com/termux/app/data/customization/CustomizationStore.kt`
- Create: `app/src/main/java/com/termux/app/data/customization/AndroidCustomizationStore.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/AndroidCustomizationStoreTest.kt`

**Interfaces:**
- Consumes: `AppCustomization`, `ChromeThemeSettings`, `LayoutSettings`, `AppearanceMode`.
- Produces: `interface CustomizationStore { fun load(defaultMode: AppearanceMode): AppCustomization; fun saveChrome(settings: ChromeThemeSettings); fun saveLayout(settings: LayoutSettings) }`.

- [ ] **Step 1: Write the failing tests**

Use Robolectric with the app context. Assert:
- absent keys load model defaults and the supplied default mode;
- save/load roundtrip for every chrome and layout field;
- invalid enum names load defaults;
- scale 999 loads 140, pages 0 loads 1;
- action set roundtrips `float,palette`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.AndroidCustomizationStoreTest"`
Expected: FAIL.

- [ ] **Step 3: Implement the store**

Use `context.getSharedPreferences(AppearancePreferenceKeys.PREFERENCES_FILE, MODE_PRIVATE)`. Keys exactly as in the spec. `load` reads `chrome_mode` or the `defaultMode` argument. Parse enums by `entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }`. String set is comma-joined. Null accent removes the key. All values go through `sanitized()`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.AndroidCustomizationStoreTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/data/customization app/src/test/java/com/termux/app/data/customization
git commit -m "Added(customization): Persist chrome and layout settings"
```

### Task 4: Repository, terminal color refresh, and application wiring

**Files:**
- Create: `app/src/main/java/com/termux/app/data/customization/CustomizationRepository.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxApplication.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/CustomizationRepositoryTest.kt`

**Interfaces:**
- Consumes: `CustomizationStore`, `AppCustomization`, `TerminalColorSet`.
- Produces: `CustomizationRepository(store, defaultMode, readTerminalColors)` with `state: StateFlow<AppCustomization>`, `terminalColors: StateFlow<TerminalColorSet>`, `updateChrome`, `updateLayout`, `refreshTerminalColors`, `fallbackPaletteSource`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `update chrome persists and emits`() {
    val store = FakeStore()
    val repository = CustomizationRepository(store, AppearanceMode.DARK) { ColorSchemes.NORD.colors }
    repository.updateChrome(repository.state.value.chrome.copy(source = ChromeThemeSource.BUNDLED))
    assertEquals(ChromeThemeSource.BUNDLED, repository.state.value.chrome.source)
    assertEquals(ChromeThemeSource.BUNDLED, store.savedChrome?.source)
}

@Test fun `refresh terminal colors emits new colors`() {
    var colors = ColorSchemes.NORD.colors
    val repository = CustomizationRepository(FakeStore(), AppearanceMode.DARK) { colors }
    colors = ColorSchemes.DRACULA.colors
    repository.refreshTerminalColors()
    assertEquals(ColorSchemes.DRACULA.colors, repository.terminalColors.value)
}
```

Also test `defaultChromeMode(rawNightMode: String?)`: `"false"` → LIGHT, `"true"` → DARK, `"system"` → SYSTEM, `null` → DARK.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.CustomizationRepositoryTest"`
Expected: FAIL.

- [ ] **Step 3: Implement repository and wiring**

Repository uses `MutableStateFlow`; updates sanitize before save/emit. `TermuxApplication` initializes the repository after `TermuxAppSharedProperties.init`, reading the raw `night-mode` with `properties.getPropertyValue(TermuxPropertyConstants.KEY_NIGHT_MODE, null, true)`. Build `readTerminalColors` from `AppearanceStore` + `AndroidAppearancePreferences`.

`AppearanceActivity.onAppearanceApplied` calls `refreshTerminalColors()`. `TermuxActivity` calls it wherever `mAppliedAppearanceRevision` is refreshed after an appearance change.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.CustomizationRepositoryTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/data/customization app/src/test/java/com/termux/app/data/customization app/src/main/java/com/termux/app/TermuxApplication.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt
git commit -m "Added(customization): Wire repository into the application"
```

### Task 5: Material 3 adapter and app-wide theme

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/theme/ChromeScheme.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt`
- Test: `app/src/test/java/com/termux/app/ui/theme/ChromeSchemeTest.kt`

**Interfaces:**
- Consumes: `ChromePalette`, `AppCustomization`, `CustomizationRepository`.
- Produces: `fun ChromePalette.toColorScheme(): ColorScheme`, `val LocalAppCustomization: ProvidableCompositionLocal<AppCustomization>`, `fun resolveDarkMode(mode, systemDark): Boolean`.

- [ ] **Step 1: Write the failing test**

Assert every `ChromePalette` role maps to the matching `ColorScheme` field, and `resolveDarkMode` handles LIGHT/DARK/SYSTEM.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.ChromeSchemeTest"`
Expected: FAIL.

- [ ] **Step 3: Implement adapter and theme**

`ChromeScheme.kt` maps roles with `darkColorScheme`/`lightColorScheme`. `TermuxShellTheme`:
- reads the repository from `LocalContext.current.applicationContext as? TermuxApplication`, falling back to `AppCustomization()`;
- collects `state` and `terminalColors` with `collectAsState()`;
- resolves dark from mode and `isSystemInDarkTheme()`;
- uses `dynamicDark/LightColorScheme` for `SYSTEM_DYNAMIC` on API 31+, otherwise `ThemePalette.build(...).toColorScheme()`;
- provides `LocalAppCustomization` and keeps `LocalContentColor` behavior;
- `shellAccentColor` reads the same snapshot.

Update `ThemeGallery.kt` to delegate `relativeLuminance`/`contrastRatio` to `ColorMath`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.ChromeSchemeTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/theme app/src/test/java/com/termux/app/ui/theme
git commit -m "Added(theme): Apply customization palette app-wide"
```

### Task 6: Appearance hub with Chrome and Layout tabs

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/appearance/ChromeSection.kt`
- Create: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`

**Interfaces:**
- Consumes: `ChromeThemeSettings`, `LayoutSettings`, `TerminalColorSet`, `CustomizationRepository`.
- Produces: `AppearanceTab { TERMINAL, CHROME, LAYOUT }`, `ChromeSection(...)`, `LayoutSection(...)`, `AppearanceScreen(..., initialTab, chrome, layout, terminalColors, onChromeChanged, onLayoutChanged)`.

- [ ] **Step 1: Write failing Compose/Robolectric tests**

- Terminal tab shows Apply; Chrome and Layout do not.
- Switching to Chrome and changing source calls `onChromeChanged` immediately.
- Switching tabs keeps a staged terminal color edit (draft foreground change survives).
- Layout reset requires confirmation.
- Selected tab survives a saved-state roundtrip.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceHubTest"`
Expected: FAIL.

- [ ] **Step 3: Implement the hub**

`AppearanceScreen` owns `var tab by rememberSaveable { mutableStateOf(initialTab) }`, renders `PrimaryTabRow`, and keeps the Terminal content in its own composable. The Terminal Apply bar renders only on the Terminal tab. Chrome/Layout reset with `AlertDialog` confirmation.

Chrome controls: source chips, mode chips, bundled gallery + accent picker, contrast warning, transparency slider moved from Terminal. Layout controls: placement/density/action checkboxes, scale slider, keycap style, pages, margin mode/sliders, palette trigger, bubble size.

Activity collects the repository state and passes settings/callbacks; callbacks call `updateChrome`/`updateLayout` immediately. After a mode change, call `AppCompatActivityUtils.setNightMode(this, nightModeName, true)`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceHubTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/appearance app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt
git commit -m "Added(appearance): Add Chrome and Layout tabs"
```

## Phase 2 — Layout Controls

### Task 7: Session bar placement, density, and actions

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionIcons.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt`
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionBarLayoutTest.kt`

**Interfaces:**
- Consumes: `LocalAppCustomization.current.layout`, `SessionBarPlacement`, `SessionBarDensity`, `SessionAction`.
- Produces: `SessionTabWidth(density)`, optional trailing Float/Palette icons ordered by `visibleSessionActions`.

- [ ] **Step 1: Write failing tests**

- `sessionTabWidth(COMPACT) < sessionTabWidth(REGULAR)`.
- `barPlacementOrder(TOP)` puts the sessions bar before the terminal; `BOTTOM` after it.
- Action list filters to the configured set and keeps configured order.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.SessionBarLayoutTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

Read layout from `LocalAppCustomization`. In `TerminalShellHost`, extract `SessionsBarSlot` and place it in the `Column` before or after `TerminalPane`. Pass density into `SessionsBar`/`SessionTab`; use 48dp minimum height in both. Add Float and Palette icons to `SessionIcons` and render optional trailing `IconButton`s in configured order; the plus menu's float item and the long-press palette stay as redundant access.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.SessionBarLayoutTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui app/src/test/java/com/termux/app/ui/sessions
git commit -m "Added(layout): Configure session bar placement and actions"
```

### Task 8: Extra-keys scale, style, and page count

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysState.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/ExtraKeysLayoutTest.kt`

**Interfaces:**
- Consumes: `LayoutSettings.extraKeysScalePercent`, `extraKeysPages`, `keycapStyle`.
- Produces: `scaledExtraKeysHeight(basePx, percent): Int`, `visibleExtraKeysPages(settings): IntRange`, `applyKeycapStyle(view, style)`.

- [ ] **Step 1: Write failing tests**

- `scaledExtraKeysHeight(100, 120) == 120`.
- 100% is unchanged; 80/140 clamp.
- one-page layout exposes only `PAGE_KEYS`.
- `FLAT` disables keycap visuals; `OUTLINED` and `ELEVATED` enable them.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ExtraKeysLayoutTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

`TermuxActivity.updateExtraKeysBar` multiplies the row height by the sanitized scale. `ExtraKeysBar` hides page 2 and its pager dot when pages == 1 and routes swipes accordingly. `TermuxActivity` applies `setKeycapVisuals(style != FLAT)` when each grid is created; `ELEVATED` additionally sets a slightly higher key background alpha in `ExtraKeysBar` (no shared API change).

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ExtraKeysLayoutTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/java/com/termux/app/ui/keys app/src/test/java/com/termux/app/domain/customization/ExtraKeysLayoutTest.kt
git commit -m "Added(layout): Style extra keys and control page count"
```

### Task 9: Margin override, palette trigger, and bubble size

**Files:**
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Modify: `app/src/main/java/com/termux/app/ui/floating/FloatingBubble.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` palette key gate
- Test: `app/src/test/java/com/termux/app/domain/customization/UiControlPolicyTest.kt`

**Interfaces:**
- Consumes: `LayoutSettings.marginMode/marginHorizontalDp/marginVerticalDp/paletteTrigger/bubbleSize`.
- Produces: `resolveMargins(settings, propertiesH, propertiesV): Pair<Int, Int>`, `paletteEnabled(trigger, fromShortcut, fromBar): Boolean`, `bubbleDiameter(size): Dp`.

- [ ] **Step 1: Write failing tests**

- override margins are used; follow-properties uses property values; nulls under override fall back to 0.
- shortcut-only disables the bar action; bar-only disables the hardware shortcut; both enables both.
- bubble diameters are strictly increasing and 48dp minimum.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.UiControlPolicyTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

`setMargins()` resolves the override and calls `updateTerminalMargins`. The palette key handler checks `paletteEnabled`. `FloatingBubble` reads `LocalAppCustomization.current.layout.bubbleSize` inside `TermuxShellTheme` and sizes itself; the icon scales proportionally.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.UiControlPolicyTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app app/src/test/java/com/termux/app/domain/customization/UiControlPolicyTest.kt
git commit -m "Added(layout): Control margins, palette trigger, and bubble size"
```

## Phase 3 — Terminal Extras

### Task 10: Wallpaper fit and tint

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/background/BackgroundFx.kt`
- Modify: `app/src/main/java/com/termux/app/ui/background/TerminalBackgroundState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellBackground.kt`
- Modify: `app/src/main/java/com/termux/app/domain/appearance/DisplayPreferences.kt`
- Modify: `app/src/main/java/com/termux/app/data/appearance/TermuxDisplayPreferences.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt`
- Test: `app/src/test/java/com/termux/app/domain/background/BackgroundFitTest.kt`

**Interfaces:**
- Produces: `enum class WallpaperFit { CROP, FIT, FILL }`, `BackgroundFx.fitCenter(srcW, srcH, dstW, dstH): Rect`, `DisplaySettings.fit: String`, `DisplaySettings.tintColor: Int`, `DisplaySettings.tintAlpha: Int`.

- [ ] **Step 1: Write failing tests**

- fit-center destination rect stays inside bounds, preserves source aspect, is centered.
- degenerate source returns empty.
- crop and fill differ for a mismatched aspect ratio.
- tint alpha clamps 0–100.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.background.BackgroundFitTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

Add fit/tint keys to `DisplayPreferences`, store them through `TermuxDisplayPreferences`, load/save in `AppearanceState`, update `TerminalBackgroundState` with fit/tint fields, and draw accordingly in `ShellBackground` (CROP = current source crop; FIT = centered letterbox; FILL = stretch; tint drawn after the image, before dim). Add controls to `BackgroundSection`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.background.BackgroundFitTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java app/src/test/java/com/termux/app/domain/background/BackgroundFitTest.kt
git commit -m "Added(appearance): Add wallpaper fit modes and tint"
```

### Task 11: Font weight and safe fallback

**Files:**
- Modify: `app/src/main/java/com/termux/app/data/appearance/AppearancePreferences.kt`
- Modify: `app/src/main/java/com/termux/app/data/appearance/AndroidAppearancePreferences.kt`
- Modify: `app/src/main/java/com/termux/app/domain/appearance/AppearanceModel.kt`
- Modify: `app/src/main/java/com/termux/app/data/appearance/AppearanceStore.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/FontSection.kt`
- Modify: `app/src/test/java/com/termux/app/**/Fake*Preferences.kt` (all fakes)
- Test: `app/src/test/java/com/termux/app/domain/appearance/FontWeightTest.kt`

**Interfaces:**
- Produces: `TerminalAppearance.fontWeight: Int = 400`, `AppearancePreferences.getFontWeight()/setFontWeight(Int)`, `fontWeightFor(Typeface?, weight): Typeface?`.

- [ ] **Step 1: Write failing tests**

- `fontWeightFor` returns normal weight for null/invalid.
- 300/400/500/600/700 roundtrip through the store.
- invalid candidate font leaves the previous font installed (existing test extended).
- preference sanitiser clamps to 300–700 and snaps to the nearest 100.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.appearance.FontWeightTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

Add `FONT_WEIGHT` key, default 400. Store reads/writes it. `checkForFontAndColors` wraps `Typeface.create(base, weight, false)` in `runCatching`, falling back to the base then `Typeface.MONOSPACE`. Add a weight row to `FontSection` and the preview.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.appearance.FontWeightTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java app/src/test/java
git commit -m "Added(appearance): Add terminal font weight selection"
```

### Task 12: More presets and background image gallery

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/appearance/ColorSchemes.kt`
- Create: `app/src/main/java/com/termux/app/data/appearance/BackgroundGalleryStore.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Test: `app/src/test/java/com/termux/app/domain/appearance/NewPresetsTest.kt`
- Test: `app/src/test/java/com/termux/app/data/appearance/BackgroundGalleryStoreTest.kt`

**Interfaces:**
- Produces: `BackgroundGalleryStore(context)` with `list()`, `add(path)`, `remove(path)`, `prune()`, capped at 8.

- [ ] **Step 1: Write failing tests**

- new presets exist, have unique names, and pass `hasLowContrast` false.
- gallery caps at 8, most recent first, prunes missing files.
- delete removes file and thumbnail.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.appearance.NewPresetsTest" --tests "com.termux.app.data.appearance.BackgroundGalleryStoreTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

Add Catppuccin Latte, Tokyo Night Storm, Rosé Pine Moon, Gruvbox Light Hard with upstream values and contrast fixes. Gallery stores `filesDir/backgrounds/gallery/` entries and a path list in prefs; thumbnails reuse `decodeSampledBitmap`; prune on read. Render a horizontal thumbnail row under the background image row.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.appearance.NewPresetsTest" --tests "com.termux.app.data.appearance.BackgroundGalleryStoreTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java app/src/test/java
git commit -m "Added(appearance): Add presets and background image gallery"
```

## Phase 4 — Integration and Verification

### Task 13: Transparency, settings search, and docs

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `res/values/strings.xml`
- Modify: `docs/ledger/manual-checks.md`

- [ ] **Step 1: Add transparency local**

Provide `LocalChromeTransparency` from `TermuxShellTheme` using `DisplaySettings.interfaceTransparency`; apply it to Compose app surfaces (Appearance, Snippets, Backup, floating window). Keep the 0–70 clamp.

- [ ] **Step 2: Add search entries**

Add leaf rows for Chrome source, mode, accent, contrast, transparency, session bar placement, density, actions, extra-keys scale/style/pages, margins, palette trigger, bubble size, wallpaper fit, and tint.

- [ ] **Step 3: Add manual checks**

Append the spec's manual checklist to `docs/ledger/manual-checks.md`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java app/src/main/res docs/ledger/manual-checks.md
git commit -m "Changed(settings): Index customization controls and document device checks"
```

### Task 14: Full gate and final review

- [ ] **Step 1: Run all unit tests**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL; all modules pass.

- [ ] **Step 2: Run lint**

Run: `./gradlew lint`
Expected: BUILD SUCCESSFUL; no new errors.

- [ ] **Step 3: Verify layering**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.LayeringTest"`
Expected: PASS.

- [ ] **Step 4: Review the diff**

Run: `git diff --stat origin/master...HEAD` and `git status --short`.
Expected: only planned files; no generated assets; no 32-bit ABI changes.

- [ ] **Step 5: Commit any final test fixes**

```bash
git add -A
git commit -m "Fixed(customization): Resolve final test and lint findings"
```
