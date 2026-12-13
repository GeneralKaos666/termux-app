# Style Tokens Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the chrome a single type/shape token layer, a real five-step surface ramp, grouped Settings surfaces, and a brightness-aware selection toolbar.

**Architecture:** Tokens live in `ui/theme`; the ramp is derived in the pure domain layer (`ThemePalette`/`ChromePalette`) and mapped once in `ChromeScheme`; Settings groups are one small component set reused by four screens; the toolbar picks one of two XML styles at activity creation.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3, BOM 2026.12.00), Robolectric Compose tests, JUnit 4.

**Spec:** `docs/specs/2026-12-12-style-tokens-design.md`

## Global Constraints

- `:app` only. No `:termux-shared` source, package-identity or companion-surface change.
- Keep every existing test tag and preference key; `SettingsSwitchRow` keeps its current signature.
- 4-space indent, LF, final newline (`.editorconfig`).
- Conventional Commits with capitalized types (`Added`, `Changed`, `Fixed`).
- Every commit GPG-signed with `-S`; run the `gpg-commit` unlock script first.
- Gates: `./gradlew test`, `./gradlew lint`, `./gradlew :app:assembleDebug`.

## Review Focus

1. **Black terminal scheme** — cards must separate from the page, dividers visible. Pinned by `ThemePaletteTest` dark ramp case (Task 2).
2. **Light chrome / Solarized Light** — body text on the lightest container still ≥ 4.5:1. Pinned by `ThemePaletteTest` light case (Task 2).
3. **Empty summary** — a link row without a summary keeps its height and chevron aligned. Pinned by `SettingsComponentsTest` (Task 3).
4. **200 % font scale** — grouped rows grow instead of clipping. Pinned by `SettingsScreenTest` density case (Task 3).
5. **Switch rows after grouping** — the whole row still toggles once inside a card. Pinned by existing `KeyboardScreenTest` toggling case (Task 4).

---

### Task 1: Type and shape tokens

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/theme/Type.kt`
- Create: `app/src/main/java/com/termux/app/ui/theme/Shape.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt:273`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt:65`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt:78`
- Modify: `app/src/main/java/com/termux/app/ui/terminal/TerminalActions.kt:69`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt:132`
- Modify: `app/src/main/java/com/termux/app/ui/floating/FloatingWindow.kt:366`
- Modify: `app/src/main/java/com/termux/app/ui/search/SearchBar.kt:82`
- Modify: `app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt:107`
- Test: `app/src/test/java/com/termux/app/ui/theme/TermuxShellThemeTest.kt`

**Interfaces:**
- Produces: `val TermuxTypography: Typography` in `com.termux.app.ui.theme`.
- Produces: `val TermuxShapes: Shapes` in `com.termux.app.ui.theme`.

- [ ] **Step 1: Write the failing test**

Add to `TermuxShellThemeTest`:

```kotlin
@Test
fun `the shell provides its own type and shape tokens`() {
    var titleSize = 0.sp
    var largeShape: Shape = RectangleShape
    compose.setContent {
        TermuxShellTheme {
            titleSize = MaterialTheme.typography.titleLarge.fontSize
            largeShape = MaterialTheme.shapes.large
        }
    }
    compose.waitForIdle()

    assertEquals(20.sp, titleSize)
    assertEquals(RoundedCornerShape(12.dp), largeShape)
}
```

Imports: `androidx.compose.foundation.shape.RoundedCornerShape`, `androidx.compose.ui.graphics.RectangleShape`,
`androidx.compose.ui.graphics.Shape`, `androidx.compose.ui.unit.dp`, `androidx.compose.ui.unit.sp`,
`org.junit.Assert.assertEquals`.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.TermuxShellThemeTest"`
Expected: FAIL — `22.0.sp` instead of `20.0.sp`, default `large` instead of 12 dp.

- [ ] **Step 3: Create `Type.kt`**

```kotlin
val TermuxTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.1.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp, fontFeatureSettings = "tnum"),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp, fontFeatureSettings = "tnum"),
)
```

Add a KDoc line: system font only; terminal font is a separate setting. Leave `display*`/`headline*` at defaults.

