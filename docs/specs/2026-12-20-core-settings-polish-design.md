# Core settings polish design

**Status:** approved 2026-12-20. **Decision owner:** maintainer.

**Builds on:** `2026-12-17-settings-ia-reorg-design.md` and
`2026-12-18-settings-clarity-design.md`. The frozen information architecture, stored preference
keys, destinations, search indexing and immediate-save behaviour remain in force.

## Problem

The core settings screens work, but they are visually and textually behind the Appearance screen
redesign:

- Settings cards use a different shape, container colour and row inset from Appearance cards.
- Labels are Title Case and summaries are old preference-screen prose: future tense, multi-line
  instructions and parenthetical defaults mixed into the sentence.
- Main Settings shows only static row summaries, so Keyboard and Advanced give no clue to their
  current state before opening.
- Search has no clear button, no result count and only a bare "No settings match" message.
- `Floating terminal` opens by toggling immediately, but looks identical to navigation rows with a
  chevron.
- A missing companion app silently disables its log-level row with no explanation.

## Scope

In scope:

- Main Settings hub (`SettingsScreen`, shared Settings components).
- Keyboard screen.
- Advanced screen.
- Companion-plugin settings screen hosted inside `SettingsActivity`.

Out of scope:

- Appearance screen and its tabs; already redesigned.
- Backup & restore, Snippets, About, Donate, floating-window controls and in-terminal surfaces.
- Preference-key changes, default-value changes, preference migration, package-identity changes.
- Section order, row order, row keys, destinations or search-index changes.
- An Apply model: Keyboard, Advanced and plugin settings continue to persist immediately.
- Accessibility-specific rework beyond preserving existing semantics, test tags and touch targets.

## Goals

1. Bring core settings cards, headers, spacing and typography into the Appearance visual language.
2. Rewrite visible labels and toggle summaries as concise sentence-case, present-tense copy.
3. Show live Keyboard and Advanced state summaries on the hub and refresh them on return.
4. Make search easier to clear and understand while preserving matching and navigation behaviour.
5. Distinguish the direct `Floating terminal` toggle from navigation rows.
6. Explain why a companion plugin log-level row is unavailable.

## Shared settings visual language

`SettingsComponents` owns the look; screens continue to compose headers, groups, link rows, switch
rows and notices.

- `SettingsGroup`: `surfaceContainerLow`, 1 dp `outlineVariant` border, rounded medium shape,
  matching Appearance section cards. No outer row inset inside the group; rows own their inset.
- `SettingsDivider`: `outlineVariant`, inset 12 dp at both ends.
- `SettingsScrollColumn`: 12 dp end padding; 8 dp top/bottom padding.
- `SettingsSectionHeader`: `titleSmall`, `onSurfaceVariant`, 20 dp top, 8 dp bottom, 4 dp start.
- Rows: minimum 56 dp height, 12 dp horizontal and vertical inset; title uses `bodyLarge`
  `onSurface`; summary uses `bodyMedium` `onSurfaceVariant`; existing 24 dp chevrons stay aligned
  to the title/summary block.
- `SettingsScreenIntro`: `bodySmall` `onSurfaceVariant`, 4 dp end inset inside the 12 dp column
  gutter, 8 dp vertical padding, used once at the top of Keyboard, Advanced and plugin screens.
- Existing switch rows remain full-row `Role.Switch` targets. Existing link rows remain full-row
  `Role.Button` with a trailing chevron, except direct actions below.
- `SettingsNotice`: tonal rounded card with status text; error state uses `errorContainer` and
  `onErrorContainer`.
- No new icon family; the search glyph is added to `ShellIcons` using the same `materialIcon`
  helper and Material path language as existing shell icons.

## Main Settings hub

### Search

- Keep the search field pinned above the scrolling list; query survives state restoration. Use
  12 dp side padding to align with the cards.
- Add a leading search icon and a trailing clear `IconButton` shown only while the query is
  non-blank. Clearing restores the full grouped list and keeps the field focused.
- While a query is non-blank, show a pluralised result count line under the field:
  `1 result` / `%1$d results`.
- Empty results show `No settings match` plus
  `Try a setting, screen or feature name.` in the result area.
- Search still matches the existing resolved catalog and leaf entries and still navigates to the
  existing targets. Dynamic row summaries do not change which entries match.

### Hub rows and live summaries

Keep the catalog sections, rows, keys and order unchanged.

- `SettingsState` gains two Compose-observable displayed summaries with optional defaults:
  `keyboardSummary` and `advancedSummary`, plus `updateSummaries(keyboard, advanced)`.
- `SettingsState` applies a live summary override only for row keys `keyboard` and `advanced`,
  including matching rows in search results. All other rows keep their catalog summary.
- `SettingsActivity` stays the only preferences reader:
  - Build a summary from `KeyboardState(TermuxKeyboardPreferences(preferences))`:
    - soft keyboard disabled: `On-screen keyboard off`
    - enabled and only without hardware: `Only without a hardware keyboard`
    - otherwise: `On-screen keyboard on`
  - Build a summary from `AdvancedState(TermuxAdvancedPreferences(applicationContext, preferences))`:
    - `Log level: %1$s` using `Logger.getLogLevelLabel(context, logLevel, true)`
  - Construct the state with initial summaries in `onCreate` and call
    `updateSummaries(...)` from `onResume` so returning from Keyboard or Advanced refreshes the hub.
  - If preferences cannot be built, keep the existing static catalog summaries.
