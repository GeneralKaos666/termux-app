# Package Progress Bar Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show one overlay strip in the terminal area with the apt/dpkg phase, package, count and percent while a package run is active in the visible session.

**Architecture:** A nullable `OutputTap` on `TerminalSession` hands each pty chunk to a pure-Kotlin `PackageProgressParser` owned per session by `PackageProgressRegistry` in `TermuxService`. The activity publishes the visible session's snapshot through `PackageProgressState`; `PackageProgressBar` renders it inside `TerminalPane` as an overlay, so the terminal never changes size.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), JUnit 4, Robolectric (`:app`), Gradle 9.9.4 + AGP 9.5.3, JDK 21.

**Spec:** `docs/specs/2026-12-13-package-progress-bar-design.md`

## Global Constraints

- Unit tests: `./gradlew test` is the gate. Per class: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.terminal.PackageProgressStateTest"`. Gradle 9.9.4 has no `:terminal-emulator:test --tests`; use `:terminal-emulator:testDebugUnitTest`.
- `LayeringTest` fails the build if `domain/` imports `android.`, `androidx.`, `com.termux.app.ui` or `com.termux.app.data`, or if `ui/` imports `com.termux.app.terminal.` / the activity, service, application or installer.
- Commit types are exactly `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security` — capitalized, present tense, e.g. `Added(app): …`.
- No height change around the terminal: the strip is an overlay inside `TerminalPane`, never a `Column` sibling.
- Parser must only publish on apt/dpkg frames; idle timeout is `2_000` ms; tail buffer is `4 KiB`.
- 4-space indent, LF, final newline; no ktlint/detekt in this repo.

## Review Focus

- A foreign tool prints `Downloading ... 12% of 47.1 MB` or `10%` — the strip must stay hidden (arming rule).
- apt emits a frame split across pty chunks — the tail buffer must rejoin it (tested at every split point).
- A run finishes and the user does nothing — the strip must disappear after 2 s with no new output (fake clock test).
- The user switches tabs mid-run — the strip must show the destination session's run or hide, never the previous tab's.
- The terminal is the embedded `TerminalView`; adding the strip must not resize it (no `updateSize` call, no reflow).

---

### Task 1: Progress model and apt download frames

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/pkg/PackageProgress.kt`
- Create: `app/src/main/java/com/termux/app/domain/pkg/PackageProgressParser.kt`
- Test: `app/src/test/java/com/termux/app/domain/pkg/PackageProgressParserTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `enum class PackagePhase { PREPARE, DOWNLOAD, UNPACK, CONFIGURE, TRIGGERS }`
  - `data class PackageProgress(val phase: PackagePhase, val packageName: String?, val percent: Int?, val done: Int, val total: Int?)`
  - `class PackageProgressParser(private val clock: () -> Long = System::currentTimeMillis) { fun feed(bytes: ByteArray, length: Int = bytes.size); fun snapshot(): PackageProgress?; fun reset() }`
  - `PackageProgressParser.IDLE_TIMEOUT_MS = 2_000L`, `MAX_TAIL_CHARS = 4 * 1024`

- [ ] **Step 1: Write the failing test**

```kotlin
class PackageProgressParserTest {
    @Test fun `download frame publishes phase package and percent after arming`() {
        val parser = PackageProgressParser()
        parser.feed("\rReading package lists... 0%\r\rReading package lists... Done\r\n")
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
        assertEquals(PackageProgress(PackagePhase.DOWNLOAD, "ncdu", 30, 1, null), parser.snapshot())
    }

    @Test fun `nothing is published before two apt frames`() {
        val parser = PackageProgressParser()
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
        assertNull(parser.snapshot())
        parser.feed("\r53% [1 ncdu 12.0 kB/37.6 kB 32%]\r")
        assertEquals(32, parser.snapshot()?.percent)
    }

    @Test fun `foreign percentages never arm the parser`() {
        val parser = PackageProgressParser()
        parser.feed("\rDownloading ... [#####] 12% of 47.1 MB\rDownloading ... [######] 13% of 47.1 MB\r")
        parser.feed("\r10%\r20%\r")
        assertNull(parser.snapshot())
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.pkg.PackageProgressParserTest"`
Expected: FAIL — unresolved reference `PackageProgressParser`.

- [ ] **Step 3: Implement the model and the apt frame matcher**

