# UI Accessibility Audit Fixes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the accessibility and UX findings from the 2026-12-12 static UI audit without regressing the shell's fixed-width session tabs, reduced-motion support, or theme architecture.

**Architecture:** Small, independent Compose/theme fixes. Domain colour maths stay pure and unit-tested; Compose behaviour gets Robolectric UI tests where semantics or layout are observable; purely visual changes are gated by a manual device checklist. Transparency keeps its user setting: inactive tabs stay transparent inside a thin outline, while bar icons and handles get opaque local backings.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Robolectric 4.18.1, `createComposeRule`, Gradle 9.9.3, JDK 21.

**Spec:** No separate design doc. The audit findings and the decisions taken for each are restated in [Findings and Decisions](#findings-and-decisions) below.

## Global Constraints

- `minSdkVersion=28`, `compileSdkVersion=37`, Kotlin 2.4.21, JDK 21; `:app` ships `arm64-v8a` only. Do not add ABI filters or dependencies.
- All user-visible text goes through `app/src/main/res/values/strings.xml`. New keys need a UK-English base string only; do not hand-edit generated assets or `app/src/main/assets/`.
- Use existing tokens (`MaterialTheme.colorScheme.*`) in UI code. Do not add new hardcoded hex colours.
- `:app` layering: `ui` may not import the activity, service, application or installer; `domain` may not import Android/AndroidX/Compose.
- Unit tests run with `./gradlew :app:testDebugUnitTest --tests "<class>"`; the full gate is `./gradlew test`.
- Commit messages use Conventional Commits with a capitalised type: `Fixed(ui): ...`, `Changed(ui): ...`, `Added(ui): ...`.
- Do not change the `com.termux` package identity or `:termux-shared` public API.
- Honour `LocalShellAnimationsEnabled`; do not add unconditional animation to new UI.

## Findings and Decisions

| ID | Finding | Decision |
|---|---|---|
| H1 | 8-column ANSI swatches are ~36dp wide on a 360dp phone | T2: wrapping `FlowRow`, 48dp cells, selected border + `selected` semantics |
| H2 | `primary`/`error` are only clamped to 3:1 but used as small text | T1: enforce 4.5:1 for `primary` and `error` against the worst surface in `ThemePalette` |
| H3 | Session tab titles/subtitles marquee continuously | T3: static ellipsis; full title stays in `contentDescription` and rename flow |
| H4 | Transparent bars put text over arbitrary terminal pixels | T4: inactive tabs keep a transparent interior inside a 1dp `outlineVariant` border (chrome transparency shows through by default); bar icons and handles get opaque backings |
| M1 | Tab text column fixed at 64dp ignores font scale | T3: width scales with `LocalDensity.fontScale`, still fixed per scale |
| M2 | Terminal More menu checked state is visual only | T5: `checkable` flag + `toggleableState` semantics |
| M3 | Font-size and blink sliders have no accessible label | T6: `contentDescription` on both sliders |
| M4 | Hex field error is colour-only, Confirm silently disabled | T7: validation helper + supporting error text with live region |
| M5 | Backup switch rows: only the switch is tappable | T8: whole row `toggleable`, matching `SettingsSwitchRow` |
| M6 | Swatch selection invisible and unannounced | T2: selected border + semantics |
| M7 | Radio-like galleries lack `selectableGroup`; palette rows use Button role | T5: `selectableGroup()` and `Role.RadioButton` |
| L1 | First-run overlay ignores system-bar insets | T9 |
| L2 | Starter chips read as raw commands | T9: "Run …" description and Button role |
| L3 | Move up/down labels do not name the action | T9: formatted descriptions |
| L4 | Palette empty state is silent | T9: polite live region |
| L5 | Link URL truncated for screen readers | T9: full URL `contentDescription` |
| L6 | Search toggles rely on "Aa" / ".*" / "W" | Deferred: descriptions already exist; visible help is a product/copy decision |
| L7 | Mini key previews use 8sp | Deferred: decorative preview inside a labelled card |
| L8 | Inactive tab subtitle at 72% alpha | T3: full-opacity `onSurfaceVariant` |

## File Structure

- Modify: `app/src/main/java/com/termux/app/domain/customization/ThemePalette.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellChrome.kt`
- Modify: `app/src/main/java/com/termux/app/ui/TerminalPane.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/ui/terminal/TerminalActions.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (one call site)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/FontSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorPicker.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/CreateBackupCard.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/KeyLayoutGallery.kt`
- Modify: `app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt`
- Modify: `app/src/main/java/com/termux/app/ui/firstrun/FirstRunOverlay.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/terminal/LinkActions.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Create tests under `app/src/test/java/com/termux/app/ui/...` listed per task.

## Review Focus

- **Near-threshold themes:** an accent or ANSI red that previously passed at exactly 3:1 must now produce readable small text. T1's tests use deliberately hostile colours.
- **Large font:** 200% font scale must enlarge the tab capsule, not clip or reflow it per title. T3's density test pins the width.
- **TalkBack state:** checked/selected/error state must be spoken, not only drawn. T5/T7/T8 tests assert semantics where Compose exposes them; manual TalkBack covers the rest.
- **Bright terminal content:** at 70% transparency, light terminal pixels must not sit behind chrome text. T4 removes text from translucent areas; manual check covers every bar.
- **Long translations / narrow phones:** new wrapping swatches and first-run insets must survive 320dp and translated strings. T2 runs at 360dp; the final manual check covers 320dp and huge font.

---

### Task 1: Text-safe accent and error contrast

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/customization/ThemePalette.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/ThemePaletteTest.kt`

**Interfaces:**
- Consumes: `ColorMath.ensureContrast(foreground: Int, background: Int, minimum: Double): Int`.
- Produces: no public API change; `ChromePalette.primary`, `.error` now guarantee `>= 4.5` against `.surfaceVariant` and `.background`.

- [ ] **Step 1: Update the failing test**

Replace `low contrast accent is adjusted to three to one against background` with:

```kotlin
@Test
fun `low contrast accent and error are adjusted for body text`() {
    val palette = ThemePalette.build(
        ChromeThemeSettings(
            source = ChromeThemeSource.BUNDLED,
            accent = 0xFF000000.toInt(),
        ),
        ColorSchemes.TERMUX_DEFAULT.colors,
        dark = true,
    )
    assertTrue(ColorMath.contrastRatio(palette.primary, palette.background) >= 4.5)
    assertTrue(ColorMath.contrastRatio(palette.primary, palette.surfaceVariant) >= 4.5)
    assertTrue(ColorMath.contrastRatio(palette.error, palette.background) >= 4.5)
    assertTrue(ColorMath.contrastRatio(palette.error, palette.surfaceVariant) >= 4.5)
}
```

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest"`
Expected: FAIL on the `>= 4.5` assertion (accent was clamped to 3.0).

- [ ] **Step 3: Enforce body contrast in `ThemePalette.build`**

Change the `primary` and `error` lines to use `BODY_CONTRAST` against `surfaceVariant`:

```kotlin
val primary = ColorMath.ensureContrast(primaryBase, surfaceVariant, BODY_CONTRAST)
...
val error = ColorMath.ensureContrast(source.ansi[1], surfaceVariant, BODY_CONTRAST)
```

`surfaceVariant` is the closest surface to the text in both themes, so passing it also passes against the lighter background. Keep `secondary` and `tertiary` at `UI_CONTRAST`: they are used as surfaces/containers, not body text.

- [ ] **Step 4: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.ThemePaletteTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization/ThemePalette.kt \
  app/src/test/java/com/termux/app/domain/customization/ThemePaletteTest.kt
git commit -m "Fixed(ui): Guarantee body contrast for accent and error text"
```

---

### Task 2: ANSI swatch targets and selected state

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/ColorSectionTest.kt` (create)

**Interfaces:**
- Produces:
  - `internal fun AnsiSwatches(colors: TerminalColorSet, selectedIndex: Int? = null, onSelect: (Int) -> Unit)`
  - `ExtendedPalette` keeps its existing signature; `selectedIndex` already exists there.
- Consumes: `colorToHex(color: Int): String`, `MaterialTheme.colorScheme.primary`.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.termux.app.domain.appearance.ColorSchemes
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ColorSectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `ansi swatches meet the 48dp target and expose selection`() {
        compose.setContent {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AnsiSwatches(
                    colors = ColorSchemes.TERMUX_DEFAULT.colors,
                    selectedIndex = 1,
                    onSelect = {},
                )
            }
        }

        val node = compose.onNodeWithTag("ansi_swatch_1")
        assertTrue(node.getUnclippedBoundsInRoot().width >= 48.dp)
        node.assertIsSelected()
    }
}
```

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorSectionTest"`
Expected: FAIL — `AnsiSwatches` has no `selectedIndex` parameter and no `ansi_swatch_1` tag.

