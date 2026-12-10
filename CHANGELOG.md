# Changelog

Notable user-facing changes in this repository. Earlier releases are on the
[GitHub Releases](https://github.com/GeneralKaos666/termux-app/releases) page.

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
