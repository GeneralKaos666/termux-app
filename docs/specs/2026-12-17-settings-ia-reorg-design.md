# Settings information-architecture reorg design

**Status:** approved 2026-12-17. **Decision owner:** maintainer.
**Supersedes:** the settings information-architecture sections of
`2026-12-12-settings-consolidation-and-chrome-surfaces-design.md`. The chrome-surface, theme-bridge
and XML-removal decisions in that spec remain valid.

## Problem

The consolidated Settings stack still has duplicate or misplaced settings blocks:

- **Backup & restore** appears twice: on main Settings under Data and again inside Advanced.
- **Keyboard** offers two controls for the same page-one extra-keys preset: inline preset chips and
  the separate **Key layouts** preview screen.
- **Appearance** repeats headings and splits related blocks across tabs: a `Display` heading appears
  in both Terminal and Chrome, a `Layout` heading sits inside Terminal, and terminal margins are
  split between Terminal (`Terminal Margin Adjustment`) and Layout (`Terminal padding`).
- Main Settings groups are inconsistent: Snippets sits under Appearance, Floating terminal sits under
  Data, and the Advanced section contains only a row also named Advanced.
- Search catalogues duplicate entries that are already main rows (`Snippets`, `Backup`) or point to a
  preview screen that no longer exists (`Key layouts`).

The old screenshots in `docs/screenshots/` predate the current Compose settings stack and are not a
reference for this work; the current code is.

## Goals

1. Remove duplicate settings rows and controls; each setting has one visible home.
2. Reorganize main Settings, Appearance, Keyboard and Advanced into predictable groups.
3. Keep Settings search pinned at the top of the main Settings screen so a user who cannot remember
   where a setting lives can always search for it.
4. Keep search global across main rows and leaf controls, with results navigating to the owning
   screen/tab/section.
5. Preserve preference keys and stored values; no preference migration and no package-identity
   change.

## Non-goals

- No preference-key migration, schema change or companion-app package change.
- No redesign of Backup, Snippets, studio editors or companion plugin behavior beyond entries needed
  to remove duplicates and keep navigation working.
- No changes to terminal rendering, theme colors or chrome surface rules.

## Main Settings information architecture

The main Settings screen keeps its sections and sub-pages. Section order and rows:

| Section | Rows |
|---|---|
| Appearance | **Appearance** → Appearance screen (was “Display”) |
| Input | **Keyboard** → Keyboard screen; **Snippets** → Snippets screen (moved from Appearance) |
| System | **Floating terminal** action (toggle float); **Advanced** → Advanced screen |
| Data | **Backup & restore** → Backup screen |
| Companion apps | Plugin rows, only when installed |
| About | **About**; **Donate** (hidden on Play Store builds) |

Rules:

- Section titles must not duplicate their only row title except where the approved label is the same
  (“Appearance” section → “Appearance” row).
- Remove the Backup & restore row from Advanced and remove `onOpenBackup` plumbing from
  `AdvancedScreen` / `AdvancedActivity`; remove the old `AdvancedTags.BACKUP` tag.
- Rename the Appearance destination title and screen title to **Appearance**; summary covers colours,
  font, background, interface and layout.
- Catalog row keys stay unchanged: `display`, `snippets`, `keyboard`, `advanced`, `backup`,
  `termux_float`, plugin keys, `about`, `donate`.
- Preference keys remain unchanged.

## Search on main Settings

- The search field stays on the main Settings screen at the top, above the section list. It is
  pinned (outside the scrolling section column) so it stays reachable while browsing.
- Blank query shows the grouped section rows. Non-blank query hides the grouped list and shows one
  result group (existing behavior), with the pinned field still visible above it.
- Search remains global across catalog rows plus `LeafSettings`: it must find controls inside
  Appearance, Interface and Layout tabs, Keyboard controls, Advanced controls, and plugin rows.
- Remove leaf entries that duplicate main catalog rows or dead screens:
  - `leaf.display.snippets` (main `snippets` row is searchable)
  - `leaf.keyboard.key_layouts` (Key layouts preview row/screen removed)
  - `leaf.advanced.backup` (main `backup` row is searchable)
- Update leaf entries for moved/renamed controls:
  - Appearance leaf summaries use the renamed Appearance title.
  - `leaf.chrome.*` entries map to Appearance tab `INTERFACE`.
  - `leaf.display.margin` and `leaf.layout.margins` map to Appearance tab `TERMINAL` because both
    margin controls move into Terminal spacing.
  - Add a leaf entry for “Ask before opening links” under Appearance → Terminal → Links.
- Empty query restores the full list; query survives state restoration.

## Appearance screen

Tabs are renamed and ordered:

1. **Terminal**
2. **Interface** (renamed from Chrome; `AppearanceTab.INTERFACE`)
3. **Layout**

### Terminal tab

Sections, top to bottom:

