# Settings clarity design

**Status:** approved 2026-12-18. **Decision owner:** maintainer.

**Amends:** the settings information-architecture sections of
`2026-12-17-settings-ia-reorg-design.md` and the Appearance apply model it kept. The tab
structure, pinned search, preference-key freeze and companion-app rules remain valid except
where changed below.

## Problem

Users can find Settings rows, but the settings flow still has unclear scope and weak touch
affordances:

- **Duplicated Extra keys controls.** The Keyboard screen owns the extra-keys handle and the
  page-one/page-two preset chips while Appearance owns key height, keycap style, key pages and
  the Extra keys editor. One feature is split across two top-level screens.
- **Mixed save rules across Appearance and Studio.** Colours, font and cursor wait for
  **Apply**; background, spacing, links, app theme and layout write immediately; Studio is a
  separate screen with its own **Save/Discard** reached through cards on Layout.
- **Reset scopes are vague.** Reset buttons share generic "Reset to defaults?" wording,
  although each resets a different scope.
- **Touchable controls look static in sub-screens.** Colour rows, the log-level row and palette
  swatches do not show a clear interaction cue, so they read as labels or previews rather than
  controls that open a picker or dialog.

## Goals

1. Each feature's controls have one home. Remove the Extra keys section from the Keyboard screen
   and keep all remaining Extra keys controls in Appearance › Layout › Extra keys.
2. Make Appearance one staged editor across four tabs — Terminal, App theme, Layout, and
   **Bar & keys** (renamed Studio). Every edit stages into one draft; one **Apply** saves all
   staged changes, including session-bar and extra-keys customization. Apply is enabled only
   while the draft is dirty. Studio is no longer a separate screen or a second save model.
3. Make reset scope explicit in the button label and confirmation message; resets stage
   defaults into the draft like any other edit.
4. Make every actionable control in the settings sub-screens visibly touchable, with consistent
   button semantics and touch targets.
5. Preserve stored preference keys, component-customization storage and values; no migration
   and no package-identity change.

## Non-goals

- No search changes. Search stays on the main Settings screen exactly as today; no search
  action is added to Appearance, Keyboard, Advanced or plugin screens. Existing Studio search
  leaf entries keep their keys/titles, route to Appearance › Bar & keys, and only lose "Studio"
  wording in their summaries. Removed Keyboard-control leaf entries are deleted.
- No flattening of the Appearance tabs; the existing three tabs stay and Bar & keys becomes the
  fourth.
- No moving of remaining Appearance groups (Session bar, Extra keys controls in Layout,
  Command palette, Floating bubble, Corners and buttons), soft-keyboard controls or plugin
  screens.
- No preference-key, default-value, domain-API or component-store format removal. Stored
  `extra_keys_preset`, page-two preset, extra-keys-handle values and component customization
  files stay valid and keep being honored by the terminal and shell.
- No changes to individual Bar & keys editor controls, preview behavior or validation rules
  beyond hosting them in the tab and sharing the Appearance draft/Apply flow.
- No change to backup, snippets, plugin settings content, theme-color, engine or rendering
  behavior.

## Keyboard screen

- `KeyboardScreen` keeps the **Soft keyboard** section only: soft-keyboard switch and
  "only if no hardware keyboard" switch.
- Remove the **Extra keys** section header, the extra-keys-handle switch, both preset pickers
  and the two preset-note lines.
- `KeyboardState` drops the handle/preset observable properties and setters; the
  `KeyboardPreferences` interface and its `TermuxKeyboardPreferences` implementation stay as-is
  because the terminal and Bar & keys editors still read those stored values.
- Remove the removed controls' test tags (`EXTRA_KEYS_HANDLE`, `PRESET_PAGE1`, `PRESET_PAGE2`,
  `presetChip`) and the now-unused preset-label UI helper if nothing else references it.
- Remove now-unused Extra keys UI strings only where no remaining code or test references them.
  Remove the removed controls' search leaf entries (`leaf.keyboard.extra_keys`,
  `leaf.keyboard.extra_keys_handle`).
- Update the Settings row summary for Keyboard to "On-screen keyboard".

## Appearance staged save model

Appearance behaves as one editor across its four tabs. Nothing on this screen writes to disk
or to the customization stores until **Apply**.

### Draft state

The draft is one snapshot covering every Appearance-owned value:

- **Terminal appearance:** colour scheme and custom colours, cursor style/blink, font family
  candidate/removal, font size, font weight, ligatures.