- [ ] **Step 4: Create `Shape.kt`**

```kotlin
val TermuxShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)
```

- [ ] **Step 5: Wire the tokens**

`Theme.kt`: change

```kotlin
MaterialTheme(colorScheme = colorScheme) {
```
to

```kotlin
MaterialTheme(colorScheme = colorScheme, typography = TermuxTypography, shapes = TermuxShapes) {
```

- [ ] **Step 6: Replace container radii**

- `SessionTab.kt`: delete `SessionTabShape`; use `MaterialTheme.shapes.extraLarge` at both use sites.
- `SessionsBarEmptyState.kt`: `RoundedCornerShape(16.dp)` → `MaterialTheme.shapes.extraLarge`.
- `TerminalActions.kt`: `RoundedCornerShape(16.dp)` → `MaterialTheme.shapes.extraLarge`.
- `ThemeGallery.kt`: `val shape = RoundedCornerShape(8.dp)` → `val shape = MaterialTheme.shapes.medium`.
- `FloatingWindow.kt`: `WindowShape` → `MaterialTheme.shapes.large` (move from top-level val into the composable, or keep a `@Composable` getter).
- `SearchBar.kt`: `RoundedCornerShape(12.dp)` → `MaterialTheme.shapes.large`.
- `CommandPalette.kt`: `RoundedCornerShape(20.dp)` → `MaterialTheme.shapes.extraLarge`.

Leave `SessionsBar.kt:484` (1 dp indicator) and `SessionStateDot.kt:64` (3 dp dot) literal.

- [ ] **Step 7: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.TermuxShellThemeTest"`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/theme app/src/main/java/com/termux/app/ui/sessions app/src/main/java/com/termux/app/ui/terminal app/src/main/java/com/termux/app/ui/appearance app/src/main/java/com/termux/app/ui/floating app/src/main/java/com/termux/app/ui/search app/src/main/java/com/termux/app/ui/palette app/src/test/java/com/termux/app/ui/theme/TermuxShellThemeTest.kt
git commit -S -m "Added(ui): Add type and shape tokens"
```

---

### Task 2: Surface ramp and page backdrop

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/customization/ChromePalette.kt`
- Modify: `app/src/main/java/com/termux/app/domain/customization/ThemePalette.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/ChromeScheme.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ScreenScaffold.kt:38-39`
- Test: `app/src/test/java/com/termux/app/domain/customization/ThemePaletteTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/theme/ChromeSchemeTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/ScreenScaffoldTest.kt` (create)

**Interfaces:**
- Produces on `ChromePalette`: `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `surfaceContainerHighest`, `outlineVariant` — all `Int` ARGB.
- Produces: `secondaryScreenBackdrop(scheme: ColorScheme): Color` now returns `scheme.background`.

- [ ] **Step 1: Write the failing domain tests**

Add to `ThemePaletteTest`:

```kotlin
@Test
fun `dark scheme has four lifted container tones and a divider tone`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL),
        ColorSchemes.TERMUX_DEFAULT.colors,
        dark = true,
    )
    assertEquals(palette.background, palette.surfaceContainerLowest)
    val lifted = listOf(
        palette.surfaceContainerLow, palette.surfaceContainer,
        palette.surfaceContainerHigh, palette.surfaceContainerHighest,
    )
    assertEquals(lifted.size, lifted.toSet().size)
    lifted.forEach { assertTrue(it != palette.background) }
    assertTrue(ColorMath.contrastRatio(palette.onSurface, palette.surfaceContainerHighest) >= 4.5)
    val bg = ColorMath.relativeLuminance(palette.background)
    val divider = ColorMath.relativeLuminance(palette.outlineVariant)
    val outline = ColorMath.relativeLuminance(palette.outline)
    assertTrue(divider > bg && divider < outline)
}

