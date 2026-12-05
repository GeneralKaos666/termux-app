# UI/UX audit fixes — design

**Date:** 2026-12-04
**Source:** `docs/ledger/outstanding-work.md` §1.5 (audit 2026-12-03)
**Status:** implementation spec

## Goal

Resolve every finding in audit §1.5 that can be fixed in code without new content
(translations) or a device-only palette decision.

## Acceptance criteria

1. Every chrome control has a touch target of at least 48dp in both axes, or 24dp with at
   least 8dp of spacing where the dense bar makes 48dp impossible; the shell spec
   (`docs/specs/2026-10-10-shell-and-sessions-ux-design.md:44`) is met for the sessions bar.
2. The first-run overlay scrolls, survives large font and landscape, reports install failure,
   offers retry, and offers a skip that opens a failsafe session.
3. The command palette is a real modal window for accessibility, traps focus, and announces
   the selected row.
4. Interface transparency cannot make chrome text unreadable (maximum 70 %).
5. Bars keep text contrast over a background picture; a bottom snackbar never covers the
   extra-keys bar.
6. Unseen output, backup progress and backup errors are announced by TalkBack.
7. Theme presets expose selection and a low-contrast warning; the colour picker exposes
   saturation and brightness to accessibility services.
8. Destructive floating-window close asks first; drag and resize have accessibility actions.
9. Snippets editor prompts before discarding edits.
10. Hardcoded display strings move to `strings.xml`; RTL remains out of scope until a
    translation exists (documented as a limitation, not silently ignored).

## Decisions

- **Dense chrome:** sessions bar grows to 48dp; chips stay visually 32dp but get a 48x48
  clickable box; adjacent targets get 8dp spacing. Floating header grows to 48dp buttons
  and a 56dp header.
- **Transparency:** clamp to 70 % in `ShellChromeState` and the SeekBar. A stored 100
  remains readable because the state clamps it.
- **First-run skip:** starts a failsafe session (`addNewSession(true, null)`), the existing
  recovery path, and hides the overlay because a session now exists.
- **Palette:** use a Compose `Dialog` with `usePlatformDefaultWidth = false`,
  `decorFitsSystemWindows = false`, and a full-size scrim. Rows get `Role.Button` and a
  `selected` state.
- **Colour picker:** keep the 2D canvas as the fast path; add visible Saturation and
  Brightness sliders for accessibility and precision.
- **Backup actions:** move secondary actions into an overflow menu. Restore stays visible.
- **Low contrast:** do not alter upstream palettes. Mark presets below 4.5:1 with a warning
  chip and expose it in the content description.
- **RTL:** keep `supportsRtl="false"` until an actual translation is added; the terminal key
  grids are physical LTR layouts. Recorded as a limitation.

## Out of scope

- New translations and RTL QA.
- Changing Solarized Light’s upstream palette.
- Device-only feel checks (they belong in `manual-checks.md`).

## Verification

- Unit tests for clamping, first-run state, snippets dirty tracking, contrast warning and
  localized preset groups.
- Compose/Robolectric semantics tests for the palette dialog, 48dp targets and the colour
  picker sliders if the test host supports them.
- `./gradlew :app:testDebugUnitTest` and `./gradlew test`.
