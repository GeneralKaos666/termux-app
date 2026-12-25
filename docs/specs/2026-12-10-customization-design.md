# App customization design

**Status:** implemented. **Decision owner:** maintainer. **Date:** 2026-12-10.

## Problem

The fork exposes a mature terminal appearance editor, but the app chrome is fixed: a Material You
dark scheme on API 31+ and a grey fallback below, with no user choice. Layout is only partly
configurable, through `termux.properties`, and those values have no UI. Terminal extras such as
wallpaper fit, font weight, and an image gallery are missing.

Users want one place to personalize the app itself: chrome theme, terminal look, and layout. The
work spans three layers but shares one preferences store, one palette engine, and one Appearance
hub, so it ships as one spec in four phases.

## Goals

- Let users choose chrome colors independently of system Material You.
- Let chrome follow the terminal scheme, including a light or dark override.
- Expose layout controls that currently require editing `termux.properties`.
- Extend the terminal editor with wallpaper fit/tint, font weight, more presets, and an image
  gallery.
- Keep terminal appearance file-driven and keep the existing staged Apply flow.
- Preserve explicit `night-mode` choices and every existing terminal setting.

## Non-goals

- No package-identity, companion-app, or `:termux-shared` public-API changes.
- No true glyph fallback chain (Android renders one `Typeface`; see Limits).
- No arbitrary user-defined toolbar buttons; only existing session-bar actions.
- No theme import/export format in this iteration.
- No per-scheme background-image memory.

## Approach

A central theme engine plus a tabbed Appearance hub.

- `domain/theme` builds an ARGB `ChromePalette` from a bundled preset or the applied terminal
  scheme. Pure Kotlin, no Android or AndroidX imports (the `LayeringTest` gate). `ui/theme` adapts
  the palette to Material 3 `ColorScheme` and supplies the system dynamic palette.
- `data/customization` persists chrome and layout settings in the existing `termux_appearance`
  preferences file and exposes `StateFlow<AppCustomization>`.
- `TermuxShellTheme` consumes the flow, so every Compose surface recolors without recreation.
- `AppearanceActivity` becomes a three-tab hub: Terminal, Chrome, Layout.
- Terminal appearance keeps its current staged Apply/Discard path and files.

Rejected alternatives:

- Per-screen settings with duplicated palette logic: inconsistent colors and no coherent
  follow-terminal mode.
- Fixed preset packs only: too little personalization, contradicts the breadth goal.

## Architecture

### Domain model (`domain/theme`, pure Kotlin)

```kotlin
enum class ChromeThemeSource { FOLLOW_TERMINAL, BUNDLED, SYSTEM_DYNAMIC }
enum class AppearanceMode { LIGHT, DARK, SYSTEM }
enum class SessionBarPlacement { TOP, BOTTOM }
enum class SessionBarDensity { COMPACT, REGULAR }
enum class KeycapStyle { FLAT, OUTLINED, ELEVATED }
enum class MarginMode { FOLLOW_PROPERTIES, OVERRIDE }
enum class PaletteTrigger { SESSION_BAR, HARDWARE_SHORTCUT, BOTH }
enum class BubbleSize { SMALL, MEDIUM, LARGE }
enum class CornerStyle { ROUNDED, CUT }
enum class SessionAction { FLOAT, PALETTE }

data class ChromeThemeSettings(
    val source: ChromeThemeSource = ChromeThemeSource.FOLLOW_TERMINAL,
    val mode: AppearanceMode = AppearanceMode.DARK,
    val presetName: String = ColorSchemes.TERMUX_DEFAULT.name,
    val accent: Int? = null,
)

data class LayoutSettings(
    val sessionBarPlacement: SessionBarPlacement = SessionBarPlacement.TOP,
    val sessionBarDensity: SessionBarDensity = SessionBarDensity.REGULAR,
    val visibleSessionActions: Set<SessionAction> = setOf(SessionAction.FLOAT, SessionAction.PALETTE),
    val extraKeysScalePercent: Int = 100,
    val keycapStyle: KeycapStyle = KeycapStyle.FLAT,
    val extraKeysPages: Int = 2,
    val marginMode: MarginMode = MarginMode.FOLLOW_PROPERTIES,
    val marginHorizontalDp: Int? = null,
    val marginVerticalDp: Int? = null,
    val paletteTrigger: PaletteTrigger = PaletteTrigger.BOTH,
    val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val cornerRadiusDp: Int = 24,
    val outlineColor: Int? = null,
    val cornerTransparencyPercent: Int = 0,
)

data class AppCustomization(
    val chrome: ChromeThemeSettings = ChromeThemeSettings(),
    val layout: LayoutSettings = LayoutSettings(),
)
```

