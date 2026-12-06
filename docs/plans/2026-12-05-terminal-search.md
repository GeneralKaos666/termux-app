# Terminal Search Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add find-in-terminal across screen and scrollback with highlights and navigation.

**Architecture:** Facade wraps the engine search; `TerminalView` owns highlight state and maps absolute matches to the viewport; a pure Compose state layer and `SearchBar` sit in `app/ui/search`, wired to the activity through a controller interface.

**Tech Stack:** Kotlin 2.4.21, Jetpack Compose, JUnit 4, Robolectric for app tests, JohNan 1.2.0.

**Spec:** `docs/specs/2026-12-05-terminal-search-design.md`

## Global Constraints

- Java 21 target; Temurin 21 toolchains; CI may launch Gradle on 17 and forks 21.
- `ui` must not import activity/service/application; `domain` must not import Android/AndroidX.
- No engine types outside `:terminal-emulator`.
- GPG-signed commits, Conventional Commits capitalized types.
- Test commands use `:terminal-emulator:testDebugUnitTest`, `:terminal-view:testDebugUnitTest`,
  `:app:testDebugUnitTest`.

## Review Focus

- Search across a soft-wrapped token must report one match spanning two absolute rows.
- Invalid regex must show an error and clear highlights, not return stale ones.
- Next/previous at the edges must wrap, and the counter must match the active index.
- Closing the bar must clear highlights and return IME focus to the terminal.
- Searching scrollback must not shift the rendered rows when the active match is scrolled to.

---

### Task 1: Facade search API

**Files:**
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt`
- Modify: `terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt`
- Test: `terminal-emulator/src/test/java/com/termux/terminal/SearchTest.kt`

**Interfaces:**
- Produces: `data class SearchMatch(startRow, startCol, endRow, endCol)` in `com.termux.terminal`;
  `TerminalBuffer.search(query, ignoreCase, useRegex, wholeWord): List<SearchMatch>`;
  `TerminalBuffer.validateSearchRegex(query): String?`;
  `TerminalEmulator.search(...)` delegating to the buffer.

- [ ] **Step 1: Write failing tests**

Cases: `"abc"` finds one match at row 0 cols 0..3 (inclusive mechanics: engine `endCol` is exclusive);
case-insensitive finds `ABC`; `ignoreCase=false` misses it; regex `a.c` matches; whole word `cat`
misses `concatenate`; a 15-char token on a 10-column terminal yields a match with
`startRow = 0` and `endRow = 1`; after 200 newlines, a match in scrollback has
`startRow = activeTranscriptRows + screenRow - 100` style absolute row (assert the searched text is
found after `getImagePlacements`-free `screen.snapshotRow` scroll, i.e. compare with
`screen.activeTranscriptRows`); empty query and invalid regex return empty;
`validateSearchRegex("(")` returns non-null, `"a.*"` returns null.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.SearchTest"`

Expected: FAIL — `search` unresolved.

- [ ] **Step 3: Implement the facade**

`TerminalBuffer.search` calls `emulator.johNan.getScreenBuffer().search(query, SearchOptions(ignoreCase, useRegex, wholeWord))`
and maps `TerminalMatch` to `SearchMatch` one-to-one. `validateSearchRegex` calls
`com.johnan.terminal.core.validateSearchRegex` (Kotlin top-level, import it) and maps null through.
`TerminalEmulator.search` is a one-line delegate.

- [ ] **Step 4: Run the tests**

Run: `./gradlew :terminal-emulator:testDebugUnitTest --tests "com.termux.terminal.SearchTest"`

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalBuffer.kt \
        terminal-emulator/src/main/kotlin/com/termux/terminal/TerminalEmulator.kt \
        terminal-emulator/src/test/java/com/termux/terminal/SearchTest.kt
git commit -S -m "Added(terminal): Expose terminal search and regex validation"
```

---

### Task 2: View highlights and scroll-to-match

**Files:**
- Create: `terminal-view/src/main/java/com/termux/view/SearchHighlights.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalView.kt`
- Modify: `terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt`
- Test: `terminal-view/src/test/java/com/termux/view/SearchHighlightsTest.java`

**Interfaces:**
- Consumes: Task 1's `SearchMatch`.
- Produces: `SearchHighlights.rectFor(match, topRow, transcriptRows, cellWidth, rowSpacing, origin): FloatArray?`
  (returns `{left, top, right, bottom}` viewport-relative, split per row by the caller);
  `TerminalView.setSearchHighlights(matches, activeIndex)`, `clearSearchHighlights()`,
  `scrollToSearchMatch(match)`.

- [ ] **Step 1: Write failing geometry tests**

A match on absolute row 2, transcript 0, topRow 0, cell 10×20, origin 4 → rect
`(startCol*10, 4 + 2*20, endCol*10, 4 + 3*20)`; a multi-row match yields one rect per row; a match
above `topRow` or below `topRow + rows` is skipped; `endCol == startCol` yields no rect.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.SearchHighlightsTest"`

Expected: FAIL — class missing.

- [ ] **Step 3: Implement highlights**

`SearchHighlights` is Android-free (own FloatArray). `TerminalView` stores
`mSearchMatches: List<SearchMatch>` and `mSearchActiveIndex`, and passes them to the renderer.
`TerminalRenderer` draws rects after the row loop: `0x80FFFF00` for matches, `0x80FF8000` for the
active one, using `canvas.drawRect(RectF, paint)` with a dedicated paint (alpha in the color).
`scrollToSearchMatch` sets `topRow` to
`min(0, max(-activeTranscriptRows, -(match.startRow - transcriptRows) + rows / 2))`, calls
`setTopRow`, and invalidates.