- **Preview** (existing sample pane; unchanged)
- **Colour scheme**: import/export, theme gallery
- **Colours**: background, foreground, cursor, ANSI swatches, 256-colour palette
- **Cursor**: style, blink
- **Font**: font picker, size, weight, ligatures
- **Background**: mode, image controls/gallery/preview, picture fit, tint, tint opacity, dim, blur,
  opacity
- **Terminal spacing**: both margin controls grouped together:
  - **Keyboard margin adjustment**: legacy `terminal_margin_adjustment` toggle, renamed from
    “Terminal Margin Adjustment” (still uses the existing preference key and behavior).
  - **Terminal padding**: existing `MarginMode` selector (Follow properties / Custom) plus
    horizontal and vertical margin sliders when Custom. Both anchors (`leaf.display.margin`,
    `leaf.layout.margins`) live in this section.
- **Links**: “Ask before opening links” toggle (moved out of the stray Layout heading in Terminal).

Remove the repeated **Display** section heading from Terminal. Background/margin/layout controls
continue to apply immediately; text colours, cursor, font and background media remain staged as
today.

### Interface tab (formerly Chrome)

Sections:

- **Colour source**: Follow terminal / Bundled / System dynamic, with unavailable note
- **Brightness**: Light / Dark / System
- **App theme** (when bundled): theme gallery, accent colour, low-contrast warning
- **Interface**: interface transparency slider under an Interface heading, not a repeated Display
  heading
- **Reset interface** (existing reset chrome action: resets chrome settings and interface
  transparency)

`ChipRow`/`EnumChipRow` and existing cards remain shared appearance components.

### Layout tab

Sections:

- **Session bar**: placement, density, Session bar studio card
- **Extra keys**: Extra keys studio card, key height, keycap style, pages
- **Palette**: trigger
- **Floating bubble**: bubble size
- **Corners**: corner style, radius, outline color, corner transparency, reset layout

Remove the terminal-margins controls from Layout; their anchors and state move to Terminal spacing.
Keep the existing layout reset behavior for `LayoutSettings` (including layout margin values).

## Keyboard screen

- Keep soft-keyboard controls at top.
- Keep inline page-one and page-two preset chips under Extra keys, plus the preset note.
- Remove the **Key layouts** row from Keyboard.
- Delete the duplicate Key layouts preview entry point: `KeyLayoutGalleryActivity`,
  `KeyLayoutGallery`, manifest entry, associated key-gallery strings, and `onOpenKeyLayouts` plumbing
  from `KeyboardScreen` / `KeyboardActivity`.
- Page-one presets continue to save through the existing `extra_keys_preset` key; page-two presets
  through the existing page-two key.

## Advanced screen

- Keep **Logging** (Log level, Terminal View Key Logging) and **Notifications** (Plugin Error
  Notifications, Crash Report Notifications).
- Remove the **Backup & restore** group/card and callback.
- Update summary to “Logging and notifications”.
- Plugin screens stay unchanged, reusing the shared log-level setting/row/dialog.

## Compatibility and constraints

- All stored preference keys and defaults stay unchanged; no migration code.
- `SettingsDestination` values remain the navigation contract; `AppearanceActivity.EXTRA_INITIAL_TAB`
  values change only for the renamed Interface enum, and routing accepts the new name.
- `LayeringTest` remains satisfied: UI receives callbacks/state and does not read preferences.
- Theme bridge, chrome surfaces and companion package identity are untouched.

## Testing

- Update `SettingsCatalogTest`: new section order, row placement, keys, titles.
- Update `SettingsScreenTest`: pinned search field above list and results; search finds moved leaf
  controls and plugin rows; section/row assertions match new grouping.
- Update `AppearanceHubTest` / `AppearanceDisplayScreenTest`: tab label “Interface”, tab state
  restoration, moved Terminal spacing controls, links section, background/margin behavior.
- Update `KeyboardScreenTest` / `KeyboardStateTest`: preset chips remain; Key layouts row gone.
- Update `AdvancedScreenTest` / `AdvancedActivity` tests: Backup row/callback gone; toggles and log
  level still work.
- Update `LeafSettingsTest` and `SettingsActivityTargetsTest`: removed duplicate leaf entries; new
  tab mappings for moved controls; links leaf entry.
- Add/adjust tests ensuring duplicate controls are gone: no Backup row in Advanced, no Key layouts
  entry in Keyboard.
- Gates: `./gradlew test`, `./gradlew :app:lintDebug`. Update manual checks ledger if a device check
  is needed for updated settings navigation.

## Acceptance

- Main Settings shows the six sections in the approved order with no duplicate Backup row.
- Search is visible at the top of main Settings at all times and finds settings across all pages,
  including relocated controls.
- Appearance shows Terminal / Interface / Layout; each control has one home; both margin controls
  appear together under Terminal spacing with clear labels.
- Keyboard shows inline preset chips for both pages and no Key layouts preview row/screen.
- Advanced shows only Logging and Notifications.
- Preference keys and stored values are unchanged; all tests and app lint pass.