- Search entries remain built from the static catalog plus leaf entries exactly as today.

### Copy and affordances

- Appearance row summary: `Terminal colours, font, background, app theme and layout`.
- Plugin rows: `Logging level for %1$s` using each plugin's app-name entity.
- `Floating terminal` target is a direct action, not navigation. Display a trailing **Toggle**
  label in primary `labelLarge` typography instead of a chevron, in both grouped and search-result
  rows. The whole row stays clickable and still triggers the existing `SettingsDestination.FLOAT`
  action.
- Detect action rows from the existing target (`FLOAT`); do not add a new catalog field or change
  `SettingsEntry`.

## Keyboard screen

- Intro: `Choose when the on-screen keyboard appears in terminal sessions.`
- Section header: `On-screen keyboard`.
- Controls stay in the same order and write through immediately:

| Control | Off summary | On summary |
|---|---|---|
| `Soft keyboard` | `Keep the on-screen keyboard hidden.` | `Show the on-screen keyboard. (Default)` |
| `Only without a hardware keyboard` | `Show it even when a physical keyboard is connected. (Default)` | `Show it only when no physical keyboard is connected.` |

- Existing test tags and preference methods stay unchanged.
- Summary mapping is exposed as a small UI-layer helper so `SettingsActivity` and tests share the
  same rules.

## Advanced screen

- Intro: `Diagnostics, logging and notifications for the Termux app.`
- Section headers remain `Logging` and `Notifications`.
- Controls stay in the same order and write through immediately:

| Control | Off summary | On summary |
|---|---|---|
| `Log level` | Current logger label with chevron; picker behaviour unchanged | — |
| `Terminal view key logging` | `Do not log terminal view keys. (Default)` | `Write every terminal key to logcat. Verbose; can slow the terminal.` |
| `Plugin error notifications` | `Hide companion app error flashes and notifications.` | `Show flashes and notifications when a companion app reports an error. (Default)` |
| `Crash report notifications` | `Do not notify when a crash report is created.` | `Notify when Termux or a companion app crashes. (Default)` |

- Existing test tags, dialogs and preference methods stay unchanged.

## Companion plugin settings

- Resolve the plugin display name from the existing title resources.
- When the companion app is available:
  - Show intro: `Logging for %1$s.`
  - Keep the `Logging` section and log-level row/picker as today.
- When the companion is missing (`state.enabled == false`):
  - Show an error notice above the Logging section:
    `%1$s is not installed. Install the companion app to change its log level.`
  - Keep the log-level row visible but dim it and show `Companion app not installed` as its
    secondary value; clicking it still does nothing and opens no picker.
- Existing plugin titles, tags, preference wrappers and target routing stay unchanged.

## Tests

- `SettingsComponentsTest`: link/switch row interaction, minimum height and chevron alignment stay;
  add trailing action label replaces chevron, notice content, and intro rendering.
- `SettingsScreenTest`: pinned search remains; clear button clears query and restores list; result
  count updates; no-results hint appears; live summary overrides appear for Keyboard/Advanced and
  in search results; search matching is unchanged; Floating terminal shows `Toggle` and still
  executes its action.
- `KeyboardScreenTest`, `KeyboardStateTest`, new `SettingsSummariesTest`: new copy and all three
  keyboard summary outcomes; toggles still persist immediately.
- `AdvancedScreenTest`, `AdvancedStateTest`: new copy, log-level chooser and toggles still persist
  immediately; summary formatting includes the logger label.
- `PluginSettingsScreenTest`, `PluginSettingsStateTest`: available intro; missing-companion notice,
  dimmed row and blocked picker; available picker still commits.
- `LeafSettingsTest`, `SettingsCatalogTest`, `SettingsActivityTargetsTest`, `SettingsActivityTest`:
  stored keys, leaf entries, catalog order and navigation targets unchanged; updated string
  resources resolve; activity refreshes summary state on resume; `LayeringTest` stays satisfied.
- Gates: `./gradlew test` and `./gradlew :app:lintDebug`.
- Add one manual-check row to `docs/ledger/manual-checks.md` covering search clear/count/no-results,
  live hub summaries refreshing after returning from Keyboard/Advanced, Floating terminal action
  cue, and the missing-companion notice.

## Acceptance

- Core settings screens use the Appearance-aligned card system, typography and spacing.
- Labels and summaries use the approved sentence-case, present-tense copy.
- Main Settings shows live Keyboard and Advanced summaries that refresh after returning from
  those screens; all other row summaries stay static.
- Search stays pinned, preserves matching/navigation, and adds clear button, result count and
  helpful no-results hint.
- Floating terminal is visibly a direct Toggle action rather than a navigation row.
- A missing companion app shows an explanatory notice and dimmed unavailable log-level row.
- No stored key, default value, row order, section order, destination, search-index entry or
  package identity changes.
- All unit tests and app lint pass.