- [ ] **Step 3: Implement the swatch layout**

In `ColorSection.kt`, replace the two fixed 8-column `Row`s with one `FlowRow`:

```kotlin
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnsiSwatches(
    colors: TerminalColorSet,
    selectedIndex: Int? = null,
    onSelect: (Int) -> Unit,
) {
    Spacer(Modifier.height(8.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 0 until 16) {
            val swatchColor = colors.ansi[index]
            val selected = index == selectedIndex
            val description = stringResource(
                R.string.appearance_color_ansi,
                index,
                colorToHex(swatchColor),
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RectangleShape)
                    .background(Color(swatchColor))
                    .border(
                        width = if (selected) 2.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RectangleShape,
                    )
                    .clickable { onSelect(index) }
                    .testTag("ansi_swatch_$index")
                    .semantics {
                        contentDescription = description
                        this.selected = selected
                        role = Role.Button
                    },
            )
        }
    }
}
```

Add imports: `androidx.compose.foundation.border`, `androidx.compose.ui.platform.testTag`.

- [ ] **Step 4: Pass the selected index from `AppearanceScreen`**

Replace the ANSI call with:

```kotlin
AnsiSwatches(draft.colors, selectedIndex = selectedColorIndex) { index ->
    selectedColorIndex = index
    onColorTarget(AnsiTarget(index))
}
```