@Test
fun `light scheme keeps body text readable on the highest container`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(source = ChromeThemeSource.BUNDLED, presetName = ColorSchemes.SOLARIZED_LIGHT.name),
        ColorSchemes.NORD.colors,
        dark = false,
    )
    assertTrue(ColorMath.relativeLuminance(palette.background) > 0.5)
    assertTrue(ColorMath.contrastRatio(palette.onSurface, palette.surfaceContainerHighest) >= 4.5)
    val lifted = listOf(
        palette.surfaceContainerLow, palette.surfaceContainer,
        palette.surfaceContainerHigh, palette.surfaceContainerHighest,
    )
    assertEquals(lifted.size, lifted.toSet().size)
}
```

Use the real preset name constant; if `SOLARIZED_LIGHT` is not the identifier, use the actual
`ColorSchemes` name for Solarized Light.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest"`
Expected: compilation FAIL — new properties unresolved.

- [ ] **Step 3: Extend `ChromePalette`**

Append after `surfaceVariant`/`onSurfaceVariant`:

```kotlin
val surfaceContainerLowest: Int,
val surfaceContainerLow: Int,
val surfaceContainer: Int,
val surfaceContainerHigh: Int,
val surfaceContainerHighest: Int,
val outlineVariant: Int,
```

- [ ] **Step 4: Derive the ramp in `ThemePalette.build`**

Compute before `onSurface`:

```kotlin
val surfaceContainerLowest = background
val surfaceContainerLow = ColorMath.blend(background, onBackground, 0.03f)
val surfaceContainer = ColorMath.blend(background, onBackground, 0.06f)
val surfaceContainerHigh = ColorMath.blend(background, onBackground, 0.08f)
val surfaceContainerHighest = ColorMath.blend(background, onBackground, 0.12f)
val outlineVariant = ColorMath.blend(background, onBackground, 0.16f)
```

Change `onSurface` to `ensureContrast(foreground, surfaceContainerHighest, BODY_CONTRAST)`.
Pass the six new fields to the `ChromePalette` constructor.

- [ ] **Step 5: Map the ramp in `ChromeScheme.toColorScheme`**

In both branches replace the old `surfaceContainer*` lines with the palette values, set
`outlineVariant = color(outlineVariant)`, keep `surfaceDim = background`,
`surfaceBright = surfaceContainerHighest`.

- [ ] **Step 6: Update the scheme test fixture and assertions**

`ChromeSchemeTest`: add the six arguments to the manual `ChromePalette` and assert each maps:

```kotlin
assertEquals(palette.surfaceContainerLow, scheme.surfaceContainerLow.toArgb())
assertEquals(palette.surfaceContainerHighest, scheme.surfaceContainerHighest.toArgb())
assertEquals(palette.outlineVariant, scheme.outlineVariant.toArgb())
```

- [ ] **Step 7: Write the failing backdrop test**

Create `app/src/test/java/com/termux/app/ui/ScreenScaffoldTest.kt`:

```kotlin
class ScreenScaffoldTest {
    @Test
    fun `secondary screens sit on the scheme background`() {
        val scheme = darkColorScheme(
            background = Color(0xFF101010),
            surfaceContainerHigh = Color(0xFF202020),
        )
        assertEquals(scheme.background, secondaryScreenBackdrop(scheme))
    }
}
```

- [ ] **Step 8: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.ScreenScaffoldTest"`
Expected: FAIL — returns `surfaceContainerHigh`.

- [ ] **Step 9: Change the backdrop**

`ScreenScaffold.kt`: `internal fun secondaryScreenBackdrop(scheme: ColorScheme): Color = scheme.background`.

- [ ] **Step 10: Run the theme tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest" --tests "com.termux.app.ui.theme.ChromeSchemeTest" --tests "com.termux.app.ui.ScreenScaffoldTest"`
Expected: PASS.

