# Offline Help hub design

**Status:** approved. **Decision owner:** maintainer. **Date:** 2026-12-26.

## Problem

`HelpActivity` is a single `WebView` pointed at `https://wiki.termux.com`. Opening Help without a
connection fails, every Help button opens the same generic page, and the app's own settings and
workflows have no offline explanation. Local manpages are already installed under
`$PREFIX/share/man`, and `mandoc` is available, but the app does not expose them.

## Goals

- Make Help work offline by default and never load the online wiki automatically.
- Provide searchable, structured app guides for the current app's controls and workflows.
- Route each existing Help button to its matching guide instead of the same generic page.
- Browse, search and read installed local manpages without leaving the app.
- Keep the online Termux wiki as an explicit, external-only action.
- Preserve the current activity entry point, theme, accessibility behaviour and arm64-only app rules.
- Shape the topic, search and block model so later troubleshooting, diagnostics and guided support
  fit without replacing the hub.

## Non-goals

- **No accounts, sign-in, cloud sync or profile features, now or in future phases.**
- No automatic wiki, network, telemetry or upload traffic from Help. There is no background fetch.
- No automatic command execution. Any future guided action that runs a command or changes a setting
  must show the action first and require explicit confirmation.
- No full offline copy of the wiki, no Markdown parser or asset pipeline, and no new dependency or
  permission for the first phase.
- No manpage editing or installing packages automatically from Help.
- No troubleshooting diagnostics, setting deep-link actions or interactive walkthroughs in the first
  phase; those are follow-on phases below.

## Scope and phases

### Phase 1 — offline Help hub (this implementation)

- Help home with search, guide cards and a Commands & man pages entry.
- Structured guide articles covering the current app.
- Contextual Help routing from Keyboard, Appearance, Backup, Advanced, Terminal and Settings.
- Local installed-manpage index, search, section filter and sandboxed reader.
- Explicit external wiki action in Help home overflow.
- Offline and failure states, tests and manual-check coverage.

### Phase 2 — troubleshooting and diagnostics (future, needs its own plan)

- Add Troubleshooting topics to the same catalog and search.
- Add a local **Copy diagnostics** action for app/device/package facts. It writes to the clipboard
  only; there is no upload.
- Add typed Help actions that open the relevant app settings screen. Actions are described by the
  content model and handled by the Activity; the guide remains usable without them.
- Expand companion-app guidance with installed/not-installed state where useful.

### Phase 3 — guided support center (future, needs its own plan)

- Add interactive setup and troubleshooting walkthroughs with steps and checks.
- A walkthrough step may open a setting or offer a command to copy/run; any command execution is
  shown first and requires explicit user confirmation.
- Walkthrough state machines stay in `domain/help`; execution remains in the Activity/service layer.

Accounts are not part of any phase.

## Information architecture

### Routes

| Route | Purpose |
|---|---|
| Home | Search field, guide cards, **Commands & man pages** entry with installed count, overflow with **Open Termux wiki in browser**. |
| Topic | A guide article with title, structured blocks, related-topic links and a **Browse all help** link when opened directly from a Help button. |
| Man pages | Search by name/description, section filter for 1–8, installed count and list. |
| Man page reader | Loading, rendered HTML, and error states for one validated entry. |

The app bar back control pops the in-app stack and finishes Help at its root. Launching Help with a
topic ID opens a single-entry stack containing that topic, so Back returns straight to the calling
screen. A guide card or search result from Home pushes a topic; Man pages pushes the list and a
selected page pushes the reader. Rotation preserves the stack, search text and selected entry; a
new process re-scans the local index.

### Guide catalog (Phase 1)

Each topic has a stable ID used by intents, internal links and tests:

