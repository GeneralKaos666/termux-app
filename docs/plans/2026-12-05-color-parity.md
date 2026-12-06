# Color Parity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make JohNan-backed sessions render colors exactly like the pre-migration engine, restore the `onColorsChanged` repaint path, and clear engine OSC overrides on a theme reload.

**Architecture:** `TerminalColors` becomes a projection of engine color state reconciled on every append, instead of incremental writes. A facade `reloadColorScheme()` feeds the engine its own reset control sequences through the public parser. Renderer color behavior is pinned with recorded-canvas tests.

**Tech Stack:** Kotlin 2.4.21, Java 17 source level, AGP 9.5.3, Gradle 9.9.3, JUnit 4, JohNan terminal-core-android 1.2.0.

**Spec:** `docs/specs/2026-12-05-color-parity-design.md`

## Global Constraints

- `minSdkVersion=28`, `targetSdkVersion=28`, `compileSdkVersion=37` (minor 1) — unchanged.
- Package identity `com.termux`, `TermuxConstants`, and `:termux-shared` public API unchanged.
- No facade-side OSC parsing, no reflection for color resets; the engine parser is the only parser.
- No external-enum properties on `TerminalEmulator` (lint analysis crashes on them; see the
  `lastEngineCursorShape` comment).
- All commits GPG-signed (`git commit -S`), Conventional Commits with capitalized types
  (`Added`, `Changed`, `Fixed`, `Removed`).
- Unit-test commands run on the module Test tasks:
  `./gradlew :terminal-emulator:testDebugUnitTest --tests "<class>"` and
  `./gradlew :terminal-view:testDebugUnitTest --tests "<class>"`.

## Review Focus

- **Bare `OSC 104`** (reset the whole palette) must restore all 256 entries, not leave the last
  override behind. Tested in Task 1.
- **Repeated identical override** must not fire a callback or bump the palette counter on every
  output chunk. Tested in Task 1.
- **24-bit color with bold** must bypass palette brightening; the truecolor value wins. Tested in
  Task 3.
- **Theme reload with an active OSC override** must drop the override and apply the new scheme.
  Tested in Task 2.
- **Scheme change while another session is not current** must reach that session on its next
  append. Tested in Task 1 (projection) and Task 2 (reload).

---

### Task 1: Reconcile the palette from engine state and notify on change

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt:150-197` (`syncColors` and its call in `append`)
- Create: `terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt`

**Interfaces:**
- Consumes: `johNan.screenState.value` (`TerminalScreenState`:
  `dynamicPaletteOverrides: Map<Int, Int>`, `dynamicForegroundRgb: Int?`,
  `dynamicBackgroundRgb: Int?`, `dynamicCursorRgb: Int?`),
  `TerminalColors.COLOR_SCHEME.mDefaultColors: IntArray`,
  `TerminalOutput.onColorsChanged()`, `TerminalColors.bumpChangeCounter()`.
- Produces: private `TerminalEmulator.syncColors(state: TerminalScreenState)` that leaves
  `mColors.mCurrentColors` equal to the projection in the spec §3, and emits at most one
  `session.onColorsChanged()` per append only when a value changed.

- [ ] **Step 1: Write the failing facade tests**

Create `ColorParityTest.kt` with a counting output and the test cases below. Assert style values
through `emu.screen.snapshotRow(0).styles[0]` and `TextStyle.decodeForeColor/decodeBackColor/
decodeEffect`; assert palette values against `TerminalColors.COLOR_SCHEME.mDefaultColors`, never a
hardcoded scheme constant.

```kotlin
class CountingOutput : TerminalOutput() {
    var colorsChanged = 0
    override fun write(data: ByteArray, offset: Int, count: Int) {}
    override fun titleChanged(oldTitle: String?, newTitle: String?) {}
    override fun onCopyTextToClipboard(text: String?) {}
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() { colorsChanged++ }
}

@Before fun resetScheme() { TerminalColors.COLOR_SCHEME.updateWith(Properties()) }
@After fun restoreScheme() { TerminalColors.COLOR_SCHEME.updateWith(Properties()) }