`PackageProgress.kt` holds the enum and data class exactly as in Interfaces. In the parser:
strip CSI (`ESC [` … final byte `0x40..0x7E`), OSC (`ESC ]` … `BEL`/`ESC \`) and other two-byte
escapes; split frames on `\r` and `\n`; keep an unterminated tail of at most `MAX_TAIL_CHARS`. Match
ASCII after trimming: `^(Reading package lists|Building dependency tree|Reading state information)\.\.\. \d+%$`
→ `PREPARE`; `^Get:(\d+) ` → `DOWNLOAD`, `done = index`; `^(\d+)% \[Working\]$` → `DOWNLOAD`,
`percent`; `^(\d+)% \[(\d+) (\S+) (.+?) (\d+)%\]$` → `DOWNLOAD`, package, `percent`, `done = index`.
Arm on the first `PREPARE` or `Get:` frame and publish only once `matchedFrames >= 2`. Drop `percent`
for a frame that does not carry one. `snapshot()` returns `null` while unarmed or idle.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.pkg.PackageProgressParserTest"`
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/pkg app/src/test/java/com/termux/app/domain/pkg
git commit -m "Added(app): Parse apt download frames into package progress"
```

---

### Task 2: dpkg phases, totals, chunk boundaries and idle expiry

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/pkg/PackageProgressParser.kt`
- Test: `app/src/test/java/com/termux/app/domain/pkg/PackageProgressParserTest.kt`

**Interfaces:**
- Consumes: Task 1's model and parser API.
- Produces: same API, plus the behavior below. `done` counts completed configure steps; `total` comes
  from `N upgraded, M newly installed`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `dpkg frames move the phase and count configured packages`() {
    val parser = PackageProgressParser()
    parser.feed("\rSetting up base one (1.0) ...##########...]\r")
    parser.feed("\rSetting up base two (2.0) ...#####......]\r")
    // field order: phase, package, percent, done, total
    val p = parser.snapshot()!!
    assertEquals(PackagePhase.CONFIGURE, p.phase)
    assertEquals("base two", p.packageName)
    assertEquals(2, p.done)
}

@Test fun `totals come from the summary line`() {
    val parser = PackageProgressParser()
    parser.feed("16 upgraded, 2 newly installed, 1 to remove and 0 not upgraded.\r\n")
    parser.feed("\rSetting up a (1.0) ...##]\r")
    parser.feed("\rSetting up b (1.0) ...##]\r")
    assertEquals(18, parser.snapshot()?.total)
}

@Test fun `unpack and trigger frames carry their phase`() {
    val parser = PackageProgressParser()
    parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) ....]\r")
    parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) .....]\r")
    assertEquals(PackagePhase.UNPACK, parser.snapshot()?.phase)
    assertEquals("nodejs", parser.snapshot()?.packageName)
    parser.feed("\rProcessing triggers for mandoc (1.14.6-8) ...##]\r")
    assertEquals(PackagePhase.TRIGGERS, parser.snapshot()?.phase)
}

@Test fun `a frame split at every byte boundary is still matched`() {
    val frame = "\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r"
    for (split in 1 until frame.length) {
        val parser = PackageProgressParser()
        parser.feed("\rReading package lists... 0%\r")
        parser.feed(frame.substring(0, split).toByteArray())
        parser.feed(frame.substring(split).toByteArray())
        assertEquals("split at $split", "ncdu", parser.snapshot()?.packageName)
    }
}

@Test fun `the strip hides after the idle timeout`() {
    var now = 1_000L
    val parser = PackageProgressParser { now }
    parser.feed("\rReading package lists... 0%\r")
    parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
    assertNotNull(parser.snapshot())
    now += PackageProgressParser.IDLE_TIMEOUT_MS + 1
    assertNull(parser.snapshot())
}

