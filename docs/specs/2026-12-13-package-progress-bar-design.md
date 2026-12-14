# Package progress bar design

**Status:** approved 2026-12-13 (maintainer, in session). **Decision owner:** maintainer.

## Problem

`pkg update` / `pkg upgrade` progress is only visible in the terminal text itself: apt draws its
own `\r` bars (`12% [1 nodejs 26.15.0-1 2.3 MB/47.1 MB 43%]`, and, through
`Dpkg::Progress-Fancy`, a `...#####....]` bar next to every `Setting up <pkg> (<ver>) ...` line).
On a phone that means the state of a long run scrolls away with the output, is unreadable when the
terminal is narrow, and is gone if a run starts before the user looks at the tab.

The app currently has no idea that a package run is happening at all: nothing outside the emulator
inspects the pty output, and the only chrome that reacts to terminal state is the bell flash.

## Intent

While, and only while, apt/dpkg is working in the session the user is looking at, show one compact
native progress strip at the bottom of the terminal area, above the extra-keys bar, so the run's
phase, package, count and percent stay visible regardless of scroll position. When no package run
is active the strip does not exist.

## Constraints

- **No reflow.** A bar that changes the terminal's height would resize the pty on every show/hide,
  which is the exact cost `ChromeFadeIn`/`ChromeFadeOut` in `ShellHost.kt` exist to avoid. The strip
  is an overlay inside `TerminalPane`, so `TerminalView.updateSize` never runs for it.
- **apt/dpkg only.** A run of `git`, `curl`, `gradle` or any other tool that prints a percentage must
  not raise the strip, and a single stray matching line must not either.
- **Layering.** `app/src/test/java/com/termux/app/LayeringTest.kt` is a build gate: the parser lives
  in `domain/` and may not import Android or AndroidX; `ui/` may not import the integration layer
  under `com.termux.app.terminal.`.
- **Additive library change.** `:terminal-emulator` and `:termux-shared` are published for the
  companion apps; the new `TerminalSession` output tap must be nullable and a no-op when unset, and
  `:termux-shared` must not change at all.
- **No engine work.** JohNan's `terminal-core` keeps parsing the same bytes; the app reads a copy of
  the pty chunk, it does not wrap or intercept the emulator.

## Evidence

Captured from this device (60×50 pty, `apt install --download-only` under `script`):

```
\rReading package lists... 0%\r\rReading package lists... 100%\r\rReading package lists... Done\r
\x1b[33m\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\x1b[0m\rGet:1 … aarch64 ncdu aarch64 1.24.1-1 [37.6 kB]\r
\rFetched 37.6 kB in 0s (149 kB/s)\r
```

and from `pkg up` on this device (16 packages upgraded): `Unpacking nodejs (26.15.0-1) over
(26.15.0) ............]`, `Setting up stylua (2.7.0) ...#######....................]`, `Processing
triggers for mandoc (1.14.6-8) ...##########.]`.

Confirmed on device: an exactly terminal-width line redrawn with `\r` stays on one line in this app,
so the strip is for *visibility*, not to replace broken in-place rendering.

## Architecture

```
pty bytes ──► TerminalSession.MainThreadHandler ──► TerminalEmulator.append()
                                  │
                                  └─► OutputTap.onOutput(buffer, length)   (app-owned, nullable)
                                              │
                                              ▼
                          app/termux/PackageProgressRegistry ──► PackageProgressParser (one/session)
                                              │
                                              ▼
                          app/ui/terminal/PackageProgressState (Compose snapshot)
                                              ▼
                          app/ui/terminal/PackageProgressBar (overlay)
```

### 1. Byte tap (`:terminal-emulator`)

The tap lives on `TerminalSession`, not on the emulator: `TerminalSession.initializeEmulator` creates
the emulator only on the first `updateSize`, and most sessions get that from a `TerminalView` layout,
so an emulator-level hook would be unset for a run that starts in a tab the user has not opened yet.
`TerminalSession` exists from birth, and `TermuxSession` (in the published `:termux-shared`) is
unchanged because the app installs the tap itself.