| ID | Title | Coverage |
|---|---|---|
| `getting-started` | Getting started | First launch/bootstrap, terminal basics, packages, storage and home directory. |
| `sessions-and-float` | Sessions & floating terminal | Creating, switching, renaming and closing sessions; session bar; floating terminal. |
| `keyboard` | Keyboard & extra keys | Soft/hardware keyboard options, extra-keys row, swipe-up popup, presets and hardware shortcuts. |
| `terminal-controls` | Terminal controls | Context menu, copy/paste, selection, URLs, share, scrollback and terminal input controls. |
| `appearance` | Appearance | Theme/night mode, colors, font, background/acrylic, cursor, layout and motion. |
| `snippets-and-command-palette` | Snippets & command palette | Creating and running snippets, command palette search and invocation. |
| `backup-restore` | Backup & restore | Backup screen, termux-sync backups, restore gates, local/remote status, export/import/share. |
| `advanced-notifications` | Advanced & notifications | Notification and process settings, wake lock, logging and advanced app controls. |
| `companion-apps` | Companion apps | Termux:API, X11, Widget, Boot, Styling, Float and Tasker: what each is for and how it connects. Shows local installed/not-installed state for each companion. |

The guide text describes the app's shipped UI. It must not promise features that do not exist or
require internet. Each guide links to related guides by typed topic ID.

### Contextual Help routing

All existing Help entry points call a single helper that creates `HelpActivity` with an optional
`EXTRA_HELP_TOPIC` containing a stable topic ID value.

| Entry point | Destination |
|---|---|
| Termux terminal menu → Help | Home |
| Settings → Help row | Home |
| Terminal context menu Help (if present in a submenu) | Home |
| Keyboard screen Help | `keyboard` |
| Appearance screen Help | `appearance` |
| Backup screen Help | `backup-restore` |
| Advanced screen Help | `advanced-notifications` |

Unknown, missing or removed topic IDs open Home. Only topic IDs are accepted in the intent; routes
and filesystem paths are never accepted from an intent. The Settings Help summary string changes
from the wiki description to the offline Help hub description.

### Search

- Home search runs in memory over guide titles, headings, paragraphs, bullets, keywords and installed
  manpage names/descriptions. Blank query shows the guide cards and the Commands & man pages entry.
- Non-blank results are grouped **Guides** and **Man pages**, with counts. Ranking is exact
  title/name match, then prefix, then substring, with case-insensitive matching and stable
  alphabetical tie-breakers.
- The Man pages screen has its own query field and section filter. Search there additionally matches
  descriptions when available. No query text is passed to a shell or to `apropos`.
- Manpage descriptions are a best-effort enrichment: one hidden `$PREFIX/bin/apropos .` invocation
  is parsed into name/section/description entries and mapped onto the scanned files. If
  `apropos`/`mandoc.db` is missing or its output is unusable, name search still works and results
  simply have no description.

## Content model

Guide content is immutable Kotlin data in `data/help/content`, split by guide or section. The model is
explicit rather than Markdown or HTML, so content is compiler-checked and needs no parser or asset
pipeline:

- `HelpTopic(id: HelpTopicId, title, summary, keywords, blocks: List<HelpBlock>)`.
- `HelpBlock` sealed variants for headings, paragraphs, bullets, code blocks, notes, related-topic
  links and external links. Internal links hold a `HelpTopicId`; external links are only opened
  through the system browser after an explicit tap.
- Code blocks and notes render as distinct blocks in Compose; all text uses the shell theme and
  scales with system font size.

Phase 2 adds action/diagnostic blocks; Phase 3 adds walkthrough/confirmation blocks. Those variants
are not implemented in Phase 1. The block model is the extension point, not a new parser.

## Architecture and layers

### `domain/help`

Pure Kotlin, no Android imports:

- Stable topic IDs, guide/topic models, typed internal and external links.
- Help destinations and navigation stack state transitions, including back and unknown-topic fallback.
- Guide and manpage matching/ranking, result grouping and section filtering.
- Manpage filename parsing (`name.section` and `name.section.gz`), canonical-path validation rules,
  `apropos` output parsing and manpage entry models.
- Manpage reader states (`Idle`, `Loading`, `Ready`, `MissingTool`, `EmptyIndex`, `Failed`) and
  error-to-message classification.