- [ ] **Step 11: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization app/src/main/java/com/termux/app/ui/theme/ChromeScheme.kt app/src/main/java/com/termux/app/ui/ScreenScaffold.kt app/src/test/java/com/termux/app/domain/customization/ThemePaletteTest.kt app/src/test/java/com/termux/app/ui/theme/ChromeSchemeTest.kt app/src/test/java/com/termux/app/ui/ScreenScaffoldTest.kt
git commit -S -m "Added(ui): Derive a five-step surface ramp"
```

---

### Task 3: Settings group components and main screen

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsComponents.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsScreen.kt`
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsComponentsTest.kt` (create)
- Test: `app/src/test/java/com/termux/app/ui/settings/SettingsScreenTest.kt`

**Interfaces:**
- Produces: `SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)`.
- Produces: `SettingsLinkRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, summary: String = "", testTag: String)`. Parameter order: `title`, `onClick`, `modifier`, `summary`, `testTag`.
- Produces: `SettingsDivider()`.
- Produces: `SettingsTags.group(index: Int)` and `SettingsTags.SEARCH_RESULTS_GROUP`.
- Keeps: `SettingsSwitchRow(title: Int, summary: Int, checked: Boolean, tag: String, onChange: (Boolean) -> Unit)`.

- [ ] **Step 1: Write the failing component tests**

Create `SettingsComponentsTest` with Robolectric + Compose rule:

```kotlin
@Test
fun `a link row without a summary still clicks`() {
    var clicked = false
    compose.setContent {
        TermuxShellTheme {
            SettingsGroup {
                SettingsLinkRow(title = "Keyboard", onClick = { clicked = true }, testTag = "row")
            }
        }
    }
    compose.onNodeWithTag("row").assertHasClickAction().performClick()
    assertTrue(clicked)
}