The existing `selectedColorIndex` state is already declared in `TerminalTab`.

- [ ] **Step 5: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorSectionTest"`
Expected: PASS. At 360dp with 16dp side padding, the flow wraps to five 48dp cells per row.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt \
  app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt \
  app/src/test/java/com/termux/app/ui/appearance/ColorSectionTest.kt
git commit -m "Fixed(ui): Make ANSI swatches accessible targets and expose selection"
```

---

### Task 3: Session tab readability at large font scale

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt`
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionTabTest.kt`

**Interfaces:**
- Produces:
  - `internal fun sessionTabTextWidth(density: SessionBarDensity, fontScale: Float = 1f): Dp`
  - `internal fun sessionTabWidth(density: SessionBarDensity, fontScale: Float = 1f): Dp`
  - `SessionTabWidth` stays as the font-scale-1 value for existing callers/tests.
- Consumes: `LocalDensity.current.fontScale`.

- [ ] **Step 1: Add the failing font-scale test**

Append to `SessionTabTest`:

```kotlin
@Test
fun `tab width grows with the font scale without following the title`() {
    compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale = 2f),
        ) {
            Row {
                SessionTab(
                    item = tab("bash", active = true),
                    unseen = false,
                    fromIndex = 0,
                    sessionCount = 1,
                    onSelect = {},
                    onRename = {},
                    onClose = {},
                    onMove = { _, _ -> },
                    onTabBoundsChanged = { _, _ -> },
                    snapshotTabBounds = { emptyList() },
                    animationsEnabled = false,
                    onDragStateChanged = {},
                )
            }
        }
    }

    compose.onNodeWithContentDescription("bash")
        .assertWidthIsEqualTo(sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 2f))
}
```

Update the two existing assertions from `SessionTabWidth` to `sessionTabWidth(SessionBarDensity.REGULAR, fontScale = 1f)`. Add these imports to the test file: `androidx.compose.runtime.CompositionLocalProvider`, `androidx.compose.ui.platform.LocalDensity`, `androidx.compose.ui.unit.Density`, and `com.termux.app.domain.customization.SessionBarDensity`.

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.SessionTabTest"`
Expected: FAIL to compile — `sessionTabWidth` has no `fontScale` parameter.