### `data/help`

- The structured guide catalog and keywords.
- Filesystem scanner for `$PREFIX/share/man/man1` through `man8`. It accepts regular files named
  `<name>.<section>` or `<name>.<section>.gz`, verifies the canonical path stays inside the man root,
  and yields sorted entries. Scan runs off the main thread.
- Command/argument builders for `apropos` and `mandoc`. They always produce argument arrays and
  resolve the fixed `$PREFIX/bin/...` executable paths; user query text never enters a command.
- No Compose/UI/Activity/service import. It returns models, files and argument arrays to the
  Activity composition root.

### `ui/help`

- Compose screens for Home, search results, Topic, Man pages and Man page reader; all use
  `TermuxShellTheme` and `ScreenScaffold` styling.
- Semantic test tags for every interactive control and state. Touch targets are at least 48 dp.
  Loading/error states announce as polite live regions, focus the error title, and stay scrollable.
- The reader hosts a narrowly wrapped WebView control. It receives only validated HTML and a text
  title; it performs no filesystem or service work.
- Screens receive state and callbacks only. They do not start activities, bind services, build shell
  commands or touch shared preferences.

### `HelpActivity`

The composition root and only integration point:

- Keeps the existing manifest entry, label "Help", `Theme_TermuxSecondaryActivity`, no action bar,
  night-mode/theme setup and title.
- Reads the optional topic ID from the launch intent, owns the navigation state and screen state
  holder, and restores it across rotation.
- Binds `TermuxService` using the existing start/bind pattern used by Backup so hidden commands can
  run. If binding fails, guides, search and the scanned manpage list still work; rendering and
  description enrichment show an unavailable/retry state.
- Runs the index scan and guide lookup off the main thread. Starts `apropos`/`mandoc` through the
  existing hidden-session execution pattern with fixed executable paths and argv. Renders are
  cancelled and any hidden session is released when leaving the reader or destroying Help.
- Opens the wiki only through `Intent.ACTION_VIEW` from the explicit overflow action, preserving the
  existing "No browser is available" toast. Opens external guide links the same way.
- Queries installed companion packages locally for the Companion apps guide; no network or extra
  permission is involved.

The existing layering rules stay intact: `domain` depends on neither Android nor app layers; `data`
does not import Compose/UI/Activity/service/terminal-app layers; `ui` does not import activities,
services, preferences or events. `HelpActivity` is the only place that joins them.

## Manpage rendering and offline boundary

1. Scan the local manpage directories and build an in-memory index. Display the installed count.
2. Select an entry by section and name; resolve its validated path from the index.
3. Start a hidden command using argv:
   `$PREFIX/bin/mandoc -T html <validated absolute path>`.
   A fixed wrapper redirects stdout to a private cache file; no user input is interpolated into shell
   syntax. Wait for exit status with a bounded timeout; exit 0 and non-empty HTML are required.
4. Wrap the HTML with minimal theme-aware CSS (shell background/foreground/accent, readable tables,
   code blocks and headings) and load it with `loadDataWithBaseURL` using no network base.
5. WebView hardening: JavaScript off, DOM storage off, file/content URL access off, universal file
   access off, mixed content never allowed, cache disabled and `blockNetworkLoads = true`.
   Navigation is limited to same-document anchors; every other URL/navigation is rejected. The WebView
   is destroyed when the reader leaves composition or the Activity is destroyed.
6. Respect system font scale with WebView text zoom so manpages remain readable at large font sizes.

The Help hub itself makes no network requests. Guide articles are native Compose. The only online
destination is the explicit **Open Termux wiki in browser** overflow action, which leaves the app.

## Failure and empty states

- **Man directory missing / no pages found:** guides and search remain usable; Man pages shows an
  empty state explaining that no local manual pages are installed. No install is attempted.
- **`mandoc` missing:** reader shows a clear message, including the package hint `pkg install
  mandoc`, with Retry and Back; the rest of Help remains usable.