- **Display and spacing:** background mode, chosen/removed background image, fit, tint, tint
  opacity, dim, blur, opacity, keyboard-margin toggle, terminal padding mode and margins, link
  action-sheet toggle, interface transparency.
- **App theme:** colour source, light/dark mode, bundled colour scheme, accent colour.
- **Layout:** session-bar placement/density, extra-key height, keycap style, key pages, command
  palette trigger, floating bubble size, corner style/radius/outline/transparency.
- **Bar & keys:** session-bar controls and component styles, extra-key pages and component
  styles (`ComponentCustomization`), plus the explicitly-cleared extra-key page markers.

Rules:

- Every edit updates the draft immediately and marks the screen dirty when the draft differs
  from the last applied snapshot. No preference, file or repository write happens on edit.
- Dirty state spans all tabs: editing a Terminal control, a Layout control and a Bar & keys
  editor leaves one shared dirty draft. Switching tabs preserves the draft and expanded
  sections.
- The preview pane and section summaries read the draft so staged choices are visible before
  Apply; the Bar & keys live preview reads the draft component customization and draft layout.
- The background image picker copies a candidate image to a staging location; the active
  background file and stored image path stay unchanged until Apply. Removing the active image
  is staged too. Apply installs/removes the file and updates the stored path; Discard deletes
  the staged candidate and keeps the current image. Choosing a recent gallery picture follows
  the same staged path; adding/removing gallery items remains gallery management.
- Choosing a font validates and stages the candidate (or removal) as today; installing or
  removing the font file happens on Apply. Validation errors show the existing font error and
  leave the draft's current font unchanged.

### Apply bar

- One bottom bar is pinned across all four Appearance tabs. It contains **Discard** and
  **Apply**; keep a visible **Unsaved changes** label in the bar when dirty.
- Apply and Discard are disabled when clean. When dirty (and no operation is busy), both are
  enabled; Apply gets the accent/primary button style.
- Apply validates and persists the entire draft in one operation:
  - materialize the session-bar controls from the draft layout and extra-key pages from the
    current extra-keys source snapshot, preserving explicitly cleared pages, and validate the
    component draft with the existing component validation rules;
  - when validation fails, do not write anything: stay on the screen, show the existing
    validation heading and issue rows in the Bar & keys tab and report the validation failure
    message;
  - when valid, write `colors.properties` and font preferences/file, write display
    preferences, update chrome and layout customization state, persist sanitized component
    customization through the component repository, commit the staged background image
    change, bump the styling revision once, refresh terminal colours, then clear dirty state;
  - on success finish the screen as the current Terminal Apply does.
- Apply runs off the main thread and serializes its writes; a second Apply is ignored while one
  is in flight. On a write failure it shows the existing `appearance_apply_error` message,
  keeps the draft dirty and leaves the screen open so the user can retry; already-idempotent
  writes may be retried safely.
- Discard, from the bar or the Back confirmation, restores every tab to the last applied
  snapshot, deletes staged font/image candidates and performs no writes.
- Back with a clean draft finishes immediately. Back with a dirty draft opens the existing
  discard-changes confirmation; cancelling stays on the screen with the draft intact.

## Bar & keys tab (renamed Studio)

- Appearance tabs are `Terminal`, `App theme`, `Layout`, `Bar & keys` in that order.
  `AppearanceTab` adds `BAR_KEYS`; its label is the new string "Bar & keys". User-facing
  "Studio" wording is removed from the Appearance flow.
- Remove the Session bar and Extra keys `StudioEntryCard`s and `onOpenStudio` plumbing from the
  Layout tab. Layout keeps placement, density, key height, keycap style, key pages, palette
  trigger, bubble size, corners and its reset.
- The Bar & keys tab embeds the existing Studio editors inside Appearance:
  - a `SecondaryTabRow` with Session bar / Extra keys (existing `StudioTab` values);
  - the existing pinned `StudioPreview` for the active sub-tab;
  - the existing scrollable `SessionBarEditor` / `ExtraKeysEditor` body, its dialogs and
    validation issue list;
  - a per-sub-tab reset action (Reset session bar / Reset extra keys) that stages defaults
    into the draft after confirmation.
- The tab has no own app bar, back button, `ScreenScaffold`, Save/Discard bar, discard dialog,
  BackHandler or Save-and-finish flow. Its edits update the shared Appearance draft; the shared
  Appearance Apply bar saves or discards them.
- The Bar & keys draft loads from `CustomizationProvider.componentRepository.state`; Apply
  persists through that repository's `replace(sanitized)` after validation. Component-store
  format and sanitization stay unchanged.
