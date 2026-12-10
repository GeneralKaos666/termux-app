# antislop audit 001 follow-up - 2026-12-10

All 13 findings were approved and addressed. Build, unit tests and lint pass.

## Fixes

1. R-25 active extra keys
   Active text is now `@color/black` on `grey_500` (7.84:1).
   `app/src/main/res/values/themes.xml`,
   `app/src/main/res/values-night/themes.xml`.

2. R-25 dialog body contrast
   Removed `@android:color/tab_indicator_text` from the message view; text now
   follows the dialog theme (black on white, white on dark).

3. R-25 dialog title contrast
   Title panel uses `red_800` `#C4001D` with white text (6.24:1).
   `termux-shared/src/main/res/values/styles.xml`,
   `termux-shared/src/main/res/layout/dialog_show_message.xml`.

4. R-34 forced light dialog
   `MessageDialogUtils` no longer forces `Theme_AppCompat_Light_Dialog` and no
   longer hardcodes black buttons. App themes now supply dark framework and
   AppCompat dialog themes even in system day mode.
   `termux-shared/.../MessageDialogUtils.java`,
   `app/src/main/res/values/themes.xml`.

5. R-38 background remove label
   Added `appearance_action_remove_image` ("Remove image") and used it in
   `BackgroundSection`. Note: the old string value was only "Remove", not
   "Remove font"; the new label is clearer and no longer shares the font key.
   `app/src/main/res/values/strings.xml`,
   `app/src/main/java/com/termux/app/ui/appearance/BackgroundSection.kt`.

6. R-03 touch targets
   ANSI swatches are 48dp tall.
   `app/src/main/java/com/termux/app/ui/appearance/ColorSection.kt`.

7. R-37 direction
   Added `DESIGN.md` with identity, palette, typography, shape, motion,
   accessibility, dials and explicit reasons.

8. R-04 icons
   Added `ic_settings_backup.xml` and pointed the Backup row at it.
   `app/src/main/res/xml/termux_preferences.xml`.

9. R-01/R-29 palette
   Pure red is gone. `red_400` is now `#D32F2F` (white text 4.98:1), `red_800`
   remains the alert panel. Night `colorOnPrimary` changed to white so text on
   primary clears AA. `DESIGN.md` records the alert accent and its purpose.

10. R-34 report theme
    Added `Theme.TermuxReportActivity` (always dark) and assigned it to
    `ReportActivity`. Secondary activities also get a black window background
    through `Theme.TermuxSecondaryActivity`.

11. R-04/R-32 search glyphs
    Replaced `✕`, `↑`, `↓` with Material vector icons while keeping the
    content descriptions.
    `app/src/main/java/com/termux/app/ui/search/SearchBar.kt`.

12. R-31 dead drawer styling
    Deleted `app/src/main/res/values/attrs.xml`,
    `app/src/main/res/values/styles.xml` and the drawer theme items.

13. R-20/C-1 visual consistency
    Settings forces night resources, uses the monochrome `Theme.TermuxSettingsActivity`,
    and all secondary activities share the black window and dark dialog themes.
    AppCompat is still the preference row implementation; the palette, surfaces
    and dialog treatment now match the Compose shell.

## Verification

- `./gradlew :app:assembleDebug test lint`: BUILD SUCCESSFUL.
- Contrast checked with `antislop-human/contrast-check.py`:
  - `#D32F2F` on white: 4.98:1 PASS
  - `#C4001D` on white: 6.24:1 PASS
  - black on `#9E9E9E`: 7.84:1 PASS
  - `#58A6FF` on `#121212`: 7.42:1 PASS
- `#FF0000`, `tab_indicator_text`, `Theme_AppCompat_Light_Dialog`, 40dp ANSI
  swatches and drawer references no longer appear in app or shared UI sources.
- No device click-through was run. Verification is build, lint, unit tests and
  source inspection; record device checks in `docs/ledger/manual-checks.md`.

## Device test addendum

Tested on the NX769J target (`10.0.0.169:40819`, API 36) after the first commit.

- The active extra-key state was text-only in `SpecialButtonState`, so black text
  sat on the black key background and vanished. Fixed by painting the active
  background and restoring the stock background and tint on deactivate.
- Pixel check after tapping Ctrl: key cell `#9E9E9E`, glyph `#000000`, 7.84:1.
  Tapping again restores the black cell and white glyph.
- Checked on device: session bar, palette, find bar icons, Settings hub,
  Backup, Snippets, Appearance ("Remove image"), discard dialog, About report.
  All render dark, controls respond, no FATAL entries in logcat.

## Post-device fix: default content colour

The settings screens showed black labels on the black background. Root cause:
`TermuxShellTheme` set a Material 3 colour scheme but never provided
`LocalContentColor`, and `Text` outside a `Surface` or `Card` falls back to the
platform black.

Fix: the theme root now provides `colorScheme.onBackground` as
`LocalContentColor`. Surface and Card still override it locally. Added
`TermuxShellThemeTest` to assert the default content colour reaches 4.5:1
against the background; it failed before the fix and passes after it.

Device check after reinstall: Appearance ("Background dim", "Background blur",
"Terminal Margin Adjustment", "Ask before opening links"), Snippets title and
empty state, and the Backup title and list header all render light.

