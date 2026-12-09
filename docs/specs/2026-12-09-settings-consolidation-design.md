# Settings consolidation design

**Status:** proposed. **Decision owner:** maintainer.

## Problem

Two settings stacks remain: the XML `PreferenceFragment` screens under
`app/src/main/java/com/termux/app/fragments/settings/` and the Compose screens under `ui/`. The
2026-10-16 information architecture (Display / Keyboard / Advanced) is frozen, and the Display row
already opens the Compose appearance screen, so the remaining fragments are the last of the old
stack.

## Inventory

| Fragment | Screen | Keys it owns |
|---|---|---|
| `TermuxPreferencesFragment` | Keyboard | `keyboard`, `soft_keyboard`, `soft_keyboard_enabled`, `soft_keyboard_enabled_only_if_no_hardware`, `extra_keys`, `extra_keys_page2_preset`, `extra_keys_preset`, `extra_keys_preset_note`, `key_layouts` |
| `TermuxPreferencesFragment` | Advanced | `advanced`, `logging`, `log_level`, `terminal_view_key_logging_enabled`, `notifications`, `crash_report_notifications_enabled`, `plugin_error_notifications_enabled`, `backup`, `backup_restore`, `snippets`, `about`, `donate` |
| plugin fragments | Termux:API / Float / Tasker / Widget | cross-app settings only; they must not move into the app |

Display is already Compose (§ the 2026-12-07 design) and stays the reference implementation.

## Target

1. Keyboard → `ui/settings/KeyboardScreen.kt`: preset pickers (page 1 and page 2), the extra-keys
   text-field editor, keycap/all-caps toggles, soft-keyboard mode, key layout link.
2. Advanced → `ui/settings/AdvancedScreen.kt`: log level, key logging, the three notification
   toggles, backup row, snippets row, about/donate rows.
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

- No `PreferenceFragment` left inside the main app; `fragments/settings/termux*` retains only the
  plugin screens.
- Every frozen key still resolves; D-7/D-8 style manual checks pass again on device.
- Settings search finds every key it found before.