- Delete `StudioActivity`, its manifest entry and its intent extras; replace `StudioScreen`'s
  shell roles with an inline tab composable. Keep editor/preview composables and validation
  code intact. Remove Studio save/discard strings that no caller uses; replace the generic
  Studio reset strings with the scoped reset copy.
- Keep `SettingsDestination.STUDIO_SESSION_BAR` and `STUDIO_EXTRA_KEYS` as navigation
  destinations, but route them to `AppearanceActivity` with initial tab `BAR_KEYS` and the
  matching Studio sub-tab selected. Existing search leaf entries keep their keys and titles;
  update their summaries to drop "Studio" and name the bar/keys settings instead.

## Reset scopes

Each reset keeps its confirmation dialog, names its scope, and stages defaults into the draft
like any other edit. Nothing resets on disk until Apply.

| Location | Button | Confirmation title | Confirmation message |
|---|---|---|---|
| Appearance › Terminal (inside the tab, replacing the old ActionBar reset) | Reset colours and cursor | Reset colours and cursor? | Restores the default colour scheme and returns cursor shape and blink to `termux.properties`. Font, background, spacing and links stay. Tap Apply to save. |
| Appearance › App theme | Reset app theme | Reset app theme? | Resets app colour source, brightness, app colour scheme, accent and interface transparency. Tap Apply to save. |
| Appearance › Layout | Reset layout | Reset layout? | Resets session bar placement and density, extra keys, command palette, floating bubble, corners and terminal padding. Tap Apply to save. |
| Appearance › Bar & keys › Session bar | Reset session bar | Reset session bar? | Restores default session-bar controls and default component style. Tap Apply to save. |
| Appearance › Bar & keys › Extra keys | Reset extra keys | Reset extra keys? | Clears custom extra-key pages and component style back to property, preset and default resolution. Tap Apply to save. |

- Terminal reset keeps its current effect: restores `ColorSchemes.TERMUX_DEFAULT` and clears
  cursor style/blink overrides; font family/size/weight/ligatures and background/spacing/links
  are not touched.
- App theme reset keeps its current effect: default `ChromeThemeSettings()` plus
  `ShellChromeState.DEFAULT_TRANSPARENCY_PERCENT`.
- Layout reset keeps its current effect: `LayoutSettings()`, including terminal padding values.
- Session bar reset stages `resetSessionBar()` defaults; extra keys reset stages
  `resetExtraKeys()` defaults and records both pages as explicitly cleared.
- Remove `appearance_reset_title`/`appearance_reset_message`, `studio_reset_title` and
  `studio_reset_message` once no caller uses the generic strings.

## Touchability in settings sub-screens

Every interactive control in Appearance, Keyboard, Advanced and the companion plugin settings
screens gets a clear visual action cue while keeping its current behavior. Toggles, chips,
sliders, buttons, tabs and collapsible section headers already qualify and do not change.

### Chooser and navigation rows

Rows that open a picker or dialog use the same affordance as `SettingsLinkRow`: a trailing
`QuickActionIcons.ChevronRight`, full-row ripple, `Role.Button` semantics and at least 48 dp
touch height.

- **`ColorRow`** (terminal background/foreground/cursor colours, background tint and layout
  outline colour): keep label, hex value and swatch; add the trailing chevron. The row is
  currently under 48 dp tall with no button role; raise it to 48 dp minimum and set
  `role = Role.Button`.
- **`LogLevelRow`** (Advanced and the companion plugin screens): add the trailing chevron so
  the row no longer reads as static "Log level / current value" text. It already opens the
  level dialog and has `Role.Button`; keep the current value as the secondary line.

### Selectable palettes and presets

- **ANSI swatches and 256-colour palette cells**: give every swatch a 1 dp resting outline
  (`outlineVariant`) and keep the 2 dp primary selection ring, so squares do not read as
  non-interactive colour previews. Show the existing "Tap a swatch to edit it" hint for the
  ANSI palette too, not only inside the expanded 256-colour palette. Keep the 48 dp touch size
  and `Role.Button` / `selected` semantics.
- **Theme gallery `PresetCard`**: add a visible selected marker (check icon) alongside the
  existing selected border; keep `Role.RadioButton`, selected-state semantics and the merged
  spoken description.
- **Recent background pictures** (`BackgroundGalleryRow`): draw a visible border around each
  thumbnail tile, give the tile `Role.Button` semantics with a "use this picture" description
  separate from the remove button, and add a short "Tap a picture to use it" hint above the
  row. The remove button keeps its 48 dp target.

