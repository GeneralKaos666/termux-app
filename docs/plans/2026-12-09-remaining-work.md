# Remaining Work Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close every item still open in `docs/ledger/outstanding-work.md` — the review-remediation
remainder, the two spec cycles, the settings consolidation, the socket/JNI device work and the
remaining manual checks — in an order where every step is independently shippable.

**Architecture:** Five phases. Phase A is bookkeeping (push, worktree). Phase B is the device-free
`TermuxActivity` remainder and the session-bar `/proc` reads, each extraction with a test. Phase C is
the socket work: the `android.net.LocalSocket` migration and the JNI `shutdown` export behind the
existing `LocalSocketManager` facade, plus debug-only fault injection so D-54's three rows become
runnable. Phase D is the `ExecutionCommand` encapsulation with a deprecation window. Phase E covers
the items that need a design cycle before code (engine colour reset, settings consolidation,
session restore) and runs the remaining manual checks. xterm conformance was dropped on 2026-12-09.

**Tech Stack:** Kotlin + Compose, Java 21, Gradle 9.9.3 / AGP 9.5.3, Robolectric 4.18.1, JNI
(`termux.c`, `local-socket.cpp`), Bash, GitHub Actions.

**Spec:** none yet for Phase E; those tasks produce their own specs. Phase B–D are specified here
from the ledger entries and the merged review (PR #21) findings.

**Status 2026-12-09:** Phase A and B1–B4 shipped earlier. C1 dropped (the framework `LocalSocket`
cannot listen on the app's filesystem am socket with public API). C2 shipped and passed on device.
C3 shipped: the debug-only `D54FaultReceiver` drives all three D-54 rows, and all three passed on
NX769J / API 36 with build `2.6.3+3f21a6c`. E1 and E2 specs are written. E3 dropped. E4 re-assessed.
E5 done except three rows that need TalkBack, a network-off pass and a system animation-scale change;
each carries its reason in `manual-checks.md`. **D1 stays open on purpose** (major-version break for
the companion apps).

## Global Constraints

- JDK 21 for every Gradle invocation; `ANDROID_HOME=/data/data/com.termux/files/usr/opt/android-sdk`.
- `./gradlew test` is the gate (currently 1034 tests, 0 failures: app 616, emulator 154, view 190,
  shared 74). `./gradlew lint` must stay clean; `shellcheck -S warning …` and
  `bash scripts/termux-backup/tests/run.sh` for shell changes.
- `:app:assembleDebug` and the native build cannot run on this aarch64 host
  (`ERROR: Unknown host CPU architecture: aarch64`); C changes are verified with
  `clang --target=aarch64-linux-android28 -fsyntax-only -std=c11 -Wall -Wextra -Werror` against the
  NDK sysroot, and the device verified APK is the CI artifact.
- Layering (`app/src/test/java/com/termux/app/LayeringTest.kt`): `domain` may not import
  Android/AndroidX, `ui` or `data`; `data` may not import Compose or `ui`; `ui` may not import the
  activity/service/application/installer or touch `SharedPreferences` (only the `AppearanceActivity`
  and `BackupActivity` composition roots).
- Published modules (`:terminal-emulator`, `:terminal-view`, `:termux-shared`) keep their public API
  and behaviour; `TermuxConstants` package identity and the companion package names must not change.
- Commit messages: `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security` + capital
  present-tense description. Every commit GPG-signed (`-S`) and verified.
- Device work targets NX769J / API 36 with the CI arm64 debug APK; the emulator is not the test
  device.

## Review Focus

Conditions this plan's tasks can meet but no test currently pins:

1. A `TermuxActivity` extraction that keeps compiling but changes callback ordering for the
   extra-keys grids or the first-run overlay.
2. `/proc` label reads moved off the frame path but still returning a stale label after a session
   switch.
3. The `LocalSocket` migration changing peer-uid rejection or fd ownership (device-visible security
   change).
4. `ExecutionCommand` encapsulation breaking a companion-app call site that compiled against public
   fields.
5. Debug-only fault injection left reachable in a release build.

## Phase A — Bookkeeping

### Task A1: Publish the pending ledger commit

**Files:** none.

- [x] **Step 1: Verify the local commit and push**

```bash
git log --oneline -2 && git push origin master
```

Expected: `438d666d` lands on `origin/master`.

- [x] **Step 2: Remove the merged worktree**

```bash
git worktree remove /data/data/com.termux/files/home/repos/termux-app-review-fix
git worktree prune
```

Expected: `git worktree list` shows only the main checkout.

## Phase B — `TermuxActivity` remainder

### Task B1: Extract the terminal background controller

**Files:**
- Create: `app/src/main/java/com/termux/app/terminal/TerminalBackgroundController.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (`syncTerminalBackground`, the
  `mTerminalBackgroundState`/`mTerminalBackgroundLoading`/`mTerminalBackgroundLoadedBlur` fields)
- Test: `app/src/test/java/com/termux/app/terminal/TerminalBackgroundControllerTest.kt` (create)

**Interfaces:**
- `class TerminalBackgroundController(private val scope: CoroutineScope, private val state: TerminalBackgroundState, private val prefs: () -> TerminalBackgroundPrefs, private val loader: suspend (Boolean, Int) -> Bitmap?)`
- `fun sync(forceReload: Boolean)`; `fun isLoaded(): Boolean`

- [x] **Step 1: Write the failing test** — `forceReloadClearsTheBitmapBeforeLoading` and
  `blurChangeBelowApi31Reloads` (fake loader records calls, fake prefs supply mode/dim/blur/opacity).
- [x] **Step 2: Run it and watch it fail** — `./gradlew :app:testDebugUnitTest --tests "*TerminalBackgroundControllerTest*"`.
- [x] **Step 3: Implement** by moving the body of `syncTerminalBackground` unchanged, keeping the
  `lifecycleScope` launch and the `isDestroyed` guard; the activity keeps a one-line delegate.
- [x] **Step 4: Run** — `./gradlew :app:testDebugUnitTest` (616 tests + new), no test edits.
- [x] **Step 5: Commit** — `Changed(app): Move the terminal background handling out of TermuxActivity`.

### Task B2: Extract the chrome controller

**Files:**
- Create: `app/src/main/java/com/termux/app/terminal/ShellChromeController.kt`
- Modify: `TermuxActivity.kt` (extra-keys views, margins, `syncInterfaceTransparency`, the special
  button state map)
- Test: `app/src/test/java/com/termux/app/terminal/ShellChromeControllerTest.kt`

**Interfaces:** `class ShellChromeController(private val chrome: ShellChromeState, private val prefs: () -> Int)` with `fun syncTransparency()`, `fun attach(page: Int, view: ExtraKeysView)`, `fun reload(preset: String)`.

- [x] **Step 1: Write the failing test** — `transparencySyncsTheChromeState`,
  `secondPageReplacesOnlyItsOwnView`.
- [x] **Step 2: Run it and watch it fail.**
- [x] **Step 3: Implement** as a pure move; the activity passes its callbacks in.
- [x] **Step 4: Run** `:app:testDebugUnitTest`, plus `LayeringTest`.
- [x] **Step 5: Commit** — `Changed(app): Move the shell chrome wiring out of TermuxActivity`.

### Task B3: Extract the first-run flow

**Files:**
- Create: `app/src/main/java/com/termux/app/terminal/FirstRunFlow.kt`
- Modify: `TermuxActivity.kt` (the `mFirstRunState` uses at ~413, 694-745, 845)
- Test: `app/src/test/java/com/termux/app/terminal/FirstRunFlowTest.kt`

**Interfaces:** `class FirstRunFlow(private val state: FirstRunState, private val installer: (callback: () -> Unit) -> Unit)` with `fun onStart(finishIfNotVisible: () -> Unit)`, `fun beginInstall()`, `fun stage(text: String)`, `fun fail()`.

- [x] **Step 1: Write the failing test** — `installBeginsOnce`,`stagesAreForwarded`, `failureEndsTheInstall`.
- [x] **Step 2: Run it and watch it fail.**
- [x] **Step 3: Implement** the move; the activity keeps the intent/failsafe decisions.
- [x] **Step 4: Run** `:app:testDebugUnitTest`.
- [x] **Step 5: Commit** — `Changed(app): Move the first-run overlay flow out of TermuxActivity`.
- [x] **Step 6: Report the new `TermuxActivity.kt` line count** (1674 now; target under 1200 after
  B1–B3; do not force it).

### Task B4: Move the `/proc` session label off the frame path

**Files:**
- Modify: `TermuxActivity.kt` (`refreshSessionsBar` subtitle branch), `ui/sessions/SessionsBarPresenter.kt`
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionsBarPresenterTest.kt`

**Interfaces:** `SessionsBarPresenter` gains `fun withSubtitle(id: Int, subtitle: String?)` style
input; the activity feeds subtitles from a coroutine that reads `ForegroundCommandCache` on
`Dispatchers.IO` and re-projects.

- [x] **Step 1: Write the failing test** — `aLateSubtitleUpdatesOnlyItsSession` (project a model, apply
  a subtitle for one id, assert other rows unchanged) and `subtitleIsAbsentUntilComputed`.
- [x] **Step 2: Run it and watch it fail.**
- [x] **Step 3: Implement** — compute labels in `lifecycleScope.launch { withContext(Dispatchers.IO) }`
  with the existing 1 s cache, then re-render. `refreshSessionsBar` itself must not call
  `ForegroundCommandCache`.
- [x] **Step 4: Verify** with a strict test: a presenter unit test plus a source assertion in the test
  that the activity's `refreshSessionsBar` no longer references `mForegroundCommands`.
- [x] **Step 5: Commit** — `Changed(app): Compute session subtitles off the frame path`.

## Phase C — Local socket and JNI

### Task C1: Design the `LocalSocket` migration — dropped 2026-12-09

The framework candidate cannot listen on the app's filesystem am socket with public API
(`LocalServerSocket(String)` is abstract-namespace only; no public address constructor; `listen()`
is not public). The shipped JNI accept/stop/shutdown fixes stay; see the spec status. Do not run.

**Files:** `docs/specs/2026-12-09-local-socket-migration-design.md` (create)

- [x] **Step 1: Brainstorm** the facade boundary: keep `LocalSocketManager`,
  `LocalSocketRunConfig`, `LocalClientSocket`, `LocalServerSocket` public signatures; replace the
  JNI fd state machine with `android.net.LocalServerSocket`/`LocalSocket` +
  `getPeerCredentials()` on API 28+.
- [x] **Step 2: Compare** peer-uid rejection, timeouts (`setSoTimeout` vs the JNI read/write
  timeouts), abstract-namespace paths, and fd ownership; list every behaviour the current JNI
  provides that the framework equivalent does not.
- [x] **Step 3: Spec the device checks** (D-56: peer uid allowed/disallowed, timeout, close while
  blocked) and the rollback path.
- [x] **Step 4: Commit the spec** — `Added(docs): Specify the LocalSocket migration`.
- [x] **Step 5: Do not implement without the spec review** — implementation is its own plan.

### Task C2: Add the JNI `shutdown(fd, SHUT_RDWR)` export

**Files:**
- Modify: `termux-shared/src/main/cpp/local-socket.cpp`, `LocalSocketManager.java`,
  `LocalServerSocket.java` (`stop()`)
- Test: `LocalServerSocketLoopTest` (fake `SocketOps` records the shutdown call)
- Doc: `docs/ledger/manual-checks.md` D-54 row gains the exact device step

- [x] **Step 1: Write the failing test** — `stopShutsDownBeforeClosing` (fake ops records
  `shutdown` then `close`; stop() calls both in that order).
- [x] **Step 2: Implement** the `shutdown` JNI entry point beside `closeSocket`, expose it on
  `SocketOps`, and call it in `stop()` before `closeServerSocket`.
- [x] **Step 3: Compile-verify** with the clang syntax command in Global Constraints.
- [x] **Step 4: Run** `./gradlew :termux-shared:test`.
- [x] **Step 5: Commit** — `Fixed(termux-shared): Wake a blocked accept with shutdown`.
- [x] **Step 6: Device step** — run the D-54 "stop while blocked" row on NX769J and record it.

### Task C3: Make D-54's fault-injection rows runnable

**Files:**
- Modify: `AmSocketServer.java`/`LocalServerSocket.java` (debug-only hooks),
  `docs/ledger/manual-checks.md`
- Test: none (device-driven), guarded by `BuildConfig.DEBUG`

**Interfaces:** a `DEBUG_SOCKET_FAULTS` receiver registered only when `BuildConfig.DEBUG`, accepting
`--es fault emfile|stop_blocked|second_start`, with a build-time check that release manifests do not
contain it.

- [x] **Step 1: Add** the receiver and the three fault paths.
- [x] **Step 2: Prove release exclusion** — `./gradlew :app:assembleRelease` (CI only; locally assert
  the receiver is declared in `src/debug/AndroidManifest.xml` and not in `src/main`).
- [x] **Step 3: Run the three rows on device** and record results in D-54.
- [x] **Step 4: Commit** — `Added(app): Add debug-only socket fault injection for D-54`.

## Phase D — `ExecutionCommand` encapsulation

### Task D1: Encapsulate the payload fields behind a deprecation window

**Files:**
- Modify: `termux-shared/src/main/java/com/termux/shared/shell/command/ExecutionCommand.java`
- Modify callers in `:app` (`RunCommandService.kt`, `TermuxService.kt`) and `:terminal-view` if any
- Test: `ExecutionCommandPayloadTest` + a source check that `:app` has no direct field writes

- [ ] **Step 1: Write the failing test** — `argumentsSetterCopiesTheArray`,
  `getArgumentsReturnsACopy`.
- [ ] **Step 2: Add** private fields with `public` getters returning copies and setters that copy;
  keep the old public fields but mark them `@Deprecated` for one release. Do **not** remove the fields
  in this release: the companion apps compile against them.
- [ ] **Step 3: Migrate in-repo callers** to the accessors and add a `LayeringTest`-style check that
  `:app` does not touch the deprecated fields.
- [ ] **Step 4: Record the removal release** in `docs/ledger/outstanding-work.md` (major-version
  note) and in `:termux-shared`'s class KDoc.
- [ ] **Step 5: Run** `./gradlew test`.
- [ ] **Step 6: Commit** — `Deprecated(termux-shared): Encapsulate the command payload fields`.

## Phase E — Spec cycles, settings and checks

### Task E1: Spec the engine colour-reset API

**Files:** `docs/specs/2026-12-09-engine-colour-reset-design.md` (create)

- [x] **Step 1: Brainstorm** options: upstream API request, parser-state guard before the OSC
  injection, or a facade-side palette reset that re-applies on the next chunk.
- [x] **Step 2: Choose and record** the mitigation for the mid-escape-sequence case; cost the
  upstream request.
- [x] **Step 3: Commit** — `Added(docs): Specify the engine colour-reset gap`.

### Task E2: Spec the settings consolidation

**Files:** `docs/specs/2026-12-09-settings-consolidation-design.md` (create)

- [x] **Step 1: Inventory** every remaining XML `PreferenceFragment` screen under
  `app/src/main/java/com/termux/app/fragments/settings/` and its frozen `app:key`.
- [x] **Step 2: Spec** the Compose replacements, the key migration (none expected) and the search
  index update; follow the 2026-10-16 IA plan's direction.
- [x] **Step 3: Commit** — `Added(docs): Specify the settings consolidation`.

### Task E3: Spec xterm conformance — dropped 2026-12-09

Dropped by the maintainer. The parked spec stays in `docs/specs/2026-12-09-xterm-conformance-design.md`
as a record; do not run it.

### Task E4: Session restore decision

**Files:** `docs/ledger/outstanding-work.md` only.

- [x] **Step 1: Re-assess** against `docs/plans/2026-11-15-termux-backup-restore.md` (restore exists;
  live-session restore does not) and record either `[deferred]` again with the reason or `[needs spec]`
  with the gap.
- [x] **Step 2: Commit** — `Changed(docs): Re-assess session restore`.

### Task E5: Run the remaining manual checks

**Files:** `docs/ledger/manual-checks.md`

- [x] **Step 1: Run** the six older unchecked rows on NX769J: unseen-output announcement, first-run
      failure/retry, reduced motion, kitty animation off-screen resume, animated placeholder,
      animation z-order. Where a row needs a scriptable payload, use the existing kitty test payloads
      from `terminal-emulator/src/test`.
- [x] **Step 2: Run D-54's three rows** once C3 lands.
- [x] **Step 3: Record** pass/fail with the device and build tag; leave a row unchecked only with a
      written reason.
- [x] **Step 4: Commit** — `Changed(docs): Record the remaining device checks`.
- [x] **Step 5: Close row 33** in the §4.3 table once no `[ ]` rows remain.

## Execution notes

- B1–B4 and D1 are device-free; C1 and E1–E2 are design-only; C2/C3 and E5 need the phone.
- Order: A1 → B1 → B2 → B3 → B4 → C2 → C3 → E5 → D1. Specs (C1, E1–E2) can run in parallel with any
  device-free code task.
- If any ledger entry turns out to be already fixed when read, record the evidence and drop the task
  rather than inventing a change.