- [ ] **Step 3: Scale the text column**

```kotlin
internal fun sessionTabTextWidth(
    density: SessionBarDensity,
    fontScale: Float = 1f,
): Dp = when (density) {
    SessionBarDensity.COMPACT -> 40.dp
    SessionBarDensity.REGULAR -> SessionTabTextWidth
} * fontScale.coerceIn(1f, 2f)

internal fun sessionTabWidth(
    density: SessionBarDensity,
    fontScale: Float = 1f,
): Dp = sessionTabTextWidth(density, fontScale) + SessionTabChromeWidth

internal val SessionTabWidth: Dp = sessionTabWidth(SessionBarDensity.REGULAR)
```

In `SessionTab`, read `val fontScale = LocalDensity.current.fontScale` and pass it to both `sessionTabWidth(...)` and `sessionTabTextWidth(...)`.

- [ ] **Step 4: Remove the auto-marquee**

Replace both `Modifier.basicMarquee()` usages with:

```kotlin
modifier = Modifier,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
```

Remove the `basicMarquee` import and add `androidx.compose.ui.text.style.TextOverflow`. Keep `contentDescription = item.title`, so TalkBack still reads the full title and the rename flow edits it.

- [ ] **Step 5: Remove the subtitle alpha**

Change the subtitle colour from `contentColor.copy(alpha = 0.72f)` to `contentColor`. The inactive tab token is already `onSurfaceVariant`, which is contrast-checked.

- [ ] **Step 6: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.SessionTabTest"`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt \
  app/src/test/java/com/termux/app/ui/sessions/SessionTabTest.kt
git commit -m "Fixed(ui): Scale session tabs with font size and remove auto-marquee"
```

---

### Task 4: Contrast-safe backing for transparent chrome

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellChrome.kt`
- Modify: `app/src/main/java/com/termux/app/ui/TerminalPane.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`

**Interfaces:**
- Consumes: `backgroundAlpha: Float` at existing call sites.
- Produces: `SessionsRestoreHandle` and `ExtraKeysHandle` lose their `backgroundAlpha` parameters. Inactive tabs keep a transparent interior so the chrome transparency shows through; a 1dp `outlineVariant` border marks them as raised and inactive. Bar icons and handles sit on opaque `surfaceVariant` / `surface` backings. The active tab stays filled `secondaryContainer`.

- [ ] **Step 1: Outline inactive tabs, keep their interior transparent**

Leave the inactive container transparent:

```kotlin
targetValue = if (item.active) {
    MaterialTheme.colorScheme.secondaryContainer
} else {
    Color.Transparent
},
```

Give the inactive capsule a 1dp outline so it reads as raised without filling it:

```kotlin
val shapeModifier = if (item.active) {
    Modifier
} else {
    Modifier.border(
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = SessionTabShape,
    )
}
```

Apply `.then(shapeModifier)` after `.background(containerColor)` on the inner `Row`. Imports: `androidx.compose.foundation.BorderStroke`, `androidx.compose.foundation.border`.

The interior shows the bar's translucent `surface`, so the user's transparency setting is the default look. Text tokens remain `onSurfaceVariant`; verify at the default transparency and note any readability loss at the maximum.

- [ ] **Step 2: Give bar icon targets an opaque circular backing**

In `SessionsBar`, for the collapse chevron, the new-session `+`, and each `visibleActions` box, add before `.clickable` / `.combinedClickable`:

```kotlin
.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
```

Their icons are tinted `onSurfaceVariant`, which is contrast-checked against `surfaceVariant`. Import `androidx.compose.foundation.shape.CircleShape`.