`SessionAction` covers only configurable actions: `FLOAT`, `PALETTE`. Collapse and new-session stay
fixed so the bar cannot lose navigation.

### Palette engine (`domain/theme/ThemePalette.kt`)

`buildChromePalette(settings, terminalColors: TerminalColorSet): ChromePalette` is deterministic
and testable. `ChromePalette` is a data class of ARGB `Int` roles (`background`, `surface`,
`surfaceVariant`, `onBackground`, `onSurface`, `primary`, `onPrimary`, `secondary`, `tertiary`,
`error`, `onError`, `outline`, plus the container roles). No Compose types cross into `domain`.

Source selection for the domain builder:

- `FOLLOW_TERMINAL`: use the applied `colors.properties` set, read through `AppearanceStore`.
- `BUNDLED`: use `ColorSchemes.byName(settings.presetName)`; fall back to `TERMUX_DEFAULT`.
- `SYSTEM_DYNAMIC`: not handled by the builder; `ui/theme/ChromeScheme.kt` maps the platform
  dynamic scheme directly and falls back to the bundled Termux palette on API < 31.

`ui/theme/ChromeScheme.kt` converts every `ChromePalette` role to `ColorScheme` with
`darkColorScheme(...)` or `lightColorScheme(...)`, chosen by the resolved mode.

Mode handling:

- If the requested brightness matches the source scheme, neutral roles use its exact background and
  foreground.
- If the user forces the opposite brightness, rebuild neutrals from the source hue: dark background
  at 4–10% HSL lightness, light background at 94–98%, foreground at 92–96% (dark) or 8–14% (light).
- `SYSTEM` resolves with `isSystemInDarkTheme()` in Compose and `Configuration.UI_MODE_NIGHT_*` for
  non-Compose code; it never becomes a fourth stored value.

Role mapping:

- `background` = neutral background.
- `surface` = 4% mix of foreground into background; `surfaceVariant` 10%; `surfaceContainer*`
  variants at 6/8/12%.
- `onBackground`/`onSurface` = foreground after contrast correction.
- `primary` = accent when set (Bundled only; ignored in Follow terminal), else ANSI blue
  (`color4`), else cursor color.
- `secondary` = ANSI magenta (`color5`), `tertiary` = ANSI cyan (`color6`), `error` = ANSI red
  (`color1`).
- `outline` = 45% mix of foreground into background.
- Every `on*` role chooses black or white by relative luminance.

Contrast guard:

- Body text pairs target WCAG AA 4.5:1; non-text roles target 3:1.
- `on*` colors are forced to black or white first. If a pair still fails, adjust the role's HSL
  lightness in 2% steps until it passes, then stop at the nearest passing value.
- A theme card shows a warning when a bundled preset cannot meet 4.5:1 without adjustment.
- The guard never blocks Apply and never throws.

Follow-terminal tracking:

- The Chrome tab preview uses the staged Terminal draft, labeled `Preview`.
- The live app chrome uses the applied scheme and recomputes when `AppearanceStyling.revision`
  changes, which happens on Terminal Apply.
- If the colors file cannot be read, fallback order is system dynamic (API 31+), then bundled
  `Termux Default`. The last good scheme stays if recomputation throws.

### Persistence (`data/customization`)

`CustomizationStore` interface, with `AndroidCustomizationStore` over the existing
`termux_appearance` file. Keys:

| Key | Type | Default |
|---|---|---|
| `chrome_source` | string | `follow_terminal` |
| `chrome_mode` | string | `dark` |
| `chrome_preset` | string | `ColorSchemes.TERMUX_DEFAULT.name` |
| `chrome_accent` | int (`null` removes) | `null` |
| `layout_session_placement` | string | `top` |
| `layout_session_density` | string | `regular` |
| `layout_session_actions` | string set | `float,palette` |
| `layout_extra_keys_scale` | int | `100` |
| `layout_keycap_style` | string | `flat` |
| `layout_extra_keys_pages` | int | `2` |
| `layout_margin_mode` | string | `follow_properties` |
| `layout_margin_h` | int | absent |
| `layout_margin_v` | int | absent |
| `layout_palette_trigger` | string | `both` |
| `layout_bubble_size` | string | `medium` |
| `layout_corner_style` | string | `rounded` |
| `layout_corner_radius_dp` | int | `24` |
| `layout_outline_color` | int (`null` removes) | `null` (auto) |
| `layout_corner_transparency` | int | `0` |

