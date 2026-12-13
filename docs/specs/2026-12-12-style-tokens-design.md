# Style tokens and surface hierarchy design

**Status:** approved 2026-12-12. **Decision owner:** maintainer.
**Amends:** `2026-12-12-settings-consolidation-and-chrome-surfaces-design.md` §Backdrop roles (the
page role moves from `surfaceContainerHigh` back to `background`; cards and groups carry the lift).

## Problem

The chrome palette is coherent, but the style layer above it is not.

1. `TermuxShellTheme` passes only `colorScheme` to `MaterialTheme` (`ui/theme/Theme.kt:273`).
   Typography and shapes are the Material 3 defaults, so the app has no type or shape decision of
   its own. Corner radii are written inline in nine files (`1, 3, 8, 12, 16, 20dp`), so the same
   visual class gets different geometry depending on which screen drew it.
2. `ChromePalette.toColorScheme` collapses the Material tonal ramp: `surfaceContainerLowest` and
   `surfaceContainerLow` both return `background`, while `surfaceContainer` / `High` / `Highest`
   all return `surfaceVariant` (`ui/theme/ChromeScheme.kt:49-55`, `:83-89`). `outlineVariant` equals
   `outline` (`:48`, `:81`), so a divider is as heavy as a border. Cards, sheets and grouped rows
   cannot layer.
3. Settings is the only primary surface with no grouping: flat text rows directly on the page
   backdrop, plain section headers, no card, divider, icon or chevron
   (`ui/settings/SettingsScreen.kt`, `ui/settings/SettingsComponents.kt`). Appearance and Backup
   already use cards, chips and dividers, so the app ships two visual languages.
4. The selection toolbar is fixed `#202020` / `#E0E0E0` (`res/values/themes.xml:67-74`), so a light
   chrome palette or a light terminal scheme still gets a dark floating toolbar.

Dialogs are **not** a gap: `TermuxApplication` publishes `shellColors()` through
`TermuxThemeProvider`, and `MessageDialogUtils` / `ShellDialogTheming` re-tint framework dialogs to
the chrome palette. The fixed XML dialog values are pre-show fallbacks only.

## Goals

1. One token layer: a single type scale and a single shape scale consumed by every Compose screen.
2. A real five-step surface ramp plus a divider tone, derived from the same palette maths and
   identical under dark, light, follow-terminal and dynamic colour.
3. Settings reads as the same product as Appearance and Backup: grouped rows in cards, consistent
   row anatomy and spacing.
4. The selection toolbar follows the chrome brightness.
5. No public API change, no module boundary change, no preference migration.

## Visual direction

Quiet terminal. Material 3 structure and depth, restrained geometry: radius 4–12 dp for controls
and cards, 16 dp for sheets/dialogs, no expressive shapes, no new brand colour, no additional
motion. The terminal stays the loudest element on screen.

## Type scale

`ui/theme/Type.kt` adds `TermuxTypography`, based on the Material defaults, with these overrides:

| Style | Size / line height | Weight | Tracking |
|---|---|---|---|
| `titleLarge` | 20 / 26 | Medium | 0 |
| `titleMedium` | 16 / 22 | Medium | 0 |
| `titleSmall` | 13 / 18 | Medium | 0.1 |
| `bodyLarge` | 16 / 24 | Normal | 0.1 |
| `bodyMedium` | 14 / 20 | Normal | 0.1 |
| `bodySmall` | 12 / 16 | Normal | 0.2 |
| `labelLarge` | 13 / 16 | Medium | 0.1 |
| `labelMedium` | 12 / 16 | Medium | 0.1, tabular |
| `labelSmall` | 11 / 14 | Medium | 0.1, tabular |

- `display*` and `headline*` keep their Material defaults; nothing in the app uses them today.
- Tabular figures (`fontFeatureSettings = "tnum"`) are set on `labelMedium`, `labelSmall` and
  `bodySmall`, which carry counters, byte sizes and hex values, so live text does not reflow.
- The system font stays. The terminal's own font is a separate setting; the chrome does not
  override it.
- All sizes are `sp`; the scale is checked at 200 % system font scale.

## Shape scale

`ui/theme/Shape.kt` adds `TermuxShapes`:

| Token | Radius | Role |
|---|---|---|
| `extraSmall` | 4 dp | compact controls |
| `small` | 6 dp | text fields, inline controls |
| `medium` | 8 dp | cards, gallery presets, popup surfaces |
| `large` | 12 dp | settings groups, floating window, menu panels |
| `extraLarge` | 16 dp | session tabs, dialogs, command palette |