private fun TerminalEmulator.feedOsc(text: String) {
    val bytes = text.toByteArray(StandardCharsets.UTF_8)
    append(bytes, bytes.size)
}
```

Tests and assertions:

- `sgrIndexedForeground`: for each of `"\u001B[2J\u001B[H\u001B[31mX"`,
  `"\u001B[2J\u001B[H\u001B[91mX"`, `"\u001B[2J\u001B[H\u001B[39mX"`, clear the screen and write
  one glyph, then decode foreground of column 0: `1`, `9`, `TextStyle.COLOR_INDEX_FOREGROUND`.
- `sgrIndexedBackground`: same pattern with `41`, `101`, `49` → background `2`, `10`,
  `TextStyle.COLOR_INDEX_BACKGROUND`.
- `sgr256Colors`: `"\u001B[38;5;196mX"` → foreground `196`;
  `"\u001B[48;5;21mX"` → background `21`.
- `sgr24BitColor`: `"\u001B[38;2;10;20;30mX"` → foreground `0xff0a141e.toInt()`.
- `boldKeepsIndex`: `"\u001B[1;31mX"` → foreground `1` and
  `decodeEffect(...) and TextStyle.CHARACTER_ATTRIBUTE_BOLD != 0`.
- `osc4UpdatesPalette`: capture `val before = mColors.changeCounter`; feed
  `"\u001B]4;1;#ff0000\u001B\\"`; assert `mColors.mCurrentColors[1] == 0xffff0000.toInt()`,
  `colorsChanged == 1`, `mColors.changeCounter == before + 1` (the constructor's `reset()` already
  bumps the counter once, so never assert an absolute value).
- `osc104SingleRestoresOne`: set index 1 as above, then feed `"\u001B]104;1\u001B\\"`; assert
  index 1 equals `COLOR_SCHEME.mDefaultColors[1]` and `colorsChanged == 2`.
- `osc104BareRestoresAll`: set index 1 and index 2, feed `"\u001B]104\u001B\\"`; assert every
  entry `0..255` equals `COLOR_SCHEME.mDefaultColors[i]`.
- `oscSpecialColorsAndResets`: feed
  `"\u001B]10;rgb:ffff/0000/0000\u001B\\"`, `"\u001B]11;rgb:0000/ffff/0000\u001B\\"`,
  `"\u001B]12;rgb:0000/0000/ffff\u001B\\"`; assert indices 256/257/258 are
  `0xffff0000/0xff00ff00/0xff0000ff`; then feed `"\u001B]110\u001B\\"`,
  `"\u001B]111\u001B\\"`, `"\u001B]112\u001B\\"` and assert each equals
  `COLOR_SCHEME.mDefaultColors[256/257/258]`.
- `repeatedOverrideNotifiesOnce`: capture the counter before; feed the same
  `OSC 4;1;#ff0000` twice; assert the counter advanced exactly once and `colorsChanged == 1`.
- `plainOutputDoesNotNotify`: feed `"plain"`; assert `colorsChanged == 0`.
- `schemeChangeAppearsOnNextOutput`: set `COLOR_SCHEME.updateWith(Properties().apply {
  setProperty("color1", "#123456") })`, feed `"x"`; assert `mCurrentColors[1] == 0xff123456.toInt()`.

- [ ] **Step 2: Run the tests and confirm the expected failures**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ColorParityTest"`

Expected: the SGR tests pass; the OSC reset tests fail with the stale override still present, and
the callback tests fail with `colorsChanged == 0`.

- [ ] **Step 3: Rewrite `syncColors` as a full projection**

Replace the incremental override writes with a single loop. Exact shape:

```kotlin
private fun syncColors(state: TerminalScreenState) {
    var changed = false
    for (i in 0 until 256) {
        val rgb = state.dynamicPaletteOverrides[i]
        val desired = if (rgb != null) 0xff000000.toInt() or rgb else TerminalColors.COLOR_SCHEME.mDefaultColors[i]
        if (mColors.mCurrentColors[i] != desired) {
            mColors.mCurrentColors[i] = desired
            changed = true
        }
    }
    changed = applySpecialColor(state.dynamicForegroundRgb, TextStyle.COLOR_INDEX_FOREGROUND) or changed
    changed = applySpecialColor(state.dynamicBackgroundRgb, TextStyle.COLOR_INDEX_BACKGROUND) or changed
    changed = applySpecialColor(state.dynamicCursorRgb, TextStyle.COLOR_INDEX_CURSOR) or changed
    if (changed) {
        mColors.bumpChangeCounter()
        session.onColorsChanged()
    }
}

private fun applySpecialColor(rgb: Int?, index: Int): Boolean {
    val desired = if (rgb != null) 0xff000000.toInt() or rgb else TerminalColors.COLOR_SCHEME.mDefaultColors[index]
    if (mColors.mCurrentColors[index] == desired) return false
    mColors.mCurrentColors[index] = desired
    return true
}
```

