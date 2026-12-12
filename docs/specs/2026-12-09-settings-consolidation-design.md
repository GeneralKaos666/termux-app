# Settings consolidation design

**Status:** superseded 2026-12-12 by
`2026-12-12-settings-consolidation-and-chrome-surfaces-design.md`, which replaces the remaining XML
root and plugin screens with one Compose Settings screen and deletes the XML stack entirely. The
2026-12-09 Keyboard/Advanced work below remains the historical record. **Decision owner:**
maintainer.

## Problem

Two settings stacks remained: the XML `PreferenceFragment` screens under
`app/src/main/java/com/termux/app/fragments/settings/` and the Compose screens under `ui/`. The
2026-10-16 information architecture (Display / Keyboard / Advanced) is frozen, and the Display row
already opened the Compose appearance screen. Keyboard and Advanced have since moved; the root
Settings screen and the plugin screens are the remaining XML.

## Inventory

| Fragment | Screen | Keys it owns |
|---|---|---|
| `TermuxPreferencesFragment` | Keyboard | `keyboard`, `soft_keyboard`, `soft_keyboard_enabled`, `soft_keyboard_enabled_only_if_no_hardware`, `extra_keys`, `extra_keys_page2_preset`, `extra_keys_preset`, `extra_keys_preset_note`, `key_layouts` |
| `TermuxPreferencesFragment` | Advanced | `advanced`, `logging`, `log_level`, `terminal_view_key_logging_enabled`, `notifications`, `crash_report_notifications_enabled`, `plugin_error_notifications_enabled`, `backup`, `backup_restore` |
| `SettingsActivity` | root | `termux`, plugin rows, `about`, `donate`; stays XML because it hosts the plugin fragments |
| plugin fragments | Termux:API / Float / Tasker / Widget | cross-app settings only; they must not move into the app |

Display is already Compose (§ the 2026-12-07 design) and stays the reference implementation.

## Target

1. Keyboard → `ui/settings/KeyboardScreen.kt`: soft-keyboard mode, preset pickers (page 1 and
   page 2), the preset note and the key-layout link.
2. Advanced → `ui/settings/AdvancedScreen.kt`: log level, key logging, the two notification toggles
   and the backup row. Snippets stays a hub row; About/Donate stay on the root Settings screen
   because they are not part of the Termux panel.
3. The hub keeps its three rows; the plugin fragments are untouched (they run in the companion apps).

Both screens read and write the same `app:key` values through the existing preference wrappers
(`TermuxAppSharedPreferences`, `TermuxPreferences`), so no migration is needed — the hub's 13 leaf
keys stay frozen.

## Constraints

- `LayeringTest`: the new screens are `ui`, so they may not import the activity/service/installer or
  touch `SharedPreferences`; they take a state holder and callbacks, like the appearance screen.
- The search index (`settings search`) must gain the new entries and drop the fragment titles.
- Dialog-only actions (reset extra keys, clear log) move to Compose dialogs; no XML left.
- The plugin fragments stay XML: they are owned by the companion apps.

## Acceptance

- Display, Keyboard and Advanced all open activities; the root/hub and the plugin screens stay XML.
- Every frozen key still resolves; D-57/D-58 re-checked the moved screens on device 2026-12-09.
- Settings search still finds the four hub rows it found before.
