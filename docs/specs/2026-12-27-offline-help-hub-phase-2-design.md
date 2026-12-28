# Offline Help hub Phase 2 design — troubleshooting and diagnostics

**Status:** approved. **Decision owner:** maintainer. **Date:** 2026-12-27.
**Parent design:** `docs/specs/2026-12-26-offline-help-hub-design.md`.

## Problem

Phase 1 gives the fork offline guides, search, local manpages and contextual Help routing. When
something goes wrong, a guide can explain what to check, but it cannot copy the app/device facts a
maintainer needs, and it cannot take the user straight to the settings screen being described. The
user has to find the screen manually, and support requests often omit the facts that identify the
environment.

## Goals

- Add searchable troubleshooting topics to the existing guide catalog and search.
- Add a local **Copy diagnostics** action that copies a safe, fixed-shape summary to the clipboard
  only and confirms with a short toast.
- Add typed Help actions that open the relevant existing settings screen or tab.
- Keep guide content accurate to this fork and usable when diagnostics data or settings targets are
  unavailable.
- Preserve the Phase 1 offline boundary, accessibility, layering rules, arm64-only rule and activity
  identity.

## Non-goals

- No accounts, sign-in, cloud sync or profile features.
- No network request, upload, telemetry, analytics or background fetch from Help.
- No diagnostics dialog, saved report file, log upload or share intent in Phase 2.
- No environment dump, logcat capture, shell history, command output, file contents, clipboard
  contents, tokens/secrets or build fingerprint.
- No automatic command execution, package installation or settings mutation from Help.
- No interactive walkthroughs or command-copy-and-run flows; those stay in Phase 3.
- No new dependency, permission, service API or settings navigation API.

## Scope

### Troubleshooting topic catalog

Append five topics to `HelpCatalog.topics` after the nine Phase 1 guides, with stable wire IDs:

| ID | Title | Coverage |
|---|---|---|
| `troubleshooting-startup` | Troubleshooting startup, packages and storage | Bootstrap/prefix problems, failed `pkg` operations, HOME/prefix paths, storage permission and `~/storage` links, where to check settings and logging. |
| `troubleshooting-input-display` | Troubleshooting keyboard and display | Soft/hardware keyboard, extra keys and presets, appearance tabs (interface, terminal, layout, status indicator, bar & keys), snippets/command-palette visibility. |
| `troubleshooting-backup` | Troubleshooting backup and restore | Missing Python/rich dependencies, termux-sync config/status, local versus remote limits, restore gates, SAF import/export/share availability. |
| `troubleshooting-companions-service` | Troubleshooting companion apps and service | Companion not listed or reported missing, service binding unavailable, notifications/wake lock/log level, session bar and extra-key customization. |
| `troubleshooting-manpages` | Troubleshooting Help and man pages | Empty local index, missing `mandoc` (`pkg install mandoc`), `apropos` descriptions missing, render failure/timeout, service-unavailable reader state, no browser toast. |

Every new topic uses only Phase 1 block types plus the Phase 2 action block, links to related guides,
and avoids claims that the app does not ship. Content stays English like the Phase 1 catalog.

### Action and settings target model

Add to `domain/help`:

- `HelpBlock.Action(label: String, summary: String = "", action: HelpAction)`.
- `HelpAction` sealed interface:
  - `HelpAction.CopyDiagnostics` — data object.
  - `HelpAction.OpenSettings(target: HelpSettingsTarget)` — data class.
- `HelpSettingsTarget` enum:
  - `SETTINGS`, `KEYBOARD`, `ADVANCED`, `BACKUP_RESTORE`, `SNIPPETS`, `APPEARANCE`
  - `APPEARANCE_TERMINAL`, `APPEARANCE_INTERFACE`, `APPEARANCE_LAYOUT`,
    `APPEARANCE_STATUS_INDICATOR`, `APPEARANCE_BAR_KEYS`
  - `APPEARANCE_SESSION_BAR`, `APPEARANCE_EXTRA_KEYS`

Target mapping in the Activity layer:

| Target | Destination |
|---|---|
| `SETTINGS` | `SettingsActivity` |
| `KEYBOARD` | `KeyboardActivity` |
| `ADVANCED` | `AdvancedActivity` |
| `BACKUP_RESTORE` | `BackupActivity` |
| `SNIPPETS` | `SnippetsActivity` |
| `APPEARANCE` | `AppearanceActivity` default tab |
| `APPEARANCE_TERMINAL` | `AppearanceActivity` with `EXTRA_INITIAL_TAB = TERMINAL` |
| `APPEARANCE_INTERFACE` | `AppearanceActivity` with `EXTRA_INITIAL_TAB = INTERFACE` |
| `APPEARANCE_LAYOUT` | `AppearanceActivity` with `EXTRA_INITIAL_TAB = LAYOUT` |
| `APPEARANCE_STATUS_INDICATOR` | `AppearanceActivity` with `EXTRA_INITIAL_TAB = STATUS_INDICATOR` |
| `APPEARANCE_BAR_KEYS` | `AppearanceActivity` with `EXTRA_INITIAL_TAB = BAR_KEYS` |
| `APPEARANCE_SESSION_BAR` | existing `appearanceStudioIntent(..., StudioTab.SESSION_BAR)` |
| `APPEARANCE_EXTRA_KEYS` | existing `appearanceStudioIntent(..., StudioTab.EXTRA_KEYS)` |

The mapping helper lives with the Activity composition root and uses explicit local intents. It does
not accept paths, URLs or free-form route strings.

### Copy diagnostics payload

`domain/help` owns a pure, deterministic payload model and formatter:
`HelpDiagnosticFact(label, value)` and `HelpDiagnosticsFormatter.format(facts)`. The formatter emits
the header `Termux Help diagnostics` followed by one `label: value` line per fact in the supplied
order.

The Activity gathers local facts and passes only this fixed, ordered safe summary:

1. App version name and versionCode.
2. Package name.
3. Android release and API level.
4. Supported ABIs.
5. Device manufacturer and model.
6. Termux prefix path and home path.
7. Active Termux session count, or `unavailable` when the service is not bound.
8. Log level label from current advanced preferences, or `unavailable`.
9. Current night-mode setting name, or `unavailable`.
10. Soft-keyboard enabled and soft-keyboard-only-without-hardware flags, or `unavailable`.
11. Companion install status for each entry from `HelpCompanions.apps` (`installed`/`not installed`).
12. `mandoc` present (`$PREFIX/bin/mandoc`), `apropos` present, and scanned manpage count (or scan
    unavailable/failed state).

Explicitly excluded from the payload: environment variables, tokens/secrets, logs/logcat, shell
history, clipboard contents, command output, file contents, URLs with query strings, build
fingerprint, and user/account identifiers.

On tap, the Activity builds the summary, writes plain text to the system clipboard, and shows the
toast `Diagnostics copied to clipboard.` No dialog, file, network request or stored history is
created. If the clipboard service is unavailable, a failure toast is shown and the guide remains
usable. Missing service/preference/tool data never prevents copying the available facts.

### Topic screen action rows

`HelpTopicScreen` gains `onAction: (HelpAction) -> Unit`. `HelpBlock.Action` renders as a 48 dp
minimum tappable row with its label and optional summary, a distinct semantic test tag, a button
role and a clear action affordance. The screen only invokes the callback; it does not read
preferences, inspect packages, touch files or start activities.

Action callbacks stay in `HelpActivity`:

- `CopyDiagnostics` — builds/copies/toasts as above.
- `OpenSettings(target)` — starts the mapped local activity; an unavailable target shows a toast
  and leaves the Help screen open. Back from the destination returns to the same Help topic.
- Unknown actions cannot occur because the model is sealed.

### Search and Home

`HelpSearch.containsInBody` includes action labels and summaries so queries such as `diagnostics`,
`keyboard settings`, `backup`, or `man page` find the troubleshooting topics. Home keeps the same
blank-query layout with all guide cards in catalog order and the Commands & man pages entry; the new
troubleshooting cards appear after the Phase 1 guides and remain searchable. No new Home route or
overflow action is added in Phase 2.

### Companion guidance

The Companion apps guide keeps its Phase 1 local installed/not-installed status section. The new
companions/service troubleshooting topic adds guidance for missing or undetected companions and
reuses the same local status source; no network or extra package queries are added beyond the local
`HelpCompanions.apps` check already used by `HelpActivity`.

## Failure and empty states

- Clipboard unavailable: failure toast, guide stays open, no crash.
- Service unbound: diagnostics session count is `unavailable`; copy still succeeds; manpage guidance
  points to the reader's Retry/Back states.
- Preferences unavailable: affected diagnostics fields are `unavailable`; copy still succeeds.
- Scan failed/empty: manpage count reports its state in diagnostics; troubleshooting text explains
  the Man pages empty/retry states.