All reads sanitize: unknown enum names fall back to the default, percentages clamp to 80–140,
page count clamps to 1–2, margins clamp to 0–64 dp, corner radius clamps to 0–24 dp, corner
transparency clamps to 0–70, and a custom outline colour is forced opaque. A null accent or outline
colour removes the key.

Migration on first read after upgrade:

- When `night-mode` is explicitly set, `chrome_mode` is initialized from it: `true` → `DARK`,
  `false` → `LIGHT`, `system` → `SYSTEM`. When the property is absent, `chrome_mode` keeps the
  `DARK` default. This preserves explicit choices and starts unset installs dark.
- `chrome_source` initializes to `FOLLOW_TERMINAL` for every install, as requested.
- No terminal keys move; `colors.properties`, `font.ttf`, and existing appearance keys are
  untouched.

`CustomizationRepository` owns a `MutableStateFlow<AppCustomization>`, is created in
`TermuxApplication`, and exposes atomic `updateChrome` / `updateLayout` methods. `TermuxShellTheme`
collects it. `shellAccentColor(context)` reads the current snapshot synchronously so the Java
activity's selection handles keep matching.

Day/night changes still go through `AppCompatDelegate` (`AppCompatActivityUtils.setNightMode`).
After migration, `TermuxApplication.onCreate` and `TermuxActivity.setActivityTheme` apply the
repository's mode instead of re-reading `night-mode`; the property remains the initial seed only. A
mode change may recreate activities; `AppearanceActivity` saves the selected tab and scroll.

### Terminal extras

- Wallpaper fit: `CENTER_CROP`, `FIT_CENTER`, or `FILL`; stored next to the background mode.
  Rendering goes through the existing background path (`TerminalBackgroundState` / `BackgroundFx`).
- Tint: ARGB color plus 0–100 alpha, drawn over the picture and under the terminal text.
- Font weight: `Typeface.create(base, weight, false)` on API 28+ in
  `TermuxTerminalSessionActivityClient`, then the existing `TerminalView.setTypeface` path. Weight
  choices 300, 400, 500, 600, 700. Failure falls back to 400. The Appearance preview applies the
  same weight.
- Font fallback is safe-revert: an invalid or oversized candidate is rejected and the previous font
  stays installed; with no installed font, system monospace is used.
- Presets: add Catppuccin Latte, Tokyo Night Storm, Rosé Pine Moon, and Gruvbox Light Hard to
  `ColorSchemes`, each with contrast tests.
- Image gallery: up to 8 recent images under `filesDir/backgrounds`, 20 MiB each, thumbnails
  generated on IO. Selecting an entry copies it to the active background path; deleting removes the
  file and its thumbnail. Entries whose file is missing are dropped on read.
- Chrome transparency: reuse `DisplaySettings.interfaceTransparency`; extend it to Compose app
  surfaces (Appearance, Snippets, Backup, floating window) through a `LocalChromeTransparency`
  composition local. Keep the existing 0–70 clamp.
- New-session button: tapping "+" starts a session immediately; long-pressing it always opens the
  command palette, independent of `paletteTrigger`. The one-item dropdown is gone.
- Terminal More menu: the platform context menu is replaced by a centered Compose dialog driven by
  `TerminalActionsState`. Long-press, the MENU key and the selection toolbar's More… row route
  through `TerminalViewClient.onShowContextMenu`, so the menu uses the chrome scheme and opens in
  front of the user. The rename, received-file, kill, close, URL and max-terminal dialogs re-tint
  their framework dialog (including the input field) with `ShellDialogTheming`.

## UI

`AppearanceActivity` gets a `PrimaryTabRow` with three tabs. Terminal keeps the existing preview,
sections, and Apply/Discard bar. Chrome and Layout write instantly and show a per-tab Reset.

Chrome tab, top to bottom:

1. Source selector: Follow terminal / Bundled / System dynamic. Dynamic is disabled below API 31
   with an explanation; Follow terminal is always available.
2. Mode: Light / Dark / System.
3. Bundled gallery, shown only for Bundled: the existing `ColorSchemes` presets rendered as light
   and dark cards, plus an accent color picker.
4. Contrast warning, when applicable.
5. Interface transparency slider (moved from Terminal; same preference key).

Layout tab, top to bottom:

1. Session bar: placement, density, visible actions with order.
2. Extra keys: scale slider 80–140%, keycap style, page count 1–2.
3. Terminal padding: Follow `termux.properties` or override horizontal/vertical sliders.
4. Palette and bubble: trigger choice, bubble size.
5. Corners and buttons: Rounded / Cut style, corner radius slider 0–24 dp, outline colour
   (Auto or custom picker), and background transparency 0–70%. Applies to both floating handles,
   the bar's collapse chevron, the new-session "+", any visible session action, and the session tab
   pill.