Apply the same to the `SessionsRestoreHandle` `IconButton` background: use opaque `MaterialTheme.colorScheme.surface`, and on a bell flash use opaque `primaryContainer`. Remove its `backgroundAlpha` parameter. That also makes `ShellRestoreHandle`'s `chromeAlpha` parameter unused: remove it and the arguments in `ShellHost.kt`. The icon tint is `onSurface`, which is contrast-checked against `surface`.

- [ ] **Step 3: Make the empty-state prompt opaque**

In `SessionsBarEmptyState`, give the whole empty-state `Row` an opaque `surface` background and keep its text on `onSurface` / `onSurfaceVariant`, or wrap the prompt in a `secondaryContainer` chip with `onSecondaryContainer` text. Mark the leading `$` decorative with `Modifier.clearAndSetSemantics { }` only if the row has an opaque backing.

- [ ] **Step 4: Make the extra-keys handles opaque**

In `ExtraKeysBar`, change `ExtraKeysHandle`'s background to opaque `MaterialTheme.colorScheme.surface`, remove its `backgroundAlpha` parameter, and drop the argument in `TerminalPane.kt`. Verify `view_terminal_toolbar_extra_keys` key backgrounds are opaque; if the grid itself is translucent, give the bar `surface` with no alpha and keep transparency only for the sessions bar.

- [ ] **Step 5: Verify visually**

Run the app with a bright terminal background (white-on-black or a light colour scheme) and interface transparency set to 70%. Check the session tab labels, the bar icons, the restore handle, the empty-state prompt and the extra-keys handle. Inactive tabs must keep their transparent interior with a thin outline and look raised but quieter than the active tab. If the maximum transparency makes inactive titles unreadable, record it and lower `MAX_TRANSPARENCY_PERCENT` in a follow-up; do not fill the tab.

- [ ] **Step 6: Run the existing bar tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.*"`
Expected: PASS. No new unit test: Compose has no colour-contrast assertion; this step is the regression guard for layout/behaviour.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt \
  app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt \
  app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt \
  app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt \
  app/src/main/java/com/termux/app/ui/ShellChrome.kt \
  app/src/main/java/com/termux/app/ui/TerminalPane.kt \
  app/src/main/java/com/termux/app/ui/ShellHost.kt
git commit -m "Fixed(ui): Outline inactive tabs and back chrome icons"
```

---

### Task 5: Terminal menu state and radio groups

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/terminal/TerminalActions.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (one call site around `shouldKeepScreenOn()`)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt`
- Modify: `app/src/main/java/com/termux/app/ui/keys/KeyLayoutGallery.kt`
- Modify: `app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt`
- Test: `app/src/test/java/com/termux/app/ui/terminal/TerminalActionsMenuTest.kt` (create)

**Interfaces:**
- Produces:
  - `data class TerminalAction(val label: String, val enabled: Boolean = true, val checked: Boolean = false, val checkable: Boolean = false, val onSelect: () -> Unit)`
  - Menu items with `checkable = true` expose `ToggleableState.On/Off`.
- Consumes: `AnimatedShellDialog` for the test host.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.termux.app.ui.terminal

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TerminalActionsMenuTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `checkable action exposes its checked state`() {
        val state = TerminalActionsState()
        state.show(
            listOf(
                TerminalAction(
                    label = "Keep screen on",
                    checked = true,
                    checkable = true,
                    onSelect = {},
                ),
            ),
        )

        compose.setContent { TerminalActionsMenu(state) }

        compose.onNodeWithText("Keep screen on").assertIsOn()
    }
}
```

If Compose's dialog window is not visible to the test rule on Robolectric, move the item into a small test-only `Row` that applies the same semantics helper; do not weaken the assertion.

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.terminal.TerminalActionsMenuTest"`
Expected: FAIL — `TerminalAction` has no `checkable` parameter, and `assertIsOn` finds no `ToggleableState`.

- [ ] **Step 3: Add the `checkable` field and semantics**

In `TerminalActions.kt`:

```kotlin
data class TerminalAction(
    val label: String,
    val enabled: Boolean = true,
    val checked: Boolean = false,
    val checkable: Boolean = false,
    val onSelect: () -> Unit,
)
```