- [ ] **Step 4: Run the tests and confirm they all pass**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ColorParityTest"`

Expected: PASS.

- [ ] **Step 5: Run the whole emulator module and commit**

Run: `./gradlew :terminal-emulator:testDebugUnitTest`

Expected: PASS including `JohNanFacadeBehaviorTest`.

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt
git commit -S -m "Fixed(terminal): Restore palette defaults and color-change callbacks in the JohNan facade"
```

---

### Task 2: Clear engine overrides on a theme reload

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt` (add
  `reloadColorScheme()` and its reset constant)
- Modify: `app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt:511`
- Modify: `terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt` (add the reload
  test)

**Interfaces:**
- Consumes: Task 1's `syncColors`, `append()`'s engine parser path
  (`johNan.processOutputSync(ByteArray, Int)`).
- Produces: `fun TerminalEmulator.reloadColorScheme()` — clears engine-side OSC overrides, resets
  `mColors` to the scheme, and emits one `onColorsChanged()`.

- [ ] **Step 1: Write the failing reload test**

Add to `ColorParityTest`:

```kotlin
@Test
fun reloadColorSchemeDropsEngineOverrides() {
    val output = CountingOutput()
    val emu = TerminalEmulator(output, 20, 6, 10, 20, 100, null)
    emu.feedOsc("\u001B]4;1;#ff0000\u001B\\")
    emu.feedOsc("\u001B]10;rgb:ffff/0000/0000\u001B\\")
    assertEquals(0xffff0000.toInt(), emu.mColors.mCurrentColors[1])

    TerminalColors.COLOR_SCHEME.updateWith(Properties().apply { setProperty("color1", "#123456") })
    val notificationsBeforeReload = output.colorsChanged
    emu.reloadColorScheme()

    assertEquals(notificationsBeforeReload + 1, output.colorsChanged)
    assertEquals(0xff123456.toInt(), emu.mColors.mCurrentColors[1])
    assertEquals(TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND],
        emu.mColors.mCurrentColors[TextStyle.COLOR_INDEX_FOREGROUND])
}
```

`feedOsc` is the existing append helper (`append(bytes, bytes.size)`).

- [ ] **Step 2: Run it and confirm it fails**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ColorParityTest"`

Expected: FAIL — `reloadColorScheme` unresolved.

- [ ] **Step 3: Implement `reloadColorScheme()`**

Add `COLOR_RESET_SEQUENCE` to the **existing** companion object at the top of the class (do not
create a second companion), and add `reloadColorScheme()` near `reset()`:

```kotlin
private const val COLOR_RESET_SEQUENCE =
    "\u001B]104\u001B\\\u001B]110\u001B\\\u001B]111\u001B\\\u001B]112\u001B\\"

fun reloadColorScheme() {
    val bytes = COLOR_RESET_SEQUENCE.toByteArray()
    johNan.processOutputSync(bytes, bytes.size)
    mColors.reset()
    syncColors(johNan.screenState.value)
    session.onColorsChanged()
}
```

The reset sequence must contain all four codes: bare `104` clears the whole palette; `110`, `111`,
`112` clear foreground, background and cursor. Do not add a PTY write.

- [ ] **Step 4: Run the test and confirm it passes**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.ColorParityTest"`

Expected: PASS.

- [ ] **Step 5: Route the app's theme reload through the facade**

In `TermuxTerminalSessionActivityClient.checkForFontAndColors()`, replace:

```kotlin
if (session != null && session.emulator != null) {
    session.emulator.mColors.reset()
}
```

with:

```kotlin
if (session != null && session.emulator != null) {
    session.emulator.reloadColorScheme()
}
```

- [ ] **Step 6: Compile the app and commit**

Run: `./gradlew :app:compileDebugKotlin`