`Theme.kt` passes `typography = TermuxTypography` and `shapes = TermuxShapes`.

Literal replacement:

- `SessionTab.kt:65` 16 → `MaterialTheme.shapes.extraLarge`.
- `SessionsBarEmptyState.kt:78` 16 → `extraLarge`.
- `TerminalActions.kt:69` 16 → `extraLarge`.
- `ThemeGallery.kt:132` 8 → `medium`.
- `FloatingWindow.kt:366` 12 → `large`.
- `SearchBar.kt:82` 12 → `large`.
- `CommandPalette.kt:107` 20 → `extraLarge`.
- `SessionsBar.kt:484` (1 dp active indicator) and `SessionStateDot.kt:64` (3 dp dot) stay literal:
  they are graphics, not container geometry.

## Surface ramp

`ChromePalette` gains `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`,
`surfaceContainerHigh`, `surfaceContainerHighest` and `outlineVariant`.

`ThemePalette` derives the containers by blending `background` toward `onBackground`:

| Role | Blend |
|---|---|
| `surfaceContainerLowest` | 0 % |
| `surfaceContainerLow` | 3 % |
| `surfaceContainer` | 6 % |
| `surfaceContainerHigh` | 8 % |
| `surfaceContainerHighest` | 12 % |
| `surfaceVariant` | 10 % (unchanged) |
| `outlineVariant` | 16 % |
| `outline` | 45 % (unchanged) |

The ratios are absolute over the scheme background, not relative to `surface`, so the ramp is stable
under light and dark. `surfaceContainerLowest` intentionally equals `background`; the four lifted
roles are distinct from each other.

`onSurface` is recomputed with `ensureContrast` against `surfaceContainerHighest` instead of
`surface`, so text on the lightest container still holds the 4.5:1 body floor.

`ChromeScheme.toColorScheme` maps the six new values in both branches. `surfaceDim` stays
`background`, `surfaceBright` becomes `surfaceContainerHighest`. The dynamic-colour branch is
untouched because the platform already supplies a full ramp; only the derived palette needs this.

`ScreenScaffold.kt` page backdrop changes from `surfaceContainerHigh` to `background`. Page =
background, groups and cards = `surfaceContainerHigh`, dialogs/sheets = `surfaceContainerHighest`.
This replaces the 2026-12-12 "page is the lifted surface" rule: with cards present, the page no
longer needs to carry the lift, and a light terminal scheme no longer paints every secondary screen
in the same flat tone.

`ShellColors` and `TermuxThemeColors` keep their fields. `surfaceContainerHigh` now carries the 8 %
tone instead of `surfaceVariant` (10 %); the native bridge therefore follows the new ramp with no
API change.

## Settings surfaces

`ui/settings/SettingsComponents.kt` gains three composables:

- `SettingsGroup` — a `Card` with `containerColor = surfaceContainerHigh`,
  `border = 1dp outlineVariant`, `shape = shapes.large`, 16 dp horizontal row padding and inset
  `HorizontalDivider(color = outlineVariant)` between rows.
- `SettingsLinkRow` — title (`bodyLarge`), optional summary (`bodyMedium`, `onSurfaceVariant`),
  trailing chevron (`onSurfaceVariant`, 24 dp), minimum 56 dp, full row clickable with `Role.Button`.
- `SettingsSwitchRow` — keeps its current signature and test-tag contract, moves to 56 dp minimum
  and the same padding inside the group; the whole row stays toggleable with `Role.Switch`.

`SettingsSectionHeader` gains `onSurfaceVariant`, 24 dp top and 8 dp bottom padding, 4 dp start
inset.

`SettingsScreen` renders each visible section as header + group. Search results render as one group
while the query is non-blank. The search field keeps its test tag, gains 8 dp top and 16 dp bottom
spacing and `shapes.small`.

`KeyboardScreen`, `AdvancedScreen` and `PluginSettingsScreen` already share
`SettingsSectionHeader`; they group their rows the same way. Row order, callbacks, tags and
semantics do not change.

No leading icons in this pass: it would require new path assets and a second alignment rule. The
trailing chevron is the only new element.

## Selection toolbar

Add `TermuxSelectionToolbar.Light` next to the existing dark style: background `#F2F2F2`, text,
title and action labels `#000000`. A style cannot be applied to an activity theme and reach a
floating `ActionMode`; the action mode reads `android:actionModeStyle`, so two theme overlays,
`TermuxSelectionToolbarOverlayDark` and `TermuxSelectionToolbarOverlayLight`, point that attribute at
the dark and light toolbar styles. `Theme.kt` exposes
`selectionToolbarStyleRes(shellBackground: Int)` (luminance > 0.5 selects the light overlay).
`TermuxActivity.onCreate` calls
`theme.applyStyle(selectionToolbarStyleRes(shellColors(this).background), true)` before
`setContentView`.