On each `DropdownMenuItem` add:

```kotlin
modifier = Modifier.semantics {
    if (action.checkable) {
        toggleableState = if (action.checked) ToggleableState.On else ToggleableState.Off
    }
},
```

Imports: `androidx.compose.ui.semantics.toggleableState`, `androidx.compose.ui.state.ToggleableState`.

- [ ] **Step 4: Mark the keep-screen-on action checkable**

In `TermuxActivity.showTerminalActionsMenu`, extend the local `add` helper with `checkable: Boolean = false` and pass it to `TerminalAction`. Add `checkable = true` for `CONTEXT_MENU_TOGGLE_KEEP_SCREEN_ON`. Leave all other actions at the default.

- [ ] **Step 5: Add the selectable groups**

- `ThemeGallery`: put `Modifier.selectableGroup()` on the outer `Column`.
- `KeyLayoutGallery`: put `Modifier.selectableGroup()` on the `LazyRow`.
- `CommandPalette`: put `Modifier.selectableGroup()` on the result `LazyColumn`; change the row role from `Role.Button` to `Role.RadioButton`.

Imports: `androidx.compose.foundation.selection.selectableGroup`.

- [ ] **Step 6: Run the test and the palette tests**

```bash
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.terminal.TerminalActionsMenuTest"
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.palette.*"
```

Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/terminal/TerminalActions.kt \
  app/src/main/java/com/termux/app/TermuxActivity.kt \
  app/src/main/java/com/termux/app/ui/appearance/ThemeGallery.kt \
  app/src/main/java/com/termux/app/ui/keys/KeyLayoutGallery.kt \
  app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt \
  app/src/test/java/com/termux/app/ui/terminal/TerminalActionsMenuTest.kt
git commit -m "Fixed(ui): Announce terminal menu state and group radio lists"
```

---

### Task 6: Accessible slider labels

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/FontSection.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceControlLabelsTest.kt` (create)

**Interfaces:**
- Produces: cursor blink slider has `contentDescription` `"Cursor blink rate"`; font size slider has `contentDescription` `"Font size"`.
- Consumes: `stringResource`.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceControlLabelsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `font size and blink sliders have accessible names`() {
        compose.setContent {
            Column {
                FontSizeRow(size = 14, range = 10..30, onChange = {})
                BlinkRow(rate = 500, onChange = {})
            }
        }

        compose.onNodeWithContentDescription("Font size").assertExists()
        compose.onNodeWithContentDescription("Cursor blink rate").assertExists()
    }
}
```

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceControlLabelsTest"`
Expected: FAIL — no node has either description.

- [ ] **Step 3: Add the strings and semantics**

In `strings.xml` add:

```xml
<string name="appearance_cursor_blink_rate">Cursor blink rate</string>
```

In `FontSizeRow`, hoist the label and add it to the `Slider`:

```kotlin
val fontSizeLabel = stringResource(R.string.appearance_font_size)
Slider(
    // existing parameters...
    modifier = Modifier.semantics { contentDescription = fontSizeLabel },
)
```

In `BlinkRow`, do the same for the rate slider:

```kotlin
val blinkLabel = stringResource(R.string.appearance_cursor_blink_rate)
Slider(
    // existing parameters...
    modifier = Modifier.semantics { contentDescription = blinkLabel },
)
```

Imports: `androidx.compose.ui.res.stringResource`, `androidx.compose.ui.semantics.contentDescription`, `androidx.compose.ui.semantics.semantics`.

- [ ] **Step 4: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceControlLabelsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/appearance/FontSection.kt \
  app/src/main/res/values/strings.xml \
  app/src/test/java/com/termux/app/ui/appearance/AppearanceControlLabelsTest.kt
git commit -m "Fixed(ui): Label the font-size and blink sliders"
```

---

### Task 7: Explain the hex colour error

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/appearance/ColorPicker.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/appearance/ColorPickerTest.kt`

**Interfaces:**
- Produces: `internal fun isHexError(text: String): Boolean` — true for non-blank text that `parseColor` rejects.
- Consumes: `parseColor(text: String): Int?`.