### Consistency rules

- Use existing theme tokens (`outlineVariant`, `primary`, `onSurfaceVariant`) and existing
  vector icons; no hardcoded colours or new icon sets.
- Give every new chevron a test tag following the existing `*_chevron` convention for UI tests.
- Do not add interaction cues to non-clickable headings, summaries or the terminal preview.

## Testing

- `KeyboardScreenTest` / `KeyboardStateTest`: only soft-keyboard controls remain; removed
  state properties and callbacks are gone; soft-keyboard toggles still write through.
- `KeyboardPreferenceKeysTest`: stored key names/values and `ExtraKeysPreset` constants stay
  pinned unchanged.
- `LeafSettingsTest`: removed `leaf.keyboard.extra_keys*` entries absent; Studio leaf entries
  keep keys/titles and updated summaries; all other search entries unchanged.
- `SettingsScreenTest` / `SettingsCatalogTest`: Keyboard summary is "On-screen keyboard";
  existing search behavior and result rows stay unchanged.
- `AppearanceStateTest` / `AppearanceControllerTest`: staged-draft tests cover terminal,
  display, chrome, layout and component drafts — edits mark dirty without disk or repository
  writes; Apply persists all sections once; validation failure blocks all writes and keeps
  dirty; Discard restores all tab data including component draft and cleared pages; pending
  font/image candidates clear on Apply/Discard; write failure keeps dirty draft; retry
  succeeds; no old loaded/draft leak.
- `AppearanceDisplayScreenTest` / `AppearanceHubTest` / `AppearanceActivityTest`: four tabs
  including Bar & keys; shared Apply bar visible on all tabs, Apply/Discard disabled when clean
  and enabled when dirty; tab switch preserves dirty state; Apply writes every section once
  and bumps revision once; background image staged on pick and committed only on Apply; scoped
  reset labels/messages stage defaults without writing; no per-tab ActionBar; Back dirty
  confirmation preserves draft on cancel; Layout has no Studio entry cards.
- Bar & keys tests: embedded sub-tabs switch Session bar/Extra keys and preserve drafts;
  previews/editors render from Appearance draft; Apply materializes controls with draft layout
  and pages with source snapshot; validation issues show in tab and block Apply; scoped resets
  stage defaults; Discard reverts component draft.
- Existing Studio editor tests (`SessionBarEditorTest`, `ExtraKeysEditorTest`, preview tests)
  move to the inline tab host or a test harness with the shared Apply bar; Save-button
  assertions become Apply/dirty assertions. `StudioActivityTest` is replaced by the Bar & keys
  host tests; delete assertions for the removed Studio Activity, Save/Discard bar and manifest
  entry.
- `SettingsActivityTest` / `SettingsActivityTargetsTest`: `STUDIO_*` destinations route to
  `AppearanceActivity` with `BAR_KEYS` tab and matching sub-tab; all other routing unchanged.
- Affordance tests: `ColorRow` exposes button role and trailing chevron; `LogLevelRow` shows the
  chevron on Advanced and plugin screens; ANSI hint text is present; theme preset selected
  marker and gallery hint render; existing click behavior still opens each picker/dialog.
- Gates: `./gradlew test`, `./gradlew :app:lintDebug`.
- Update `docs/ledger/manual-checks.md` with a device row for staged Apply across four tabs,
  Bar & keys Apply/validation, and the touch affordances if the plan needs manual confirmation.

## Acceptance

- Keyboard screen shows only Soft keyboard; Extra keys controls exist only in Appearance ›
  Layout › Extra keys and Appearance › Bar & keys.
- Appearance has four tabs: Terminal, App theme, Layout, Bar & keys. Studio no longer exists as
  a separate screen, card entry or second save flow.
- Appearance edits across all tabs, including Bar & keys controls/styles, stay in one dirty
  draft; nothing persists before Apply; Apply validates and saves everything; invalid component
  edits block Apply with visible issues; Discard reverts everything; Back with dirty changes
  confirms discard.
- Each reset names and stages its own scope, with a message saying Apply saves it.
- Search is unchanged: pinned on main Settings only, no search in sub-screens; Studio leaf
  results open Appearance › Bar & keys.
- Interactive rows and palettes in Appearance, Advanced and plugin screens visibly read as
  touchable; chooser rows show a trailing chevron and expose button semantics.
- Stored preference keys, values and component-customization storage are unchanged; all tests
  and app lint pass.
