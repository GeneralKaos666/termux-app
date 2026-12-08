# Compose-owned display settings — design

**Date:** 2026-12-07
**Scope:** make the Compose appearance screen the single owner of terminal display/style settings and
retire the XML Display preferences screen.
**Ledger item:** `outstanding-work.md` §3.2 two settings stacks.

## 1. Problem

Display/style settings are split across two UI systems. The Settings hub opens an XML
`DisplayPreferencesFragment` containing an `Appearance` row that launches the Compose
`AppearanceActivity`, plus XML rows for the terminal background (mode, image, dim, blur, opacity)
and the terminal margin. Appearance owns themes, colours, cursor and fonts; XML owns background and
margin; both write preferences. Users cross into Compose and back to finish one concept.

## 2. Goals and non-goals

**Goals**

- Move the background and margin controls into the Compose appearance screen.
- Remove the XML Display screen; the hub's Display row opens the Compose screen directly.
- Keep every persisted key and value semantics unchanged.
- Keep Keyboard, Advanced, Debugging and plugin settings on the existing XML stack.

**Non-goals**

- Migrating the remaining preference screens to Compose.
- Renaming any preference key or string used by plugin XMLs.
- A new settings hub.

## 3. Ownership and navigation

- `AppearanceActivity` becomes the Display destination: the hub entry
  (`termux_display_preferences_title`) starts it directly.
- `DisplayPreferencesFragment` and `termux_display_preferences.xml` are deleted.
- The Compose screen gains a **Background** section and a **Display** section (margin), above or
  beside the existing style sections, in this order: Style (existing), Background, Display,
  Extended (existing).
- The preference keys stay: `terminal_background`, `terminal_background_choose_image`,
  `terminal_background_dim`, `terminal_background_blur`, `terminal_background_opacity`,
  `terminal_margin_adjustment`.

## 4. State and persistence

- Extend the screen state with the display values read through `AndroidUiPreferences`:
  background mode (`solid`/`wallpaper`/`image`), image present flag, dim 0–90, blur 0–25,
  opacity 10–100, margin enabled.
- Background and margin changes apply immediately, matching the XML controls; appearance edits keep
  their existing staged Apply/Discard behaviour. The screen shows the mixed semantics explicitly
  ("Background changes apply immediately").
- Image pick: `ActivityResultContracts.OpenDocument` for images, copied to
  `files/backgrounds/terminal_background.jpg` the same way the fragment does, then a mode change to `image`.
  Removing the image deletes that file and the preference.
- After any background/margin write, send the existing reload broadcast so `TermuxActivity`
  re-syncs the shell; the existing `AppearanceStyling`/broadcast receiver path is reused.
- The existing activity-scoped `AppearanceController`/`AppearanceState` stays the state owner for
  this screen; the ViewModel convention applies to new screens. Background and margin values join
  that state, and the Apply/Discard logic is unchanged.

## 5. UI

- Background: segmented mode selector, "Choose image" button (enabled for `image`), image preview
  row with Remove, dim/blur/opacity sliders with the same ranges, and summaries.
- Display: terminal margin switch with the existing on/off strings.
- All strings reuse the existing `termux_terminal_view_terminal_background_*` and
  `termux_terminal_view_terminal_margin_*` resources; no new keys.

## 6. Testing

- `DisplaySettingsTest` (plain JUnit): background mode/image/dim/blur/opacity and margin
  round-trip through `AndroidUiPreferences`; image removal deletes the file and preference.
- Robolectric screen test: mode `solid` hides the choose/remove controls; `image` shows them;
  slider bounds match the XML ranges; the margin switch reflects the stored value.
- `SettingsPreferencesXmlTest` updates: the Display XML file no longer exists and its keys are
  asserted through the Compose state instead; the exactly-once key audit still passes.
- Manual check D-52: change background mode, pick an image, adjust dim/blur/opacity, toggle margins,
  return to the terminal, and confirm the shell updates and the values survive a restart.

## 7. Risks

- The image picker and file copy move from a fragment to an activity result; a failed copy must
  leave the previous image and mode untouched and show the existing error message.
- The mixed immediate/staged semantics can confuse; the screen states which changes apply when.
- Removing the XML screen must not remove the plugin-shared strings; only the Display XML and its
  fragment go.
- Device verification of the picker and live shell refresh is required; unit tests cannot prove the
  activity-result flow.

## 8. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- No preference key or plugin-shared string changes.
- The hub opens the Compose Display screen; no XML Display screen remains.
- Background/margin changes refresh the terminal and persist across restart (D-52).
