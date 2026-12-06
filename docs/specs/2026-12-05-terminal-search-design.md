# Terminal search — design

**Date:** 2026-12-05
**Phase:** JohNan engine integration, Phase 2, sub-project 3 of 4

## 1. Problem

The engine exposes `ScreenBuffer.search(query, SearchOptions)` and `validateSearchRegex`, but the
facade has no search method, the view has no highlight layer, and the app has no find UI. Searching
scrollback is impossible. This is a new capability, not a regression: the old Termux engine had no
search either.

## 2. Goals and non-goals

**Goals**

- Full find bar: query, match counter, next/previous with wrap, close, case / regex / whole-word
  toggles, regex validation message.
- Matches across scrollback and soft-wrapped rows, using the engine's logical-line search.
- Yellow highlight for matches, orange for the active match; active match scrolled into view.
- Keyboard: Enter next, Shift+Enter previous, Escape close.

**Non-goals**

- Replace-mode, search history, persistent queries.
- Search inside images or beyond what the engine indexes.
- Changing the extra-keys layout for search; the entry point is the command palette.

## 3. Facade API

```kotlin
data class SearchMatch(
    val startRow: Int, val startCol: Int,
    val endRow: Int, val endCol: Int,   // endCol exclusive
)

// TerminalBuffer
fun search(query: String, ignoreCase: Boolean, useRegex: Boolean, wholeWord: Boolean): List<SearchMatch>
fun validateSearchRegex(query: String): String?   // null = valid, otherwise the message

// TerminalEmulator
fun search(...): List<SearchMatch> = screen.search(...)
```

Rows are **absolute**: `0` is the oldest scrollback row. `TerminalBuffer` converts engine
`TerminalMatch` values directly; the engine already returns absolute rows and end-exclusive columns.

`TerminalView` gains:

- `setSearchHighlights(matches: List<SearchMatch>, activeIndex: Int)` — copies the list, stores it,
  invalidates.
- `clearSearchHighlights()`.
- `scrollToSearchMatch(match: SearchMatch)` — translates `startRow` to an external row
  (`startRow - screen.activeTranscriptRows`), clamps `topRow` so the row is visible (centered when
  possible), and invalidates.

`TerminalRenderer` draws highlights after the row loop and before `zIndex >= 0` images: a
translucent yellow rect for every visible match, orange for the active one, using the same absolute
→ viewport mapping as images. Highlight geometry lives in a pure helper
(`SearchHighlights.rectsFor(...)`) so it is JVM-testable.

## 4. App UI

New package `app/src/main/java/com/termux/app/ui/search/`:

- `SearchUiState` (visible, query, `ignoreCase`, `useRegex`, `wholeWord`, matches, activeIndex,
  regexError) and pure reducers (`nextMatch`, `previousMatch`, `withQuery`, `withOptions`,
  `withMatches`, `close`) with no Android imports.
- `SearchController` interface implemented by the activity bridge; the Compose UI only calls the
  interface, keeping `ui` free of service/activity imports (LayeringTest).
- `SearchBar` composable: outlined text field with autofocus, `n/m` counter (hidden for an empty
  query), Aa / `.*` / W toggle buttons, up/down buttons, close button, error text under the field.
  It is hosted in a focusable `Dialog` window: an in-place Compose overlay over the interop
  `AndroidView` received taps but never held text-field/IME focus.
- `ShellHost` hosts the bar inside its existing Compose overlay, above the terminal and below the
  sessions bar. Opening search pauses terminal IME? No: the text field owns the IME while visible;
  closing returns focus to the terminal.
- Entry point: new `PaletteAction.FIND_IN_TERMINAL` ("Find in terminal") in the command palette.
  `TermuxActivity` wires the controller to the current session's emulator, updates the view
  highlights, and scrolls to the active match; changing session or closing the bar clears them.

## 5. Behavior

- Empty query: no matches, counter hidden, highlights cleared.
- Invalid regex: `regexError` shown, zero matches, highlights cleared; toggling regex off clears the
  error.
- Query/option change re-runs search and selects match 0.
- Next/previous wrap (`(i + 1) % n`, `(i - 1 + n) % n`); with no matches the index is `-1`.
- Session output while the bar is open does not re-run search automatically; the next query or
  option change does. Next/previous walk the matches found by the last query. (Cheap and avoids
  re-searching on every PTY chunk.)

## 6. Testing

Facade (`terminal-emulator/src/test/.../SearchTest.kt`):

- case-sensitive vs insensitive, regex, whole word;
- match on a soft-wrapped line reports start/end on the correct absolute rows;
- match in scrollback after pushing rows out;
- empty query, no match, invalid regex returns empty (validation is separate);
- `validateSearchRegex` returns null for valid and a message for invalid patterns.

Pure UI/state (`app/src/test/.../ui/search/`): reducers for wrap, counter, close, regex error,
option toggles; no Android dependencies.

View (`terminal-view/src/test/.../SearchHighlightsTest.java`): absolute→viewport mapping, active
vs inactive colors, off-screen matches skipped.

Device `D-46`: open from palette, search text across scrollback, next/previous wrap, highlights,
regex error, close clears highlights, IME returns to terminal.

## 7. Risks

- Search cost is O(scrollback) per query; acceptable for an explicit find action, not run per chunk.
- Highlight drawing must not disturb the render band optimization; highlights invalidate the whole
  view when the set or active index changes.
- Existing LayeringTest forbids `ui` importing activity/service; the controller interface keeps the
  boundary honest.

## 8. Acceptance criteria

- `./gradlew test`, `lint`, `assembleDebug` green.
- Search finds text in scrollback and wrapped lines on device.
- No new public API in `:termux-shared`; package identity unchanged.