This is a brightness match, not an exact palette match: the platform action mode exposes no runtime
colour hook. If a device ignores `applyStyle` for the floating toolbar, the dark toolbar stays and
the limitation is recorded as a manual check rather than worked around by replacing the platform
selection UI.

Dialogs, TextIO, Report and FileReceiver need no change; they already read the shared palette.

## Files

New:

- `app/src/main/java/com/termux/app/ui/theme/Type.kt`
- `app/src/main/java/com/termux/app/ui/theme/Shape.kt`

Changed:

- `ui/theme/Theme.kt` — pass tokens; add `selectionToolbarStyleRes`.
- `domain/customization/ChromePalette.kt` — six new fields.
- `domain/customization/ThemePalette.kt` — derive the ramp.
- `ui/theme/ChromeScheme.kt` — map the ramp in both branches.
- `ui/ScreenScaffold.kt` — page backdrop.
- `ui/settings/SettingsComponents.kt`, `SettingsScreen.kt`, `KeyboardScreen.kt`,
  `AdvancedScreen.kt`, `PluginSettingsScreen.kt`.
- `ui/sessions/SessionTab.kt`, `ui/sessions/SessionsBarEmptyState.kt`,
  `ui/sessions/SessionsBar.kt` (token reference only), `ui/terminal/TerminalActions.kt`,
  `ui/appearance/ThemeGallery.kt`, `ui/floating/FloatingWindow.kt`, `ui/palette/CommandPalette.kt`,
  `ui/search/SearchBar.kt`.
- `TermuxActivity.kt` — toolbar style selection.
- `res/values/themes.xml` — light toolbar style.
- Tests listed below.

## Testing

- `ChromeSchemeTest`: new roles exist, the four lifted container tones are distinct from each other
  and from `background`, `outlineVariant` luminance sits between `background` and `outline`, and
  the `onSurface` contrast floor holds on `surfaceContainerHighest`, in dark and light.
- `ThemePaletteTest` (new or extended): ramp ordering under a black terminal scheme, a light scheme
  (Solarized Light) and a custom preset.
- `SettingsScreenTest`, `KeyboardScreenTest`, `AdvancedScreenTest`, `PluginSettingsScreenTest`:
  existing navigation, toggle, search and tag assertions still pass with the groups; add one
  assertion that a section renders header plus grouped rows.
- `SelectionToolbarStyleTest` (new): `selectionToolbarStyleRes` returns the light overlay for
  a light palette and the dark overlay for a dark palette, and applying the overlay makes
  `android:actionModeStyle` resolve to the matching toolbar style.
- Gates: `./gradlew test`, `./gradlew lint`, `./gradlew :app:assembleDebug`.
- Manual checks appended to `docs/ledger/manual-checks.md`: light chrome dialog and toolbar, card
  versus page contrast in both modes, inset dividers, 200 % font scale, 48 dp targets.

## Non-goals

- New brand colours or a new accent system; follow-terminal stays as is.
- A custom UI font, expressive Material shapes or new expressive components.
- Motion changes; the existing spring/ease system is unchanged.
- Icon set redesign, RTL or translations.
- Exact palette matching for the platform selection toolbar or other surfaces with no runtime
  colour hook.
- Terminal shell and transparency behaviour.

## Acceptance

- `MaterialTheme` receives both typography and shapes; no inline radius remains outside the two
  documented graphics.
- The four lifted container tones differ in dark and light (`surfaceContainerLowest` equals
  `background` by design); `outlineVariant` sits between `background` and `outline`; cards separate
  from the page on a black terminal scheme.
- Settings, Keyboard, Advanced and Plugin screens render grouped cards with inset dividers and
  trailing chevrons for navigation rows; every row keeps its 48 dp target and test tag.
- A light chrome palette gets the light selection toolbar; a dark palette keeps the dark one.
- `./gradlew test` and `./gradlew lint` pass. The style-token work itself changes no `:termux-shared`
  source; later review-fix commits do (the published-caller dialog restore, the default
  `onTermuxThemeCleared()` listener, the additive extra-keys changes, the report theming and the
  theme-provider colours), and `docs/ledger/outstanding-work.md` §1.6 records why each is backward
  compatible.
