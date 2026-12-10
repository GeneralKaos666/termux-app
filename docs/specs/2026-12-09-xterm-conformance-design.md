# xterm conformance remainder

**Status:** **dropped 2026-12-09** by the maintainer; kept as a record, not planned. **Decision
owner:** maintainer.

## What is known

The WS6 compatibility audit (2026-10-25) cleared the facade boundary: the public
`com.termux.terminal.*` surface is backward-compatible and no gaps remain between the facade and the
1.2.0 engine. What is not done is a sequence-by-sequence conformance pass against xterm itself.

The engine is external (`io.github.johnan:terminal-core-android`), so a conformance gap splits three
ways:

1. **Facade gap** — the app passes the wrong bytes or drops a state update. Fixable here.
2. **Engine gap** — JohNan does not implement the sequence. Needs an upstream issue and a version
   bump, not a local patch (do not reintroduce the old in-house VT engine).
3. **Not applicable** — sequences the app deliberately does not support (for example graphics
   protocols it forwards to kitty handling).

## Proposed run

1. Extract the sequence list from `docs/` and the engine's own conformance notes; one row per
   sequence with expected cursor/attribute/screen effect.
2. For each row, write a facade test in `terminal-emulator/src/test` that drives
   `TerminalEmulator.append` and asserts through `TerminalBuffer.snapshotRow`/`getSelectedText`.
   Renderer-visible changes also get a `:terminal-view` test.
3. Classify each failure into the three buckets above; file the engine gaps upstream.
4. Only then write an implementation plan for the facade bucket.

## Acceptance for the run

- A table in this document with every sequence classified, no row without an owner.
- Facade tests for every bucket-1 sequence, failing before the fix.
- An upstream issue list for bucket 2, with the engine version each gap is confirmed against.