@Test fun `a download-complete line ends a download-only run`() {
    val parser = PackageProgressParser()
    parser.feed("\rReading package lists... 0%\r")
    parser.feed("\rGet:1 https://example.test ncdu [37.6 kB]\r")
    assertNotNull(parser.snapshot())
    parser.feed("\rDownload complete and in download only mode\r\n")
    assertNull(parser.snapshot())
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.pkg.PackageProgressParserTest"`
Expected: FAIL — dpkg phases never match, `total` always null, idle never expires.

- [ ] **Step 3: Extend the parser**

Add matchers: `^N (upgraded|newly installed), …` → `total = upgraded + newlyInstalled`;
`^(Preparing to unpack|Unpacking) (.+?)( \(|$).*` → `UNPACK`; `^Setting up (.+?) \((.+?)\).*` →
`CONFIGURE`, `done += 1`; `^Processing triggers for (.+?) \((.+?)\).*` → `TRIGGERS`;
`^Download complete.*` → `null` snapshot unless a dpkg frame was seen in this run. Zero-count frames
(`$0 upgraded, 0 newly installed`) contribute `0`. Bytes arrive as UTF-8; decode with replacement so a
multi-byte character split across chunks cannot throw.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.pkg.PackageProgressParserTest"`
Expected: PASS (9 tests).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/pkg app/src/test/java/com/termux/app/domain/pkg
git commit -m "Added(app): Follow dpkg phases and run totals in package progress"
```

---

### Task 3: `TerminalSession` output tap

**Files:**
- Modify: `terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java` (interface next to the other public types, field near `mEmulator`, call sites in `MainThreadHandler.handleMessage`)

**Interfaces:**
- Consumes: nothing.
- Produces: `TerminalSession.OutputTap { void onOutput(byte[] buffer, int length); }` and
  `public void setOutputTap(OutputTap tap)`.

- [ ] **Step 1: Add the tap without behavior change**

```java
/** Receives every pty read chunk on the main thread before it reaches the emulator. */
public interface OutputTap {
    void onOutput(byte[] buffer, int length);
}

private volatile OutputTap mOutputTap;

/** Installs [tap]; null removes it. Never affects what the emulator renders. */
public void setOutputTap(OutputTap tap) {
    mOutputTap = tap;
}
```

In `MainThreadHandler.handleMessage`, read the field once per chunk and call it before
`mEmulator.append(...)` at both reader sites (the `MSG_NEW_INPUT` append and the drain loop in
`MSG_PROCESS_EXITED`). Do not tap the write path.

- [ ] **Step 2: Verify the library still builds and its tests pass**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, no existing test changes.

- [ ] **Step 3: Commit**

```bash
git add terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java
git commit -m "Added(terminal): Expose an optional pty output tap on the session"
```

---

### Task 4: Per-session registry in the service

**Files:**
- Create: `app/src/main/java/com/termux/app/termux/PackageProgressRegistry.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxService.kt` (`executeTermuxSession` ~752, `onTermuxSessionExited` ~809, add a public lookup)
- Test: `app/src/test/java/com/termux/app/termux/PackageProgressRegistryTest.kt`

**Interfaces:**
- Consumes: `PackageProgressParser`, `PackageProgress`, `TerminalSession.setOutputTap`.
- Produces:
  - `class PackageProgressRegistry { fun attach(session: TerminalSession); fun detach(session: TerminalSession); fun snapshot(session: TerminalSession?): PackageProgress?; fun clear() }`
  - `TermuxService.packageProgress(session: TerminalSession?): PackageProgress?`

- [ ] **Step 1: Write the failing test**

```kotlin
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackageProgressRegistryTest {
    @Test fun `the tap feeds the session parser and detach stops it`() {
        val registry = PackageProgressRegistry()
        val session = TerminalSession("/bin/sh", "/", arrayOf("-c", "true"), emptyArray(), 100, null)
        registry.attach(session)
        session.dispatchOutputTapForTest("\rReading package lists... 0%\r".toByteArray())
        session.dispatchOutputTapForTest("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r".toByteArray())
        assertEquals("ncdu", registry.snapshot(session)?.packageName)
        registry.detach(session)
        assertNull(registry.snapshot(session))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.termux.PackageProgressRegistryTest"`
Expected: FAIL — unresolved `PackageProgressRegistry`.

- [ ] **Step 3: Implement the registry and wire the service**

`attach(session)` creates a `PackageProgressParser`, stores it in a `HashMap<TerminalSession, PackageProgressParser>`
and calls `session.setOutputTap { b, n -> parser.feed(b, n) }`. `detach` clears the tap and removes the
entry. `snapshot(session)` returns `null` for an unknown session. In `TermuxService`:
`executeTermuxSession` calls `mPkgProgress.attach(task.terminalSession)` after the session is built,
`onTermuxSessionExited` calls `mPkgProgress.detach(termuxSession.terminalSession)`, `onDestroy` calls
`mPkgProgress.clear()`, and the public `packageProgress(session)` forwards to `snapshot`. For the test,
add a package-private `dispatchOutputTapForTest(byte[])` on `TerminalSession` that invokes
`mOutputTap.onOutput(...)` (also used by no production code path).

- [ ] **Step 4: Run it to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.termux.PackageProgressRegistryTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/termux app/src/main/java/com/termux/app/TermuxService.kt terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java app/src/test/java/com/termux/app/termux
git commit -m "Added(app): Track package progress per terminal session"
```

---

### Task 5: State holder, bar and pane wiring

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/terminal/PackageProgressState.kt`
- Create: `app/src/main/java/com/termux/app/ui/terminal/PackageProgressBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/TerminalPane.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt` (param plumbing through `installTerminalShellHost` and `TerminalShellHost`)
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (create the state, set the provider, refresh on session change)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/terminal/PackageProgressStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/terminal/PackageProgressBarTest.kt`

**Interfaces:**
- Consumes: `PackageProgress`, `PackagePhase`, `TermuxService.packageProgress(session)`, `ChromeFadeIn`/`ChromeFadeOut`, `LocalShellAnimationsEnabled`.
- Produces:
  - `class PackageProgressState { var active: PackageProgress? by mutableStateOf(null); private set; fun provider(source: () -> PackageProgress?); fun refresh() }`
  - `@Composable internal fun PackageProgressBar(state: PackageProgressState, modifier: Modifier = Modifier)`

- [ ] **Step 1: Write the failing tests**

```kotlin
class PackageProgressStateTest {
    @Test fun `refresh publishes and clears the provider value`() {
        val state = PackageProgressState()
        var next: PackageProgress? = PackageProgress(PackagePhase.CONFIGURE, "nodejs", null, 7, 16)
        state.provider { next }
        state.refresh()
        assertEquals("nodejs", state.active?.packageName)
        next = null
        state.refresh()
        assertNull(state.active)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PackageProgressBarTest {
    @Test fun `the bar renders no text while hidden`() { /* composeTestRule.setContent { PackageProgressBar(state) } ; assert no node with pkg_progress_phase */ }
    @Test fun `the bar shows phase package count and percent`() { /* active = CONFIGURE, "nodejs", 62, 7, 16 ; assert text "Configuring · nodejs · 7/16 · 62%" */ }
    @Test fun `an unknown percent renders without a percent`() { /* active = DOWNLOAD, "ncdu", null, 1, null ; assert text "Downloading · ncdu" */ }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.terminal.PackageProgressStateTest" --tests "com.termux.app.ui.terminal.PackageProgressBarTest"`
Expected: FAIL — unresolved `PackageProgressState` / `PackageProgressBar`.

- [ ] **Step 3: Implement state, bar, pane and activity wiring**

State as in Interfaces, with `refresh() { active = provider()?.let { it } }`. Bar: `AnimatedVisibility`
with `fadeIn(ChromeFadeIn)`/`fadeOut(ChromeFadeOut)` (snapped when `LocalShellAnimationsEnabled` is
false); `Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)`
36.dp tall, 12.dp horizontal margin; one `Text` (12.sp, `labelMedium`, `maxLines = 1`,
`TextOverflow.Ellipsis`) built as `phaseLabel + " · " + package + " · " + "done/total" + " · " + "percent%"`,
omitting each missing part; a 4.dp `LinearProgressIndicator` (determinate when `percent != null`, else
indeterminate) at the bottom. `Modifier.semantics { liveRegion = LiveRegionMode.Polite }` with a
`contentDescription` naming the phase and package only. A `LaunchedEffect(state.active != null)` loop
calls `state.refresh()` every 500 ms while active, so the idle timeout hides the bar with no new bytes.
Strings: `pkg_progress_preparing` "Preparing", `pkg_progress_downloading` "Downloading",
`pkg_progress_unpacking` "Unpacking", `pkg_progress_configuring` "Configuring",
`pkg_progress_triggers` "Triggers". `TerminalPane` takes `packageProgressState` and stacks the bar above
the snackbar host in a `bottom`-aligned `Column`. `ShellHost.installTerminalShellHost` and
`TerminalShellHost` pass the state down. `TermuxActivity` creates one `PackageProgressState`, calls
`provider { termuxService?.packageProgress(getCurrentSession()?.getTerminalSession()) }`, and calls
`refresh()` wherever the current session changes (`onSessionSelected` and the service-connection
update path).

- [ ] **Step 4: Run them to verify they pass, plus the full suite**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.terminal.*"`
Expected: PASS. Then run: `./gradlew test`
Expected: BUILD SUCCESSFUL; `LayeringTest` green (parser has no Android imports).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/terminal
git commit -m "Added(app): Show a package progress strip over the terminal"
```

---

### Task 6: Manual check row

**Files:**
- Modify: `docs/ledger/manual-checks.md`

**Interfaces:**
- Consumes: the built app from Task 5.
- Produces: one recorded manual row.

- [ ] **Step 1: Add the row**

Add under the UI group: `pkg upgrade -y` → strip appears during download, follows unpack/configure/
triggers, terminal does not resize, strip disappears at the end, and `git fetch` / `gradle build`
never raise it. Mark `[check]` until run on device.

- [ ] **Step 2: Commit**

```bash
git add docs/ledger/manual-checks.md
git commit -m "Added(docs): Record the package progress manual check"
```