- [ ] **Step 1: Write the failing test**

Append to `ColorPickerTest`:

```kotlin
@Test
fun `invalid non-blank hex text is an error`() {
    assertTrue(isHexError("zz"))
    assertTrue(isHexError("#12345"))
    assertFalse(isHexError(""))
    assertFalse(isHexError("#123456"))
}
```

Add `org.junit.Assert.assertFalse` / `assertTrue` imports if missing.

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorPickerTest"`
Expected: FAIL to compile — `isHexError` is missing.

- [ ] **Step 3: Implement the helper and the supporting text**

```kotlin
internal fun isHexError(text: String): Boolean =
    text.isNotBlank() && parseColor(text) == null
```

In `ColorPickerDialog`, compute:

```kotlin
val hexError = isHexError(hexText)
```

Use `isError = hexError` and:

```kotlin
supportingText = if (hexError) {
    {
        Text(
            text = stringResource(R.string.appearance_color_picker_hex_error),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
} else {
    null
},
```

Add to `strings.xml`:

```xml
<string name="appearance_color_picker_hex_error">Enter a hex colour like #RRGGBB</string>
```

- [ ] **Step 4: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.ColorPickerTest"`
Expected: PASS.

- [ ] **Step 5: Manual check**

Open Appearance → any colour → type `zz` in Hex. The field shows the error text; TalkBack announces it; Confirm stays disabled.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/appearance/ColorPicker.kt \
  app/src/main/res/values/strings.xml \
  app/src/test/java/com/termux/app/ui/appearance/ColorPickerTest.kt
git commit -m "Fixed(ui): Explain invalid hex colours in the picker"
```

---

### Task 8: Backup switch rows and error announcements

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/CreateBackupCard.kt`
- Test: `app/src/test/java/com/termux/app/ui/backup/BackupScreenComponentsTest.kt` (create)

**Interfaces:**
- Produces: `internal fun SwitchRow(text: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit)` — whole row is the toggle target.
- Consumes: `Modifier.toggleable(value, role = Role.Switch, enabled, onValueChange)`.

- [ ] **Step 1: Write the failing test**

```kotlin
package com.termux.app.ui.backup

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupScreenComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tapping the backup switch label toggles the row`() {
        var toggled = false
        compose.setContent {
            SwitchRow(
                text = "Include home",
                checked = false,
                enabled = true,
                onCheckedChange = { toggled = it },
            )
        }

        compose.onNodeWithText("Include home").performClick()

        assertTrue(toggled)
    }
}
```

- [ ] **Step 2: Run it and verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.backup.BackupScreenComponentsTest"`
Expected: FAIL — the label is not clickable.

- [ ] **Step 3: Make the whole row toggleable**

```kotlin
Row(
    modifier = Modifier
        .fillMaxWidth()
        .toggleable(
            value = checked,
            role = Role.Switch,
            enabled = enabled,
            onValueChange = onCheckedChange,
        ),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = null, enabled = enabled)
}
```

Imports: `androidx.compose.foundation.selection.toggleable`, `androidx.compose.ui.semantics.Role`.

- [ ] **Step 4: Announce the create-card label error**

In `CreateBackupCard`, add to the `supportingText` `Text`:

```kotlin
modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
```

Imports: `androidx.compose.ui.semantics.LiveRegionMode`, `liveRegion`, `semantics`.

- [ ] **Step 5: Run the test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.backup.BackupScreenComponentsTest"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt \
  app/src/main/java/com/termux/app/ui/backup/CreateBackupCard.kt \
  app/src/test/java/com/termux/app/ui/backup/BackupScreenComponentsTest.kt
