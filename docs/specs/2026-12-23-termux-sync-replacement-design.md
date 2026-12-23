# Replace termux-backup with termux-sync design

**Status:** approved. **Decision owner:** maintainer. **Date:** 2026-12-23.

## Problem

The in-app backup screen and `scripts/termux-backup/` ship a custom bash backup tool with its own
`config.conf`, `SHA256SUMS` format and JSON/progress protocol. The maintainer wants the app to use
the external open-source tool
[`djunekz/termux-sync`](https://github.com/djunekz/termux-sync) for backup and restore instead,
while keeping the existing in-app Backup screen and its flows.

## Goals

- Replace `termux-backup` with a pinned, **unmodified** copy of upstream `termux-sync` v1.4.0.
- Keep the in-app Backup screen working end to end: provision, status, list, create, restore,
  delete, SAF export/import and share.
- Adapt the UI and domain model to what termux-sync actually supports instead of patching upstream.
- Support termux-sync's local, GitHub and Google Drive configurations; configure remote credentials
  and advanced settings with `termux-sync setup` in the terminal.
- Handle termux-sync's missing prerequisites (`python3`, `rich`) from the app.
- Preserve the existing launcher, layering, package identity and arm64-only constraints.

## Non-goals

- No edits to upstream `termux-sync.py`, `LICENSE` or its release behaviour, ever. No local fork,
  patch, custom flag, injected progress hook or vendored rewrite.
- No migration of old `termux-backup` config, old backups under `/sdcard/termux-backups`, or old
  `SHA256SUMS` archives. Old backups are not listed or restorable by the new tool.
- No in-app editor for every termux-sync setting (exclude patterns, schedule, encryption, tokens);
  `termux-sync setup` and `config.json` remain the source of truth.
- No change to package identity, companion-app integration, or supported ABIs.

## Upstream constraint

Upstream source is stored under `scripts/termux-sync/upstream/` and kept byte-identical:

| File | Source | SHA-256 |
|---|---|---|
| `termux-sync.py` | `djunekz/termux-sync` tag `v1.4.0` (commit `482afa7190e72027703815c4cb6db9df4923c91f`) | `17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214` |
| `LICENSE` | same tag | `b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3` |

`syncBackupAssets` fails the build if either hash differs. Upgrading means replacing both files
with the new release files and updating the pin, version and hashes; app-side code lives outside
`upstream/`.

## Current state

- `scripts/termux-backup/` is the bundled bash CLI with `config.conf`, `SHA256SUMS`, `--json`,
  `--progress-file` and its own tests; `app/build.gradle` packages it under APK assets
  `termux-backup/`.
- `BackupScriptProvisioner` copies that tree into `$PREFIX/lib/termux-backup`, links
  `$PREFIX/bin/termux-backup`, and skips when `.app-version` matches `VERSION`.
- `BackupRunner` starts the bash script in a hidden `TermuxService` session, polls
  `progress.jsonl`, and uses `run.lock` for single-run ownership.
- `BackupSnapshotReader` reads `~/.config/termux-backup/config.conf` and `SHA256SUMS` backup
  directories directly from disk.
- `BackupCommand`, `BackupJson`, `BackupProgressParser` and the ViewModel encode the old CLI flags,
  JSON results, phases and safety-archive/verify/prune behaviour.
- `SafBackupTransfer`/`SafBackupManifest` validate and copy `SHA256SUMS` directories through SAF.
- The Termux bootstrap ships neither `python3` nor `rich`.

## Architecture

### Vendoring, build and provisioning

`scripts/termux-sync/` contains:

- `upstream/termux-sync.py` and `upstream/LICENSE` — byte-identical upstream files, hash-checked in
  Gradle.
- `UPSTREAM.md` — source URL, tag, commit, hashes and update instructions.
- `termux-sync` — app-owned bash dispatcher, installed as
  `$PREFIX/lib/termux-sync/termux-sync`; it execs `$PREFIX/bin/python3` with the installed
  `termux-sync.py`. The shebang uses the Termux bash path because `#!/usr/bin/env` does not exist
  on Android.

`syncBackupAssets` copies the upstream entry, license, dispatcher and a generated `VERSION` asset
(read from upstream's `VERSION = "1.4.0"` constant) into APK assets under `termux-sync/`. The old
`scripts/termux-backup/` tree and its CI shellcheck/test steps are removed. Root README documents
the replacement and upstream license attribution.

`BackupScriptProvisioner` keeps its atomic staging/swap and `.app-version` behaviour with new paths:

- install dir: `$PREFIX/lib/termux-sync`
- command link: `$PREFIX/bin/termux-sync` -> `$PREFIX/lib/termux-sync/termux-sync`
- Python entry: `$PREFIX/lib/termux-sync/termux-sync.py`

After a successful install it removes only app-managed legacy files: `$PREFIX/lib/termux-backup`
when it carries the `.app-version` marker, and `$PREFIX/bin/termux-backup` when it points into that
directory. User backups and user-created scripts are never touched.

### App paths

`BackupDefaults` moves to the termux-sync layout, all rooted at `TermuxConstants`:

- config dir: `~/.config/termux-sync` (same directory upstream owns and excludes from backups and
  restores)
- CLI config: `~/.config/termux-sync/config.json`
- app events file: `~/.config/termux-sync/events.jsonl`
- run lock: `~/.config/termux-sync/run.lock`
- transfer state: `~/.config/termux-sync/transfer.json`
- default local backup root: `~/termux-backups` (termux-sync's `local_path` default)

The old `~/.config/termux-backup` directory, old config and old backups are left on disk untouched
but ignored.

### Dependency management

New data-layer pieces:

- **Probe** (`BackupDependencyChecker`): off the main thread, checks that `$PREFIX/bin/python3` is
  executable and that `python3 -c "import rich"` succeeds, with a short timeout. Result:
  `Ready`, `MissingPython`, `MissingRich` (or a probe failure carried as a message).
- **Installer**: runs in a hidden session under the same single-run lock as backup commands and is
  cancellable through the normal runner cancel path. Command:
  `pkg install -y python python-pip && python3 -m pip install rich`.
  It requires network/package mirrors available to Termux.

`BackupUiState` carries the dependency state and whether an install is running. When not `Ready`,
the screen shows a dependency card with an **Install dependencies** action and error detail; CLI
actions (backup, restore, delete, remote list refresh) are disabled. Local disk status/list,
export and share stay available because they do not run Python. When install finishes, re-probe;
success refreshes status/list and enables actions; failure shows the last transcript error line.
The install button is also disabled while any run or transfer is active.

### Command model

`BackupCommand` models only the termux-sync commands the app needs:

| UI action | Command | argv (after the script path) |
|---|---|---|
| Create backup | `Backup(label?)` | `backup [--label LABEL] --json-events` |
| Restore | `Restore(name)` | `restore --name NAME --json-events` |
| Delete | `Delete(name)` | `delete --name NAME --yes --json-events` |
| Remote list | `ListBackups` | `list --json-events` |

No shell string is built from user input: the runner receives an argument array. `delete` includes
`--yes` because events mode requires it; `restore` never includes `--yes` because events mode
forbids it and uses stdin confirmation gates. Label validation remains letters, digits, dot,
underscore and dash, max 48 characters, so directory names stay predictable.

Verify, prune and status commands are removed: termux-sync has no verify/prune/status events, prunes
automatically to `max_backups` after a backup, and its status data is read from `config.json` and
local paths.

### Runner and event protocol

Keep the hidden `TermuxSession` runner and `run.lock` ownership model. Start the command through
Termux bash with a redirection wrapper, e.g.:

```
bash -c 'events="$1"; shift; exec "$@" > "$events"' _ EVENTS_FILE PYTHON3 SCRIPT ARGS...
```

- The shell redirects upstream's `--json-events` stdout into `events.jsonl` and execs `python3`, so
  the session pid (and lock pid) is the Python process; stderr stays the human transcript.
- Upstream flushes stdout after every event, so the app polls `events.jsonl` live.
- Existing provisional lock, live-pid start-time checks and stale-lock sweep remain.
- Cancel (owned or attached) kills the process group with `kill(-pid, SIGKILL)` so Python and its
  `tar`/`pkg` children exit together; lock cleanup remains as today.
- `BackupSessionClient` also records the terminal exit status when the session finishes, giving a
  fallback when a process dies without emitting a terminal protocol event.

New confirmation API on the session runner: `sendConfirmation(token)` writes one JSON line
(`{"confirm":"TOKEN"}\n`) to the session's stdin. Allowed tokens are `RESTORE`, `AUTORUN` and
`CANCEL`. For an attached run with no owned session handle, `TermuxService` exposes a method to
find a hidden session by shell pid and write bytes to it; the Activity passes that callback to the
runner. If no matching session exists, sending fails and the UI reports an error instead of hanging.

New domain parser (`BackupProgressParser` replacement) reads `events.jsonl` as protocol version 2:

- Terminal events: `result` (success, exit 0), `error` (`message`, `hint`, `exit_code`), `cancelled`
  (`reason`; `declined` exits 0 and is a user cancellation, `user`/`interrupted` exit 130).
- Progress: `start`, `stage` (id/label/state/index/total), `progress` (stage/current/total/detail/
  unit) tracked for display; `verify` failure info and `autorun` files retained.
- Restore: `plan` fields (name/date/label/storage/versions/packages/diff counts/archives/size) and
  `package_diff` chunks are consumed; the plan counts are enough for the UI.
- `list`: `backup` events carry name/date/label/packages/size/version/compression, followed by
  `result` count.
- Unknown fields and unknown event kinds are ignored. A `v` greater than 2 marks the run
  unsupported and stops controls instead of guessing.
- Partial trailing lines/corrupt lines are skipped while polling; the file is truncated at each
  start.
- Duration/progress updates are advisory. If a session exits without a terminal event, the runner
  marks failure using the session exit status and the transcript's last error line.
- Pending gates are derived from the event stream so a reopened screen shows the right dialog:
  a `plan` with no later download/verify/extract/packages/cleanup stage and no terminal event waits
  for `RESTORE`; a non-empty `autorun` with no later extraction/packages/cleanup stage and no
  terminal event waits for `AUTORUN`.

### UI changes

**Create card:** label field and Create button only. Remove compression chips, keep field,
include-home/include-config switches and exclude-secrets switch. These are termux-sync config keys;
configure them via `termux-sync setup`. Success summary comes from the backup `result` event (name,
size, packages, storage). The old automatic post-backup verify is removed.

**Restore flow:** tapping Restore starts `restore --name NAME --json-events`. On `plan`, show a
restore-plan dialog with the plan's name/date/label/package count and diff counts when available,
plus the overwrite warning. Confirm sends `RESTORE`; Cancel/dismiss sends `CANCEL`. After
verification, when `autorun.files` is non-empty, show an auto-running-files dialog listing the
sanitized paths with a default-decline decision. Confirm sends `AUTORUN`; Cancel/dismiss sends
`CANCEL`. An empty autorun list proceeds without a second dialog. Extraction/packages/cleanup then
run. `result` with `warnings: true` (failed packages or archives) is shown as a partial restore with
failure names/counts; any completed restore shows the restart prompt. Safety archive, undo and the
packages toggle are removed. A gate declined by the user reports Cancelled, not an error.

**Status and list:**

- `BackupSnapshotReader` parses `config.json` with upstream defaults (`storage` local, `local_path`
  `~/termux-backups`, `compression` gz, `max_backups` 5) and expands `~`.
- Local backend: read backup directories with a valid `manifest.json` whose safe `name` matches the
  directory name; entries carry manifest date, label, size (sum of archive sizes), package count,
  version and compression, in the same newest-first order as upstream's list. Status shows local
  path, writable, shared-storage access, free space, count, compression and max backups.
- GitHub/Google Drive backends: status shows the backend and configured target (repo/folder) with
  no local path, writable or free-space fields. Entries are loaded with `list --json-events` through
  the runner, so Python/rich and configured credentials are required.
- `BackupEntry` drops safety/backup kind and gains label/compression/version where useful. Status
  and entry models use nullable/local-only fields instead of pretending remote storage has a root
  on disk.

**Entry actions:** Restore, Export, Share and Delete remain. Verify, Prune/overflow prune action,
Undo restore, safety badge, partial exit-code-3 handling and related state/strings are removed.
Delete keeps its typed confirmation dialog.

### SAF export/import and share

Replace `SHA256SUMS` with termux-sync's manifest format: `manifest.json` with `files` entries
(`archive`, `size`, `checksum`), `packages` list, and optional `packages.txt`. Validation is strict
on foreign input: manifest must parse, `files` must be an object of entries with safe basename
archives and 64-hex checksums, archive sizes non-negative, packages a list of strings; every
referenced archive must exist.

- **Export:** read and validate `manifest.json`, copy archives while computing SHA-256 and comparing
  the manifest checksum, copy `manifest.json` and `packages.txt` (when present) into the SAF
  destination directory. No checksum file is generated.
- **Import:** read/validate the manifest and archive list from the SAF tree, check free space, copy
  into a staging directory verifying each archive checksum, and write the verified manifest bytes.
  Destination directory name is the safe `manifest.name`; if it is missing/unsafe synthesize one,
  and on collision append `-N`. When the destination name differs, rewrite `name` in the staged
  `manifest.json` so upstream list/restore/delete agree with the directory name. Failures/cancel
  delete staging output.
- **Share:** existing tar.gz packing and share sheet stay unchanged; packing a directory does not
  depend on its internal format. SAF export/import/share actions are offered only when the
  configured backend is `local`; remote entries are managed through termux-sync's own CLI.

The SAF manifest/name classes and their tests are rewritten for this format; old `SHA256SUMS`
imports are rejected with a clear message.

## Error handling and security

- Upstream config may contain a GitHub token; the app reads only storage/target/display fields and
  never logs or renders credentials. Remote credentials stay in `config.json` mode 0600.
- Event fields and manifest fields from storage are untrusted input: no shell interpolation, strict
  SAF path/name/checksum validation, and UI strings render them as plain text only.
- Dependency install failures surface the transcript's last line; no silent retry loop.
- A killed/crashed run without a terminal event becomes a failure summary, never a stuck busy state.
- Storage warnings remain for shared-storage locations; the default `~/termux-backups` is private.
- Upstream's lack of authenticated backups/encryption is documented as inherited upstream behaviour,
  not improved by the app.

## Testing

Unit tests in `:app` cover:

- Upstream pin hashes and generated asset layout/build failure on missing version or hash mismatch.
- Provisioner asset copy, executable/link setup, version skip/force, atomic swap and legacy cleanup
  only for app-managed paths.
- Command argv for backup/restore/delete/list including `--json-events` and `--yes` rules.
- Protocol v2 parser: stages, progress, plan/package_diff, autorun, verify, result/error/cancelled,
  partial lines, unknown events, version > 2 rejection, gate derivation and exit fallback.
- Runner: events file redirect command, lock ownership, process-group cancel, confirmation writes to
  owned session and attached hidden session callback, dependency install path and cancellation.
- Snapshot reader: `config.json` defaults/overrides, `~` expansion, manifest listing/order/invalid
  skips, local vs remote status fields.
- Dependency probe states (ready/missing Python/missing rich/probe failure) and installer completion
  behaviour.
- ViewModel/Compose state: dependency card/install, label-only create, restore plan -> RESTORE,
  autorun -> AUTORUN/CANCEL, declined gate Cancelled, partial warnings summary, delete, remote list,
  removed verify/prune/undo/safety flows, updated strings.
- SAF manifest validation, export checksum verification, import checksum/collision manifest rewrite,
  free-space check and cleanup.

Run `./gradlew test` across modules and `./gradlew lint` where available. Upstream's own Python test
suite is not vendored or modified; the vendored files are verified by hash.

## Documentation and rollout

- Update root `README.md` to describe termux-sync, dependencies, paths, attribution and dropped old
  features.
- Update `docs/ledger/outstanding-work.md` with the replacement entry/decision; add device/manual
  checks to `docs/ledger/manual-checks.md` for dependency install, backup creation, restore
  RESTORE/AUTORUN gates, cancel/attach, remote backend list, SAF round-trip and share.
- Remove old `scripts/termux-backup/` and its CI steps; keep `.github/workflows/` green.
- Commit spec with the implementing changes.