Expected: BUILD SUCCESSFUL.

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt \
        terminal-emulator/src/test/java/com/termux/terminal/ColorParityTest.kt \
        app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.kt
git commit -S -m "Fixed(app): Clear OSC color overrides when the color theme reloads"
```

---

### Task 3: Pin renderer color behavior

**Files:**
- Create: `terminal-view/src/test/java/com/termux/view/TerminalRendererColorTest.java`

**Interfaces:**
- Consumes: `TerminalRenderer.render(...)` (same entry the cursor tests use),
  `TerminalEmulator.mColors.mCurrentColors`, `TextStyle.decode*`.
- Produces: no production API. The test class only.

- [ ] **Step 1: Write the renderer color tests**

Model the harness on `TerminalRendererCursorTest` (real facade emulator, recording
`Canvas`/`Paint`, 10 px cells). Six tests:

- `boldForegroundUsesBrightPaletteEntry`: feed `"\u001B[1;31mX"`; the glyph paint colour equals
  `emu.mColors.mCurrentColors[9]`, not `[1]`.
- `dimForegroundBlendsToTwoThirds`: feed `"\u001B[2;37mX"`; expected value computed from the
  resolved foreground `r*2/3, g*2/3, b*2/3` with alpha `0xff` (the renderer's libvte formula).
- `inverseSwapsForegroundAndBackground`: feed `"\u001B[7;31mX"`; glyph paint colour equals
  `emu.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND]` and the painted background
  rectangle equals `emu.mColors.mCurrentColors[1]`.
- `truecolorForegroundBypassesPalette`: feed `"\u001B[1;38;2;10;20;30mX"`; glyph paint colour is
  `0xff0a141e` even with bold set.
- `coloredUnderlineUsesUnderlineColor`: feed `"\u001B[4;58;2;200;100;50mX"`; the underline draw
  colour is `0xffc86432`.
- `defaultBackgroundDrawsNoRect`: feed `"X"`; no background rectangle is recorded for the cell.

- [ ] **Step 2: Run and confirm the state**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.TerminalRendererColorTest"`

Expected: PASS if renderer behavior is already correct. If a test fails, fix only the renderer
path that test names; do not change the palette projection from Task 1.

- [ ] **Step 3: Run the whole view module and commit**

Run: `./gradlew :terminal-view:testDebugUnitTest`

Expected: PASS including `TerminalRendererCursorTest`.

```bash
git add terminal-view/src/test/java/com/termux/view/TerminalRendererColorTest.java
git commit -S -m "Added(terminal-view): Pin renderer color behavior after the engine migration"
```

---

### Task 4: Record the device check and close the sub-project

**Files:**
- Modify: `docs/ledger/manual-checks.md` (new `D-44` row and section)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: note color parity landed; graphics/search remain)

**Interfaces:**
- Consumes: everything above.
- Produces: documentation only.

- [ ] **Step 1: Add D-44 to the manual-check table and detail section**

Row: `| D-44 | Color parity: 16/256/truecolor, OSC set/reset, theme reload | **open** | §28 below |`.
Detail steps, exact commands:

```bash
printf '\033[31mred \033[32mgreen \033[34mblue\033[0m\n'
for i in $(seq 16 255); do printf "\033[48;5;%dm " "$i"; done; printf '\033[0m\n'
printf '\033[38;2;255;128;0mtruecolor\033[0m\n'
printf '\033]10;#ff0000\033\\'; printf 'fg overridden\n'
printf '\033]110\033\\'; printf 'fg reset\n'
printf '\033]11;#101010\033\\'; printf 'bg overridden\n'
printf '\033]111\033\\'
```

Then edit `~/.termux/colors.properties`, reload the session styling (the existing appearance
reload path), and confirm the OSC 4/10 overrides are gone and the new scheme is visible.

- [ ] **Step 2: Update ledger §2.6**

Add one line under §2.6 recording that color parity shipped: projection in `syncColors`,
`onColorsChanged` restored, `reloadColorScheme()` added, `ColorParityTest` and
`TerminalRendererColorTest`; graphics, search and selection remain.

- [ ] **Step 3: Run the full gate**

Run: `./gradlew test`

Expected: BUILD SUCCESSFUL.

Run: `./gradlew lint`

Expected: BUILD SUCCESSFUL.

Run: `./gradlew assembleDebug`

Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record the color parity work and its device check"
```
