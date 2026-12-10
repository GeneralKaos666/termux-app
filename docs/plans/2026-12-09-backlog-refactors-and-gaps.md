# Backlog Refactors and Gaps Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close the five open items left in `docs/ledger/outstanding-work.md` that can be done in this
tree — the last `:terminal-view` View-bound seams, the `TermuxActivity` session-action glue, the
`ExecutionCommand` deprecation guard, hub-wide settings search, and a single-file backup export.

**Architecture:** Six independent slices, each landing on its own commit. Tasks 1–2 push the last
testable decisions out of `TerminalView`/`TerminalKeyHandler` into pure objects. Task 3 does the same
for the session actions in `TermuxActivity`. Task 4 adds a source guard so the deprecated
`ExecutionCommand` fields cannot creep back into `:app`. Task 5 turns the hub's search into a search
over every leaf setting by adding a static catalog with a navigation target. Task 6 adds a one-file
archive export on top of the existing backup directory.

**Tech Stack:** Kotlin, Java 21, Gradle 9.9.3 / AGP 9.5.3, Robolectric 4.18.1 for `:app` and
`:terminal-view`, JUnit 4, AndroidX Preference, SAF.

**Spec:** none. These implement ledger entries (§3.2 remainder, §5.6, §5.6 deferrals, §1.3, §5.7), so
the ledger travels with the plan.

## Global Constraints

- JDK 21 for every Gradle invocation; `ANDROID_HOME=/data/data/com.termux/files/usr/opt/android-sdk`.
- `./gradlew test` is the gate (1071+ tests, currently 0 failures) and `./gradlew lint` must stay
  clean. Per module: `:terminal-view:testDebugUnitTest`, `:app:testDebugUnitTest`.
- `:app:assembleDebug` and native builds cannot run on this aarch64 host; neither task needs them.
- `LayeringTest` must stay green: `domain` imports no Android/AndroidX, `data` imports no Compose,
  `ui` imports no activity/service/application/installer and no `SharedPreferences`.
- Commit format is Conventional Commits, capitalized type, GPG-signed
  (`sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"; git commit -S`), and every
  commit message must say what the user can now do differently.
- Behaviour-preserving moves keep the existing log strings, order of checks and defaults.

## Review Focus

- **Soft-keyboard code points must not be normalised.** A dead key typed on the IME (`~`, `^`) reaches
  the shell as that character; only a physical keyboard device id gets the AOSP normalisation. A
  refactor that applies normalisation to every source breaks IME input on non-US layouts.
- **Control+Shift order.** `controlDown` is resolved before normalisation; a shortcut like Ctrl+Shift+6
  must keep producing the control byte, not a normalised glyph.
- **Top-row restore after a session switch.** A cached top row is only valid while the transcript is
  still deep enough; restoring an out-of-range row leaves a blank viewport.
- **Hub search must not lie.** A result row that cannot open anything is worse than "No settings
  match"; every catalog entry must carry a target that exists in this build.
- **Single-file export must not delete the source directory.** The archive is an additional artifact.

---