- Missing `mandoc`: guidance includes `pkg install mandoc`; no command is started by Help.
- Settings destination unavailable: toast and Help stays open.
- No browser: existing `No browser is available.` toast remains unchanged.

## Architecture and layers

### `domain/help`

Pure Kotlin: new topic IDs, `HelpBlock.Action`, `HelpAction`, `HelpSettingsTarget`,
`HelpDiagnosticFact`, `HelpDiagnosticsFormatter`, and search matching for action text. No Android
imports or app-layer imports.

### `data/help`

New `content/Troubleshooting*Guide.kt` data files and catalog entries. Existing companion metadata
reused. No Compose/UI/Activity/service imports.

### `ui/help`

Action row rendering in `HelpTopicScreen`/`HelpComponents`, new semantic tags for action rows,
callbacks only. Copy/launch/fact collection remain in the Activity. Code-block copy behavior from
Phase 1 is unchanged except reusing shared action-row styling where appropriate.

### `HelpActivity`

Composition root and only integration point for copying diagnostics, showing action toasts, querying
local package/preferences/session facts, and starting settings activities. Existing hidden-session
manpage lifecycle and offline boundary are unchanged. Test hooks may inject deterministic
diagnostic facts and/or a clipboard sink so Activity tests do not depend on device state.

## Offline, security and privacy requirements

- No Help action makes a network request or uploads data. Copy diagnostics writes only to the
  device clipboard.
- No automatic command execution; Phase 2 actions are clipboard copy and local activity launch only.
- No user search text, free-form path or action payload enters shell syntax.
- Diagnostics gather only the fixed safe fields above; no token, environment, log, history, file
  content or command output is read into the payload.
- Existing manifest permissions, package identity, arm64-only rules and service APIs remain
  unchanged.

## Tests and verification

- **Pure tests (`domain/help`, `data/help`):**
  - catalog has the 14 topics in the expected order with unique IDs and valid related links;
  - every troubleshooting topic has non-empty structured content, valid action targets, related
    links, no accounts/sign-in promises, and no automatic command promises;
  - search finds troubleshooting topics through title, body, keywords and action label/summary;
  - diagnostics formatter output is deterministic, fixed-order, and contains only supplied facts;
  - every `HelpSettingsTarget` maps to the expected local activity and explicit extras.
- **Compose tests (`ui/help`):**
  - Topic renders action blocks in order with label/summary, 48 dp touch targets and distinct tags;
  - action click invokes the callback once with the exact `HelpAction`;
  - existing block rendering, accessibility, search grouping and manpage screens stay green.
- **Robolectric Activity tests:**
  - Copy diagnostics writes the expected safe summary to the clipboard, shows the toast, performs no
    network/browser launch and works with service/preferences unavailable (`unavailable` fields);
  - each settings action starts the expected Activity with the expected Appearance/Studio extras;
  - failed settings/clipboard paths show a toast and keep Help open;
  - rotation retains the troubleshooting topic;
  - old Phase 1 tests and layering tests stay green; no `HelpActivity` call site constructs its
    Intent directly.
- **Manual checks:** add an Offline Help Phase 2 section covering Copy diagnostics on a real device
  (fields present, no secrets, clipboard-only, toast), every settings action/Back, offline launch,
  themes/large font/TalkBack, missing `mandoc`/manpages/service states and companion status.

## Dependent source changes

- `app/src/main/java/com/termux/app/domain/help/` — topic IDs, action/target models, diagnostics
  model/formatter, search.
- `app/src/main/java/com/termux/app/data/help/` — troubleshooting guide content and catalog.
- `app/src/main/java/com/termux/app/ui/help/` — Topic action rows and tags.
- `app/src/main/java/com/termux/app/activities/HelpActivity.kt` — action dispatch, clipboard,
  toasts, local diagnostic fact collection, settings intent mapping.
- `app/src/main/res/values/strings.xml` — action/toast/diagnostic labels; no unused new strings.
- Tests under `app/src/test/java/com/termux/app/domain/help/`, `data/help/`, `ui/help/` and
  `activities/`.
- `docs/ledger/outstanding-work.md` §5.9 and `docs/ledger/manual-checks.md`.

## Future Phase 3 contract

Phase 3 may add interactive walkthrough/confirmation blocks inside this same catalog and block model.
Walkthroughs may offer copied or explicitly confirmed commands, but must show the command first,
require explicit confirmation, keep state machines in `domain/help` and execution in the
Activity/service layer. Accounts remain excluded.
