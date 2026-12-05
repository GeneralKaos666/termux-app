# UI/UX audit fixes — plan

**Spec:** `docs/specs/2026-12-04-ui-ux-audit-fixes-design.md`
**Ledger:** `docs/ledger/outstanding-work.md` §1.5

## M1 — Accessibility core

- [x] `ShellChromeState`: clamp transparency to 70 %, test alpha mapping.
- [x] `SessionsBar`: 48dp chevron/plus hit areas, 8dp spacing, unseen in state description.
- [x] `SessionTab`: 48dp menu hit area, bounded title width, unseen state description.
- [x] `SessionsBarEmptyState`: 48dp start action and starter chips.
- [x] `ExtraKeysBar`: 48dp bar icons, dynamic hint colour.
- [x] `CommandPalette`: Compose `Dialog`, focus trap, row role/selected, IME padding.
- [x] `FloatingWindow`: 48dp header buttons with spacing, close confirmation, accessibility
      move/resize actions.
- [x] `FloatingBubble`: merged semantics.
- [x] `SnackbarHost`: offset above the extra-keys bar.

## M2 — First run and transparency

- [x] `FirstRunState`: failure flag and test.
- [x] `FirstRunOverlay`: scroll, error line, retry, skip, live regions.
- [x] `ShellHostCallbacks` + `TermuxActivity`: `onFirstRunSkip` failsafe session.
- [x] `DisplayPreferencesFragment` / preference XML: transparency max 70.

## M3 — Secondary screens

- [x] `AppearanceScreen`: 48dp colour swatches in a wrapping `FlowRow` (the old fixed
      16-column grid gave ~18dp cells), vector chevrons, preview ellipsis.
- [x] `ThemeGallery`: `selectable` semantics, localized groups, low-contrast warning.
- [x] `ColorPicker`: visible saturation/brightness sliders.
- [x] `BackupScreen`: overflow menus, live regions, plural packages, error styling.
- [x] `SnippetsScreen`: discard prompt, sticky Add/Apply bar.
- [x] `KeyLayoutGallery`: remove duplicate card action.

## M4 — Chrome and polish

- [x] `IntroSplash`: no fade when animations are off.
- [x] Theme/status bar: black status bar with light icons across activities.
- [x] Extract hardcoded strings (theme groups, preview sample, first-run log lines,
      backup packages).
- [x] `docs/ledger/outstanding-work.md`: mark §1.5 items fixed, record RTL limitation.
- [x] Run `./gradlew test`; review diff; mutation spot checks.
