# Termux

Termux is a terminal app and Linux environment for Android. This repository holds the app itself;
the packages you install inside Termux live in
[termux/termux-packages](https://github.com/termux/termux-packages).

Release history is in [CHANGELOG.md](CHANGELOG.md).

## Screenshots

Plain phone screenshots from Android 16, on version 3.6.5. Capture details are in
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

## Features

- **Sessions bar** at the top of the terminal. Switch tabs, drag to reorder, or use the tab menu to
  rename, close or move a session. Tabs show when a session is busy, has new output, has exited or
  failed. Collapse the bar with the chevron and bring it back from the small handle.
- **Extra keys** below the terminal. Choose one or two key grids, or a text page for sending text.
  Swipe left and right or tap the page dots to switch pages; the chevron hides the keys.
- **Appearance** in Settings → Display & theme → Appearance. Change terminal colours, fonts, cursor,
  background, app theme, layout, the status popup, session bar buttons and extra keys. Changes wait
  until you tap Apply. Appearance replaces the old Termux:Styling app.
- **Wallpapers**: use a solid colour, your system wallpaper or your own image. Only still images are
  supported; live wallpapers do not work.
- **Floating terminal**: open a movable, resizable terminal window over the current session. Start
  it from the command palette, a session bar button, Settings → System → Floating terminal or the
  notification's Float button. No separate Termux:Float app is needed.
- **Snippets** in Settings → Input → Snippets. Save commands you use often and insert them from the
  command palette or session bar.
- **Command palette** for starting sessions, opening screens, switching extra keys, pasting, finding
  text or running a snippet. Open it from the session bar or press `Ctrl+Shift+K`.
- **Find in terminal** with case, regular expression and whole-word options.
- **Settings search** at the top of Settings. It searches all settings and opens the matching
  screen, tab or section.
- **Offline Help** in Settings → Help & about → Help. Read guides and troubleshooting pages, search
  installed manual pages, copy diagnostics, and open related settings. Help also opens from the
  terminal menu and the Help button on several screens. Only the Termux wiki link opens a browser.
- **Backup & restore** in Settings → Data → Backup & restore. See
  [Backup and restore](#backup-and-restore) below.
- **Keyboard and logging settings**: control the on-screen keyboard in Settings → Input → Keyboard,
  and logging and notifications in Settings → System → Advanced. Supported companion apps get their
  own log-level screen.
- **Terminal extras**: tap links, coloured and styled underlines, ligatures, inline images and
  faster screen updates.
- **First run**: a short walkthrough helps install the Termux base packages on a fresh install.

## Install

Get the latest APK from
[Releases](https://github.com/GeneralKaos666/termux-app/releases), currently `v3.6.6`, or from the
[Build workflow](https://github.com/GeneralKaos666/termux-app/actions/workflows/debug_build.yml),
where the latest successful build on `master` is available:

1. Download an APK from Releases, or open Build, choose the latest successful run on `master` and
   download its APK. GitHub requires you to sign in to download build artifacts.
2. Download the `arm64-v8a` APK. It needs Android 9 or newer and a 64-bit ARM phone.
3. Uninstall any existing Termux app and plugins first. Other Termux builds and plugins are signed
   with different keys, so they cannot update over this app or work with it.
4. Allow your browser or file manager to install unknown apps, then open the APK.

Only use APKs from this repository's Releases or Build pages. A build from somewhere else cannot
update this app; uninstall it first.

## Using it

Run `pkg install <package>` to add tools and `pkg update` to upgrade. The
[package management wiki page](https://wiki.termux.dev/wiki/Package_Management) explains
repositories and fixes for `repository is under maintenance or down` errors. More help is on the
[Termux wiki](https://wiki.termux.dev/).

## Backup and restore

Backup & restore uses the unmodified [`djunekz/termux-sync`](https://github.com/djunekz/termux-sync)
v1.4.0 command-line tool. The app includes it and sets it up inside Termux; its source and license
are in [`scripts/termux-sync/`](scripts/termux-sync/UPSTREAM.md).

Open **Settings → Data → Backup & restore**. The screen checks for Python 3 and the `rich` package
and offers **Install dependencies** if either is missing. It can create, list, restore, delete,
export, share and import backups for local, GitHub and Google Drive storage. It shows the storage
location, number of backups and free space.

To set up remote storage, exclusions, compression and how many backups to keep, run
`termux-sync setup` in a terminal. The settings are saved in `~/.config/termux-sync/config.json`.

Restoring first shows what will happen and asks you to confirm **RESTORE**. It then lists files
that run automatically and asks you to confirm **AUTORUN** before unpacking. Restart Termux when it
finishes. A restore overwrites the backed-up home and config files and reinstalls packages from the
plan. It makes no automatic backup first and cannot be undone. Each new backup removes older ones
beyond `max_backups` (default 5).

Export, import and share work with local backups and check the backup files before using them.

Old `termux-backup` settings and `/sdcard/termux-backups` archives are not imported. The old verify,
prune, undo and per-backup compression options are gone.

## Android battery limits

Android stops background apps to save power, so a shell can stop with
`[Process completed (signal 9) - press Enter]` even when you did not close it. The Termux project
tracks this at [termux-app#2366](https://github.com/termux/termux-app/issues/2366).

## License and security

Code is under [GPLv3 only](LICENSE.md), with Apache 2.0 parts for the terminal emulator and terminal
view libraries. Report security issues as described at [termux.dev/security](https://termux.dev/security);
see also [SECURITY.md](SECURITY.md).
