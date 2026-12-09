# Engine colour-reset design

**Status:** proposed. **Decision owner:** maintainer, with an upstream request to JohNan.

## Problem

`TerminalEmulator.reloadColorScheme()` cannot ask the engine to forget its dynamic colours. The 1.2.0
facade exposes `TerminalScreenState.dynamicPaletteOverrides`, `dynamicForegroundRgb`,
`dynamicBackgroundRgb` and `dynamicCursorRgb` as read-only values, so the facade feeds OSC 104/110/
111/112 into the engine parser. That is correct while the parser is idle. If the shell's output is
mid-escape-sequence at that moment, the injected bytes are absorbed into that sequence and the reset
is lost; the code logs when it detects leftovers.

## Options

1. **Upstream API (preferred).** Ask JohNan for `TerminalCore.resetDynamicColors()` that clears the
   four override fields without the parser. Facade calls it, then `mColors.reset()`. No OSC
   injection, no parser-state coupling. Cost: upstream turnaround; blocked until 1.2.x.
2. **Parser-state guard.** Track whether the facade's last `processOutputSync` ended inside an escape
   sequence. The engine does not expose parser state, so this needs another upstream accessor — the
   same dependency as option 1 with less benefit.
3. **Defer the reset.** Mark the palette dirty and perform the OSC injection before the next output
   chunk is parsed, when the parser is at a known boundary. Removes the mid-sequence loss without an
   engine change; a background-only session may keep stale colours until it next writes.
4. **Facade-only reset.** Clear `mColors` and ignore the engine overrides. Rejected: the engine
   re-applies the overrides on the next chunk, which is exactly what the current log warns about.

## Recommendation

Option 3 now, option 1 upstream in parallel. Option 3 is implementable today: `append()` already
knows the chunk boundary, so a pending reset flag can be flushed at the start of the next `append`
and the visible state updated immediately (the renderer reads `mColors`, not the engine).

## Acceptance

- Changing the scheme while a shell is mid-escape-sequence leaves no override in the engine after the
  next output chunk.
- `ColorParityTest.reloadColorSchemeDropsEngineOverrides` keeps passing.
- A new test feeds an incomplete escape sequence, reloads, completes the sequence, and asserts the
  scheme colours are intact.
- If option 1 lands, option 3's flag becomes dead and is deleted in the same change.