- [ ] **Step 4: Run tests**

Run: `./gradlew :terminal-view:testDebugUnitTest --tests "com.termux.view.SearchHighlightsTest"`

Expected: PASS, and `./gradlew :terminal-view:testDebugUnitTest` stays green.

- [ ] **Step 5: Commit**

```bash
git add terminal-view/src/main/java/com/termux/view/SearchHighlights.kt \
        terminal-view/src/main/java/com/termux/view/TerminalView.kt \
        terminal-view/src/main/java/com/termux/view/TerminalRenderer.kt \
        terminal-view/src/test/java/com/termux/view/SearchHighlightsTest.java
git commit -S -m "Added(terminal-view): Highlight search matches and scroll to them"
```

---

### Task 3: Pure search state

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/search/SearchUiState.kt`
- Test: `app/src/test/java/com/termux/app/ui/search/SearchUiStateTest.kt`

**Interfaces:**
- Produces: `data class SearchUiState(visible, query, ignoreCase, useRegex, wholeWord, matches, activeIndex, regexError)`
  and functions `withQuery(state, matches, error)`, `next(state)`, `previous(state)`,
  `withMatches(state, matches)`, `close(state)`. No Android imports.

- [ ] **Step 1: Write failing tests**

`next`/`previous` wrap (0→1→0 for two matches; 0→1 for previous), no matches → `-1`, `close` sets
invisible and clears query/matches/error, `withQuery` resets `activeIndex` to 0 when matches exist,
`regexError` survives until a new query.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.search.SearchUiStateTest"`

Expected: FAIL — file missing.

- [ ] **Step 3: Implement the reducers**

Pure data class plus top-level functions; no Compose, Android or session imports. `next` uses
`(i + 1) % n`, `previous` uses `(i - 1 + n) % n` with `n = matches.size`.

- [ ] **Step 4: Run tests and commit**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.search.SearchUiStateTest"`

```bash
git add app/src/main/java/com/termux/app/ui/search/SearchUiState.kt \
        app/src/test/java/com/termux/app/ui/search/SearchUiStateTest.kt
git commit -S -m "Added(app): Add pure search UI state"
```

---

### Task 4: Find bar and wiring

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/search/SearchBar.kt`
- Create: `app/src/main/java/com/termux/app/ui/search/SearchController.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/domain/palette/PaletteEntry.kt` (add
  `FIND_IN_TERMINAL` and `PaletteLabels.findInTerminal`), `PaletteFilter.kt` (new entry),
  `app/src/main/res/values/strings.xml` (label)
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (palette branch + controller)
- Test: `app/src/test/java/com/termux/app/ui/search/SearchControllerTest.kt`

**Interfaces:**
- Consumes: Tasks 1–3, `ShellHostCallbacks.onSearchQueryChanged/onSearchOptionsChanged/onSearchNext/onSearchPrevious/onSearchClose`.
- Produces: `SearchController` interface
  (`search(query, ignoreCase, regex, wholeWord): List<SearchMatch>`, `validateRegex(query): String?`,
  `applyHighlights(matches, activeIndex)`, `clearHighlights()`, `scrollTo(match)`).

- [ ] **Step 1: Write a failing controller test**

A fake controller verifies: option toggle triggers a new search with the new options; next/previous
call `applyHighlights` with the wrapped index; close calls `clearHighlights` and hides the bar.
This test lives on the state/controller seam, not Compose.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.search.SearchControllerTest"`

Expected: FAIL — classes missing.

- [ ] **Step 3: Implement the Compose bar and wiring**

`SearchBar` (Material3 `Surface`, `OutlinedTextField`, `IconButton`s, toggle `FilterChip`s or text
buttons "Aa", ".*", "W", counter `n/m`, error text) with `LaunchedEffect` to request focus and
keyboard. Enter → next, Shift+Enter → previous, Escape → close. Place it in `ShellHost` above the
terminal inside the existing Compose overlay, only when `state.visible`.

`TermuxActivity` implements `SearchController` against
`getCurrentSession().emulator.screen`: `search` calls `screen.search`, `validateRegex` calls
`screen.validateSearchRegex`, `applyHighlights` calls `mTerminalView.setSearchHighlights`,
`scrollTo` calls `mTerminalView.scrollToSearchMatch`. Add `PaletteAction.FIND_IN_TERMINAL` with a
"Find in terminal" entry; selecting it opens the bar. Clear highlights on session switch and on
close.

- [ ] **Step 4: Run the app tests and compile**

Run: `./gradlew :app:testDebugUnitTest`

Expected: PASS, including `LayeringTest`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/search app/src/main/java/com/termux/app/ui/ShellHost.kt \
        app/src/main/java/com/termux/app/domain/palette/PaletteEntry.kt \
        app/src/main/java/com/termux/app/domain/palette/PaletteFilter.kt \
        app/src/main/res/values/strings.xml \
        app/src/main/java/com/termux/app/TermuxActivity.kt \
        app/src/test/java/com/termux/app/ui/search/SearchControllerTest.kt
git commit -S -m "Added(app): Add find-in-terminal bar"
```

---

### Task 5: Device check and gate

**Files:**
- Modify: `docs/ledger/manual-checks.md` (D-46)
- Modify: `docs/ledger/outstanding-work.md` (§2.6: search landed)

- [ ] **Step 1: Add D-46** with the device steps from spec §6.

- [ ] **Step 2: Update §2.6** and remove search from the deferred list.

- [ ] **Step 3: Run the gate**

Run: `./gradlew test lint assembleDebug`

Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add docs/ledger/manual-checks.md docs/ledger/outstanding-work.md
git commit -S -m "Changed(docs): Record terminal search and its device check"
```