Behavior:

- Terminal draft survives tab switches. Leaving the hub with unsaved terminal edits keeps the
  existing discard confirmation.
- Chrome and Layout reset buttons confirm before restoring defaults.
- The new rows are added to `LEAF_SETTINGS` so settings search reaches them.
- Touch targets are at least 48 dp, controls have content descriptions, text scales to 200%, and no
  state is conveyed by color alone.
- All user-facing strings go to `strings.xml`.

## Error handling

- Invalid preferences sanitize to defaults; loading never throws.
- Palette contrast failures are corrected or warned, never fatal.
- Missing or unreadable `colors.properties` follows the fallback chain; the last good scheme stays.
- Missing or corrupt wallpaper falls back to solid; a failed image copy keeps the old file.
- Font validation keeps the previous font; weight failures fall back to normal.
- Gallery files and thumbnails are validated on read; stale entries are removed.
- Preferences are written per key group with `SharedPreferences.apply()`; no cross-key partial
  state is exposed.

## Limits

- One `Typeface` per renderer: no multi-font glyph fallback chain.
- Custom chrome colours reach every Compose surface plus the Report/TextIO activities and framework
  dialogs through the `TermuxThemeProvider` bridge. The XML preference host was deleted on
  2026-12-12; Settings is Compose.
- Extra-keys page count is 1 or 2; keycap style is global.
- Corner radius stops at 24 dp, the half of a 48 dp control; a larger value would not change the outline.
- Session-bar actions are limited to float and palette, plus fixed collapse and new-session.
- `termux.properties` remains the fallback for terminal margins and key layouts.
- Target SDK 28: dynamic color is unavailable below API 31 and must degrade cleanly.

## Testing

Unit tests:

- Palette mapping for all three sources, both brightness modes, and forced-opposite brightness.
- Contrast guard outcomes and the 4.5:1 / 3:1 thresholds.
- Follow-terminal fallback order and last-good-scheme behavior.
- Preference roundtrip, defaults, sanitization, and the `night-mode` migration.
- Layout sanitization and session-action ordering.
- Wallpaper fit rectangle math and tint composition.
- Gallery retention, thumbnail cleanup, and missing-file pruning.
- Font weight selection and fallback.
- `LEAF_SETTINGS` entries for every new control.

Compose/Robolectric tests:

- Tab switching keeps the Terminal draft.
- Chrome and Layout controls write immediately.
- Reset confirmation and unsaved-discard prompt.
- Contrast warning visibility.
- Light/dark palette reaches a sample surface.

Gates:

```bash
./gradlew test
./gradlew lint
```

No new dependencies.

Manual/device checks go to `docs/ledger/manual-checks.md` when implementation starts:

- Light, dark, and system chrome.
- Follow terminal with a dark and a light terminal scheme; Apply updates chrome.
- Rotation and process death retain settings and the selected tab.
- Status and navigation bar legibility.
- Font weight on a custom font.
- Wallpaper crop/fit/fill, tint, and gallery delete.
- Extra-keys scale and keycap style.
- Session bar at bottom; bubble sizes; palette triggers.
- XML Settings host follows the chrome palette in light and dark: window, toolbar, rows and
  list-preference dialogs.

## Phases

1. **Theme foundation** — domain model, repository/store, palette engine, migration, app-wide Compose
   theme, system bars, Chrome tab.
2. **Layout** — Layout tab, session bar placement/density/actions, terminal padding override,
   extra-keys scale/style/pages, palette trigger, bubble size.
3. **Terminal extras** — wallpaper fit/tint, font weight, new presets, image gallery.
4. **Integration** — transparency on Compose app surfaces, settings-search entries, XML light/dark
   verification, docs, manual checks.

Each phase compiles and passes `./gradlew test` independently. Phases 2–4 are not started before
phase 1 lands.

## Acceptance

- Fresh install starts in Follow terminal; chrome matches the applied terminal scheme.
- Existing installs with an explicit `night-mode` keep that light/dark choice; unset installs start
  dark.
- Chrome and Layout changes appear without restart and survive rotation and process death.
- Terminal Apply updates follow-terminal chrome immediately.
- Light mode meets WCAG AA for body text; contrast tests cover every bundled preset.
- No regression in terminal rendering, companion-app compatibility, or existing appearance tests.
- `./gradlew test` and `./gradlew lint` pass.
