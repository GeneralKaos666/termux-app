# Termux

Termux is a terminal emulator and Linux environment for Android. This repository holds the app
itself: the interface you tap and the terminal emulation behind it. The packages you install
inside Termux live in [termux/termux-packages](https://github.com/termux/termux-packages).

The interface is built with Kotlin and Jetpack Compose. Release history is in
[CHANGELOG.md](CHANGELOG.md).

## Screenshots

Plain device captures on Android 16 from the 3.6.5 debug build; capture details are in
[`docs/screenshots/README.md`](docs/screenshots/README.md).

| Terminal | Settings |
|---|---|
| ![Terminal with the sessions bar and extra keys](docs/screenshots/terminal.png) | ![Main Settings](docs/screenshots/settings-termux.png) |

| Appearance | Backup & restore |
|---|---|
| ![Appearance, Terminal tab](docs/screenshots/appearance-full.png) | ![Backup & restore, empty list](docs/screenshots/backup-full.png) |

| Keyboard | Advanced | Snippets |
|---|---|---|
| ![Keyboard settings](docs/screenshots/keyboard-full.png) | ![Advanced settings](docs/screenshots/advanced-full.png) | ![Snippets, empty state](docs/screenshots/snippets.png) |

## What this app adds

- **Sessions bar** across the top by default, one 48dp touch target tall: tap a tab to switch;
  touch and hold a tab and drag to reorder it; use the tab menu (⋮) to rename, close or move the
  session left or right. Tabs show per-state status glyphs for idle, working, new output, exited
  and failed sessions, with customizable glyphs and colours. A chevron collapses the bar to a small
  restore handle; drag the handle anywhere over the terminal or tap it to bring the bar back.
- **Extra-keys bar** below the terminal with one or two key grids plus a text-send field, swiped
  left and right:
  1. a key grid (the classic Termux extra keys),
  2. an optional **second key grid with its own layout**, and
  3. a **text-send field** with a back arrow that returns to the first grid.
  A transparent page-dots pill floats just above the bar; tapping the dots advances to the next
  grid, and when the bar is collapsible the same pill carries the hide-keys chevron, which collapses
  the keys to a floating restore handle. Both grids use the shared `ExtraKeysView` engine, so custom
  layouts, modifier keys, swipe-up popups and long-press repeat keep working unchanged.
- **Controls editor** in Settings → Display & theme → Appearance → Controls: edit both extra-key pages row by row
  (keys, labels, popups and macros); add session-bar buttons for collapsing the bar, new sessions,
  the floating terminal, the command palette, sending text, running commands or inserting snippets;
  customize session-tab status icons; and style the session bar, extra keys and page-dots pill with
  live previews. A saved app layout takes precedence over `extra-keys` and `extra-keys-page2` in
  `~/.termux/termux.properties`, which take precedence over presets and defaults.
- **Appearance screen** from Settings → Display & theme → Appearance: one staged editor across five
  tabs (Terminal, App theme, Layout, Status indicator, Controls) with a shared Apply/Discard bar,
  collapsible sections and live previews:
  - **Terminal**: fifteen bundled colour schemes plus import/export and user schemes from
    `~/.termux/colors`; background, foreground, cursor and 256-colour palette editors; font, size,
    weight and ligatures; cursor style and blink; solid colour, system-wallpaper or image
    backgrounds with fit, tint, dim, blur and opacity; terminal padding and link handling.
  - **App theme**: theme source (Match terminal, Built-in palettes or System colours), brightness
    (Light, Dark or System), app colour scheme gallery with contrast warning, accent colour, and
    app transparency up to 100%.
  - **Layout**: session-bar placement (top or bottom) and density; extra-key height, keycap style,
    page count and page-dots chevron switch; command-palette trigger; floating-bubble size;
    terminal padding; and corner style, radius, outline colour and transparency.
  - **Status indicator**: a customizable temporary card replacing session-change toasts, with
    per-event triggers for tab switch, new session, closed session, exited session, title change
    and bell, plus template tokens, icon and event glyphs, placement, size, colours, shadow and
    animation controls.
  - **Controls**: the session-bar and extra-key editor described above.
  Both cursor settings can be left at their Default, which follows `termux.properties`. Appearance
  replaces the separate Termux:Styling app.
- **Wallpaper backgrounds**: follow the system wallpaper or an image of your own. Only a static
  image is read, so a live wallpaper will not work.
- **Floating terminal** (Termux:Float folded into the app, no separate APK): a draggable bubble that
  expands into a movable, resizable window over `TerminalView`, running its own session.
  Enter it from the command palette ("New floating session"), a session-bar button configured in
  Appearance → Controls, Settings → System → Floating terminal, or the foreground notification's
  "Float" action.
- **First-run walkthrough** on a fresh install before the bootstrap is installed: it leads into
  the bootstrap package install, shows only while there are no sessions, and does not return once
  the bootstrap is installed.
- **Snippets** stored in Settings → Input → Snippets, available from the command palette and
  session-bar controls.
- **Settings search** pinned at the top of main Settings across every row and leaf setting, with a
  clear button, result count and no-match hint; each result opens its screen, tab or section.
- **Offline Help hub** from Settings → Help & about → Help, the terminal context menu, and the
  contextual Help buttons on Appearance, Keyboard, Advanced, Snippets, Backup & restore and
  companion log screens: nine guides plus five troubleshooting topics, local search across guides
  and man pages, installed manual pages with section filters and a sandboxed `mandoc` reader, local
  companion-app status, **Copy diagnostics**, and troubleshooting actions that open the matching
  settings screen. Help content and manual pages work offline; only the explicit Termux wiki action
  opens a browser.
- **Keyboard and Advanced settings**: choose when the on-screen keyboard appears in Settings →
  Input → Keyboard, and set the log level, terminal-view key logging, plugin-error and crash-report
  notifications in Settings → System → Advanced. Installed Termux:API, Termux:Widget and
  Termux:Tasker get their own log-level screens. Main Settings shows live Keyboard and Advanced
  summaries that refresh after returning from those screens.
- **Command palette** for starting a session or floating session, opening Appearance or Settings,
  toggling extra keys, pasting the clipboard, finding in the terminal, jumping to a session and
  running a saved snippet. Open it from the session bar (or its overflow menu) or with
  `Ctrl+Shift+K`; choose Session bar, Hardware shortcut or Both as the trigger in Appearance →
  Layout.
- **Find in terminal** with case, regular-expression and whole-word toggles, match highlighting and
  previous/next navigation. Escape closes the find bar.
- **Backup and restore screen** under Settings → Data → Backup & restore for create, list, restore,
  delete, export, share and import with termux-sync; it also shows the storage backend, location,
  backup count and free space. See [Backup and restore](#backup-and-restore) below.
- **Engine upgrades** in the terminal itself: tap-to-open `OSC 8` hyperlinks, per-cell coloured
  underlines (`SGR 58`), richer underline styles, ligatures (toggle in Appearance) and grapheme
  shaping, sixel images, kitty graphics with static images, animations and Unicode placeholders,
  and a renderer that redraws only what changed.

Most work lands in `:app`, but the engine upgrades also change `:terminal-emulator` and
`:terminal-view`.

## Install

Take the latest APK from
[Releases](https://github.com/GeneralKaos666/termux-app/releases), currently `v3.6.5`, or from the
[Build workflow](https://github.com/GeneralKaos666/termux-app/actions/workflows/debug_build.yml),
where the tip of `master` is always built:

1. Download from the releases page, or open Build, pick the latest successful run on `master`,
   and download an APK from it. Artifact downloads require you to be logged into a GitHub account.
2. Download the `arm64-v8a` APK. It requires Android 9.0 (minSdk 28) and is built for
   `arm64-v8a` only. Release assets carry no bootstrap-variant label.
3. Uninstall every Termux app and plugin already on the device before installing. The app
   keeps the `com.termux` shared user ID, so its APKs must carry the same signature as
   everything else that runs under that ID. F-Droid, Play and other Termux builds use
   different keys, and plugins installed from another source will refuse to work alongside
   this one.
4. Allow your browser or file manager to install unknown apps, then open the APK.

The release APKs are signed with this repository's release key and are not debuggable. Treat
APKs from anywhere other than this repository's releases and Actions pages as untrusted. A build
signed with a different key cannot be upgraded in place: uninstall the previous app first.

## Using it

Run `pkg install <package>` to add tools, `pkg update` to upgrade. The
[package management wiki page](https://wiki.termux.dev/wiki/Package_Management) covers
repositories and fixes for `repository is under maintenance or down` errors. General help
sits on the [Termux wiki](https://wiki.termux.dev/).

## Backup and restore

Backup and restore use the externally maintained, unmodified
[`djunekz/termux-sync`](https://github.com/djunekz/termux-sync) v1.4.0 CLI (MIT). Its source and
provenance pin live under [`scripts/termux-sync/`](scripts/termux-sync/UPSTREAM.md); the app
packages those files byte-identically as APK assets, verifies their SHA-256 at build time, and
provisions them into `$PREFIX/lib/termux-sync` with a `$PREFIX/bin/termux-sync` launcher.

In the app, **Settings → Data → Backup & restore** checks for Python 3 and the `rich` package and
offers an **Install dependencies** button when either is missing. It can create, list, restore and
delete backups for termux-sync's local, GitHub and Google Drive configurations. Configure remote
credentials, schedule, exclusions, compression and `max_backups` with `termux-sync setup` in the
terminal (`~/.config/termux-sync/config.json`). Restores first show the emitted plan and require a
**RESTORE** confirmation, then list files that run automatically and require a separate **AUTORUN**
confirmation before extracting; a restart is requested afterwards. Restores overwrite the backed-up
home/config paths and reinstall packages from the plan; there is no automatic pre-restore snapshot
or undo. Each backup auto-prunes older backups to `max_backups` (default 5), so creating a new
backup can remove the oldest one. SAF export/import and share operate on local-backend backup
directories and validate termux-sync's `manifest.json` checksums.

Old `termux-backup` configs and `/sdcard/termux-backups` archives are not migrated; old verify,
prune, safety-archive undo and per-backup compression/keep controls are gone.

## Android 12 and above

Android kills background and CPU-hungry processes aggressively, so a shell can die with
`[Process completed (signal 9) - press Enter]` without you exiting it. The Termux project tracks
the problem and its workarounds in
[termux-app#2366](https://github.com/termux/termux-app/issues/2366).

## What's coming

- **Engine colour-reset API.** `reloadColorScheme()` still has to inject OSC resets into the engine
  parser, which can lose the reset if output is mid-escape-sequence. The preferred fix is an
  engine reset API; the fallback is in
  [`docs/specs/2026-12-09-engine-colour-reset-design.md`](docs/specs/2026-12-09-engine-colour-reset-design.md).

## License and security

Code is [GPLv3 only](LICENSE.md), with Apache 2.0 exceptions for the terminal emulator and
view libraries. Report vulnerabilities per [termux.dev/security](https://termux.dev/security);
see also [SECURITY.md](SECURITY.md).
