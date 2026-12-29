# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Android power users, developers, sysadmins and tinkerers who run command-line tools and Linux packages on a phone or tablet. They use hardware and software keyboards, large font scales, screen readers and switch access. They expect dense information and deep control; decoration is not part of the job.

## Product Purpose

A terminal emulator and Linux environment for Android: real PTY shell sessions, terminal emulation, package-management integration and the in-app UI needed to run a daily-driver shell. Success means the app is dependable for daily terminal work, stays interoperable with the Termux ecosystem, and protects user data through safe backup and restore.

## Positioning

A standalone all-in-one fork of Termux. It keeps the `com.termux` identity and companion-app interoperability while folding Termux:Styling, Termux:Float and backup/restore into one app, adding a modern Kotlin/Jetpack Compose shell and deep customization (sessions bar, extra-keys and controls editor, Appearance, command palette, snippets, status indicator). It is not a parity-only copy of upstream and not a generic skin over another terminal.

## Operating Context

Installed as an `arm64-v8a` APK on Android 9.0+ (minSdk 28), used on phones and tablets with on-screen and hardware keyboards. It shares the `com.termux` shared user ID, so it cannot coexist with official Termux or plugins signed with another key. Users bring their own `~/.termux` configuration, packages installed with `pkg`, terminal background images or system wallpapers, and companion apps (Termux:API, Termux:X11, Termux:Widget, Termux:Boot, Termux:Styling, Termux:Float). Backup and restore runs through the vendored, unmodified `djunekz/termux-sync` v1.4.0 CLI (`scripts/termux-sync/`) and **Settings → Data → Backup & restore**. Behaviour is verified on real Android hardware (see `docs/ledger/manual-checks.md`).

## Capabilities and Constraints

- Native Android app: Kotlin + Jetpack Compose UI in `:app` over the `:terminal-emulator` facade (external KMP engine `terminal-core-android`) and `:terminal-view`; `:termux-shared` remains a Java library published to JitPack and consumed by companion apps.
- Capability areas: sessions bar with drag reorder; extra-keys grid(s) and text-send page; controls editor; Appearance editor (terminal colours/fonts/background, app theme, layout, status indicator); floating terminal; first-run walkthrough; snippets; settings search; keyboard and advanced settings; command palette; find in terminal; backup and restore; engine features (OSC 8, SGR 58, ligatures, grapheme shaping, sixel, kitty graphics).
- Confirmed durable constraints:
  - **Companion compatibility:** never change `com.termux` package identity, shared user ID, or `TermuxConstants` companion package names; keep `:termux-shared` public API and behaviour backward compatible.
  - **Architecture:** `arm64-v8a` only; never add 32-bit or x86 targets; no universal APK.
  - **Licensing:** GPLv3-only app with Apache 2.0 exceptions for the terminal emulator and terminal view libraries.
  - **Backup behaviour:** vendored, unmodified `djunekz/termux-sync` v1.4.0 CLI provisioned into `$PREFIX/lib/termux-sync` with a `$PREFIX/bin/termux-sync` launcher; restores overwrite the backed-up home/config paths and reinstall packages from the rest of the plan with no automatic pre-restore snapshot or undo, and require separate RESTORE and AUTORUN confirmations; backups auto-prune older backups to `max_backups` (default 5); SAF export/import validates `manifest.json` checksums.
  - **Extra-keys dp sizing:** never change the extra-keys dp row-size values or the page-dots pill thickness. The default extra-key row is intentionally 37.5dp and the page-dots pill and its touch targets are intentionally 28dp thick (flush with the bar's top edge so they never cover keys), both as dense terminal-keyboard exceptions to the 48dp target; future accessibility or layout passes must leave that sizing untouched.
- **Out of scope:** live-session restore — sessions do not persist across process death.
- Terminology: Termux, sessions bar, extra keys, command palette, floating terminal, Appearance, Setup/bootstrap, snippets, status indicator.
- Known open work (not decided): the engine colour-reset API (`docs/ledger/outstanding-work.md`, `docs/specs/2026-12-09-engine-colour-reset-design.md`).

## Brand Commitments

Product name is Termux. This repository is the standalone fork (`GeneralKaos666/termux-app`); package and companion identity must be preserved. Existing launcher and feature graphics live in `art/`. Visual direction, palette and component rules live in `DESIGN.md`.

## Evidence on Hand

- `README.md` feature summary and install instructions; `CHANGELOG.md` release history.
- `docs/screenshots/` plain device captures from NX769J, Android 16 / API 36, debug build 3.5.1 (terminal, settings, appearance, backup, keyboard, advanced, snippets).
- `docs/specs/` design records (engine colour reset, settings consolidation, customization, motion, style tokens, IA reorg, status indicator, settings clarity, core settings polish).
- `docs/ui-review-2026-12-21.md` and `.impeccable/critique/` existing UX review findings; `docs/ledger/outstanding-work.md` and `docs/ledger/manual-checks.md`.
- `scripts/termux-sync/` vendored upstream source, LICENSE and provenance pin for `djunekz/termux-sync` v1.4.0.
- `DESIGN.md` incumbent design system; `art/` launcher and feature graphics.
- No testimonials, pricing claims, download benchmarks or marketing copy exist in the repository; do not fabricate them.

## Product Principles

1. **Terminal first.** The terminal is the product; shell chrome stays restrained and never competes with terminal output.
2. **One app, ecosystem-compatible.** Fold companion-app features into the shell without breaking Termux identity, plugin apps or shared libraries.
3. **Power users first.** Favour density, keyboard efficiency and deep customization, while a guided first run helps newcomers install bootstrap packages.
4. **Honest destructive work.** Confirmations name the real consequence: restores overwrite home/config paths with no automatic snapshot or undo, and every backup auto-prunes older backups to `max_backups`; never claim a safety net the tool does not provide.
5. **Verify on device.** Check UI and behaviour on real Android hardware, including dark theme, large font scale and reduced motion.

## Accessibility & Inclusion

Documented in `DESIGN.md` and treated as existing project requirements: WCAG AA contrast (4.5:1 normal text, 3:1 large text and component boundaries/states), every control reachable by keyboard and switch access, TalkBack semantics and state descriptions, dialogs close on Escape, large font-scale support, and reduced motion honoured via the system animator scale.
