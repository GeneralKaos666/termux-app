# Changelog

Notable user-facing changes in this repository. Earlier releases are on the
[GitHub Releases](https://github.com/GeneralKaos666/termux-app/releases) page.

## [3.6.6] - 2026-12-30

### Changed

- Polished Help spacing and copy feedback, and summarized backup diagnostics with script reinstall moved to the overflow menu.

### Fixed

- Terminal output no longer loses rows during partial-region scrolling, drains pending PTY output before resize, and debounces keyboard/layout changes to avoid overwriting earlier lines.
- Status indicator contrast, accessible text suggestions, snippets undo and unsaved state, empty-state layout, palette headings, menu alignment and the Help wiki action.

## [3.6.5] - 2026-12-29

### Added

- Offline Help troubleshooting guides with settings shortcuts and a Copy diagnostics action for local device and app state.

### Changed

- Extra-keys keycap chamfer and page-dot pill spacing now match the app's cut and rounded shape rules.

### Fixed

- Help manpage scanning, sandboxed manpage data requests, Help navigation and status guidance, and hidden backup session callbacks.
- Remaining Help, extra-keys and session UI design review findings.

## [3.6.4] - 2026-12-27

### Added

- Offline Help hub with nine guides, local search, installed manual pages and a sandboxed manpage reader.
- Contextual Help entry points from Keyboard, Appearance, Backup & restore, Advanced and Settings.

### Changed

- Help manpage browser uses a named section picker, lazy lists, filtered counts, copy actions and clearer empty, connecting and error states.
- Appearance status-trigger and anchor controls collapse into compact choices; backup, settings and controls flows are polished.

### Fixed

- Help reconnect retry now restarts the terminal service and restored readers show loading instead of a blank screen.
- Duplicate shared-preferences reload, floating exit animation with motion off, Snippets action-row anchoring, status-glyph previews, cursor-style wrapping and preview/touch-target layout issues.

## [3.6.3] - 2026-12-24

### Fixed

- Segmented buttons, slider value chips, anchor selectors and remaining Appearance and Studio buttons now follow the cut or rounded corner style.

## [3.6.2] - 2026-12-24

### Added

- Hollow block, double underline and hollow bar cursor styles.
- Cut/rounded corner consistency for the status indicator and reset buttons.
- Transparent extra-keys page dots above the toolbar without using terminal space.

### Fixed

- Terminal width, resize, colour reset, paste, selection and cursor/image invalidation.
- File copy/move, symlink, report rotation and cross-process notifications.
- Background session, float, wallpaper, installer retry and appearance defaults.

## [3.6.1] - 2026-12-23

### Added

- Customizable session-tab status icons with per-state glyph and colour pickers
  in Appearance → Bar & keys → Session bar. Tabs distinguish idle, working,
  unseen output, exited and failed states from live foreground commands and
  recent terminal output.

## [3.6.0] - 2026-12-22

### Added

- Extra-keys page-dots pill is customizable in Extra Keys Studio with pill,
  active and inactive colours, dot size, transparency and pill shape controls.
- Appearance previews terminal colours, app theme and layout live, with exact
  slider input and grouped palette dialogs.
- Settings hub shows live summaries and clearer search and action affordances.

### Changed

- Simplified the extra-keys bar: removed the snippet chip row and header,
  replaced by an overlaid interactive page-dots pill; swipe down to hide keys.
- Reworked Appearance navigation, section cards and status indicator controls.
- Clarified keyboard, advanced and missing companion logging settings copy.
- Unified shared settings components and aligned the log level row.

### Fixed

- Terminal resize keeps the cursor's blank row and pending wrap intact.
- Fixed settings search and status indicator placement and obstruction checks.
- Hardened first-run onboarding handoff, large-font banner wrapping and Escape
  handling across overlay states.
- Persisted multi-process preferences, companion log levels and notification
  toggles, and failed Appearance Apply when preferences are unavailable.
- Fixed extra-keys page reset and hidden keys, Appearance layout preview,
  backup Prune confirmation, restore results and cancelled float geometry.

## [3.5.1] - 2026-12-19

### Changed

- Renamed the session indicator to status indicator in Appearance, strings
  and settings; existing indicator preferences migrate on save.
- Placed the snippet chips above the extra-keys chevron and handle.
- Compact session tabs use smaller horizontal padding so short titles narrow
  properly.

### Fixed

- Terminal selection toolbar no longer takes focus and triggers the Android 16
  IME focus-race crash on long press.
- Extra-key modifier keys inherit the normal key style, and styled keycaps keep
  their look while pressed.
- Fixed UI audit findings in Appearance draft persistence and commit ordering,
  backup lifecycle state, shell overlay focus and insets, contrast, and
  accessibility.

## [3.5.0] - 2026-12-19

### Added

- Customizable in-app session indicator overlay replacing session-change toasts,
  with placement, style, content and visibility controls and a live preview in
  Appearance → Indicator.

### Changed

- Appearance stages indicator settings with the existing Apply/Discard flow.

### Fixed

- Indicator placement ignores IME insets, and indicator replay and first-run
  gating behave correctly.
- Keyboard popup when-expression no longer fails with a non-exhaustive match.

## [3.4.1] - 2026-12-18

### Fixed

- JitPack library builds verify the Jackson parent POM, so the terminal and
  shared libraries publish again.

## [3.4.0] - 2026-12-18

### Added

- Show extra-keys chevron switch in Appearance → Layout → Extra keys; turning
  it off hides the floating handle while keeping extra keys expanded.
- Bar & keys tab in Appearance hosts the session-bar and extra-keys editors,
  replacing the separate Studio screen.
- Collapsible Appearance categories with current-value summaries; search opens
  the matching section or tab.
- Touch affordances for colour rows, log-level rows, palette swatches, gallery
  choices and theme presets, including chevrons, selected markers, borders and
  gallery hints.

### Changed

- Appearance is one staged editor across Terminal, App theme, Layout and Bar &
  keys; Discard and Apply act on all staged changes together, with scoped reset
  buttons and confirmations.
- Main Settings is regrouped into Appearance, Input, System, Data, Companion
  apps and About; Snippets moves under Input, global search stays pinned, and
  duplicate Backup and Key layouts entries are gone.
- Appearance tabs are Terminal, App theme, Layout and Bar & keys; terminal
  spacing and link handling live in Terminal, and interface and component
  transparency can reach 100%.
- Extra-keys preset and handle controls are removed from Keyboard; all extra-key
  controls live in Appearance → Layout → Extra keys.

### Fixed

- Tapping a plain URL in the terminal transcript opens it.
- Active extra-key modifier highlights stay visible when their active and
  resting styles match.
- In-flight Appearance edits survive tab switches and apply operations, and
  staged colours, fonts and background images never persist before Apply.

## [3.3.0] - 2026-12-17

### Added

- Component customization Studio for the session bar and extra keys: per-part
  colours, corners, outline, transparency and sizes, with live previews.
- Session bar designer: reorder, enable/disable, relabel, re-icon and resize
  controls, plus custom send-text, run-command and insert-snippet actions.
- Extra-keys layout editor with row/key editing, macro editing, labels and
  popups; imports the user's `termux.properties` layout into the editor, and
  Reset restores that layout when present.
- Native extra-key styling for normal, modifier, active, pressed and popup
  keys; app layouts override property/preset layouts in documented order.

### Changed

- Custom extra-key layouts from the Studio take precedence over
  `termux.properties`, then presets, then defaults; saving materialises both
  pages from the effective seed unless explicitly cleared.
- Settings search reaches the Session bar and Extra keys Studio entries.

### Fixed

- Preserved transparent fills in component style alpha and legacy session bar
  empty-state, indicator and empty-session controls.
- Writing-field height honours the configured size without recreating the
  field or losing draft text when style changes.
- Native extra keys restore the current style after touch and refresh popup
  affordances on style/modifier changes; popup chamfer caps are preserved.
- Extra-keys preview heights follow draft row counts; Studio previews replay
  shell all-caps/display-style properties.
- Invalid or oversized property layouts warn and fall back in the editor
  without truncating; invalid stored component preferences log and fall back
  safely.

## [3.2.2] - 2026-12-15

### Changed

- Session tabs grow and shrink with their title again, capped at 240 dp
  regular and 200 dp compact; subtitles and overflow never widen a tab.
- Terminal inline-image memory follows the upstream limits: 100 MiB before
  Android 15 and 150 MiB on Android 15+, respecting the device texture limit.

### Fixed

- OSC 52 copies text to the clipboard instead of typing it into the shell,
  and BEL now runs the configured bell preference.
- Shrinking the terminal keeps non-blank rows below the cursor, growing keeps
  transcript rows, and zero-width cells no longer stall rendering.
- Session tab subtitles track the foreground command through its process group
  and refresh while visible.
- Colour schemes under `~/.termux/colors` reach bundled chrome, and the default
  font size is no longer the range minimum.
- Native dialogs and the text-selection toolbar follow corner style, radius and
  outline; collapsed divided extra keys keep their rows and sizing.
- Backup: long export names no longer fail, a failed save reports the revoked
  provider, and an active run is not treated as interrupted on EPERM.
- Files: failed copies keep the previous destination, copies keep the source
  mode, writes use unique temp files, and `../` paths normalize correctly.
- The app service no longer orphans its notification after a failed bind, and
  bootstrap "Try again" keeps its stage listener and reports load failures.
- Shared library fixes: stdin is closed for AppShell commands that read it,
  text length limits can be raised, and socket worker threads stop with their
  manager.

## [3.2.1] - 2026-12-13

### Fixed

- The cursor stays visible when "Remove animations" or the Steady blink option
  disables blinking.
- Emoji and variation-selector sequences no longer shift the rest of the row,
  and their colours and selection stay aligned.
- Resetting the terminal clears a program's OSC palette override instead of
  letting it return with the next output chunk.
- Clearing the screen no longer moves the viewport or the selection cursors.
- The floating terminal no longer crashes when "Display over other apps" is
  revoked while its session is collapsed.
- Closing a background session tab keeps the session you are using active.
- The "New session" and "New failsafe session" launcher shortcuts work while
  the app is already open.
- Text selection is cleared when switching sessions or when the grid resizes,
  and a long press below the last line no longer creates an invisible selection.
- Tapping Exit during a hidden backup no longer arms a stop that kills sessions
  started later.
- A failed bootstrap install after rotation now reaches the new screen, so its
  retry path is available.
- Backup: a failed automatic verify is reported; leaving a running screen asks
  first; an attached run keeps Cancel, its result, Undo and the restart prompt;
  collision-free backup names are reported correctly.
- Files: a failed text write keeps the previous contents, and a delete denied by
  permissions is reported instead of silently succeeding.
- The command palette focuses its query field and opens the keyboard; the empty
  sessions bar keeps chrome transparency; a staged font survives leaving the
  appearance screen.
- The system wallpaper path is guarded against out-of-memory failures.

## [3.2.0] - 2026-12-13

### Added

- Draggable floating restore chevrons: drag either handle anywhere over the
  terminal. The dropped spot survives bar toggles and resets on relaunch, with
  TalkBack move and reset actions.
- Corner controls in Appearance: Rounded or Cut at 0-24 dp on the floating
  handles, bar buttons and session tab, with a 1 dp outline (theme or custom
  colour) and 0-70 % background transparency.
- Divided keycap style, with hairline separators between keys; Outlined now
  draws its stroke and Elevated a real 1 dp lift.

### Changed

- The corner style and radius now reach every Material surface - cards,
  dialogs, menus, chips and the command palette - not only the floating
  controls. At the 24 dp default the app reads rounder than 3.1.0.

### Fixed

- A brightness change reaches the dialog, extra-key and selection-toolbar chrome
  when the terminal resumes, without a restart.
- A restore handle reaches the bottom edge once the bar above it hides, and cut
  corners stay a chamfer instead of becoming diamonds at the maximum radius.
- Status-bar icons follow the bar actually drawn, including the translucent
  terminal bars.

## [3.1.0] - 2026-12-12

### Added

- Appearance: Chrome and Layout tabs, a palette derived from the terminal colours
  with a contrast guard, terminal font weight, wallpaper background with fit and
  tint, and user colour schemes read from `~/.termux/colors`.
- Layout controls for terminal margins, extra-key styling, palette trigger,
  floating bubble size, session bar placement and visible actions.
- One Compose Settings screen with search over every leaf setting, plus
  Companion app screens for Termux:API, Tasker and Widget.
- Shared chrome palette for report, text-input and file-save surfaces.
- Unified type and shape scale, a five-step surface ramp, grouped settings
  cards, and a selection toolbar that follows the palette brightness.

### Changed

- Compose replaced the XML settings stack; every secondary screen sits on the
  chrome background with cards carrying the lift.
- Unified shell motion and reduced unnecessary recomposition.
- Session bar titles and subtitles ellipsize inside the fixed tab width instead
  of scrolling as a marquee.

### Fixed

- Appearance: an Apply that is interrupted by leaving the screen still publishes
  the written look; keycap style changes reach the bar without a restart; a
  brightness change recolours the XML and dialog chrome when the terminal resumes.
- Terminal: resize no longer crashes on stale-width rows, truecolour effects no
  longer leak bits, transcript counting is correct, and external intents are
  hardened.
- Appearance: Solarized Light meets WCAG AA; previews, persistence and user
  scheme subdirectories behave correctly.
- Backup runs and SAF transfers are hardened; concurrent script provisioning
  cannot delete another install's staging.
- UI: dialogs, session tabs, contrast, first-run insets, menus, search targets
  and accessibility labels. An open report keeps its body after a palette change,
  the link sheet closes on an outside tap, the float close confirmation is modal,
  and Find no longer races terminal output.

## [3.0.0] - 2026-12-10

### Added

- Find in terminal: a floating find bar with case, regular-expression and
  whole-word toggles, match highlighting, previous/next navigation and Escape
  to close.
- Settings search now indexes every leaf setting, not only the rows of the
  current screen.
- Backup and restore in the app: share a backup as one archive, undo a completed
  restore, verify a new backup immediately, and open the screen from a Settings
  hub row. Status and list reads no longer need a shell session.
- Keyboard and Advanced settings rebuilt on Jetpack Compose with the same
  stored preference keys.
- Appearance controls for background mode, custom image, dim, blur, opacity,
  terminal margin, link prompt and interface transparency.
- Kitty graphics support for static sixel and kitty images, animation frames,
  Unicode placeholders, relative placement and three z-order passes.

### Changed

- Android 9 (API 28) is now the minimum. Android 6.0 to 8.1 support is dropped.
- Release APKs are arm64-v8a only. The 32-bit and x86 builds are no longer
  produced.
- Release assets no longer carry the `apt-android-7` or `apt-android-5` label.
  Only the modern bootstrap variant ships, in one APK.
- The Build workflow now produces release APKs instead of debug APKs. Non-PR
  runs are signed when the release secrets are available; pull requests publish
  an unsigned `-unsigned` artifact.
- The shell uses dark dialogs and dark secondary screens. Secondary-screen text,
  dialog text and the active extra-key state now meet WCAG AA contrast.
- Session titles and subtitles scroll with a marquee instead of being
  ellipsized.
- Backup phases are named in words, and backup controls stay disabled until a
  command finishes.
- The terminal engine runs through a compatibility facade over
  `terminal-core-android` 1.2.1. The public `com.termux.terminal` API is
  unchanged.

### Fixed

- Keyboard and IME resizes no longer move the terminal background or push the
  prompt under the bar.
- Active extra keys paint their background, so the pressed state stays visible.
- Settings screens no longer render black text on the black background.
- Find in terminal opens in its own dialog and handles scrolling and session
  changes.
- Terminal fixes for PTY error paths, interrupted `waitpid`, zero-length writes,
  window-title resets, cursor style resets, grapheme-cluster selection and wide
  glyph copy.
- Appearance applies fonts and previews off the main thread, keeps dirty drafts
  open, and rejects undecodable background images.
- Backup sessions are released when abandoned, and a failed status read
  explains itself and offers a retry.

### Security

- Path containment checks fail closed and reject symlinks, dot segments and null
  paths.
- Local socket reads are bounded, result names are validated, plugin intents are
  immutable, and non-positive PIDs are never signalled.
- The release workflow is gated on tests and pins the signing certificate.

### Removed

- The unused kitty graphics parser, unreferenced display strings, and completed
  plans and specs.