### Task 1: Extract the key-event decision from `TerminalKeyHandler`

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/KeyEventPolicy.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalKeyHandler.kt:294-330`
- Test: `terminal-view/src/test/java/com/termux/view/KeyEventPolicyTest.kt` (create)

**Interfaces:**
- Consumes: `KeyCodePoints.applyControl(int)`, `KeyCodePoints.normalizeExternalKeyboard(int)`,
  `TerminalView.KEY_EVENT_SOURCE_SOFT_KEYBOARD` (0).
- Produces: `object KeyEventPolicy { fun isExternalKeyboard(eventSource: Int): Boolean;
  fun resolve(codePoint: Int, controlHeld: Boolean, eventSource: Int): Int }`.

- [ ] **Step 1: Write the failing test**

```kotlin
class KeyEventPolicyTest {
    @Test fun softKeyboardCodePointIsNotNormalised() {
        // 0x02DC is the dead-key tilde a physical keyboard reports; an IME sends it literally.
        assertEquals(0x02DC, KeyEventPolicy.resolve(0x02DC, false, 0))
    }
    @Test fun physicalKeyboardCodePointIsNormalised() {
        assertEquals('~'.code, KeyEventPolicy.resolve(0x02DC, false, 3))
    }
    @Test fun virtualKeyboardIsNotNormalised() {
        assertEquals(0x02DC, KeyEventPolicy.resolve(0x02DC, false, -1))
    }
    @Test fun controlIsAppliedBeforeNormalisation() {
        assertEquals(1, KeyEventPolicy.resolve('a'.code, true, 0))
        assertEquals('~'.code, KeyEventPolicy.resolve(0x02DC, false, 3))
    }
    @Test fun invalidCodePointIsReturnedUnchanged() {
        assertEquals(-1, KeyEventPolicy.resolve(-1, true, 3))
    }
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "*KeyEventPolicyTest*"`
Expected: FAIL — unresolved reference `KeyEventPolicy`.

- [ ] **Step 3: Implement `KeyEventPolicy`**

`isExternalKeyboard` is `eventSource > TerminalView.KEY_EVENT_SOURCE_SOFT_KEYBOARD`. `resolve` applies
`KeyCodePoints.applyControl` when `controlHeld`, then normalises only when
`isExternalKeyboard(eventSource)` and the result is `> -1`, matching the current order in
`inputCodePoint`.

- [ ] **Step 4: Replace the inline block in `inputCodePoint`**

Keep the logging, the `session == null` return, the cursor-blink call and the `onCodePoint` callback;
replace only the control/normalise pair with
`val resolved = KeyEventPolicy.resolve(codePoint, controlDown, eventSource)` and write
`host.session!!.writeCodePoint(altDown, resolved)` when `resolved > -1`.

- [ ] **Step 5: Run the module tests**

Run: `./gradlew :terminal-view:testDebugUnitTest`
Expected: PASS, including the existing `KeyCodePointsTest` and `ImeTextEncoderTest`.

- [ ] **Step 6: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/KeyEventPolicy.kt \
        terminal-view/src/main/java/com/termux/view/TerminalKeyHandler.kt \
        terminal-view/src/test/java/com/termux/view/KeyEventPolicyTest.kt
git commit -m "Changed(terminal-view): Extract the key-event decision from the key handler"
```

### Task 2: Extract the top-row restore rule from `updateSize`

**Files:**
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalSizePolicy.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt` (`updateSize`, the
  `topRow`/`cachedTopRow` block)
- Test: `terminal-view/src/test/java/com/termux/view/TerminalSizePolicyTest.kt`

**Interfaces:**
- Produces: `fun restoredTopRow(cachedTopRow: Int, transcriptRows: Int): Int`.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun restoredTopRowKeepsACachedRowThatStillFits() {
    assertEquals(-5, TerminalSizePolicy.restoredTopRow(-5, 10))
}
@Test fun restoredTopRowFallsBackWhenTheTranscriptShrank() {
    assertEquals(0, TerminalSizePolicy.restoredTopRow(-15, 10))
}
@Test fun restoredTopRowKeepsTheDefaultAtTheBottom() {
    assertEquals(0, TerminalSizePolicy.restoredTopRow(0, 0))
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "*TerminalSizePolicyTest*"`
Expected: FAIL — unresolved reference `restoredTopRow`.

- [ ] **Step 3: Implement `restoredTopRow(cachedTopRow: Int, transcriptRows: Int): Int`**

Return `cachedTopRow` when `cachedTopRow >= -transcriptRows`, otherwise `0`. That is the current
condition in `updateSize`, moved unchanged.

- [ ] **Step 4: Use it in `updateSize`**

Replace the `if (cachedTopRow >= -rowsInHistory) topRow = cachedTopRow` block with
`val topRow = TerminalSizePolicy.restoredTopRow(emulator.topRow, emulator.screen.activeTranscriptRows)`.

- [ ] **Step 5: Run the module tests**

Run: `./gradlew :terminal-view:testDebugUnitTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git commit -m "Changed(terminal-view): Extract the top-row restore rule from updateSize"
```

### Task 3: Extract the session-action decisions from `TermuxActivity`

**Files:**
- Create: `app/src/main/java/com/termux/app/terminal/SessionActions.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (`closeSessionById`,
  `moveSessionById`)
- Test: `app/src/test/java/com/termux/app/terminal/SessionActionsTest.kt` (create)

**Interfaces:**
- Produces: `object SessionActions`:
  - `fun needsCloseConfirmation(isRunning: Boolean): Boolean` — true only for a running process.
  - `fun moveTarget(fromIndex: Int, toIndex: Int): Int?` — the target index when the move is real,
    `null` when the session is unknown (`fromIndex < 0`) or the drop is on itself.

- [ ] **Step 1: Write the failing test**

```kotlin
class SessionActionsTest {
    @Test fun closingARunningSessionNeedsConfirmation() {
        assertTrue(SessionActions.needsCloseConfirmation(true))
    }
    @Test fun closingAFinishedSessionDoesNot() {
        assertFalse(SessionActions.needsCloseConfirmation(false))
    }
    @Test fun droppingASessionOnItselfIsNotAMove() {
        assertNull(SessionActions.moveTarget(2, 2))
    }
    @Test fun anUnknownSessionIsNotAMove() {
        assertNull(SessionActions.moveTarget(-1, 0))
    }
    @Test fun aRealMoveReturnsTheTargetIndex() {
        assertEquals(0, SessionActions.moveTarget(3, 0))
    }
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*SessionActionsTest*"`
Expected: FAIL — unresolved reference `SessionActions`.

- [ ] **Step 3: Implement `SessionActions`**

Both functions are one expression each; keep the `SessionActions` KDoc stating that the activity owns
the dialogs and only the decision lives here.

- [ ] **Step 4: Use them in `TermuxActivity`**

`closeSessionById` branches on `SessionActions.needsCloseConfirmation(session.isRunning())`;
`moveSessionById` uses `val target = SessionActions.moveTarget(fromIndex, toIndex) ?: return` before
`service.moveTermuxSession(fromIndex, target)`.

- [ ] **Step 5: Run the module tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS, `LayeringTest` included (`terminal/` is not a layering bucket, and the new object
imports nothing).

- [ ] **Step 6: Commit**

```bash
git commit -m "Changed(app): Extract the session-action decisions from TermuxActivity"
```

### Task 4: Guard the deprecated `ExecutionCommand` fields

**Files:**
- Create: `app/src/test/java/com/termux/app/DeprecatedPayloadFieldUsageTest.kt`
- Modify: `docs/ledger/outstanding-work.md` (§5.6 `ExecutionCommand` bullet)
- Modify: `termux-shared/src/main/java/com/termux/shared/shell/command/ExecutionCommand.java` (class
  KDoc only)

**Interfaces:**
- Consumes: the source tree at `app/src/main`.
- Produces: a failing test whenever `:app` touches `arguments`, `stdin` or `workingDirectory` as a
  field.

- [ ] **Step 1: Write the failing test**

```kotlin
class DeprecatedPayloadFieldUsageTest {
    @Test fun appSourcesDoNotUseTheDeprecatedPayloadFields() {
        val hits = listOf("arguments", "stdin", "workingDirectory")
            .flatMap { field -> scan(File("src/main"), Regex("""\.$field\b""")) }
        assertEquals(
            "Use getArguments()/setArguments(), getStdin()/setStdin() and " +
                "getWorkingDirectory()/setWorkingDirectory(): $hits",
            emptyList<String>(), hits,
        )
    }
}
```

`scan` walks `*.kt`/`*.java` under the directory and returns `path:line` strings for matches,
skipping comments. The test lives in `:app`, where the working directory is the module.

- [ ] **Step 2: Run it and watch it fail or report real hits**

Run: `./gradlew :app:testDebugUnitTest --tests "*DeprecatedPayloadFieldUsageTest*"`
Expected: PASS with an empty list (the code is already migrated, 2026-12-09). If it lists a file, fix
that call site to the accessor in the same commit.

- [ ] **Step 3: Record the removal release**

Add to `ExecutionCommand`'s class KDoc: the three fields are removed in the next major version, and
companion apps must move to the accessors. Update the §5.6 bullet to name the guard test and the
major-version removal.

- [ ] **Step 4: Run the module tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git commit -m "Added(app): Guard the deprecated command payload fields"
```

### Task 5: Search every leaf setting from the hub

**Files:**
- Create: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/java/com/termux/app/domain/settings/SettingsIndex.kt` (add
  `SettingsEntry.target`)
- Modify: `app/src/main/java/com/termux/app/fragments/settings/TermuxPreferencesFragment.kt`
  (`mAllEntries`, `showMatches`)
- Test: `app/src/test/java/com/termux/app/domain/settings/SettingsIndexTest.kt` (create)

**Interfaces:**
- Consumes: `filterSettings(List<SettingsEntry>, String)`.
- Produces:
  - `data class SettingsEntry(key, title, summary, fragment, target: SettingsTarget? = null)`.
  - `sealed interface SettingsTarget { data class Activity(val type: Class<*>) : SettingsTarget }` —
    one variant today; the hub rows and the leaf rows both use it.
  - `fun leafSettings(): List<SettingsEntry>` in `LeafSettings.kt`, built from string resources with
    a target for each.

- [ ] **Step 1: Write the failing test**

```kotlin
// Imports: com.termux.app.settings.leafSettings, com.termux.app.domain.settings.*,
// com.termux.app.ui.appearance.AppearanceActivity, com.termux.app.ui.settings.AdvancedActivity.
private val appearance = SettingsTarget.Activity(AppearanceActivity::class.java)
private val activity = SettingsTarget.Activity(AdvancedActivity::class.java)

@Test fun aLeafSettingMatchesByTitle() {
    val entries = listOf(
        SettingsEntry("hub.display", "Display", "Font, colours, background", null, target = activity),
        SettingsEntry("display.font_size", "Font size", "Terminal text size", null, target = appearance),
    )
    assertEquals(listOf("display.font_size"), filterSettings(entries, "font size").map { it.key })
}
@Test fun anEntryWithoutATargetIsNeverOfferedByLeafSearch() {
    val entries = leafSettings().filter { it.target == null }
    assertEquals(emptyList<SettingsEntry>(), entries)
}
@Test fun leafKeysAreUnique() {
    val keys = leafSettings().map { it.key }
    assertEquals(keys.size, keys.toSet().size)
}
```

`leafSettings()` reads no `Context`: it carries `@StringRes` title ids resolved by the fragment, so the
test runs on the JVM. Assert titles are non-blank after resolution in the fragment, not here.

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*SettingsIndexTest*"`
Expected: FAIL — unresolved `target`/`leafSettings`.

- [ ] **Step 3: Implement the catalog**

`LeafSettings.kt` lists one entry per user-visible control of the Display, Keyboard, Advanced and
Snippets screens (the Compose screens' controls), each with `@StringRes title`, `summary` id or
`null`, and the owning activity class (plus `BackupActivity` for the backup row). Keep the list to
controls that exist; do not invent rows.

- [ ] **Step 4: Merge the catalog into the hub index**

`mAllEntries = settingsIndex(preferenceScreen) + leafSettings()`. In `showMatches`, resolve each
title/summary id with `getString`, and on click open `entry.target` (activity) before the
`ACTIVITY_ROWS` fallback. A leaf hit shows its screen name in the summary so the user knows where it
opens.

- [ ] **Step 5: Device check (test device only)**

Install the CI debug APK on `10.0.0.169:40819` and confirm: typing `backup` on the hub finds *Backup &
restore* and opens `BackupActivity`; `font` finds *Font size* and opens `AppearanceActivity`; `zzz`
shows "No settings match". Record in `manual-checks.md` §28.

- [ ] **Step 6: Run the module tests and commit**

```bash
git commit -m "Added(app): Search every leaf setting from the settings hub"
```

### Task 6: Export a backup as one file

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/backup/BackupArchive.kt`
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupActivity.kt` (a Share action beside Export)
- Modify: `app/src/main/java/com/termux/app/ui/backup/BackupScreen.kt` (the menu item)
- Test: `app/src/test/java/com/termux/app/ui/backup/BackupArchiveTest.kt` (create)

**Interfaces:**
- Produces: `object BackupArchive`:
  - `fun archiveName(entryName: String): String` — `<entryName>.tar.xz`.
  - `fun command(entryDir: File, target: File): List<String>` — `tar -cJf <target> -C <parent>
    <name>`.
  - `fun shareUri(context: Context, target: File): Uri` — the `FileProvider` URI.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun theArchiveKeepsTheEntryName() {
    assertEquals("2026-12-09_1200.tar.xz", BackupArchive.archiveName("2026-12-09_1200"))
}
@Test fun theCommandArchivesOnlyTheEntryDirectory() {
    val cmd = BackupArchive.command(File("/root/b1"), File("/cache/b1.tar.xz"))
    assertEquals(
        listOf("tar", "-cJf", "/cache/b1.tar.xz", "-C", "/root", "b1"), cmd,
    )
}
@Test fun theArchiveNameIsStableForTheSameEntry() {
    assertEquals(BackupArchive.archiveName("b1"), BackupArchive.archiveName("b1"))
}
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*BackupArchiveTest*"`
Expected: FAIL — unresolved `BackupArchive`.

- [ ] **Step 3: Implement `BackupArchive`**

`archiveName` appends `.tar.xz`; `command` builds the argument list above; `shareUri` returns
`FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)`. If the app has
no `FileProvider`, add one to `AndroidManifest.xml` with
`android:authorities="${TERMUX_PACKAGE_NAME}.fileprovider"` and a `<cache-path>` entry — that is a
manifest change, so re-run the merged-manifest check from `manual-checks.md` §40.

- [ ] **Step 4: Wire the Share action**

Run the command in the backup session through the existing `BackupRunner` start path, then send
`ACTION_SEND` with `EXTRA_STREAM` for the produced file. The source directory is untouched; the
archive lives in the app cache and is replaced on the next export.

- [ ] **Step 5: Run the module tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS.

- [ ] **Step 6: Device check (test device only)**

On `10.0.0.169:40819`: Share a backup, receive the archive over `adb shell run-as com.termux ls
cache`, and confirm `tar -tJf` lists the entry's files while the directory still exists.

- [ ] **Step 7: Commit**

```bash
git commit -m "Added(app): Share a backup as a single archive file"
```

## Execution notes

- Tasks 1–4 are device-free. Tasks 5 and 6 need one APK build each; the aarch64 host cannot build the
  app, so use the CI artifact from `gh run download`.
- Order: 1 → 2 → 3 → 4 → 5 → 6. Each lands independently; stop after any task if the ledger entry
  turns out already fixed, and record the evidence instead of inventing a change.
- Every device step targets serial `10.0.0.169:40819` through
  `skills/termux-test-device/scripts/devadb.sh`; `emulator-5554` is denied on purpose.