`TerminalSession.MainThreadHandler` already appends every pty chunk on the main thread. Add:

```java
public interface OutputTap { void onOutput(byte[] buffer, int length); }
private volatile OutputTap mOutputTap;
public void setOutputTap(OutputTap tap) { mOutputTap = tap; }
```

and invoke the tap once per read chunk, immediately before each `mEmulator.append(mReceiveBuffer, …)`
in `handleMessage`. Null (the default) keeps the old behavior; no buffering, no copy beyond what the
callback does itself, no new threading, no engine change.

### 2. Parser (`app/src/main/java/com/termux/app/domain/pkg/PackageProgressParser.kt`)

Pure Kotlin, no Android imports. `feed(bytes: ByteArray, length: Int)` and `snapshot(): PackageProgress?`.

- **Framing.** Drop CSI (`ESC [` … final byte 0x40–0x7E), OSC (`ESC ]` … `BEL`/`ESC \`), and other
  two-byte escapes; split frames on `\r` and `\n`; keep at most 4 KiB of unterminated tail between
  calls. Frames are matched on ASCII, ignoring leading/trailing spaces.
- **Phase frames** (apt):
  - `Reading package lists... N%`, `Building dependency tree... N%`, `Reading state information... N%` → `PREPARE`
  - `Get:N <uri> … [size]` → `DOWNLOAD`, count = max item index
  - `N% [Working]` → `DOWNLOAD`, percent = N
  - `N% [i <pkg> <recv>/<total> <pct>%]` → `DOWNLOAD`, package, percent = pct, count = i
  - `Fetched …` / `Download complete…` → download finished
- **dpkg frames** (the `Dpkg::Progress-Fancy` lines):
  - `Preparing to unpack …/NN-<pkg>_<ver>…` → `UNPACK`
  - `Unpacking <pkg> (<ver>) over (<ver>) …` → `UNPACK`
  - `Setting up <pkg> (<ver>) …` → `CONFIGURE`, done packages + 1
  - `Processing triggers for <pkg> (<ver>) …` → `TRIGGERS`
- **Totals.** `N upgraded, M newly installed, …` supplies `total = N + M` (installs, removals and
  upgrades all move the run forward; removals are tolerated and only lower `done/total` accuracy).
- **Arming.** A burst is `PREPARE` or `Get:` plus at least two matching frames; before that, frames
  are remembered but no snapshot is published. This is what keeps an unrelated `… 100%` line from
  flashing the strip.
- **Ending.** `snapshot()` returns `null` after an explicit end frame (`Download complete…` while no
  dpkg frame has been seen) or after `IDLE_TIMEOUT_MS = 2000` with no matching frame, measured with
  an injected clock so tests are deterministic. `^C` needs no special case: output stops, idle ends it.
- **Percent.** Per-item when a frame carries it; otherwise `null` (indeterminate). Never invent one.

`PackageProgress` is a data class in the same package: `phase: Phase`, `packageName: String?`,
`percent: Int?`, `done: Int`, `total: Int?`.

### 3. State and wiring

- `app/termux/PackageProgressRegistry.kt` (integration layer): one `PackageProgressParser` per
  `TerminalSession`. `TermuxService.executeTermuxSession` attaches a new session and installs the
  tap; `onTermuxSessionExited` detaches it. `snapshot(session)` returns the active session's
  progress for the activity to publish.
- `app/ui/terminal/PackageProgressState.kt`: `var active: PackageProgress? by mutableStateOf(null)`,
  a `provider` set by the activity (`service.packageProgress(session)`), and `refresh()` that
  re-reads it. The bar polls `refresh()` while visible so the idle timeout can hide it without new
  output.
- Inactive sessions keep parsing; only the visible session's snapshot is published.

### 4. UI (`app/ui/terminal/PackageProgressBar.kt`, hosted by `TerminalPane`)

- Placement: inside `TerminalPane`'s `Box`, `Alignment.BottomCenter`, in the same padding slot as the
  snackbar host but stacked above it in a `Column`, so a snackbar never hides the bar and neither
  pushes the terminal.
- Size: 36 dp pill, 12 dp horizontal margin, `MaterialTheme.colorScheme.surfaceContainerHigh` fill at
  the shell's translucency, 1 dp outline, 4 dp rounded linear progress at the bottom edge.
- Content, one ellipsized row: `Configure · nodejs · 7/16 · 62%`. Phase label from string resources
  (`pkg_progress_preparing`, `_downloading`, `_unpacking`, `_configuring`, `_triggers`); count and
  percent omitted when unknown; indeterminate progress animation when `percent == null`.
- Motion: fade with `ChromeFadeIn`/`ChromeFadeOut`, snapped when `LocalShellAnimationsEnabled` is
  false. No height animation, no reflow.
- Accessibility: `liveRegion = Polite`, `contentDescription` = the same row as one sentence, so
  TalkBack announces a phase change but not every percent tick (the percent is excluded from the
  live-region text and only announced on phase change).

## Error handling and limits

| Case | Behavior |
|---|---|
| Unknown frame | Ignored; the run continues with the last known snapshot |
| Frames split across pty chunks | Tail buffer (≤4 KiB) rejoins them |
| apt changes its wording | Frame stops matching → idle timeout hides the strip; no crash, no sticky bar |
| Two runs, two sessions | Active session's run only |
| Run ends while the tab is hidden | Idle timeout ends it; switching back shows nothing |
| Terminal reset / session close | Binding detaches; state cleared |
| Percent regressions (apt redraws lower) | Snapshot takes the newest value; no clamping |

## Testing

- `app/src/test/java/com/termux/app/domain/pkg/PackageProgressParserTest.kt`: fixtures built from the
  captured streams above — plain frames, ANSI-coloured frames, a frame split at every byte boundary,
  the fancy dpkg bars, trigger-only tails, `^C` mid-run, non-apt output (`Downloading 12% of 47.1 MB`
  from a foreign tool, `gradle`'s `10%`), and the idle timeout with a fake clock.
- `app/src/test/java/com/termux/app/ui/terminal/PackageProgressStateTest.kt` (Robolectric): snapshot
  swap on session change, cleared state on close.
- `app/src/test/java/com/termux/app/ui/terminal/PackageProgressBarTest.kt` (Robolectric Compose):
  hidden when `null`, indeterminate when `percent == null`, full row text when known.
- `LayeringTest` stays green: the parser is under `domain/`.
- Manual device check, added to `docs/ledger/manual-checks.md`: run `pkg upgrade -y`, confirm the
  strip appears during download, follows unpack/configure/triggers, does not resize the terminal,
  hides at the end, and never appears for `git fetch` or `gradle build`.

## Non-goals

- Making apt render better (`pkg` behaviour stays stock Termux).
- Reading `dpkg` status via hooks, sockets or files.
- A progress UI for non-apt tools.
- Persisting progress across app restarts.
- Tap actions on the strip (jump-to-bottom, cancel).

## Files

| Change | File |
|---|---|
| Byte tap | `terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java` |
| Parser + model | `app/src/main/java/com/termux/app/domain/pkg/PackageProgressParser.kt`, `PackageProgress.kt` |
| Wiring | `app/src/main/java/com/termux/app/termux/PackageProgressRegistry.kt`, `app/src/main/java/com/termux/app/TermuxService.kt` |
| State | `app/src/main/java/com/termux/app/ui/terminal/PackageProgressState.kt` |
| UI | `app/src/main/java/com/termux/app/ui/terminal/PackageProgressBar.kt`, `app/src/main/java/com/termux/app/ui/TerminalPane.kt`, `ShellHost.kt` |
| Strings | `app/src/main/res/values/strings.xml` |
| Tests | parser, state, bar tests above; one manual check row |