- **Render failure or timeout:** cancel the command, clear stale output, show error with Retry and
  Back; navigating away cancels the work. Error content is scrollable, focused and announced as a
  polite live region.
- **`apropos`/`mandoc.db` missing or unparsable:** omit descriptions; name search and rendering still
  work.
- **Service bind/start failure:** guides, guide search and scanned manpage names/sections stay
  available; description loading and rendering report unavailable with Retry.
- **No browser installed:** existing toast; no crash.
- **Unknown topic ID:** open Home.

## Offline, security and privacy requirements

- No internet access from Help content or the manpage WebView, and no automatic wiki load.
- No telemetry, upload, account or background fetching in any phase.
- User search text is only matched in memory. Commands use fixed executables and argument arrays;
  validated manpage paths come from the local scanned index, never from an intent or free text.
- Manpage HTML is untrusted local content in the same sense as any installed package's documentation:
  scripts and all network/file access are disabled in the WebView.
- Phase 2 diagnostics copy only to the clipboard; no upload. Phase 3 execution always requires a
  visible preview and explicit confirmation.

## Tests and verification

- **Layer tests:** extend/keep `LayeringTest` green; no new bypasses.
- **Pure JVM tests (`domain/help`, `data/help`):**
  - topic ID parsing, unknown-topic fallback, navigation push/pop/back and direct-entry stacks;
  - contextual destination mapping for each Help entry;
  - guide/result ranking, grouping, case handling and keyword matching;
  - manpage filename parsing for compressed/uncompressed/invalid names, canonical path guard,
    duplicate handling and sorting;
  - `apropos` parser with aliases, multiple sections, malformed/empty lines and missing descriptions;
  - command builders using argv only, with fixed executable paths and no shell interpolation of query
    or path;
  - reader state and error classification transitions.
- **Robolectric/Compose tests (`ui/help`, `HelpActivity`):**
  - Home renders guides and the offline entrance with no wiki load on launch;
  - direct topic launch opens the matching article and Back finishes Help; Home navigation pushes and
    pops correctly;
  - search groups results, handles no matches and preserves query state on back;
  - Man pages list, empty index, section filter and missing-`mandoc`/render-error states are reachable,
    scrollable focus/live-region announced, with Retry/Back;
  - wiki action invokes an external browser intent only after the explicit action, and no-browser
    toast is shown when absent;
  - WebView sandbox settings are applied (JavaScript off, file/content access off, network blocked,
    non-anchor navigation rejected);
  - existing `HelpActivityTest` expectations are updated: title/label/theme/no-action-bar remain, and
    the old wiki-only error test is replaced with offline Hub/manpage error coverage.
- **Manual checks:** add a new offline Help hub section to `docs/ledger/manual-checks.md` when
  implementing, covering no-network launch, each contextual Help button, search, manpage rendering,
  dark/light themes, large font/TalkBack, and missing-tool/empty states. Update the existing old Help
  screen manual check.

## Dependent source changes

- `app/src/main/java/com/termux/app/activities/HelpActivity.kt` — new composition root.
- New `app/src/main/java/com/termux/app/domain/help/`, `data/help/`, `ui/help/` packages.
- Context Help call sites: `KeyboardActivity`, `AdvancedActivity`, `AppearanceActivity`,
  `BackupActivity`, `SettingsActivity`/settings catalog help row, and `TermuxActivity` context menu.
- `app/src/main/res/values/strings.xml` — update Help summary, add hub/manpage strings, remove
  obsolete wiki-only copy; keep no unused string resources.
- Tests under `app/src/test/java/com/termux/app/...`.
- `docs/ledger/outstanding-work.md` and `docs/ledger/manual-checks.md` after implementation.

## Future extension contract

Phase 2 and 3 add topics, blocks and actions inside this same architecture. They may not add an
account system or network dependency to Help, may not execute commands without a visible preview and
confirmation, and may not replace the offline home/search/navigation model. The local wiki remains
an explicitly opened external fallback only.