git commit -m "Fixed(ui): Make backup switch rows tappable and announce label errors"
```

---

### Task 9: Low-severity shell polish

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/firstrun/FirstRunOverlay.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt`
- Modify: `app/src/main/java/com/termux/app/ui/terminal/LinkActions.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Produces: first-run content respects `WindowInsets.safeDrawing`; starter chips expose "Run …"; move buttons expose "Move … up/down"; palette empty state is a polite live region; link sheet exposes the full URL.
- Consumes: existing labels.

- [ ] **Step 1: Add the new strings**

```xml
<string name="starter_command_run">Run %1$s</string>
<string name="appearance_layout_move_up_action">Move %1$s up</string>
<string name="appearance_layout_move_down_action">Move %1$s down</string>
```

- [ ] **Step 2: Apply the first-run insets**

In `FirstRunOverlay`, add `.windowInsetsPadding(WindowInsets.safeDrawing)` before `.imePadding()` on the scrolling `Column`, and import `androidx.compose.foundation.layout.WindowInsets`, `safeDrawing`, `windowInsetsPadding`.

- [ ] **Step 3: Label the starter chips**

Wrap each starter `Box` with a hoisted description:

```kotlin
val runLabel = stringResource(R.string.starter_command_run, starterLabel(starter.command))
Box(
    modifier = Modifier
        // existing modifiers...
        .semantics {
            contentDescription = runLabel
            role = Role.Button
        },
)
```

The existing `Text` remains the visual label. Import `androidx.compose.ui.semantics.Role`.

- [ ] **Step 4: Name the move actions**

In `LayoutSection`, compute `val actionLabel = stringResource(action.labelRes())` inside the loop. Use:

```kotlin
Icon(SessionIcons.ChevronUp, contentDescription = stringResource(R.string.appearance_layout_move_up_action, actionLabel))
Icon(SessionIcons.ChevronDown, contentDescription = stringResource(R.string.appearance_layout_move_down_action, actionLabel))
```

- [ ] **Step 5: Announce palette emptiness and expose the link URL**

- `CommandPalette`: add `Modifier.semantics { liveRegion = LiveRegionMode.Polite }` to the `palette_no_match` `Text`.
- `LinkActions`: add `.semantics { contentDescription = state.url }` to the URL `Text` so TalkBack always reads the complete URL even when the visual text is ellipsized.

- [ ] **Step 6: Build and run the affected tests**

```bash
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.palette.*"
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.*"
```

Expected: PASS.

- [ ] **Step 7: Manual check**

Landscape first-run screen: Install/Skip clear of system bars. Empty sessions bar: chips announce "Run …". Appearance → Layout: move buttons name the action. Palette with no match: TalkBack announces the empty message. Link sheet: TalkBack reads the full URL.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/firstrun/FirstRunOverlay.kt \
  app/src/main/java/com/termux/app/ui/sessions/SessionsBarEmptyState.kt \
  app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt \
  app/src/main/java/com/termux/app/ui/palette/CommandPalette.kt \
  app/src/main/java/com/termux/app/ui/terminal/LinkActions.kt \
  app/src/main/res/values/strings.xml
git commit -m "Fixed(ui): Polish first-run insets, chip and menu labels"
```

---

### Task 10: Whole-suite verification

**Files:**
- No code changes.

- [ ] **Step 1: Run the app unit tests**

```bash
./gradlew :app:testDebugUnitTest
```

Expected: BUILD SUCCESSFUL.

- [ ] **Step 2: Run the full gate**

```bash
./gradlew test
```

Expected: BUILD SUCCESSFUL for all four modules. Takes a few minutes.

- [ ] **Step 3: Run lint**

```bash
./gradlew :app:lint
```

Expected: no new accessibility/Compose warnings compared with `master`.

- [ ] **Step 4: Device checklist**

Run on the target phone and record results in `docs/ledger/manual-checks.md`:

- TalkBack: session tab (title, state, menu), terminal More menu (keep-screen-on on/off), colour swatch selection, hex error, backup switches, palette empty state, link URL.
- Font scale 200%: session tabs widen, titles ellipsize, no clipping; appearance and backup forms scroll.
- Light and dark theme: accent/error text readable; no hardcoded colour regressions.
- Interface transparency 70% with a bright terminal: all chrome text/icons readable, gaps still show the terminal.
- 320dp width, landscape, hardware keyboard focus order through dialogs.

- [ ] **Step 5: Commit any test-only fixes if required**

Only if the checklist changed code; otherwise no commit.