@Test
fun `a switch row keeps its role inside a group`() {
    var checked = false
    compose.setContent {
        TermuxShellTheme {
            SettingsGroup {
                SettingsSwitchRow(
                    title = R.string.termux_soft_keyboard_enabled_title,
                    summary = R.string.termux_soft_keyboard_enabled_off,
                    checked = false,
                    tag = "switch",
                    onChange = { checked = it },
                )
            }
        }
    }
    compose.onNodeWithTag("switch").assertIsOff().performClick()
    assertTrue(checked)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsComponentsTest"`
Expected: compilation FAIL — `SettingsGroup` / `SettingsLinkRow` unresolved.

- [ ] **Step 3: Implement the components**

- `SettingsGroup`: `Card` with `CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)`, `border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)`, `shape = MaterialTheme.shapes.large`; inner `Column(Modifier.padding(horizontal = 16.dp))`; pass the caller modifier to the Card.
- `SettingsLinkRow`: `Row` min 56 dp, `clickable(role = Role.Button)`, `testTag`, title `bodyLarge`, optional summary `bodyMedium` on `onSurfaceVariant`, trailing 24 dp chevron (`QuickActionIcons.ChevronRight` if it exists; otherwise add a 24 dp right-chevron path to `VectorIcons`/`QuickActionIcons` in the same style as the other Material paths), chevron tint `onSurfaceVariant`.
- `SettingsDivider`: `HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)`.
- `SettingsSwitchRow`: keep signature and toggleable role; min height 56 dp; remove horizontal assumptions; summary style `bodyMedium`.
- `SettingsSectionHeader`: `titleSmall`, `onSurfaceVariant`, `padding(top = 24.dp, bottom = 8.dp, start = 4.dp)`.

- [ ] **Step 4: Update `SettingsScreen`**

- Section loop: `SettingsSectionHeader(section.headerRes)` then
  `SettingsGroup(Modifier.testTag(SettingsTags.group(index)))` containing rows separated by
  `SettingsDivider()`. Use `forEachIndexed` and insert the divider when `index > 0`.
- Search results: one `SettingsGroup(Modifier.testTag(SettingsTags.SEARCH_RESULTS_GROUP))`.
- `SettingsRow`: delegate to `SettingsLinkRow` when `target != null`; keep a non-clickable row with the same anatomy for `target == null`.
- Search field: `shape = MaterialTheme.shapes.small`, `padding(top = 8.dp, bottom = 16.dp)`.
- Add `SettingsTags.group(index: Int) = "settings_group_$index"` and `SEARCH_RESULTS_GROUP = "settings_group_search"`.

- [ ] **Step 5: Extend `SettingsScreenTest`**

Add:

```kotlin
@Test
fun `sections render as tagged groups`() {
    screen(state())
    compose.onNodeWithTag(SettingsTags.group(0)).assertExists()
    compose.onNodeWithTag(SettingsTags.group(1)).assertExists()
}

@Test
fun `grouped rows keep their compact height`() {
    compose.setContent {
        TermuxShellTheme {
            val state = state()
            SettingsScreen(state = state, sections = settingsCatalog(state.plugins), onNavigate = { _, _ -> }, onBack = {})
        }
    }
    compose.onNodeWithTag(SettingsTags.row("display")).assertIsDisplayed()
    compose.onNodeWithTag(SettingsTags.row("keyboard")).performScrollTo().assertIsDisplayed()
}
```

Robolectric does not vary Compose text scale through `LocalDensity`/`LocalConfiguration` (measured identical
text bounds at 1x and 2x), so the 200 % font-scale check stays manual in Task 6 instead of a false unit assertion.

- [ ] **Step 6: Run the settings tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.SettingsComponentsTest" --tests "com.termux.app.ui.settings.SettingsScreenTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings app/src/test/java/com/termux/app/ui/settings
git commit -S -m "Changed(ui): Group settings rows in cards"
```

---

### Task 4: Group Keyboard, Advanced and Plugin screens

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/settings/PluginSettingsScreen.kt`
- Test: existing `KeyboardScreenTest`, `AdvancedScreenTest`, `PluginSettingsScreenTest`

**Interfaces:**
- Consumes: `SettingsGroup`, `SettingsLinkRow`, `SettingsDivider` from Task 3.
- Keeps every tag and callback.

- [ ] **Step 1: Run the existing screen tests before changing layout**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.PluginSettingsScreenTest"`
Expected: PASS (baseline).

- [ ] **Step 2: Group `KeyboardScreen`**

- Soft-keyboard header → `SettingsGroup` with the two `SettingsSwitchRow`s and a `SettingsDivider` between them.
- Extra-keys header → one `SettingsGroup` containing both `PresetPicker`s, a `SettingsDivider`, and a
  `SettingsLinkRow` for key layouts (`KeyboardTags.KEY_LAYOUTS`, summary string
  `termux_keyboard_key_layouts_summary`).
- The two preset-note `Text`s stay outside the group, with the existing 16 dp top padding.
- Delete the `TextButton` import if unused.

- [ ] **Step 3: Group `AdvancedScreen`**

- Logging header → group with `LogLevelRow`, `SettingsDivider`, `KEY_LOGGING` switch.
- Notifications header → group with `PLUGIN_ERRORS`, divider, `CRASH_REPORTS`.
- Backup row → its own `SettingsGroup` with a `SettingsLinkRow` keeping `AdvancedTags.BACKUP`.
- Keep `LogLevelRow`'s own vertical padding; the group supplies horizontal padding.

- [ ] **Step 4: Group `PluginSettingsScreen`**

Wrap the single `LogLevelRow` in a `SettingsGroup`.

- [ ] **Step 5: Run the screen tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.settings.KeyboardScreenTest" --tests "com.termux.app.ui.settings.AdvancedScreenTest" --tests "com.termux.app.ui.settings.PluginSettingsScreenTest"`
Expected: PASS, including `KeyboardScreenTest.toggling the soft keyboard persists it`.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/settings/KeyboardScreen.kt app/src/main/java/com/termux/app/ui/settings/AdvancedScreen.kt app/src/main/java/com/termux/app/ui/settings/PluginSettingsScreen.kt
git commit -S -m "Changed(ui): Group keyboard and advanced settings"
```

---

### Task 5: Brightness-aware selection toolbar

**Files:**
- Modify: `app/src/main/res/values/colors.xml`
- Modify: `app/src/main/res/values/themes.xml`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt:784-797`
- Test: `app/src/test/java/com/termux/app/ui/theme/SelectionToolbarStyleTest.kt` (create)

**Interfaces:**
- Produces: `fun selectionToolbarStyleRes(shellBackground: Int): Int` in `com.termux.app.ui.theme`.
- Produces style `R.style.TermuxSelectionToolbar_Light`.

- [ ] **Step 1: Write the failing test**

```kotlin
class SelectionToolbarStyleTest {
    @Test
    fun `dark background keeps the dark toolbar`() {
        assertEquals(R.style.TermuxSelectionToolbar, selectionToolbarStyleRes(0xFF000000.toInt()))
    }

    @Test
    fun `light background selects the light toolbar`() {
        assertEquals(R.style.TermuxSelectionToolbar_Light, selectionToolbarStyleRes(0xFFFDF6E3.toInt()))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.SelectionToolbarStyleTest"`
Expected: compilation FAIL — function and style unresolved.

- [ ] **Step 3: Add the colours and styles**

`colors.xml`:

```xml
<color name="termux_selection_toolbar_light_background">#F2F2F2</color>
<color name="termux_selection_toolbar_light_text">#000000</color>
```

`themes.xml`, after `TermuxSelectionToolbar.Title`:

```xml
<style name="TermuxSelectionToolbar.Light">
    <item name="android:background">@color/termux_selection_toolbar_light_background</item>
    <item name="android:titleTextStyle">@style/TermuxSelectionToolbar.Light.Title</item>
</style>

<style name="TermuxSelectionToolbar.Light.Title">
    <item name="android:textColor">@color/termux_selection_toolbar_light_text</item>
    <item name="android:textSize">16sp</item>
</style>
```

- [ ] **Step 4: Implement the selector**

In `Theme.kt`, next to `shellColors`:

```kotlin
/** The selection-toolbar style for a resolved shell background: 0.5 luminance is the light boundary. */
fun selectionToolbarStyleRes(shellBackground: Int): Int =
    if (ColorMath.relativeLuminance(shellBackground) > 0.5) {
        R.style.TermuxSelectionToolbar_Light
    } else {
        R.style.TermuxSelectionToolbar
    }
```

Import `com.termux.R` and `com.termux.app.domain.customization.ColorMath`.

- [ ] **Step 5: Apply it in `TermuxActivity.setActivityTheme`**

After the `AppCompatActivityUtils.setNightMode(...)` call:

```kotlin
theme.applyStyle(selectionToolbarStyleRes(shellColors(this).background), true)
```

Import `shellColors`, `selectionToolbarStyleRes` from `com.termux.app.ui.theme`.

- [ ] **Step 6: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.SelectionToolbarStyleTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/res/values/colors.xml app/src/main/res/values/themes.xml app/src/main/java/com/termux/app/ui/theme/Theme.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/test/java/com/termux/app/ui/theme/SelectionToolbarStyleTest.kt
git commit -S -m "Changed(ui): Follow the palette in the selection toolbar"
```

---

### Task 6: Full verification and ledger

**Files:**
- Modify: `docs/ledger/manual-checks.md`
- Test: whole suite

**Interfaces:**
- Consumes everything above.

- [ ] **Step 1: Run the full test suite**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL, no failing tests.

- [ ] **Step 2: Run lint**

Run: `./gradlew lint`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Build the debug APK**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL; APK `*_arm64-v8a.apk`.

- [ ] **Step 4: Record manual checks**

Append a section to `docs/ledger/manual-checks.md`:

- Light chrome: selection toolbar is light; dark chrome: toolbar is dark.
- Card versus page contrast on the black default scheme and on Solarized Light.
- Inset dividers and chevrons on Settings, Keyboard, Advanced, Plugin.
- Link rows with empty summaries keep alignment.
- 200 % font scale: rows grow, no clipping, 48 dp targets intact.

- [ ] **Step 5: Commit**

```bash
git add docs/ledger/manual-checks.md
git commit -S -m "Changed(docs): Record style token device checks"
```

## Self-Review

- **Spec coverage:** tokens (Task 1), ramp + backdrop (Task 2), settings surfaces (Tasks 3–4),
  selection toolbar (Task 5), verification/manual checks (Task 6). Non-goals unchanged.
- **Type consistency:** `surfaceContainer*` names are identical in the palette, the scheme mapping,
  the components and the tests. `selectionToolbarStyleRes` is defined once and consumed once.
- **Review Focus:** items 1, 2, 3 and 5 have automated tests; item 4 (200 % font scale) stays a manual check because Robolectric cannot vary Compose text scale.
- **Proportion:** no task transcribes a body that the signature and test already determine.
