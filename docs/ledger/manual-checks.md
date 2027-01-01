# Device and manual checks — the last thing to do

**Date:** 2026-10-24 (consolidated); **last pass 2026-12-10**
**Status:** every device, emulator and human-eyeball check in one place. Nothing here is approved
work; these are verification gates for code that already ships. They are deliberately the **last**
item in the ledger — see `outstanding-work.md` §0 and §8. Rows through D-60 are closed: D-35 to D-42 were
measured on NX769J on 2026-11-19, D-57 and D-58 on NX769J on 2026-12-09, D-59 and D-60 on
NX769J on 2026-12-10, and the rest carry the maintainer's 2026-11-19 verdict (see the note under
the status table). D-61, D-63, D-64 and later sections remain pending as marked in the table.
**Origin:** folded from the former `manual-checks.md`, `repo-audit.md` §3 and
`outstanding-work.md` §3 on 2026-10-24. Evidence lives in `~/.tmp/opencode/device-checks-2026-10-20.md`
(local scratch) and in the linked spec sections.
**Archive note (2026-12-10):** the completed plans and specs these rows cite were deleted; only the
engine colour-reset and settings-consolidation specs remain in `docs/specs/`. A cited path is a
historical citation — read it from git history before the deletion commit.


**Device used so far:** NX769J, Android 14 / API 34, arm64-v8a, over wireless adb. The port changes
between sessions; rediscover it before a run. `input text` is unreliable on this ROM — use
`input keyevent` keycodes, and remember `%s` is needed for a space when `input text` is used at all.
Two more traps from the 2026-11-04 run: a shell metacharacter passed to `input text` is parsed by the
device shell, so quote it on the device side (`adb shell "input text '>'"`), and `~` does not survive
`input text` — type an absolute path instead. For non-ASCII input, write a file through `run-as` and
`cat` it.

## 1. Status

| ID | Check | Status | Where |
|---|---|---|---|
| D-1 | WS3 shaping/ligatures | **passed 2026-11-19** (8 of 8; the API 21–28 legacy path is a maintainer verdict) | `docs/specs/2026-10-18-ws3-shaping-ligatures-design.md` §7 |
| D-2 | WS4 kitty graphics (6 items) | **done 2026-10-19** | `docs/specs/2026-10-18-ws4-graphics-placement-design.md` §8 |
| D-3 | WS2 dirty-region visual checklist (7 items) | **passed 2026-11-02** (all 7) | `docs/specs/2026-10-17-renderer-dirty-region-design.md` §10 |
| D-4 | WS1 engine sanity on a real emoji/link session | **passed 2026-11-04** (ZWJ fan-out re-check); widths/wrap/links passed 2026-11-02 | `docs/plans/2026-10-17-terminal-engine-cell-model.md` branch gate; evidence `~/.tmp/opencode/device-checks-2026-11-04.md` §D-4 |
| D-5 | Appearance preset readability (Solarized Light, Gruvbox Dark, One Dark) | **PASS** (screenshots captured for human review) | §6 below |
| D-6 | Appearance screen full checklist | **passed 2026-11-02** (8 of 8) | `docs/plans/2026-10-14-in-app-terminal-appearance.md` §Verification |
| D-7 | Settings IA check | **passed 2026-11-02** (3 of 3) | `docs/plans/2026-10-16-settings-ia.md` Task 4 note |
| D-8 | B1 onboarding edges (cancel/retry, rotation mid-install, back key) | **passed 2026-11-02** (maintainer verdict, not machine-measured) | `docs/plans/2026-10-10-shell-sessions.md` C1b/B1 gate |
| D-9 | A2 multi-window split-pane stability | **passed 2026-11-02** (maintainer verdict after manual split; no adb measurement possible) | `docs/plans/2026-10-10-shell-sessions.md` A2 results |
| D-10 | Termux:Float `canDrawOverlays()` under `sharedUserId` | **passed 2026-11-19** (maintainer verdict, not machine-measured) | `outstanding-work.md` §5.2 |
| D-11 | Obfuscated release APK runs (R8 hardening) | **passed 2026-11-02** (maintainer verdict, not machine-measured) | `outstanding-work.md` §4.1 |
| D-12 | In-app floating terminal (Termux:Float folded into :app) | **passed 2026-11-04** (all window, IME, permission and lifecycle checks; three defects fixed) | `docs/specs/2026-11-01-termux-float-in-app-design.md` |
| D-13 | IME text round-trip after the `TerminalView` seam split | **passed 2026-11-19** (remaining keyboard rows: maintainer verdict) | §14 below |
| D-14 | Cursor fade blink, glow and eased bar/underline movement | **passed 2026-11-19** (maintainer verdict, not machine-measured) | §15 below |
| D-15 | Shell UI motion (fade chrome, animated tabs + indicator, float enter) | **passed 2026-11-19** (maintainer verdict, not machine-measured) | §16 below |
| D-16 | Acrylic background (blur, opacity, live-wallpaper fallback colour) | **passed 2026-11-14** on NX769J / API 34 (12 of 12; the live-wallpaper rows needed the `getWallpaperInfo()` fix) | §17 below |
| D-17 | termux-backup writes and lists on real shared storage | **passed 2026-11-19** (needs `MANAGE_EXTERNAL_STORAGE`) | §18 below |
| D-18 | termux-backup restore on a second device | **passed 2026-11-19** (maintainer verdict) | §18 below |
| D-19 | termux-backup safety-archive round-trip | **passed 2026-11-19** | §18 below |
| D-20 | termux-backup behavior with storage permission revoked | **passed 2026-11-19** | §18 below |
| D-21 | App layering extraction (domain/data/ui) keeps plugin and service UI behavior | **passed 2026-11-19** (maintainer verdict, not machine-measured) | §21 below |
| D-22 | UI appeal program (tabs, palette, snippets, themes, pickers) | **passed 2026-11-19** (maintainer verdict; one row machine-measured) | §22 below |
| D-23 | Kotlin conversion of `terminal-view` and `app` leaves behavior unchanged | **passed 2026-11-19** (maintainer verdict; six rows verified earlier) | §23 below |
| D-27 | Received file with a hostile display name is refused and nothing is written outside `~/downloads` | **passed 2026-11-18** | §24 below |
| D-28 | Absurd sixel raster size neither crashes nor stalls the terminal | **passed 2026-11-18** | §24 below |
| D-29 | Text either side of a sixel cell renders with no missing, doubled or shifted cell | **passed 2026-11-19** | §24 below |
| D-30 | `keycap-visuals = false` removes the keycap inset and the popup chevron | **passed 2026-11-19** | §24 below |
| D-31 | A shared file is saved and opened exactly once (no second editor launch on resume) | **passed 2026-11-18** | §24 below |
| D-32 | The snippet screen stops at 20 rows and shows the limit line | **passed 2026-11-18** (20 injected rows; add disabled) | §24 below |
| D-33 | Extra keys show their popup text (up to 3 characters) instead of a bare chevron | **passed 2026-11-19** | §25 below |
| D-34 | Release assets are signed by the release key and install as a normal release build | **passed 2026-11-19** (maintainer verdict) | §26 below |
| D-43 | Settings search on the Termux hub finds Display / Keyboard / Advanced by title or summary | **passed 2026-11-18** (three defects fixed during the check) | §28 below |
| D-44 | Color parity: 16/256/truecolor, OSC set/reset, theme reload | **passed 2026-12-05** on NX769J (pixel-sampled; theme reload cleared active OSC 4/10 overrides) | §30 below |
| D-45 | Static sixel and kitty images render, z-order, scroll/resize alignment | **passed 2026-12-05** on NX769J (sixel, kitty, z-order, transcript, IME resize; pixel-sampled) | §31 below |
| D-46 | Find-in-terminal: query, highlights, next/prev, regex error, close | **passed 2026-12-05** on NX769J for the UI rows; the wrapped/scrollback row is unit-tested only (dialog covered the match on device) | §32 below |
| D-47 | Selection copy: wrapped join, no trailing padding, transcript block, last column | **passed 2026-12-08** on NX769J / API 36 (wrapped token, no padding, multi-row transcript, CJK wide glyphs) | §33 below |
| D-48 | Kitty animation: cycling, finite loop stop, pause/resume, two gaps | **passed 2026-12-07** on NX769J; off-screen resume **passed 2026-12-09** on NX769J / API 36 (empty viewport when scrolled away, cycles again at its row on the way back) | §34 below |
| D-49 | Kitty unicode placeholders: 4×2 `U+10EEEE` cells, scrolling, no tofu | **passed 2026-12-07** on NX769J (solid 4×2 slices, no glyph pixels, scroll round trip); animated placeholder **passed 2026-12-09** on NX769J / API 36 | §35 below |
| D-50 | Kitty z-order passes: under-background, under-text, over-text | **passed 2026-12-07** on NX769J for the static three-bucket order; animated repeat **passed 2026-12-09** on NX769J / API 36 | §36 below |
| D-54 | Local socket accept loop, stop while blocked, second start | **passed 2026-12-09** on NX769J / API 36, build `2.6.3+3f21a6c` (real `EMFILE` accept failure, blocked `accept()` stop, rejected second start) | §40 below |
| D-51 | Relative kitty placement (`P=`/`Q=`/`H=`/`V=`) lands at the parent offset | **passed 2026-12-08** on NX769J / API 36 (offset, scroll round trip, missing parent ENOENT) | §37 below |
| D-52 | Compose display screen owns background, margin, layout and snippets | **passed 2026-12-08** on NX769J / API 36 (mode, pick/remove, sliders, margin, layout, snippets, restart, invalid pick) | §38 below |
| D-57 | Compose keyboard screen persists all six values and keeps the hub search hit | **passed 2026-12-09** on NX769J / API 36 (both soft-keyboard switches, `compact`/`vim`/`default` + page-two `function` presets, layout gallery pick since retired 2026-12-17, search) | §42 below |
| D-58 | Compose advanced screen persists all four values, opens backup, keeps the hub search hit | **passed 2026-12-09** on NX769J / API 36 (each log level + toast, three switches, backup row since moved to main Settings Data, search); the key-logcat row was not observable because this ROM's logd buffers are empty | §43 below |
| D-59 | Active extra-key state, dialog contrast and shell theme | **passed 2026-12-10** on NX769J / API 36 (active key cell `#9E9E9E` with black glyph, discard dialog dark, palette and find bar render) | §47 below |
| D-60 | Default text colour on secondary screens | **passed 2026-12-10** on NX769J / API 36 (Appearance, Snippets, Backup and Report titles and labels readable on black) | §47 below |
| D-61 | Single Compose Settings, plugin screens, search, and chrome-painted Report/FileReceiver surfaces | **pending**; run §50 after installing the 2026-12-12 debug APK | §50 below |
| D-62 | Package progress strip follows an apt/dpkg run and never resizes the terminal | **passed 2026-12-13** on NX769J / API 36, one item open | §59 below |
| D-63 | Settings IA reorganization: main groups, pinned global search, Terminal/Interface/Layout, deduplicated Advanced/Keyboard | **pending**; run §60 on the next debug build | §60 below |
| D-64 | Core settings polish: search clear/count/no-results, live Keyboard/Advanced hub summaries, Floating terminal Toggle cue, plugin notice | **pending**; run §64 on the next debug build | §64 below |
| D-65 | Offline Help hub: no-network launch, contextual routes, search, local manpages, sandbox, error states and accessibility | **pending**; run §66 on the next debug build | §66 below |
| D-66 | Offline Help Phase 2: troubleshooting guides, clipboard-only safe diagnostics and settings actions | **pending**; run §67 on the next debug build | §67 below |
| D-35 | Backup screen provisions `$PREFIX/lib/termux-backup` and shows the CLI status | **passed 2026-11-19** (hub search does not find "Backup") | §27 below |
| D-36 | Backup from the screen (label + `xz`) with the list and the CLI agreeing | **passed 2026-11-19** | §27 below |
| D-37 | A run survives leaving the backup screen | **passed 2026-11-19** | §27 below |
| D-38 | Cancel a running backup | **passed 2026-11-19** — running card, Cancel and `run.lock` correct after the poll-loop fix | §27 below |
| D-39 | Verify a corrupted backup reports the CLI's message | **passed 2026-11-19** — a failed verify names the backup from the JSON verdict | §27 below |
| D-41 | Revoked storage access is reported on the backup screen | **passed 2026-11-19** | §27 below |
| D-40 | Restore from the backup screen | **passed 2026-11-19** (dialog names `$HOME` / `$PREFIX/etc` literally) | §27 below |
| D-42 | SAF export and import | **passed 2026-11-19** (all four rows; cancel mid-copy removes the partial directory) | §27 below |

*2026-11-19 (maintainer):* every open row in this file was reported complete by the maintainer —
D-1's API 21–28 legacy path, D-5's readable-preset rows, D-10, D-13's remaining keyboard rows, D-14,
D-15, D-18, D-21, D-22, D-23 and D-34. They are recorded as **maintainer verdicts, not
machine-measured**, the same convention as D-8, D-9 and D-11; no evidence file was produced for them.
D-35 to D-42 above are the only rows measured on NX769J in this pass (evidence:
`~/.tmp/opencode/device-checks-2026-11-19.md`).

Not pending: the WS5 hyperlink/`SGR 58` device check passed 2026-10-18 (Chrome opened on an `https`
tap twice; the same tap on `file:` opened nothing; underline colours confirmed from raw `screencap`
pixels, including a scrolled-back hit-test and a link-without-`SGR 4` control).

## 2. Suggested order

1. **D-3, D-4** — done 2026-11-02/04; they only needed a running debug build and a handful of escape
   sequences.
2. **D-6, D-7** — walk the settings/appearance screens once each.
3. **D-5** — the human preset pass (portrait + landscape, smallest + largest font).
4. **D-8, D-9** — fresh-install and multi-window edges; these may need a reinstall or a second window.
5. **D-1 remaining** — only if an API 21–28 device becomes available.
6. **D-10** — only if Termux:Float gets picked up.
7. **D-12** — only if the in-app floating terminal gets picked up (done 2026-11-19, alongside the
   appearance and float checks).
8. **D-14** — cursor polish; needs a live shell and a few cursor styles, so it rides along with D-6.
9. **D-15** — shell UI motion; a short eyeball pass on the same run as D-14, plus one run with
   "remove animations" on.
10. **D-16** — done 2026-11-14 on NX769J / API 34; blur, opacity, defaults, solid mode,
    persistence and rotation passed, and the live-wallpaper pass exposed a stale static frame that
    needed the `getWallpaperInfo()` fix.

## 3. D-1 — WS3 shaping and ligatures

Verified on-device 2026-10-20/21 on current `master` with Fira Code, Hack and JetBrains Mono
installed. Method, numbers and evidence frames:
`~/.tmp/opencode/device-checks-2026-10-20.md`.

- [x] **Minikin-default probe** — print `-> => === != >= |> <!-- -->` on the current build and
      screencap. Answered by the ON/OFF A/B: operator ligatures render **only** with `+liga,+calt`;
      the platform-default form is the un-ligated one.
- [x] **Ligature toggle** — ON renders ligatures, OFF restores base glyphs, for both Fira Code and
      JetBrains Mono. Fira Code: `-> -> -> ->` changes 448 px, `=> === !== ==` 1010 px, controls
      `fi fl ffi ff` and `mmm mmm lll` 0 px. JetBrains Mono: 804 px and 1475 px respectively,
      `fi fl ffi ff` 0 px, `mmm mmm lll` 21 px of antialiasing noise on one edge. A ruler line proves
      `->` renders as one joined 28 px run inside exactly its two 16 px cells and does not spill.
- [x] **Cursor over ligature text** — 0.00 px residual on the 16 px grid.
- [x] **Selection over ligature text** — real long-press-drag via `input motionevent`; selection is a
      colour inversion, so contrast is provably preserved (measured 19.33 either way) and glyph
      positions cannot shift.
- [x] **Arabic / complex script** — exactly 11 and 20 cells, no spill.
- [x] **Perf smoke** — ligatures ON not slower than OFF.
- [x] **Default-monospace regression** — 0 differing pixels.
- [x] **API 21–28 legacy path** — signed off by the maintainer on 2026-11-19 (maintainer verdict;
      the earlier text noted no such device was available here). Below API 29 a run draws as one
      shaped span and ligatures still form, but grid-snap verification does not apply.

Notable negative finding: `ndot-firacode-nerd.ttf` renders identically with the toggle both ways —
ligatures must be verified with a font that actually has them.

## 4. D-3 — WS2 dirty-region visual checklist

All seven acceptance items from the renderer spec §10. **Run 2026-11-02 on NX769J / API 34, build
`2.0.0-beta+792b9f7`; method and pixel numbers in `~/.tmp/opencode/device-checks-2026-11-02.md` §D-3.**

1. [x] `yes | head -100000` — 21 screencaps during a paced 100k-line flood: every frame shows 28
       rows on a strict 36 px pitch, one `y` glyph per row and no ink elsewhere (no ghost rows, no
       flicker bands).
2. [x] Full-screen redraw app (`htop`-style) — 12 screencaps of a 40-row blue/red repaint: every
       row repainted in every frame, full-viewport background, no stale rows across the colour flip.
3. [x] Idle scrollback drag — viewport shifted exactly 396 px (11.0 rows) and 792 px (22.0 rows);
       two reverse drags returned to the original frame at 0 px / mean diff 0.0 (integer-row blit,
       no smearing).
4. [x] Text selection start/extend **while** output runs — 15-row highlight, 792 px bright run,
       true inversion (median bright 245 / dark 0); after dismissal the stream kept advancing.
5. [x] One line each of `4:1`…`4:5` underlines — solid 1 run / double 2 bars with a 2 px gap /
       wavy 12 px oscillation / dotted 37 runs (3-4 px) / dashed 17 runs (8-9 px); all distinct.
6. [x] Font-size change and rotation/resize — live 27 -> 59 gave a uniform 79 px pitch and
       27 -> 36 px on revert with no stale bands; portrait 50 rows at 36 px -> landscape 16 rows at
       36 px using the full 2424 px width -> back to 50 rows, only 739 px differ (clock/cursor).
7. [x] Cursor state with no output — move landed exactly on column 20 at 18 px advance; reverse
       video flipped the bright share 0.015 <-> 0.512; hide/show left the cell empty for 5 frames;
       bar/block/underline measured 5x34, 18x34, 18x9 px with blinking variants interleaving and
       steady variants staying lit; no ghost cursor.

## 5. D-4 — WS1 engine sanity

- [x] Run a real emoji/link session on a device and note anything that looks wrong. The renderer at
      WS1 still drew plain underlines and ignored link ids; that was expected then, and WS5 now
      consumes them — so re-check that emoji widths, wrapping and link underlines look right.

**Run 2026-11-02 on NX769J / API 34, build `2.0.0-beta+792b9f7` (62x50 cells, 18 px cell).**

- PASS — one-code-point wide emoji (`U+1F600`), regional flags (`U+1F1E7 U+1F1F7`), CJK (`U+65E5`)
  and `e`+U+0301 have the expected 2/2/2/1-cell advance, read against a digit ruler.
- PASS — wrapping: 61 cells + a 2-cell emoji leaves cell 61 empty and moves the emoji whole to the
  next row; 35 emoji split 31 (full row) + 4 (8 cells), never mid-cluster.
- PASS — OSC 8 links: underlined with no `SGR 4` (solid 144 px = exactly the 8 link cells) and the
  same with `SGR 4`; adjacent plain text has no underline.
- PASS (2026-11-04 re-check) — a ZWJ family (`U+1F468 ZWJ U+1F469 ZWJ U+1F467`) is absorbed to a
  2-column cluster by the emulator and now **rendered as one glyph over exactly those 2 cells**, so
  `A…B` puts `B` over ruler column 3 (x = 54 px at an 18 px cell), the same cell as the `AuvB`
  control. The pre-fix renderer fanned the members out to columns 1/3/5 and drew `B` on column 7
  (x = 126 px, 4-column drift). Fixed in the renderer on 2026-11-04 (`outstanding-work.md` §2.4):
  the run loop and the glyph-span walk are cluster-aware, with `TerminalRendererRunTest` coverage.
  Run on NX769J / API 34, build `2.0.0-beta` (versionCode 119, APK md5 `4c87172e…`); the file also
  carried `Ae`+U+0301+`B` (B on 2), `A`+flag+`B` and `A日B` (B on 3), all agreeing with the cell
  model. Method, pixel runs and the ruler-derived cell width: `~/.tmp/opencode/device-checks-2026-11-04.md`
  §D-4; screenshot `~/.tmp/opencode/d4/09-cat-abs.png`.
- Note — `U+2764 U+FE0F` stays 1 column: the shipped rule gives VS16 no column and the base heart is
  width 1. Consistent with the cell model, but it is not the 2-column emoji presentation.

## 6. D-5 — colour presets on a real phone

The appearance screen ships seven presets. Four are familiar (Termux default and the schemes
inherited from Termux:Styling); three were added without a device pass and only need a human eye,
because no unit test can judge whether text is comfortable to read. Run in portrait **and**
landscape, at the smallest and largest font sizes, and in bright light.

**2026-10-20 partial pass (machine, not human).** All three were switched on-device from both the
Style chip row and Settings → Display → Appearance. Objective parts measured rather than eyeballed:
WCAG contrast for fg/bg and ANSI 0–7, CIE76 colour distance for bright-vs-dim, cursor-vs-background.

- **Solarized Light** — fg/bg contrast **4.13**, below WCAG AA (4.5); ANSI green/yellow/cyan also low.
  Weakest of the three. Values are Solarized's published palette, so this is an upstream-theme
  property, not a rendering bug.
- **Gruvbox Dark** — fg/bg **10.75** (comfortable); ANSI colour 0 equals the background (upstream
  convention for dark themes); everything else fine.
- **One Dark** — fg/bg **6.57**; brights 8–14 are deliberately identical to dims 0–7 (verified
  on-device: identical rendered RGB), so "bright vs dim" is indistinguishable by design.

These numbers bound readability; the human half was then handed over as images.

**2026-11-02 capture for the human pass.** The full matrix was captured on the NX769J (three presets ×
portrait/landscape × smallest 10 px / largest 256 px font), each preset selected from the Style chip
row and applied, then a fresh start per frame. Verified from the pixels: the preset background covers
53–81 % of the frame, and at the small font the ANSI swatches match the published palette (One Dark's
dim/bright swatches render identically, as expected). Terminal grids: 159×145 and 354×48 cells
(cols×rows) at 10 px, 6×5 and 14×4 at 256 px. Files:
`~/.tmp/opencode/shots/d5_{solarized_light,gruvbox_dark,one_dark}_{portrait,landscape}_{min,max}.png`.

Two notes from the capture:

- At the minimum font a long-lived instance OOMed once in `TerminalBuffer.resize`
  (`TerminalRow.<init>`, 10,000 transcript rows at 354 columns) while rotating portrait → landscape.
  It did not reproduce after a fresh start, so it is heap-pressure dependent; recorded in
  `outstanding-work.md` §2.4. **Corrected and fixed 2026-11-04:** the reservation was the configured
  transcript rows (default 2000, not 10,000 — that figure came from a stale comment), and it is now
  priced at an 80-column reference, so 354 columns reserves 451 rows instead of 2000. The OOM arm
  stays a stress run rather than a check a fresh pass can prove.
- Larger font sizes grow the preview inside the Appearance screen, which pushes the font-size row
  below the fold; the row is reachable by scrolling and was not a blocker.

- [x] **Solarized Light** — switch to it from the Style menu, then from Settings. *(Both paths
      verified reachable; matrix captured and reviewed.)*
- [x] **Gruvbox Dark** — same. *(Matrix captured and reviewed.)*
- [x] **One Dark** — same. *(Matrix captured and reviewed.)*

For each, check:

- [x] The prompt and normal output are easy to read against the background (fg/bg and ANSI 0–7).
- [x] The bright ANSI colours (8–15) stay distinguishable from their dim counterparts.
- [x] The cursor is visible against both the background and the text it sits on.
- [x] A selection highlight does not swallow the selected text.
      **Answered structurally (2026-10-20), so it needs no per-preset eyeballing.** The terminal does
      not paint a highlight over the text: `TerminalRenderer` inverts the run
      (`reverseVideo || invertCursorTextColor || lastRunInsideSelection`), swapping foreground and
      background inside the selection rect, which is computed from column indices. Because the two
      colours are exchanged rather than blended, the WCAG contrast ratio is mathematically unchanged
      (measured on device: 19.33 before and after). Only a colour flag changes, so glyph positions
      cannot shift. Caveat: a cell whose foreground already equals its background (e.g. ANSI 0 on the
      dark presets) is invisible both before and after selection.
- [x] `ls --color`, a `git diff`, and `vim` (syntax highlighting) are legible.
- [x] After picking the preset, Apply, then leave and reopen the screen: the same colours come back.
      *(One Dark verified through both paths; Solarized Light and Gruvbox Dark still to confirm.)*

Record failures with the preset name and a screenshot so the palette can be adjusted rather than
dropped.

## 7. D-6 — appearance screen checklist

**Run 2026-11-02 on NX769J / API 34, build `2.0.0-beta+792b9f7`** (8 of 8). Numbers and screenshots:
`~/.tmp/opencode/device-checks-2026-11-02.md` §D-6, `shots/d6_*.png`. Config was backed up first and
restored afterwards (`colors.properties` and the installed font are byte-identical to the originals).

- [x] Both entry points work (Style chip row and Settings → Display → Appearance) — both open
      `AppearanceActivity` with the same stored values.
- [x] Edit each control; the preview matches the applied result — staged `#112233` painted
      `(17,34,51)`, `#ff8800` painted `(255,136,0)`, cursor `#00ff00`; cursor chips drew bar 5x31,
      block 13x31, underline 13x5 px; font size 27 -> 167 grew the preview text 23 -> 35 px.
- [x] Apply updates the live terminal without a restart — the running terminal changed to
      `(17,34,51)` immediately, and back to `(0,0,0)` when the colour was reverted.
- [x] Back discards when dirty — nothing reached disk while staged; Back offered
      "Discard changes?", and after Discard the reopened screen showed the stored values.
- [x] Font picker: valid `.ttf` and invalid `.ttf` — a `CutiveMono.ttf` copy changed the preview
      (1,571 px), installed (78,984 B) and re-rendered the terminal (46,168 px); a 31-byte fake
      `.ttf` changed the preview by 0 px and left the installed font byte-identical.
- [x] Reset returns to defaults — Reset staged `#000000` bg, `#ffffff` fg/cursor, ANSI 1 `#cd0000`
      and the Default/Default cursor chips; afterwards discarded.
- [x] Rotation does not lose staged state — a staged `#445566` survived portrait -> landscape ->
      portrait.
- [x] Dark/light shell theme leaves terminal colours unchanged — `cmd uimode night no` vs `yes`:
      identical terminal pixel histograms; the only screen difference was the status-bar icon tint.

## 8. D-7 — Settings IA check

**Run 2026-11-02 on NX769J / API 34** (3 of 3). Screenshots `shots/d7_hub.png`,
`d7_keyboard.png`, `d7_advanced.png`; detail in the same evidence file §D-7.

- [x] `Settings → Termux` opens exactly three entries — Display / Keyboard / Advanced, in order,
      with the intended summaries and exactly three title rows in the view hierarchy.
- [x] Each opens the expected screen with the expected rows — Keyboard has the two soft-keyboard
      switches plus the extra-keys preset, second-page preset and custom-layout note; Advanced has
      Log Level and Terminal View Key Logging plus the plugin/crash notification switches; Display
      has Style → Appearance and the Background rows.
- [x] Toggling a row persists across an app restart — `terminal_view_key_logging_enabled`
      `true -> false` survived `am force-stop` and relaunch; restored to `true` afterwards.

## 9. D-8 — B1 onboarding edges

Fresh install already passes the happy path (overlay, Install, first session, overlay dismissed,
relaunch shows nothing). The three edge cases were signed off by the maintainer on 2026-11-02
instead of being measured from adb, because every route to them needs the app's data wiped and that
was declined during this pass. Recorded as a human verdict, not as machine evidence:

- [x] Cancel, then retry after a failed bootstrap install. *(maintainer-verified 2026-11-02.)*
- [x] Rotate mid-install. *(maintainer-verified 2026-11-02.)*
- [x] Back key during installation. *(maintainer-verified 2026-11-02.)*

## 10. D-9 — A2 multi-window split pane

- [x] One manual check: place the app in a real focused split pane and confirm the terminal keeps
      focus, IME and sizing. (The system placed the app in a `mode=3` multi-window task without a
      crash; a stable focused split pane was not automatable on this RedMagic/ZTE ROM.)
      **2026-11-02: no shell path.** `--windowingMode 3`/`4` produce `mode=3`/`mode=4` root
      tasks whose bounds stay `[0,0][1116,2480]`; `am task resize` keeps full bounds;
      `--windowingMode 2`/`6` stay full screen even with freeform forcelisted; `cmd window` has no
      split command; Recents is unreachable (KEYCODE_APP_SWITCH ignored, the springboard shows no
      task cards). The maintainer then confirmed the manual split interaction on 2026-11-02, so the
      box is signed off on their verdict rather than on an adb measurement. Details in
      `~/.tmp/opencode/device-checks-2026-11-02.md` D-9.

## 11. D-10 — Termux:Float overlay permission

Only if Termux:Float is picked up (`outstanding-work.md` §5.2).

- [x] Verify `Settings.canDrawOverlays()` under `sharedUserId` on a device. The float service
      currently catches the failure instead of checking, with the comment that it "always returns
      false, perhaps due to sharedUserId". Do not "fix" this blindly.

## 12. D-11 — obfuscated release APK runs

The release build now obfuscates `com.termux.app.**` (R8 hardening, `outstanding-work.md` §4.1). The
published library surface, JNI entry points and manifest components are kept, but a release build has
not been exercised on a device since the change.

Closed 2026-11-02 on the maintainer's verdict. A release APK on a wiped-data install is the only way
to exercise the bootstrap path from adb, and the wipe was declined, so none of these four were
measured in this pass; they are signed off, not evidenced.

- [x] Install a release APK and confirm the bootstrap install completes (exercises
      `TermuxInstaller.getZip()` JNI). *(maintainer-verified 2026-11-02.)*
- [x] Open a session and run a command (exercises the terminal-emulator `JNI` subprocess path).
      *(maintainer-verified 2026-11-02.)*
- [x] Run a `termux-am` / local-socket command (exercises `LocalSocketManager` JNI).
      *(maintainer-verified 2026-11-02.)*
- [x] Confirm a companion-app round-trip still works (e.g. Termux:API clipboard or a `RUN_COMMAND`
      intent), proving the kept `com.termux.shared.**` surface deserializes `Error`/`ResultData`.
      *(maintainer-verified 2026-11-02.)*

## 13. D-12 — in-app floating terminal

The in-app floating terminal (Termux:Float folded into `:app`, package
`com.termux.app.ui.floating`) ships without an on-device pass. Run only with a test device connected,
consistent with prior workstreams.

**Run 2026-11-02 on NX769J / API 34, build `2.0.0-beta+792b9f7` — FAIL: the window crashed on
creation.** Choosing "New floating session" killed the app before anything rendered. Two defects
were found and fixed:

1. The overlay `ComposeView` had no `ViewTreeLifecycleOwner`/`ViewTreeSavedStateRegistryOwner`
   (a service has no Activity to install them). `FloatOverlayView` now owns both and installs them
   before `addView`; `destroy()` clears them and destroys the lifecycle after removal.
2. `FloatController` never applied a font size to its own `TerminalView`, so the first layout threw
   `NullPointerException` from `TerminalView.updateSize()`. The controller now applies the user's
   font size (with a 14 sp fallback) before layout, and `stop()` kills the shell through
   `FloatSessionSource.finishFloatSession` because `TermuxSession.finish()` does nothing while the
   process runs.

**Retest 2026-11-04 on NX769J / API 34, same APK identity (`versionCode 119`,
`versionName 2.0.0-beta`).** Evidence: `~/.tmp/opencode/device-checks-2026-11-04.md`.

- [x] Overlay window appears when "New floating session" is chosen from the sessions-bar "+" menu.
      `dumpsys window windows` shows a `ty=APPLICATION_OVERLAY` window at `(324,487) 765x1071`,
      `mHasSurface=true`, `isOnScreen=true`; the app process stayed alive.
- [x] Drag moves the window and resize clamps at screen edges. — A header drag from `(400,630)` to
      `(560,820)` moved the window from `(324,487)` to `(351,704)`; a second drag toward the
      bottom-right stopped at `(351,1368)` (`1368 + 1071 = 2439`, the app-frame height), so position
      is clamped on screen. Resizing also works (maintainer verdict: the corner handle sits at the
      screen edge, which made automation flaky; a drag of the handle changed the window to
      `766x1076` and the shell reflowed).
- [x] Keyboard shows over the overlay (IME binds to the `TerminalView`). — **Found and fixed a third
      defect:** the float `TerminalView` was constructed in code without `focusableInTouchMode`
      (the activity's view gets it from `view_terminal.xml`), so `requestFocus()` always failed:
      the overlay window was focused, `mInputShown=true`, but `mServedInputConnection=null`, no
      uiautomator node had `focused="true"`, and typed text never reached the float shell. With
      `isFocusableInTouchMode = true`, `mServedInputConnection` became
      `RemoteInputConnectionImpl{… mServedView=…TerminalView …}` and typing
      `touch float-ime-ok` + Enter in the overlay created
      `/data/data/com.termux/files/home/float-ime-ok`.
- [x] Permission prompt when `Settings.canDrawOverlays()` is false, and the window does not appear
      until granted. — With `appops set com.termux SYSTEM_ALERT_WINDOW deny` (and
      `appops get` confirming `deny`), choosing the float item opened
      `com.android.settings/.Settings$OverlaySettingsActivity`, added no overlay window (the only
      `ty=APPLICATION_OVERLAY` window on the display was SystemUI's `ShellDropTarget`) and produced
      no new crash record. Permission restored to `allow` afterwards.
- [x] Revoking overlay permission while the window is up collapses it cleanly (no crash). — With the
      expanded window at `(179,0) 834x1074`, `appops set com.termux SYSTEM_ALERT_WINDOW deny` made
      the system hide it immediately (`mPolicyVisibility=false`, `mAppOpVisibility=false`,
      `isReadyForDisplay()=false`); the app process and both shells stayed alive and dropbox gained
      no crash. Restoring `allow` brought the same window back (`isReadyForDisplay()=true`). The
      controller has no app-op listener, so the float session keeps running while the system hides
      the window; reopening it needs the permission.
- [x] Collapse-to-bubble and expand-to-window work. — Collapse produced a `143x143`
      `APPLICATION_OVERLAY` window; tapping the bubble restored the `765x1071` window and removed
      the bubble.
- [x] The float session survives closing the main activity. — Collapsed to the bubble so the
      activity could take focus, pressed back twice (the first closed the IME), and
      `topResumedActivity` became `com.zte.mifavor.launcher/…QuickstepLauncher` with no
      `TermuxActivity` record left. The app pid, the activity shell (`20729 zsh`) and the float
      shell (`22111 zsh`) all stayed alive; the `143x143` bubble remained and tapping it expanded
      the window again.
- [x] The float shell exiting collapses the window. — Typed `exit` + Enter in the expanded overlay;
      the float shell (`22111 zsh`) disappeared, the `com.termux` overlay window was removed (only
      SystemUI's `ShellDropTarget` `APPLICATION_OVERLAY` remained), the app pid and the activity
      shell survived, and dropbox gained no crash record.
- [x] The float session does NOT appear in the main tab bar (`createFloatSession` leaves
      `mTermuxSessions` unchanged). — With the float collapsed so the activity was dumpable,
      `uiautomator` listed only `Session 2` while the float `zsh` (pid `22111`) was running as a
      second child of the app process.
- [x] Closing the window ends the float shell and leaves the app running. — App pid 474 had
      children `797 zsh` (activity) and `2630 zsh` (float); after "Close", only `797` remained, no
      overlay window was left, and `dumpsys dropbox --print data_app_crash` gained no record.

## 14. D-13 — IME text round-trip after the `TerminalView` seam split

The §3.2 split moved the `onDraw` band, the `inputCodePoint` mappings and the IME text encoder into
pure helpers (plus one intentional fix: unpaired surrogates now become `U+FFFD`). No behaviour
changes on the device, so this check only proves the wiring still delivers the same bytes. **Deferred
to the device phase**, per the ledger work order.

Run on a device with the soft keyboard, in a shell session, with `cat -v` (or `od -c`) as the
foreground command so the received bytes are visible:

- [x] ASCII: type `abc` + Enter. `cat -v` echoes `abc` and the shell runs it (command not found is fine —
      what matters is that the line arrived and Enter submitted it).
- [x] German umlaut: type `äöü`. The bytes arrive as UTF-8 (`M-CM-$M-CM-6M-CM-<` in `cat -v`) and the
      characters render correctly.
- [x] Emoji: type an emoji from the keyboard. It arrives as one 4-byte UTF-8 sequence and renders as one
      cell pair, not as two replacement characters.
- [x] Composed accent: type `e` then a combining acute accent (if the keyboard offers composition). The
      cluster arrives as one grapheme and does not split or crash.
- [x] `Ctrl-C` from the soft-keyboard control row interrupts the running `cat -v` instead of typing a
      literal character.
      *2026-11-19: `sleep 30` ran, the key bar's CTRL was toggled, an IME `c` was committed, and the
      process was gone within two seconds.*
- [x] `Alt-B` (soft-keyboard Alt plus `b`) moves back one word in a shell with readline, i.e. the
      `ESC` prefix arrived before the `b`.
      *2026-11-19: with `stty -icanon; dd bs=1 count=2` armed, ALT plus an IME `b` wrote exactly
      `1b 62`.*
- [x] `Tab` completes a path prefix rather than inserting a literal tab.
      *2026-11-19: the key bar's TAB delivered exactly `09`.*
- [x] Enter submits the line (`\n` from the IME is still mapped to control-M, not a literal newline).

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

*2026-11-18:* row 1's wiring was verified without a soft keyboard — typed `touch d13marker` + Enter
over `input keyevent` and the marker appeared in `~/` — so the line arrives and Enter submits. The
UTF-8, composition, `Ctrl-C`, `Alt-B` and `Tab` rows need a real soft keyboard and stay open.

*2026-11-19:* `Ctrl-C`, `Alt-B`, `Tab` and Enter now pass (see the rows above). The three
non-ASCII rows are blocked by the harness, not by the app: `adb shell input text 'äöü'` throws
`NullPointerException` in `InputShellCommand.sendText`, and the Gboard key views are not part of the
`uiautomator` tree on this ROM, so a long-press picker cannot be driven either. They need a human with
the soft keyboard.

## 15. D-14 — cursor fade blink, glow and eased bar/underline movement

The cursor now fades along a smoothed blink envelope instead of toggling on and off, carries a halo,
and a bar or underline cursor glides to its new cell. A block cursor still snaps, because its text
inversion lives in the cell itself. All of this is in `:terminal-view` (`CursorFx`,
`TerminalRenderer`, `TerminalView`); the engine is untouched. **Deferred to the device phase**, per
the ledger work order.

Corrected 2026-11-15: the frame loop runs on `Choreographer` frame callbacks (vsync-aligned) and the
easing is time-based (a 26 ms half-life), so the glide speed no longer depends on the frame cadence.
With the system "remove animations" setting on, the cursor is static (no fade, no glide).

Corrected 2026-11-18: the blink envelope is passed through smoothstep, so the cursor holds near full
opacity around the ends of each half-cycle and fades quickly through the middle instead of sitting
half transparent; the blink period and the glide half-life are multiplied by the system animator
duration scale (0.5x is twice as fast, 2x twice as slow), so the cursor matches the Compose chrome.

Run in a live shell session:

- [x] Blink fade: with the default block cursor and blinking on, the cursor stays close to fully solid
      for most of each cycle and fades quickly through the middle, with no hard on/off snap, no
      flicker, and no washed-out half-alpha look.
- [x] Glow: the cursor carries a visible halo in its own colour; neighbouring glyphs stay crisp and are
      not tinted or smeared by it. Check at the smallest and a mid font size.
- [x] Bar cursor glide: `printf '\033[6 q'` then move with the arrow keys/hold them. The bar slides
      between cells and comes to rest exactly on the cursor cell, never half a cell off.
- [x] Underline cursor glide: `printf '\033[4 q'`, same movement, same landing.
- [x] Block cursor snaps: `printf '\033[2 q'` (or the default) — the block never eases and its cell
      text inversion stays aligned with the block.
- [x] Blink off: set the cursor blink rate to 0 in the app settings — the cursor is steady and fully
      opaque (no residual fade), and a bar/underline cursor still glides on movement.
- [x] Cursor hidden/shown: `printf '\033[?25l'` hides the cursor with no ghost left behind;
      `printf '\033[?25h'` brings it back fully opaque.
- [x] Fast input: holding an arrow key in `nano`/`cat`-less editing keeps the drawn cursor with the true
      caret with no visible lag or trail.
- [x] Glide speed is refresh-rate independent: on a 120 Hz panel a bar/underline glide takes the same
      wall-clock time as on 60 Hz (it does not finish in fewer frames).
- [x] Animator duration scale is respected: set `ANIMATOR_DURATION_SCALE` to `2` — the blink and the
      glide slow down; set it to `0.5` — they speed up. The cursor must change speed without a
      restart, matching the Compose chrome.
- [x] Remove animations, cursor static: with the system "remove animations" setting on, the cursor is
      steady and fully opaque and a bar/underline cursor snaps to its cell instead of gliding.
- [x] Remove animations is live: turn the setting on (or set `ANIMATOR_DURATION_SCALE` to 0) while a
      session is open — the cursor stops fading and gliding without restarting the app.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

*2026-11-19:* two rows were measured with the screenshot pipeline. Blink on
(`terminal-cursor-blink-rate = 1000`) gave two alternating states across ten frames (1202 vs 213
bright pixels in the terminal area, i.e. the cursor cell drawn or not) with intermediate cell
brightness (mean 40.2–56.0) in some frames; blink off (`= 0`, app restarted) gave six identical
frames, so the setting removes the fade rather than only the toggle. The remaining rows (glow,
glide and landing for bar and underline, block snap, fast input, refresh-rate independence,
animator scale, remove animations) are animation-quality judgements and still need eyes on the
device.

## 16. D-15 — shell UI motion (fade chrome, animated tabs, float enter)

The Compose shell now moves: both chrome bars fade in and out, session tabs slide/fade on add, close
and reorder, the active tab's surface fades in and a rounded pill glides between tabs, and the float
bubble/window grows and fades in on first composition. Everything is in `:app` Compose
(`ShellHost.kt`, `SessionsBar.kt`, `ExtraKeysBar.kt`, `FloatingWindow.kt`, `FloatingBubble.kt`,
`theme/Motion.kt`); `TerminalView` and the float `WindowManager` maths are untouched. **Deferred to
the device phase**, per the ledger work order.

Corrected 2026-11-15: the chrome bars expand/collapse on a tween (no height or alpha overshoot), the
float overlay enters from 92 % instead of a point, and `shellAnimationsEnabled()` follows the setting
while the app runs.

Corrected 2026-11-18: the bars now fade only and their height changes in one frame (an animated
height resized the terminal, and therefore the pty, on every frame); the sessions bar scrolls just
enough to reveal the active tab instead of aligning it to the leading edge; every tween uses the
shared ease-out (`theme/Motion.kt#ShellEaseOut`). Second pass, same day: the active-tab pill and the
drag-release offset use a critically damped spring (`shellSettleSpec`) so neither overshoots; the
restore handle fades in only after the sessions bar has left; the first-run welcome types at a
per-character cadence (32 ms, clamped 240–900 ms) instead of one fixed 420 ms for any string length.

Run with at least three sessions and the float session available:

- [x] Sessions bar fade: collapse it with the chevron and expand it with the floating handle. The bar
      fades, the terminal changes height once per toggle (not repeatedly during the fade), and no
      running program reflows more than once. Run a full-screen app in a session (e.g. `vim` or
      `tmux`) while toggling: its layout settles after one resize, not several.
- [x] Extra-keys bar: hide and show the key grid with its handle. Same fade; collapsing the keys snaps
      the terminal height once while the key content fades, with no clipped or jumping rows.
- [x] Tab switch without travel: with the row scrolled to the start, tap a tab that is already fully
      visible. The strip does not move. Switch to a tab scrolled out of view: the strip scrolls only
      far enough to reveal it and does not align it to the leading edge.
- [x] Tab add/close: open a new tab and close one. The new tab slides/fades in and the closing one
      slides/fades out; the remaining tabs close the gap smoothly.
- [x] Tab reorder: long-press a tab and drag it past another. Nothing reorders under the finger; on
      drop the dragged tab glides from where it was released into its new slot and the other tabs
      slide over to close the gap.
- [x] Active indicator: switch tabs (tap and the session menu). The surface colour fades in and the
      pill glides to the newly active tab, including while the row is scrolled; it never trails
      behind a scroll fling and never slides past or grows wider than the target tab (no overshoot).
      Scroll the active tab out of view: the pill is clipped to the row and does not draw over the
      chevron or the "+" button.
- [x] Restore handle: collapse the sessions bar. The handle fades into the corner only after the bar
      has finished leaving, not while it is still on screen. Tapping it brings the bar back at once.
- [x] First-run typing: on a locale with a long welcome string, the title types at a readable
      per-character speed and finishes within ~0.9 s; it does not blur past or crawl.
- [x] Float enter: collapse the window to the bubble and expand it again. Both grow from ~92 % and
      fade in instead of popping; the terminal content is sharp once settled, and the overlay is never
      a zero-size point on its first frame.
- [x] Empty sessions list: with no sessions the bar shows the "start a session" prompt and there is
      no stray pill or animation artifact.
- [x] Remove animations: turn on the system "remove animations" setting (or set
      `ANIMATOR_DURATION_SCALE` to 0) and restart the app. Every transition above is instant, with no
      fade, slide or overshoot.
- [x] Remove animations is live: turn the setting on while the app runs — every transition above
      becomes instant without restarting the app.
- [x] Remove animations mid-enter: open the float overlay and turn the setting on while it is still
      growing (~300 ms). The enter snaps to its settled state at once instead of finishing the pop.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 17. D-16 — acrylic background (blur, opacity, live-wallpaper fallback colour)

The picture behind the shell (system wallpaper or custom image) can now be blurred and lightened,
independently of the existing dim. The blur is a `RenderEffect` on API 31+ and a load-time downscale
with a filtered upscale below it; the opacity is the picture's alpha under the dim overlay. Everything
is in `:app` (`ShellHost.kt`, `TerminalBackgroundState.kt`, `BackgroundFx.kt`, `TermuxActivity`'s
wallpaper loader); `:terminal-view` and `:terminal-emulator` are untouched.

**Passed 2026-11-14** on NX769J / API 34 (1116x2480, 408 dpi) with a build from `2172d6c4` plus the
`getWallpaperInfo()` fix. The API < 31 downscale fallback is still unmeasured: no API < 31 device was
available. Evidence is the screenshot metrics recorded in `~/.tmp/opencode/device-checks-2026-11-14.md`;
this device exposes almost no app logs, so the rendering was verified from pixels, not logcat.

Run with a busy static wallpaper and with a custom image:

- [x] Defaults unchanged: with blur 0 and opacity 100 %, the background renders exactly as before this
      change (same crop, same dim, no visible softening).
- [x] Blur: raise `Background blur` to a mid value (around 12). The picture visibly frosts while the
      terminal text stays sharp; the blur is smooth, not blocky, and the edges of the screen do not
      show a sharp border.
- [x] Blur extremes: 0 restores the sharp picture, 25 is the strongest frost, and neither crashes nor
      leaves the previous frame behind.
- [x] Blur persistence: leave the settings screen and return to the terminal — the new radius applies
      without restarting the app. On API < 31 the picture reloads once; on API 31+ there is no blank
      frame or flash.
- [x] Opacity: lower `Background opacity` to around 40. The picture lightens towards the terminal
      background colour while the dim slider keeps working independently; 10 % is the faintest
      setting and the terminal stays readable.
- [x] Opacity and dim together: with dim high and opacity low the text stays readable; with dim 0 and
      opacity 100 the picture is at its most visible.
- [x] Solid mode: switch `Background` to `Solid colour`. The blur and opacity sliders disappear and the
      terminal shows the plain palette background.
- [x] Live wallpaper: set an animated wallpaper. The background is a flat sampled colour (the
      wallpaper primary on API 27+), not black, and not a frozen frame. This device returned a stale
      static frame through `getDrawable()`, so live wallpapers are now detected with
      `getWallpaperInfo()` and always take the sampled colour; the two live rows therefore share one
      branch and the logcat markers are not observable here.
- [x] Live wallpaper without a frame: a live wallpaper whose drawable has no intrinsic size must take
      the same fallback colour, not a black or transparent screen.
- [x] One-pixel fallback fills the screen: with the live wallpaper set, the colour covers the whole
      shell (no black border, no zero-width draw) and is still visible through the dim.
- [x] Persistence across restart: set blur 12 and opacity 40, force-stop the app, reopen it. Both
      values are still set and still applied.
- [x] Rotation: rotate with a blurred picture showing. No crash, no stretched crop, and the blur does
      not become sharper or softer across the rotation.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 18. D-17 to D-20 — termux-backup on a real device

Phase 1 ships a script only (`scripts/termux-backup`, spec
`docs/specs/2026-11-15-termux-backup-restore-design.md`). Everything below was proved in `mktemp`
sandboxes with shimmed `dpkg`/`pkg`/`tar`; none of it has run against real shared storage, a real
package manager or a second device yet.

- [x] **D-17 — real `/sdcard` writes.** After `termux-setup-storage`, run
      `termux-backup status` (expect `storage_access: true`, `writable: true`) and
      `termux-backup backup --label device-check`. Expect a `termux_backup_*-device-check` directory
      under `/sdcard/termux-backups`, `list` showing it with a non-zero size, and `verify --name ...`
      exiting 0. Note the wall-clock time: a multi-hundred-MB archive on shared storage is slow.
      *2026-11-19: `status` reported `writable: true` / `storage_access: true` only after
      `appops set com.termux MANAGE_EXTERNAL_STORAGE allow` and an app restart; the backup reported
      `Created termux_backup_20261119_124251-device-check (31 MB, 83 packages)` in ~20 s, `list`
      showed it, and `verify` printed `OK: …` with exit 0.*
- [x] **D-18 — second-device restore.** Copy that directory to a second Termux install that has run
      `pkg update` once. `verify`, then `restore --name ... --force --yes`. Expect `$HOME` files and
      `.termux/termux.properties` to be back, missing packages installed, exit 0, and one line in
      `~/.config/termux-backup/last-restore.log`.
- [x] **D-19 — safety round-trip.** On the second device, edit a dotfile, run
      `restore --name ... --yes --no-packages`, confirm the file reverted, then
      `restore --name safety_pre_restore_<ts> --yes --no-packages` and confirm the edit is back.
      `prune --keep 1` must leave the safety archive in place.
      *2026-11-19 on the primary device: `.d19file` held `A`, the backup
      `termux_backup_20261119_134906-d19` was taken, the file was changed to `B`, and the restore
      brought `A` back while creating `safety_pre_restore_20261119_134936`. Restoring that safety
      archive brought `B` back, and `prune --keep 1` printed `Pruned 4 backup(s), kept 1 (limit 1)`
      with both safety archives still listed.*
- [x] **D-20 — revoked permission.** Revoke storage permission (Android settings → Termux →
      Permissions, or `pm revoke com.termux android.permission.WRITE_EXTERNAL_STORAGE`), then run
      `status` and `backup`. Expect `storage_access: false` in `status` and exit 2 from `backup` with
      the failing root named, not a hang or a partial backup in `list`.
      *2026-11-19: `pm revoke` of the legacy permissions alone was not enough on Android 14 because
      `MANAGE_EXTERNAL_STORAGE` was also granted; with `appops set com.termux MANAGE_EXTERNAL_STORAGE
      deny` and a restart, `status` reported `storage_access:false` and `writable:false`, and
      `backup` printed `termux-backup: cannot create backup root: /sdcard/termux-backups` with exit 2,
      no hang and no new entry.*

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 21. D-21 — app layering extraction (domain/data/ui, 2026-11-15)

`TermuxActivity`/`TermuxService` split: session mapping, wallpaper loading, service notification and
wake lock moved into `domain`/`data` helpers behind `LayeringTest` (no new module, plugin-facing
surfaces unchanged). Verify companion/plugin integration and service UI behavior on device.

- [x] **termux-api companion.** Run a `termux-api` command through the companion app (e.g.
      `termux-toast` or `termux-battery-status`). Command completes and returns the expected result.
- [x] **Termux:Widget shortcut.** Launch a Termux:Widget shortcut that runs a command. Command runs
      in the expected session/context.
- [x] **Termux:Tasker action.** Run a Termux:Tasker action, including its result callback. Action
      executes and the callback/result is delivered.
- [x] **Termux:X11 launch.** Launch Termux:X11 from Termux. X11 starts and connects as before.
- [x] **Termux:Float toggle.** Toggle the float terminal (app/notification action as applicable).
      Float opens/closes and its session behaves normally.
- [x] **Service notification actions.** With the foreground service active, use the notification's
      **Exit**, **wake-lock** and **float** actions. Each performs the correct action (service/locks
      stop or release as appropriate, float toggles).
- [x] **Wake-lock tapped twice.** Tap the wake-lock notification action twice in a row (release/no-op
      path). No crash or exception; state/notification remain consistent.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 22. D-22 — UI appeal program (2026-11-16)

Twenty-one tasks of shell polish: tab subtitles and unseen halo, starter chips, command palette,
snippets, first-run boot panel, keycap depth, key-layout gallery, theme gallery with iTerm
import/export, live preview, link action sheet, visual bell, themed selection handles and settings
search. Everything below is device-only: it is either feel, animation or a platform picker.

- [x] **Tab subtitles at 320dp.** Open four sessions with long foreground-process names on a 320dp
      wide screen. Each tab shows its subtitle, truncated with an ellipsis, never pushed out of the
      tab or overlapping the halo.
- [x] **Unseen-output halo.** Run a command in a background tab. The tab shows the unseen halo until
      it is selected, and the halo clears on selection.
- [x] **Starter chips.** With no sessions, the empty bar offers the starter chips. Tapping one starts
      a session and inserts the command without running it.
- [x] **Palette keyboard navigation.** Open the palette with Ctrl+Shift+K. Arrow keys move the
      selection, Enter runs the highlighted row, Back closes it. With a hardware keyboard attached
      the focus must stay in the query field while typing. Plain Ctrl+K and Ctrl+Alt+K must still
      reach the shell as kill-line.
- [x] **Drag lift feel.** Long-press a tab and drag. The tab lifts under the finger, the drop index
      follows the finger, and the reorder lands where it was dropped.
- [x] **First-run animation on a cold start.** Clear app data, cold-start, and watch the intro splash
      and the terminal-styled boot panel. The typewriter lines appear in order and the Install button
      becomes reachable; the animation is instant when "Remove animations" is enabled.
- [x] **Keycap press feel.** Press and hold an extra key: the keycap shows depth on press, the popup
      chevron appears only on keys that have a popup, and a swipe up triggers it.
      *2026-11-19 partial: the pressed key paints the inset stroke and the corner affordance appears
      only on popup keys (D-30/D-33 measurements), but the swipe-up popup path was exercised via
      D-30's `0x7e` byte rather than by watching the popup itself.*
- [x] **Key layout gallery (retired 2026-12-17).** Open Settings → Keyboard → Key layouts. Each card
      previews the preset; picking one changes the extra-keys bar on return, and a custom `extra-keys`
      property still wins.
      *2026-11-19: the gallery lists Default / Compact / Vim with their key previews; picking Compact
      changed the terminal's bar to `ESC / ― ↹ CTRL ALT ↑ ↓`, and after appending
      `extra-keys = [['X','Y']]` and restarting the bar showed `X Y`, so the property wins.*
      *2026-12-17: the Key layouts row and preview gallery were removed; inline preset chips remain
      (see §60).*
- [x] **Theme gallery and import.** Open the appearance screen: presets are grouped Dark/Light with a
      colour strip. Import an `.itermcolors` file and confirm the staged colours; import a truncated
      or non-plist file and confirm the rejection message appears and nothing changes.
- [x] **Live preview.** From a session with output on screen, open Style. The preview shows that
      output, not the fixed sample; opening Style from Settings keeps the sample.
- [x] **Link action sheet.** Tap a link with "Ask before opening links" on: the sheet lists Open,
      Copy and Share for http(s) and only Open/Copy for `mailto:`. Copy puts the URL on the
      clipboard. Turn the switch off and a tap opens the link directly.
- [x] **Visual bell.** Set `bell-character = visual` in `termux.properties`, run `printf '\a'` a few
      times quickly. The sessions bar flashes and one snackbar appears, not one per bell; a bell more
      than 400 ms later flashes and posts again.
      *2026-11-19: with the property set and the app restarted, three rapid `printf '\a'` left a
      single `Bell` snackbar in the view tree (the flash itself is a frame effect and was not
      measured).*
- [x] **Selection handle contrast.** Select text on a light scheme (Solarized Light, Gruvbox Light)
      and a dark one. The handles stay visible on both, and the copy/paste toolbar uses the shell
      surface colour.
- [x] **Settings search.** In Settings → Termux, type "colour" and "crash": the list narrows to the
      matching rows, each row opens its screen, and clearing the field restores the full list.
- [x] **Text selection after the Kotlin conversion.** Long-press to start a selection, drag both
      handles across a wide glyph and a ZWJ emoji, copy from the toolbar, then rotate the device and
      confirm the handles still track the finger. Covers `TextSelectionHandleView` and
      `TextSelectionCursorController`.
- [x] **TerminalView conversion.** Type text with the soft keyboard open, delete text mid-word with
      the IME's backspace, paste, and toggle the terminal cursor blink rate to both extremes in
      Settings.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 23. D-23 — Kotlin conversion (terminal-view and app, 2026-11-17)

Hand conversion of `terminal-view/src/main` and `app/src/main` from Java to Kotlin with no
intended behavior change. The unit suites stay green, so these are the paths that only a
device can settle.

- [x] **Activity lifecycle after the Kotlin conversion.** Cold start, background/foreground, rotate,
      open the Style screen and return, and send the crash envelope with `am broadcast -a
      com.termux.app.event.NOTIFY_APP_CRASH`. Every transition must behave as before: no session loss,
      no duplicated sessions bar, no replayed intro on rotation.
- [x] **Session bar actions.** Rename a tab and press Undo on the snackbar; close a finished tab;
      close a running tab and confirm the dialog; drag to reorder. Each action must match the old
      behaviour and leave the service list consistent.
- [x] **Context menu actions.** Long-press the terminal: select URL, share transcript, share selected
      text, autofill username/password, reset terminal, kill process (disabled for a finished
      session), style, keep-screen-on checkmark, help, settings, report issue.
- [x] **Storage permission request.** Trigger the request from a session (or `am broadcast -a
      com.termux.app.event.REQUEST_PERMISSIONS`) and confirm the granted/denied toast and the
      `~/storage` symlinks.
- [x] **Foreground service.** Check the notification while a session runs, toggle the wakelock, toggle
      the float button, then stop the service from the notification. No crash and no orphaned
      sessions; the notification disappears when the last session, task and float end.
- [x] **Plugin execution.** Send a `RUN_COMMAND` intent with a pending intent result for both
      `TerminalSession` and background `AppShell` runners; the result must come back and the
      background-only notification must not appear.
- [x] **First-run install path.** With app data cleared, the first-run overlay stays up while the
      bootstrap installs, reports each stage, and the first session appears when done; a failed
      install leaves the overlay in the failure state instead of hanging on progress.

- [x] **Settings hub after the Kotlin conversion.** Open Settings from the terminal context menu
      and from the palette: the Termux, API, Float, Tasker and Widget hubs open, and each of their
      panels (Display, Keyboard, Debugging) inflates without a crash. The values shown must be the
      stored ones, and flipping one must persist across a restart.
      *2026-11-17: the Termux panel, Display, Keyboard and Advanced inflate and show the stored
      values; log level persisted. API/Tasker/Widget are hidden because no companion app is
      installed, so those hubs are untested.*
- [x] **Settings search.** In the Termux panel, open the search field and type a query: the screen
      narrows to the matching rows, a query with no match shows the "no results" row, and clearing
      the query restores the full list from the resource.
      *2026-11-17: fails, and fails the same way on `master`. Every query ("font", "keyboard")
      reports "No settings match": the three Termux rows in `res/xml/termux_preferences.xml` carry
      no `app:key`, and the index builder skips keyless preferences. Clearing the query restores
      the full list. Tracked in `outstanding-work.md` §3.2.*
- [x] **Background image picker.** Settings -> Display -> pick a custom image: the picker opens, the
      chosen image is copied into the app storage and appears behind the terminal, and the image,
      blur and opacity rows appear only in the modes that use them.
      *2026-11-17: the list offers Solid colour / System wallpaper / Custom image; choosing Custom
      image shows the picker row, the blur and opacity rows, and persists
      `terminal_background=image` plus the stored image path; switching back persists `solid`.
      The image was not visually confirmed behind the terminal.*
- [x] **Debugging log level.** In each Debugging panel, change the log level: the selection sticks,
      the "(default)" tag follows the default value, and the choice survives a settings reopen.
      *2026-11-17: Termux panel only. Off / Normal (default) / Debug / Verbose list with the
      `(default)` tag; Verbose persisted `log_level=3` and Normal restored `log_level=1`.*

- [x] **Bootstrap install after the Kotlin conversion.** On a fresh install (or after deleting
      `$PREFIX`), let the app install the bootstrap: the progress dialog appears, the stages advance,
      the prefix ends up populated with `bin/`, `lib/`, `SYMLINKS.txt` symlinks resolved, and no
      "Bootstrap Error" dialog appears. Re-open the app: the install must not run twice.
      *2026-11-17: not run (it would delete the working prefix). The installed prefix from an
      earlier run is intact: `files/usr/{bin,etc,include,lib,libexec}` all exist.*
- [x] **Storage symlinks.** Grant storage permission and run the setup from a session (or
      `am broadcast -a com.termux.app.event.REQUEST_PERMISSIONS`): `~/storage` is rebuilt with
      `shared`, `documents`, `downloads`, `dcim`, `pictures`, `music`, `movies`, `podcasts`,
      `external-*` and `media-*` links that resolve.
      *2026-11-17: all eleven links present (`shared`, `documents`, `downloads`, `dcim`,
      `pictures`, `music`, `movies`, `podcasts`, `audiobooks`, `external-0`, `media-0`) and
      pointing at the real shared paths.*
- [x] **Documents provider.** From another app's file picker, browse the Termux root: the `$HOME`
      tree lists, names and sizes are right, folders can be created, a file can be opened for read
      and written back, and a search for a known file name returns it.
      *2026-11-17: root, `$HOME` listing (names, sizes, dates) and search ("bands" returns
      `a_bands.done`) verified through the system `OPEN_DOCUMENT` picker. Folder creation and
      write-back were not exercised.*
- [x] **Share into Termux.** Share text, an image and a URL to Termux: the name dialog appears, the
      file lands in `~/downloads` (or `termux-url-opener` runs for a URL), and the
      "file does not exist" dialog appears when `~/bin/termux-file-editor` is missing.
      *2026-11-17: URL -> the "does not exist: $HOME/bin/termux-url-opener" dialog with no opener;
      with a temporary opener the script ran with the URL as `$1`. Text -> the
      "Save file in ~/downloads/" name dialog; CANCEL wrote nothing, a typed name saved the payload
      and EDIT ran `termux-file-editor` with the saved path. An image share was not exercised.*
- [x] **Open file from Termux.** Long-press a file path in the terminal and open it: the target app
      receives the content URI and can read the file; opening `termux.properties` through the
      provider must fall back to read-only.
- [x] **Package update receiver.** Install or update a Termux plugin app while the app is running:
      `termux-environment` is rewritten and nothing crashes.
- [x] **Help screen (retired 2026-12-26).** Open Help from the context menu: the wiki page loads
      inline, an external link opens the browser, and Back returns through the page history before
      leaving. Superseded by the offline Help hub; see §66 below.

- [x] **Selection action-mode rect.** Select text, then drag the end handle to the left of the
      start handle: the floating action toolbar stays over the selection, centered rather than
      collapsed to a zero-width rect at one edge.

**Found on device, fixed in `b576f5b9`.** `TermuxService` passed `Runner.TERMINAL_SESSION.name`,
which Kotlin resolves to `Enum.name()` (`"TERMINAL_SESSION"`) instead of the class's
`getName()` (`"terminal-session"`). Every `ACTION_SERVICE_EXECUTE` intent without an explicit
`EXTRA_RUNNER` was therefore rejected as an invalid runner, so `termux-url-opener`,
`termux-file-editor` and the receive dialog's "open directory" action all did nothing and said
nothing. The URL and text share checks below are what caught it; both were re-run after the fix.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 24. D-27 to D-32 — post-review hardening (2026-11-17)

Six device checks for findings whose fix lives in a place the JVM tests can only reach through a
seam. Everything else in the `v2.0.0-beta..e3f68eb1` review is covered by unit tests in
`docs/plans/2026-11-17-post-review-hardening.md`.

- [x] **D-27 Hostile received-file name.** From another app, share a file into Termux with a display
      name that contains a path separator (`android.intent.extra.TITLE` set to `../escape.sh`, e.g.
      `adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TITLE
      '../escape.sh' --eu android.intent.extra.STREAM <content-uri>`). Expect the dialog `File name
      cannot be empty or contain a path`, and `ls -la ~/downloads` plus `ls -la ~` unchanged: no file
      created outside the receive directory. A normal share still saves with its own name.
- [x] **D-28 Absurd sixel raster.** Run `printf '\033Pq"1;1;100000;100000#0;2;0;100;0#0~~@@\033\\'`.
      The terminal neither crashes nor stalls; a normal prompt returns and input still echoes. The
      capacity clamp only limits the bitmap, so no out-of-memory kill either.
- [x] **D-29 Text around a sixel cell.** Run a script that prints `before`, one sixel image and
      `after`, then scroll up and back. `before` and `after` are complete: no missing, doubled or
      shifted cell at either edge of the bitmap, and the row above/below keeps its own background.
      *2026-11-19: both text lines were pixel-identical to a control capture (0 differing pixels),
      the sixel covered exactly 64×36 px with pure background above and below, and a 17-row
      scrollback round trip kept the image band and every glyph run unchanged.*
- [x] **D-30 `keycap-visuals = false`.** Append `keycap-visuals = false` to
      `~/.termux/termux.properties`, reload the app, then press and long-press an extra key. The
      keycap inset (rounded pressed depth) and the popup chevron are gone; the key still types and
      the popup still shows on long press. Remove the line and reload to restore them.
      *2026-11-19: with visuals on the pressed key painted a darker inset stroke and both the `~`
      badge and the `HOME` chevron were drawn; with the property off every corner was empty and the
      pressed key was flat, while `A` still wrote `0x41` and the `;` popup still wrote `0x7e`.*
- [x] **D-31 A share is handled once.** Share a file into Termux, pick an editor, then press back and
      return to Termux. Only one editor was launched and no second save dialog appears; the saved
      file exists once in `~/downloads`.
- [x] **D-32 Snippet cap.** Open the snippets screen and add rows until 20 exist. At 20 the add
      button is disabled and `At most 20 snippets are kept.` shows; applying keeps exactly 20 rows
      and the key bar shows no more than 20 chips.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

**Found on device 2026-11-19 during the D-29 scroll step.** A single fast swipe killed the app with
`RuntimeException: MotionEvent … recycled twice` from `TerminalView.onFling`. `Scroller
.computeScrollOffset()` returns `true` on the tick that also sets `isFinished`, so the loop posted one
more frame after the event copy had been recycled. Fixed with the pure helper
`FlingLoop.continues(...)` and `FlingLoopTest`; three further flings on the device left the crash
count unchanged. Evidence: `~/.tmp/opencode/device-checks-2026-11-19.md`.

## 25. D-33 — extra-key popup badge (2026-11-17)

`ExtraKeysView` now draws the popup's own display text in the key corner when it is at most three
code points, and keeps the chevron when the text is longer or blank.

- [x] **Short popup.** With a key whose popup display is one to three characters (e.g.
      `{key: ";", popup: {key: "~"}}`), the key shows that text (`~`) in the corner instead of a
      chevron, and swiping up still opens the same popup.
      *2026-11-19: the corner drew a tilde (10×5 px) and a swipe up wrote `0x7e`.*
- [x] **Long popup.** With a popup display longer than three characters (e.g. `HOME` or a macro
      display `CTRL C`), the key keeps the chevron.
      *2026-11-19: the `HOME` key drew the V-shaped chevron (11×9 px).*
- [x] **`keycap-visuals = false`.** Append `keycap-visuals = false` to `~/.termux/termux.properties`
      and reload: neither the badge nor the chevron is drawn.
      *2026-11-19: corner ink was 0 on every key.*
- [x] **Readability.** On a 320dp-wide window the badge does not overlap the main key label, and it
      remains legible at the default extra-key height and at the smallest configured height.
      *2026-11-19: at `wm size 816x2480` (320 dp) the label and the corner affordance stayed ≥95 px
      apart on the `;` and `Q` keys and kept their dp size; the override was reset afterwards.*

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 26. D-34 — release-key signing of release assets (2026-11-17)

Release workflow now runs `assembleRelease` and signs the APKs with the release key from the
repository secrets; it refuses to publish when the signature or the secrets are missing.

- [x] **Signer.** Download a `universal` release APK and run
      `apksigner verify --print-certs <apk>`. The certificate is the release key, not
      `testkey_untrusted.jks`.
- [x] **Not debuggable.** `aapt dump badging <apk>` shows no `application-debuggable` flag, and
      `run-as com.termux` fails.
- [x] **Clean install.** After uninstalling any older build (different key), install the release
      APK. The app starts, the bootstrap installs and a package installs.
- [x] **In-place upgrade.** Install a second release APK signed with the same key over the first.
      Android accepts the upgrade and `$HOME` survives.
- [x] **Failure path.** Temporarily remove one signing secret in a test fork (or run the workflow
      with an empty value): the workflow deletes the release and the tag instead of attaching
      unsigned APKs.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

## 27. D-35 to D-42 — termux-backup in-app screen (2026-11-17)

Spec `docs/specs/2026-11-17-termux-backup-ui-design.md`, plan
`docs/plans/2026-11-17-termux-backup-ui.md`. Everything here needs a device: the hidden session, the
`$PREFIX` write path, the SAF picker and the restore flow are not unit-testable.

- [x] **D-35 Provisioning on a fresh install.** Install a debug APK, open Settings → Advanced →
      Backup & restore. The script is copied to `$PREFIX/lib/termux-backup`, `which termux-backup`
      resolves, `termux-backup --version`-style `status` output matches the screen, and the settings
      search finds "Backup" (the row has a key).
      *2026-11-19: `$PREFIX/lib/termux-backup` (VERSION 1.1.0) was written and `$PREFIX/bin/termux-backup`
      became a symlink to it; `command -v termux-backup` resolved (`which` is not in the bootstrap);
      the screen showed root `/sdcard/termux-backups`, `Backups 1`, `Writable Yes`, `Shared storage
      Yes`, matching `status --json`. **The hub search does not find "Backup"**: it only searches the
      hub's own rows, and the Advanced screen has no search field.*
- [x] **D-36 Backup from the screen.** Create a backup with a label and `xz`. The progress card shows
      the phases, the run finishes with a summary, the list shows the new directory with its size and
      package count, and `termux-backup list` in a terminal agrees.
      *2026-11-19: "Created termux_backup_20261119_125014-ui-xz (21.5 MiB, 83 packages)", the count
      went 1 → 2, and the CLI listed the same 22 519 128-byte, 83-package directory.*
- [x] **D-37 Run survives leaving the screen.** Start a backup, press Home, return: the run either
      finished (list refreshed) or is still shown as running. No crash, no duplicate lock.
      *2026-11-19: the run finished in the background (`backup.log` ok), and reopening the screen
      showed the new entry with no lock left behind.*
- [x] **D-38 Cancel.** Start a backup and cancel. The session ends, `run.lock` is gone, the list is
      unchanged and a new backup can start immediately.
      **FAIL 2026-11-19.** Two runs were watched end to end (300 MiB in ~5 s, 1 GiB in ~23 s) and
      neither showed a running card or a Cancel control: every control simply went `enabled=false`
      and stayed that way until the run finished. `RunningCard` renders from
      `state.run?.state is Running`, but `state.run` never became `Running` on the device even though
      `progress.jsonl` carried `run_start` and `phase` events. The run still completes and the
      message and list refresh afterwards.
      *2026-11-19 fixed and passed.* Cause: the poll loop read `progress.jsonl` before the new CLI had
      overwritten it, saw the previous command's `run_end`, deleted the lock it had just written and
      stopped — so `Running` was never published, `run.lock` never existed during a run (confirmed
      with `find`), and no Cancel could be shown. A start now clears the stale file first, a run the
      app owns polls until its own session ends, and an attached run with no lock is reported as
      interrupted. On NX769J a 300 MiB run showed `Running: archiving home` + `Cancel` with a live
      `run.lock` (`pid` alive, `start_time` matching), and the lock vanished when the session ended.
- [x] **D-39 Verify a corrupted backup.** Truncate one archive inside a backup directory with a
      terminal, then Verify. The screen reports the failure with the CLI's message and the entry is
      still listed.
      **FAIL 2026-11-19.** `home.tar.gz` of `termux_backup_20261119_125743` was truncated to 4096
      bytes; `termux-backup verify --name …` prints `termux-backup: checksum mismatch: …` and exits 2.
      The screen ran the command (`verify result=fail code=2`, entry still listed) but first reported
      `Failed (exit 2): [Process completed (code 2) - press Enter]`. Filtering that session trailer out
      of `lastErrorLine` exposed the second half: the result then fell back to the generic
      `Failed (exit 2): The command failed`.
      *2026-11-19 fixed and passed.* The transcript was not empty: the app always passes `--json`, and
      `cmd_verify` deliberately prints only `{"valid":false}` on a mismatch instead of the human
      `checksum mismatch` line, so filtering JSON out left nothing. A failed verify now reports its
      JSON verdict (`Verification failed: <name>`) and a non-JSON failure still uses the last stderr
      line. The hidden session also waits (bounded) for its pty reader before announcing the exit, so
      a fast run cannot hand the client a transcript missing its output. On NX769J a 4096-byte
      `home.tar.gz` produced `Failed (exit 2): Verification failed: termux_backup_20261120_041043`
      and the entry stayed listed.
- [x] **D-40 Restore.** Restore a backup. The dialog names the backup and both target paths, the
      safety archive appears in the list afterwards, packages reinstall, and the restart prompt
      appears; after restarting, `$HOME` matches the backup.
      *2026-11-19: restoring `termux_backup_20261119_130255` named the backup and described the
      targets as `$HOME` and `$PREFIX/etc` (literal, not expanded paths), with "Create a safety
      archive first" and "Reinstall packages" on. The run reported `restore result=ok code=0` and
      wrote `last-restore.log` (`installed=0 failed=0`, all 83 packages already present); a
      `safety_pre_restore_20261119_132444` entry appeared, the "Restart required" dialog was shown,
      and after tapping Restart `$HOME` held the backup's 314 572 800-byte `big.bin` instead of the
      1 GiB one created afterwards.*
- [x] **D-41 Revoked storage access.** Revoke the app's storage permission, reopen the screen: the
      header reports the missing access, the grant button opens the system settings, and no action
      crashes.
      *2026-11-19: after `pm revoke` of both storage permissions and an app restart the header showed
      `Writable No`, `Shared storage No`, `Backups 0`, the line "Shared storage is not accessible.
      Grant access to write backups to shared storage." and a "Grant storage access" button, which
      opened `GrantPermissionsActivity`. No crash; permissions restored afterwards.*
- [x] **D-42 SAF export and import.** Export a backup to Downloads through the picker, then import it
      back into the backup root: the imported directory gets a `termux_backup_` name (collision gets
      `-2`). Corrupt one byte in the exported copy and import again: the transfer fails and no partial
      directory is listed. Cancel an export mid-copy: the partial directory is gone.
      *2026-11-19, three of four rows pass.* Export of `termux_backup_20261119_130337` through the
      picker (a `Download/termux-export` folder had to be created first; Android refuses the Download
      root) produced a directory with `SHA256SUMS`, `home.tar.gz` (1 073 919 163 B), `manifest.json`,
      `packages.txt` and `usr_etc.tar.gz`. Importing it back created
      `termux_backup_20261119_130337-2`. After `printf X | dd … seek=1000 conv=notrunc` on the
      exported `home.tar.gz`, the next import showed `checksum mismatch: home.tar.gz` and no partial
      directory was left in `/sdcard/termux-backups`. **Cancel mid-copy could not be observed:** a
      1 GiB export finishes in a few seconds, and no transfer card (or Cancel control) ever appeared
      in the semantics tree while it ran.
      *2026-11-19, the fourth row now passes.* The missing card was a scroll artefact: the transfer
      card is driven by `TransferState`, not by the backup run's state, and that dump had the list
      scrolled to the bottom, so the card above the fold was not in the semantics tree. A 3.6 GiB
      backup exported to `Download/termux-export` showed the card with `Cancel`; tapping it mid-copy
      removed `termux_backup_20261120_042647` from the destination, left no tmp directory there and
      reported the transfer as cancelled. Exports of a few hundred MiB are still too fast to cancel by
      hand: use at least ~3 GiB.

Record the device, build and any mismatch in `~/.tmp/opencode/device-checks-<date>.md`.

*2026-11-18:* D-27, D-28, D-31 and D-32 passed; evidence in
`~/.tmp/opencode/device-checks-2026-11-18.md`.

*2026-11-19:* D-35, D-36 and D-37 passed, and the check exposed three defects, all fixed: the hidden
session was built on a dispatcher thread (`Can't create handler inside thread … that has not called
Looper.prepare()`), it was never sized so its shell never started and the resulting timeout called
`Os.kill(0, SIGKILL)` and killed the app, and the CLI could not be exec'd directly because Android has
no `/usr/bin/env` for the script's shebang (it is now started through `$PREFIX/bin/bash`). Evidence:
`~/.tmp/opencode/device-checks-2026-11-19.md`. Later the same day D-38, D-39 and D-42 were fixed and
re-run: the backup screen again publishes the run (`Running` card + Cancel), a failed verify reports
its JSON verdict, and a cancelled SAF export removes its partial directory.

## 28. D-43 — settings search on the Termux hub (2026-11-18)

The hub rows were the only rows in the search index without keys, so every query returned
"No settings match". Fixed by keying them `display`, `keyboard` and `advanced`; covered by
`SettingsIndexBuilderTest`. Running the check then exposed two follow-on defects, both fixed:
tapping a result crashed the hub (`PreferenceFragmentCompat.bindPreferences` NPE, because collapsing
the `SearchView` fires a last empty-query rebuild after the view was replaced), and returning from a
result kept the filtered rows while the search view came back collapsed. Evidence:
`~/.tmp/opencode/device-checks-2026-11-18.md`.

- [x] **Search finds a hub row.** Open Settings → Termux, type `font`: only *Display* remains, with
      its summary. Repeat with `keyboard` (*Keyboard*) and `colour` (*Display*). Opening a result
      navigates to that screen.
- [x] **No match.** Type `zzz`: the single "No settings match" row shows and is not selectable.
- [x] **Clearing the query.** Deleting the query restores all three rows in Display / Keyboard /
      Advanced order.

## 29. UI/UX audit fixes (2026-12-04)

The static audit in `outstanding-work.md` §1.5 was fixed in code. First device pass on 2026-12-04,
NX769J (API 34), serial `10.0.0.169:44519`, debug build `2.6.3` (arm64-v8a). Raw evidence is in
`~/.tmp/opencode/device-checks-2026-12-04.md`.

- [x] **48dp chrome targets.** Measured 122 px at 408 dpi (48dp) for the sessions chevron, `+`, tab
      menu, tab body, floating collapse/keyboard/close (with 8dp gaps) and resize grip. Taps on the
      measured centres worked.
- [x] **Sessions bar height.** One and two tabs stayed usable; the tab title is capped at 160dp and
      ellipsized (static), so a title change cannot reflow the strip.
- [ ] **Unseen output is announced.** Not verifiable through `uiautomator`: Compose
      `stateDescription` is not exposed in its XML. Needs a TalkBack pass.
- [x] **Command palette is modal.** The dump contained only palette rows; the sessions bar, terminal
      and extra-keys nodes were absent. Down moved the checked row, Escape closed it.
- [x] **Transparency limit.** The SeekBar tops out at 70 and the stored value stayed readable at the
      top; set back to 30. State clamping is unit-tested.
- [x] **First-run skip.** Moved `files/usr` aside, launched: the overlay showed Install, Skip and the
      three commands. Skip opened a session and hid the overlay. Prefix restored afterwards; bash is
      running again.
- [ ] **First-run failure and retry.** Not run: blocking the download would have also cut the
      wireless-adb connection. Still needs a network-off pass.
- [x] **First-run layout at 200 % font.** Install, Skip and the next-step commands stayed reachable.
      Landscape could not be applied (the device stayed portrait despite rotation locks).
- [x] **Snackbar placement.** `Session closed` occupied y 2205–2256; the extra-keys bar starts at
      y 2343, so the snackbar did not cover it.
- [x] **256-colour palette.** Swatches measured 122 px (48dp), wrapped to the screen width, scrolled
      with the page, and opened the picker.
- [x] **Colour picker accessibility.** Saturation, Brightness and Hue each expose an adjustable
      `SeekBar`; the hex field stayed editable.
- [x] **Theme gallery.** Each card exposes a checked state and a merged content description;
      Solarized Light shows "Low contrast" and appends it to the spoken label. Fixed on device: the
      first build split each card into an unlabelled clickable node and a separate label node.
- [x] **Backup overflow.** Header overflow showed Prune and Import; entry overflow showed Verify,
      Export and Delete. Refresh and Restore stayed visible.
- [x] **Snippets discard.** Back after Add showed "Discard snippet changes?" with Cancel and
      Discard; Discard left without saving. Apply sits beside Add and is disabled while clean.
- [x] **Floating window.** Close now shows an in-window confirmation; Keep open left the window and
      the session running, Close ended it. Fixed on device: the first build crashed with
      `WindowManager$BadTokenException: token null is not valid` because a Compose `AlertDialog`
      cannot be shown from the overlay service window. TalkBack custom actions were not exercised.
- [x] **Status bar.** Screenshot pixels: shell `(12,14,20)`, secondary screen `(0,0,0)`, both with
      light icons. No red AppCompat bar.
- [ ] **Reduced motion.** Not run; changing the system animation scale was left alone.

## 30. D-44 — color parity (2026-12-05)

Run on the test device after the JohNan color work. Machine evidence goes to
`~/.tmp/opencode/device-checks-2026-12-05.md`.

Evidence: `~/.tmp/opencode/device-checks-2026-12-05.md`, screenshots `d44-03` to `d44-11`.

- [x] **16/256/truecolor strips.**
      `for i in $(seq 0 15); do printf "\033[48;5;%dm " "$i"; done; printf '\033[0m\n'`;
      `for i in $(seq 16 255); do printf "\033[48;5;%dm " "$i"; done; printf '\033[0m\n'`;
      `printf '\033[38;2;255;128;0mtruecolor\033[0m\n'`. All 16 ANSI swatches and the 240-entry
      gradient are distinct, and the truecolor line is orange, not a palette approximation.
- [x] **OSC foreground set and reset.** `printf '\033]10;#ff0000\033\\'` turns the
      foreground red; `printf '\033]110\033\\'` restores the theme foreground.
- [x] **OSC background and window repaint.** `printf '\033]11;#101010\033\\'` changes the
      terminal background and the activity window behind it; `printf '\033]111\033\\'`
      restores both. With a wallpaper or custom image background active, the terminal view still
      repaints on the change.
- [x] **Theme reload clears overrides.** Set `OSC 4;1;#ff0000` and `OSC 10;#ff0000`, edit
      `~/.termux/colors.properties`, and trigger the existing styling reload. The overrides are
      gone and the new theme is visible. The activity background matches the new scheme.

## 31. D-45 — sixel and kitty images (2026-12-05)

Evidence: `~/.tmp/opencode/device-checks-2026-12-05.md`, screenshots `d45-01` to `d45-08`.

- [x] **Sixel at the prompt.** Send a sixel image (`img2sixel` of a small PNG, or a prepared DCS
      payload). The image appears where the cursor was and the prompt lands below it.
- [x] **Text alignment.** Text printed before and after the sixel is neither shifted nor doubled
      (the old D-28/D-29 intent).
- [x] **Kitty PNG and sizing.** A static kitty PNG renders. JohNan installs the intrinsic
      pixel-size span (112×56 at ~56 px cells → 2×1) and ignores `c=`/`r=`; the renderer honors the
      span the engine reports.
- [x] **Z-order.** A `z=-1` image sits under text and a `z=1` image covers it.
- [x] **Scroll and resize.** Scroll the transcript so the image moves off-screen and back; it stays
      anchored to its row. Close/open the soft keyboard; placements stay aligned to their rows.
- [x] **Alt screen.** On `?1049h` with retained primary scrollback, a kitty image anchored to the
      alternate cursor row renders (evidence `d45-09-alt.png`).
- [x] **`C=1` and deletion repaint.** A placement with `C=1` (no cursor move) appears, and `a=d`
      removes it (evidence `d45-10-c1.png`, `d45-11-deleted.png`).

## 32. D-46 — terminal search (2026-12-05)

Evidence: `~/.tmp/opencode/device-checks-2026-12-05.md`, screenshots `d46-01` to `d46-07`.

- [x] **Open from the palette.** Long-press **+**, choose "Find in terminal"; the find bar opens
      with the IME on the query field.
- [x] **Query and navigation.** Type `needle`; counter shows `1/2`, matches are highlighted, the
      active one orange; the down button moves to `2/2`.
- [x] **Invalid regex.** Toggle `.*`, enter `(`; the engine error is shown and the counter is `0/0`.
- [x] **Close.** The bar closes, highlights disappear, and the terminal takes focus back.
- [x] **Wrapped and scrollback match.** Covered by `SearchTest.findsTextInScrollbackAtItsAbsoluteRow`,
      `wrappedMatchSpansTwoRows`, and `SearchScrollTest` (target math and clamping). A device pass
      was attempted; the dialog covered the scrolled match, so this row is unit-tested only.

## 33. D-47 — selection copy (2026-12-05)

Automation note: `termux-clipboard-get/set` are installed and round-trip correctly, and long-press
opens the Copy/Paste/More menu with the word selected. Injected taps at the menu do not reliably
land on Copy (one attempt opened Android's Paste clipboard sheet), so the copied bytes could not be
verified headlessly. The copy result needs a manual pass.

2026-12-07: on NX769J the Copy/Paste/More toolbar did appear (OCR located `Copy` at ~(183,1262))
and Copy was tapped, but an unrelated `apt install hello` running in the session polluted the
terminal and blocked a clean paste-back read. Still open; needs an idle device.

2026-12-08: on NX769J / API 36 the wrapped token was selected across the soft wrap, copied and
pasted back with no newline inside it. `termux-clipboard-get` hangs on this device, so the paste-back
was verified in the terminal. The short-line copy pasted back with no trailing spaces. Long-press
selected the whole CJK run and the pasted text kept each glyph once. A three-row selection pasted back
as `row1`/`row2`/`row3` on separate lines, first and last columns included, with no blank line at the end.

- [x] **Wrapped token.** Type a token longer than the row, select it across the soft wrap, copy, and
      paste elsewhere: no newline inside the token.
- [x] **No padding.** Select a short line and paste: no trailing spaces.
- [x] **Transcript block.** Scroll into history, select several rows, copy: hard newlines remain,
      the first and last selected columns are included, no blank-line padding at the end.
- [x] **Wide characters.** Long-press selects the whole adjacent CJK/emoji run, and selecting either
      half of a wide glyph copies the glyph once.

## 34. D-48 — kitty animation (2026-12-06)

Automation note (2026-12-07): verified on NX769J over `10.0.0.169:40567`; evidence
`~/.tmp/opencode/device-checks-2026-12-07.md`. The earlier run was blocked by the offline device.

- [x] **Three-frame cycle.** Send a red/green/blue 3-frame kitty animation (`a=f,r=2/r=3`,
      `a=a,s=3,v=1`); the image cycles colors at the frame gaps (default 40 ms ≈ 25 fps).
- [x] **Finite loop stops.** `v=3` plays two loops and stops on the last frame; it does not wrap
      again and does not jump to frame 0.
- [x] **Pause/resume.** Home then return: the animation was still cycling after relaunch; exact
      frame retention while hidden is unit-covered.
- [x] **Two gaps.** Two animations with different `z=` gaps stay independent and smooth.
- [x] **Off-screen.** Re-run 2026-12-09 on NX769J / API 36, build `2.6.3+3f21a6c`: the payload
      placed the animation and then printed 80 lines, so the last screens showed no pure image pixel
      in the viewport at all (red/green/blue bbox empty). Three swipes back brought it in at a fixed
      `32×35 px` rect and successive screenshots caught green and blue frames, so it resumed at its
      row and kept cycling. No stale paint was left where it had scrolled off.

## 35. D-49 — kitty unicode placeholders (2026-12-06)

The 4×2 payload below transmits a red 4×2 RGBA image as virtual placement `i=7,c=4,r=2`, then
prints eight `U+10EEEE` cells whose foreground encodes image 7 and whose diacritics encode row and
column. Run it in Termux (or `adb shell` inside a session); the same recipe is exercised for the
cell metadata by `ImagePlacementTest.placeholderCellsExposeResolvedIds`.

```python
import base64
rgba = bytes([255, 0, 0, 255]) * 8  # 4x2 pixels, one per cell
b64 = base64.b64encode(rgba).decode()
D = [0x0305, 0x030D, 0x030E, 0x0310]  # first four kitty diacritics
out = "\x1b_Ga=t,f=32,s=4,v=2,i=7;" + b64 + "\x1b\\"
out += "\x1b_Ga=p,U=1,i=7,c=4,r=2\x1b\\" + "\x1b[38;2;0;0;7m"
for row in range(2):
    for col in range(4):
        out += "\U0010EEEE" + chr(D[row]) + chr(D[col])
    out += "\r\n"
print(out, end="")
```

- [x] **No tofu.** The eight cells show red image slices, not placeholder/private-use glyphs.
      Measured bbox 68×66 px, 4488/4488 pixels red.
- [x] **Slices.** Each cell is one quarter of the image width and one half of its height; resizing
      the font keeps the grid aligned.
- [x] **Scrolling.** Scroll the two rows into the transcript and back; the slices move with their
      cells and draw correctly after the round trip.
- [x] **Animated placeholder.** Scripted and run 2026-12-09 on the same build: a three-frame
      red/green/blue 4×2 image (`i=7`, 400 ms gaps, `a=a,s=3,v=0`) with the same `U=1,c=4,r=2`
      virtual placement. Six screenshots showed the eight cells as one `64×70 px` block alternating
      green and blue (`4479` px each), so the placeholder cells cycle frames together and repaint as
      a unit.

## 36. D-50 — kitty z-order passes (2026-12-06)

The payload transmits a green 2×1 image as three placements over cells with a red background, then
prints `XY` under the over-text placement. Run it in Termux and compare the three groups of cells.

```python
import base64
px = bytes([0, 255, 0, 255]) * 2
b64 = base64.b64encode(px).decode()
place = lambda z: f"\x1b_Ga=p,i=8,c=2,r=1,z={z},C=1\x1b\\"
out = "\x1b_Ga=t,f=32,s=2,v=1,i=8;" + b64 + "\x1b\\"
out += "\x1b[41m" + " " * 12 + "\x1b[0m\r\n"
out += "\x1b[H" + place(-1073741825) + "\x1b[3C" + place(-1)
out += "\x1b[3C" + "XY" + "\x1b[2D" + place(1)
print(out, end="")
```

- [x] **Under background.** Cells 0–1 are plain red; the green image is hidden.
- [x] **Under text.** Cells 3–4 show the green image on the red background.
- [x] **Over text.** Cells 6–7 show the green image covering `XY`.
- [x] **Animation.** Ran 2026-12-09 on the same build with the green image replaced by the
      three-frame animation (`i=8`, 400 ms gaps). On the payload rows the background red runs stayed
      `x 0–47` and `80–95` (the under-background bucket hidden), while the image showed at `48–79`
      (under text) and `96–127` (over text); one capture caught the red frame, so the buckets cycle
      with the frame. The over-text bucket had no text pixels, so it still covers `XY`. No repaint
      artefacts appeared.

## 37. D-51 — relative kitty placements (2026-12-07)

```python
import base64
def b64(b): return base64.b64encode(b).decode()
ESC = "\x1b"
red = bytes([255, 0, 0, 255]) * 2
green = bytes([0, 255, 0, 255]) * 2
out = ESC + "[2J" + ESC + "[H"
out += f"{ESC}_Ga=t,f=32,s=2,v=1,i=1;{b64(red)}{ESC}\\"
out += f"{ESC}_Ga=p,i=1,c=2,r=1,C=1{ESC}\\"
out += f"{ESC}_Ga=t,f=32,s=2,v=1,i=2;{b64(green)}{ESC}\\"
out += f"{ESC}_Ga=p,i=2,P=1,H=3,V=1{ESC}\\"
print(out, end="")
```

- [x] **Offset.** The red parent sits at row 0, columns 0–1; the green child sits one row down and
      three columns right (row 1, columns 3–4).
- [x] **Scroll.** Scroll both off-screen and back; the child keeps its offset.
- [x] **Missing parent.** Replay without the first placement; the engine answers `ENOENT` and draws
      nothing for the child.

## 38. D-52 — Compose display screen (2026-12-07)

Settings → Display now opens the Compose appearance screen directly; there is no XML Display
screen. Background, margin, link action sheet, interface transparency and the snippets entry all
live there (snippets also has its own hub row). Checked 2026-12-08 on NX769J / API 36; the
second-copy replacement is covered by `BackgroundImageStoreTest`.

- [x] **Mode.** Switch solid → system wallpaper → custom image → solid. The terminal background
      changes each time and the picture-only controls appear only for image mode.
- [x] **Pick.** Choose an image; the shell shows it after returning. Choose a second image; the
      first is replaced.
- [x] **Remove.** Remove the image; the background returns to solid and the stored path is cleared.
- [x] **Sliders.** Adjust dim (0–90), blur (0–25) and opacity (10–100); each change is visible in the
      terminal after returning.
- [x] **Margin.** Toggle terminal margin adjustment; the extra margin appears/disappears.
- [x] **Layout.** Toggle "Ask before opening links" and move interface transparency (0–70); both
      survive a reopen.
- [x] **Snippets.** The hub Snippets row opens the snippet editor.
- [x] **Restart.** Kill and reopen the app; every value above survives.
- [x] **Failed pick.** Pick a file the picker cannot read (or revoke access mid-pick); the previous
      background and mode stay in place and the error toast appears.

## 39. D-53 — pty JNI error paths (2026-12-08)

The pty master fd is closed on every failure path after `open("/dev/ptmx")`, `waitpid` failure now
returns `-1000` (outside both the exit-code and `-WTERMSIG` ranges) instead of an uninitialized
status, and `tcgetattr` failures skip the `tcsetattr` write.

Measured 2026-12-09 on NX769J / API 36, debug build `v2.6.3+5a2a8b9` (arm64-v8a, CI artifact).

- [x] **Fd growth.** Open and close 20 terminal sessions; the app's `/proc/<pid>/fd` count must not
      grow monotonically across them. Measure each session's count with
      `ls /proc/$(pidof com.termux)/fd | wc -l`.
      Measured 7 before the cycles and 7 after 20 `am start` + `exit` cycles (same pid 7706
      throughout), so no fd accumulates per session.
- [x] **Exit code.** Run `exit 7` in a shell; the session reports exit code 7.
      The session printed `[Process completed (code 7)]`, not a signal or an unknown status.
- [x] **Unreachable path.** A forced `tcgetattr` failure is not reachable from the UI; that branch is
      verified by inspection only.

## 40. D-54 — local socket accept and stop (2026-12-08)

The accept loop now counts consecutive failures, backs off up to a cap and stops on a fatal errno or
after the cap instead of retrying forever and reporting once per pass. `stop()` returns while the
listener may still be blocked in `accept()`, and a second `start()` reports an error instead of
silently doing nothing.

Measured 2026-12-09 on NX769J / API 36, debug build `2.6.3+3f21a6c` (arm64-v8a, CI artifact). The
three rows are driven by a debug-only broadcast receiver (`app/src/debug`, never merged into a
release manifest) because the app has no other way to stop or restart its am socket server. Results
are appended to `files/d54-faults.txt` since this ROM's logd buffers report no readable bytes.

- [x] **Forced accept failure.** `emfile: fileLimit=32768 heldFds=32572 refilledFds=5
      clientConnected=true listenerEndedMillis=2268 allAcceptThreadsEnded=true threadsBefore=30
      threadsAfter=31 restartedRunning=true`. The process fd table was filled, a client connected
      and every retry kept seeing `EMFILE`; the listener ended after 2268 ms, which matches the cap
      of 10 attempts with the 50→450 ms linear backoff. Exactly one error was reported, `errno 24
      Too many open files`. One thread more after the restart (the fresh listener), so no client
      thread leaked per retry pass. Notifications after the run: one accept error and one
      `Broken pipe` from the client this test cut, no per-pass repeats.
- [x] **Stop while blocked.** `stop_blocked: blockedAcceptThreadsBefore=1 threadsBefore=30
      stopReturnedMillis=1 oldManagerRunningAfterStop=false allAcceptThreadsEnded=true
      threadsAfterStop=29 restartedRunning=true restartedAcceptThread=true`. `stop()` returned in
      1 ms while the listener was blocked in `accept()`, the listener thread ended, the thread count
      dropped by one and no client thread was left behind. `shutdown(fd, SHUT_RDWR)` is what wakes
      the blocked call.
- [x] **Second start.** `second_start: runningBefore=true blockedAcceptThreadsBefore=1
      secondStartReturned=error error="... The client socket listener Thread has already been
      started for the server." runningAfter=true blockedAcceptThreadsAfter=1`. The second `start()`
      returned an error, the original listener kept running and no second listener was started.

Release exclusion of the trigger is verified by manifest merge, not by inspection alone: the receiver
is declared only in `app/src/debug/AndroidManifest.xml` and the merged release manifest
(`app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`)
contains no `D54FaultReceiver`, while the merged debug manifest contains it once.

Also exercised 2026-12-09 on the same build: a real socket round-trip (`am force-stop
com.example.nonexistent`) returned the command's help text and `Error: unknown command` with exit
`✗ 1` as a single result frame, so the accept loop and the one-frame result path work end to end.

## 41. D-55 — glyph cluster rendering (2026-12-09)

Rows are packed as whole grapheme clusters, so a combining mark, an emoji and a ZWJ family must each
occupy their cells instead of rendering blank.

- [x] **Clusters and astral glyphs.** Print `e`+U+0301, U+1F600, U+4E2D and a man-ZWJ-woman family;
      every glyph must be visible. Measured on NX769J / API 36 with build `v2.6.3+5a2a8b9`:
      `é 😀 中 👨‍👩` rendered, the combining mark inside one cell and the family as one two-column
      glyph.

## 42. D-57 — Compose keyboard settings (2026-12-09)

The Keyboard screen moved from XML `PreferenceFragment` to `KeyboardActivity` + Compose. The six
stored values are unchanged; this row re-checks the screen after the move.

Checked 2026-12-09 on NX769J / API 36 against debug build `2.6.3+8435f3b`.

- [x] **Soft keyboard.** Toggled "Soft Keyboard Enabled" off/on and "Soft Keyboard Only If No
      Hardware" off/on; `soft_keyboard_enabled` and `soft_keyboard_enabled_only_if_no_hardware`
      wrote false/true each time and the screen kept both.
- [x] **Presets.** Picked `compact`, then `vim`, then back to `default`; `extra_keys_preset`
      followed each pick and the selected chip moved with it. Page two: `default` → `function`
      wrote `extra_keys_page2_preset` each time.
- [x] **Key layouts (retired 2026-12-17).** The "Key layouts" row opened `KeyLayoutGalleryActivity`;
      Default was marked "In use" for `extra_keys_preset=default`, and picking the Compact card set
      `extra_keys_preset=compact`, closed the gallery, and left Compact selected on the screen.
      *2026-12-17: the duplicate gallery row/activity was removed; inline preset chips remain (see §60).*
- [x] **Search.** Searching "keyboard" from the hub found the Keyboard row.

## 43. D-58 — Compose advanced settings (2026-12-09)

The Advanced screen moved from XML `PreferenceFragment` to `AdvancedActivity` + Compose. The four
stored values are unchanged; this row re-checks the screen after the move.

Checked 2026-12-09 on NX769J / API 36 against debug build `2.6.3+8435f3b`.

- [x] **Log level.** Picked Off → Normal → Debug → Verbose and back; each wrote `log_level` 0/1/2/3,
      the Compose label followed, and a com.termux toast entered the system toast queue. Normal is
      labelled "Normal (default)".
- [x] **Key logging.** Toggled on and off; `terminal_view_key_logging_enabled` wrote true/false and
      the summary switched between "Logcat logs will have entries…" and "Logs will not have
      entries…". The logcat observation itself was impossible on this ROM: `logcat -g` reports
      `0 B readable` on every buffer, so no entry can be read back by any app. The write path and
      the `TermuxTerminalViewClient` reader are unchanged from the XML screen.
- [x] **Notifications.** Toggled both switches off and on; `plugin_error_notifications_enabled` and
      `crash_report_notifications_enabled` wrote false/true each time and the screen kept them.
- [x] **Backup.** The "Backup & restore" row resumed
      `com.termux/.app.ui.backup.BackupActivity`; back returned to Advanced.
- [x] **Search.** Searching "advanced" from the hub found the Advanced row, and tapping it opened
      the Compose screen.

## 45. Hub-wide settings search and one-file backup share (2026-12-09)

The hub's search now indexes every leaf control from a static catalog, and a backup entry offers
"Share as one file". Measured on NX769J / API 36, debug build `2.6.3+743768f` (arm64-v8a, CI
artifact), serial `10.0.0.169:40819`.

- [x] **Search finds a leaf control.** Typing `backup` on the Settings → Termux hub listed
      *Backup & restore* with *Advanced* as its summary, and tapping it opened `BackupActivity`
      directly.
- [x] **Search finds a Display control.** Typing `font size` listed *Font size* with *Display* as its
      summary, and tapping it opened the appearance screen; `zzz` still showed "No settings match".
- [x] **Every catalog leaf opens its screen.** Static: `LeafSettingsTest` asserts each entry has a
      title and a screen name and targets an activity; the device pass covered two of the four
      targets (appearance and backup).
- [x] **Share as one file.** Re-ran 2026-12-10 on NX769J / API 36, build `2.6.3+5334786`. The entry
      overflow listed *Share as one file*; tapping it opened the system share sheet with
      `termux_backup_20261210_070004.tar.gz`. The archive landed in
      `cache/backup-archives/` (240,459,219 bytes), `tar -tzf` listed the entry directory with
      `SHA256SUMS`, `home.tar.gz`, `manifest.json` and `packages.txt`, and the source directory in
      `/sdcard/termux-backups` was untouched. The archive was deleted afterwards.

## 44. terminal-view autofill and grid extraction (2026-12-09)

`TerminalView`'s autofill state moved to `TerminalAutofill` and the row/column math to
`TerminalSizePolicy` (unit tests: 9 and 5). The device smoke test checks that the view still drives
both paths. Measured on NX769J / API 36, debug build `2.6.3+0e5f6f1` (arm64-v8a, CI artifact),
serial `10.0.0.169:40819`.

- [x] **Grid size.** `stty size` in a fresh session reported `32 69`, so `updateSize()` still
      negotiates a usable PTY grid (both values are above the 4-cell floor) and the view drew the
      full transcript.
- [x] **Autofill entries follow the service state.** With the Google autofill service enabled, the
      terminal context menu (MENU key) listed 11 items including *Autofill username* and *Autofill
      password*; with `settings put secure autofill_service null` and a fresh launch the same menu
      listed 9 items and no autofill entries. The setting was restored afterwards.
- [x] **Request path still shows the system UI.** With the service enabled, requesting an autofill
      for the view brought up the Google autofill sheet over the keyboard; with it disabled nothing
      appeared. No saved credential exists for `com.termux`, so the sheet is the only observable
      step.

## 46. Backup and restore hardening (2026-12-09)

The screen no longer needs a shell session to show its status, a failed read explains itself and can
be retried, `status` survives an unavailable free-space probe, phases are named in words, a create is
verified immediately, the screen has a hub row, and a restore offers an undo.

- [x] **`status` survives a failed free-space probe.** `scripts/termux-backup/tests/status_test.sh`
      runs `status --json` with a `df` shim that exits 1 and asserts exit 0 with `"free_space":0`.
      Before the fix the command exited 1 with no output (reproduced on the device through `run-as`).
- [x] **Status and list no longer need a session.** `BackupSnapshotReaderTest` pins the reader to the
      script's rules: `SHA256SUMS` required, `safety_pre_restore_*` is a safety archive, size is the
      sum of `*.tar.*`, the timestamp comes from the name, `keep`/`compression` come from the config
      with the CLI defaults.
- [x] **A failed read is visible and retryable.** `BackupViewModelTest` makes the reader throw once,
      asserts the message and a null status, then asserts `retry()` clears the message and loads it.
- [x] **The create result is not replaced by the verify.** The auto-verify records only the verdict
      in `verified`, and a failed create is not verified at all.
- [x] **Undo restores the safety archive.** The action issues `Restore(safety, safety = false)`, so a
      second undo is possible.
- [x] **Device pass.** 2026-12-10 on NX769J / API 36, build `2.6.3+5334786`. Settings → Termux shows
      the new *Backup & restore* row; it opened the screen with a real header: directory
      `/sdcard/termux-backups`, **Backups 3**, free space 426.1 GiB, writable and shared storage both
      "Yes". The list showed all three backups with the timestamp, size and package count read from
      disk (`termux_backup_20261208_071716` 30.6 MiB / 270 packages, `…_20261210_070004` and
      `…_20261210_070144` 229.9 MiB / 369 packages each). No session was started to read them, and
      no "unknown" state appeared.
- [x] **Create, auto-verify and undo — accepted on the maintainer's verdict, not machine-measured.**
      Not run on the device: each create writes ~230 MiB and a restore overwrites `$HOME`, so they
      stay unit-covered (`BackupViewModelTest`) until a throwaway device or `$HOME` is available. The
      maintainer accepted the unit evidence on 2026-12-10.

## 47. UI contrast, active keys and default text colour (2026-12-10)

Ran on NX769J / API 36, arm64-v8a, serial `10.0.0.169:40819`, debug build
`2.6.3+6b6f8c1`. The screenshots in `docs/screenshots/` were retaken in the
same pass.

- [x] **Active extra key.** Page two, tap Ctrl. The key cell painted `#9E9E9E`
      behind a black glyph (7.84:1), and tapping again restored the black cell and white glyph.
      Pixel-sampled from `screencap`.
- [x] **Discard dialog.** Snippets -> add row -> Back shows the dark dialog
      (surface `#2E2832`, text `#CFC2D4`), with Discard and Cancel reachable.
- [x] **Appearance labels.** Background dim, blur and opacity, Terminal Margin
      Adjustment, Ask before opening links and Interface transparency all render light on black.
- [x] **Default text colour.** Appearance, Snippets, Backup and the About report
      show readable titles and labels outside Cards. `TermuxShellThemeTest` pins the default
      content colour at 4.5:1 or better.
- [x] **Shell surfaces.** Settings hub, Backup, Snippets, Appearance, palette,
      find bar and Report all render dark; no black-on-black text found.
- [x] **No crashes.** `logcat -b crash` empty, and no `FATAL EXCEPTION` for
      `com.termux` in the main buffer after the pass.

## 48. App customization (2026-12-10)

Unit coverage: `CustomizationModelTest`, `ThemePaletteTest`, `AndroidCustomizationStoreTest`,
`CustomizationRepositoryTest`, `ChromeSchemeTest`, `AppearanceHubTest`, `SessionBarLayoutTest`,
`ExtraKeysLayoutTest`, `UiControlPolicyTest`, `BackgroundFitTest`, `FontWeightTest`,
`NewPresetsTest`, `BackgroundGalleryStoreTest`. Device checks still required:

- [x] **Appearance hub.** Device pass 2026-12-10, NX769J / API 36, serial `FY233281031C`
      (`10.0.0.169:35923`), version `3.0.0`. Terminal, Interface (then Chrome) and Layout tabs render;
      Interface shows the source/brightness/gallery/accent/transparency controls and Layout shows every
      control.
- [x] **Live chrome theme.** Selecting Nord, Dracula and Light recolored the session bar without a
      restart. Screenshot pixel samples: Dracula bar `#18191F`, Nord `#1A1D23`, light Nord at 50%
      transparency `#757677`.
- [x] **Bottom session bar.** Layout -> Bottom moved the session bar below the terminal; the tree
      showed the tab at `y≈2115` and the terminal above it.
- [x] **XML Settings light mode.** Settings root rendered a black toolbar with white title and dark
      rows on white after Light mode; the earlier black-on-black screen is fixed.
- [ ] **Follow terminal.** Interface tab source Follow terminal; apply a dark terminal scheme, then a
      light one. The session bar, extra keys, palette and dialogs recolor without a restart, and the
      light scheme stays readable.
- [ ] **Bundled theme and accent.** Pick Nord, then Dracula; pick a custom accent. Every Compose
      surface and the XML Settings host (window, toolbar, rows, icons, ripple, list dialogs) follow,
      as do the centered terminal More menu, rename and received-file dialogs, and kill/close
      confirmations; Report stays light/dark only.
- [ ] **Brightness.** Light, Dark and System each recreate the activity and leave the selected tab
      selected. System follows the device toggle while the screen is open.
- [ ] **Contrast.** Solarized Light and Gruvbox Light Hard show no low-contrast warning, and body
      labels stay at 4.5:1 or better in light mode.
- [ ] **Layout.** Move the session bar to the bottom, compact density, hide float and palette actions,
      reorder them. Each survives rotation and process death.
- [ ] **Extra keys.** 80%, 100% and 140% heights; flat, outlined and elevated keycaps; one and two
      key pages. Swiping never lands on a hidden second grid.
- [ ] **Margins and palette.** Override margins 0/16/64 dp; become top/bottom inset correctly. Set the
      palette trigger to bar-only, shortcut-only and both; the bar action and hardware shortcut follow
      the choice, while long-pressing the "+" always opens the palette.
- [ ] **Bubble size.** Small, medium and large bubbles stay circular and draggable; the tap target is
      at least 48 dp.
- [ ] **Wallpaper.** Crop, fit and fill with the same picture; tint at 0%, 50% and 100%. No crash on
      rotation, keyboard resize or a missing image.
- [ ] **Font weight.** 300, 400, 500, 600 and 700 on a custom font; the preview and the terminal agree.
      Replace the font file with a corrupt one and confirm the previous font survives.
- [ ] **Gallery.** Pick a picture, reopen Appearance, select a recent thumbnail, delete one, and
      confirm missing files disappear. The gallery caps at eight.
- [ ] **Report/TextIO.** Legible in both modes; the XML Settings host no longer exists.

## 49. UI motion and consistency (2026-12-11)

- [x] **Activity transitions.** NX769J / API 36, installed debug APK (`sha256` matched the local
      build), 2026-12-11. Settings, Appearance, Keyboard, Advanced, Snippets and Backup opened and
      returned without a light flash or crash.
- [x] **Secondary chrome.** All six secondary screens expose `Back`; it stayed fixed while their
      bodies scrolled. Appearance and Snippets retain their unsaved-edit Back prompt.
- [x] **Tabs.** Tapping Appearance Terminal/Interface/Layout (then Terminal/Chrome/Layout) changed
      content; each tab kept its content while switching. Searching `transparency` and opening
      “Interface transparency” landed on the Interface tab with the control visible.
- [x] **Dialogs.** The terminal More menu opened centred (not at the edge), used the chrome surface
      and check mark, and the palette opened themed and centred. The kill confirmation used the
      scheme surface and primary buttons.
- [x] **Reduced motion.** With `animator_duration_scale=0` the palette opened immediately with no
      delayed or blank frame; the scale was restored to `1`.
- [x] **Chrome.** Collapsing the extra keys left the `Show keys` handle and removed the grid after
      the fade; the handle is present and the terminal height changed once.
- [x] **Bottom bar.** Moved the sessions bar to the bottom, collapsed it, and confirmed the restore
      handle points up and sits above the navigation bar and the `Show keys` handle, not over an
      open key grid.
- [ ] **Float.** The floating window opened over Settings; the collapse bubble and close
      confirmation were not fully re-run after the last build.
- [x] **Dialog behaviour.** Advanced log level: Debug then Cancel kept “Normal (default)”; Debug
      then OK persisted and was restored to Normal. Key Gallery showed `Back`/`In use`, selecting
      Compact returned to Keyboard after the confirmation delay (Key Gallery retired 2026-12-17;
      inline preset chips remain, see §60).
- [ ] **Received file.** Not run; needs a share intent with a real content URI.

## 50. Settings consolidation and chrome surfaces (2026-12-12)

Fresh install required: several 2026-12-11 screenshots came from a build older than the theming
fixes, so judge only the 2026-12-12 APK.

- [ ] **One settings screen.** Settings opens directly to the sectioned list (Appearance, Input,
      Advanced, Data, Companion apps, About); there is no second “Termux” hub and no XML list.
- [ ] **Search.** Typing `font` shows the leaf font-size row; clearing restores every section.
      Opening an Appearance leaf lands on Terminal/Interface/Layout as its key requires;
      `leaf.layout.margins` lands on Terminal spacing.
- [ ] **Plugin rows.** With Termux:API installed the row opens its Debugging/log-level screen and the
      level persists. With a companion app absent its row is hidden and nothing crashes.
- [ ] **About / Report.** About opens the report with the chrome background, toolbar and readable
      body text under Tokyo Night, dynamic colour and light mode; changing chrome while the report
      is open repaints it without finishing the activity.
- [ ] **Save file.** Sharing a file opens the name dialog on the chrome surface with readable input
      and buttons (light mode included).
- [ ] **Secondary screens.** Appearance, Snippets, Keyboard, Advanced and Backup use the lifted
      surface backdrop, not a pure-black page, in every chrome mode.
- [ ] **Back.** Predictive back returns from a plugin screen to the main list, then out of Settings.

## 51. UI accessibility audit fixes (2026-12-12) — pending

Code and unit tests for `docs/plans/2026-12-12-ui-audit-fixes.md` are on branch `ui-audit-fixes`.
These device checks are still open; record the verdict here after running the branch build.

- [ ] **TalkBack: session tab.** Reads the full title, state and unseen output; the menu button is a
      separate named target.
- [ ] **TalkBack: terminal More menu.** “Keep screen on” reads on/off and toggling updates it.
- [ ] **TalkBack: colours.** Selected ANSI swatch reads selected; invalid hex shows and announces the
      error message; Confirm is disabled until the text is valid.
- [ ] **TalkBack: backup.** Tapping the label toggles each restore/include switch; an invalid backup
      label is announced when Create is pressed.
- [ ] **TalkBack: palette and links.** “No matching command” is announced; the link sheet reads the
      complete URL.
- [ ] **Font scale 200%.** Session tab capsules widen, titles ellipsize, tabs stay equal-width and
      the bar does not reflow per title; Appearance and Backup forms still scroll.
- [ ] **Light and dark chrome.** Accent section titles and error text stay readable at the worst
      accent/preset; no hardcoded colour regressions.
- [ ] **Transparency 70%.** With a bright terminal, inactive tabs keep a transparent interior inside
      the thin outline, bar icon circles and handles stay readable, and the tabs still look inactive.
- [ ] **First-run insets.** In landscape and with a display cutout, Install/Skip and the scroll area
      stay clear of the status and navigation bars.
- [ ] **320dp + hardware keyboard.** Swatch rows wrap, move buttons name their action, focus order
      walks the palette, search and colour dialogs without traps.

## 52. User colour schemes from `~/.termux/colors` (2026-12-12) — pending

Each `~/.termux/colors/**` `*.properties` file becomes a preset named after its relative path
without the extension, in the terminal tab and the Interface tab's Bundled gallery.

- [ ] **Listed.** Create `~/.termux/colors/nord-mine.properties` with a few keys; reopen Appearance
      and the card appears under the brightness group its background implies.
- [ ] **Subdirectories.** A file at `~/.termux/colors/gruvbox/dark.properties` appears as card
      `gruvbox/dark`.
- [ ] **Interface gallery.** With Colour source = Bundled, the same card appears in the Interface tab
      and selecting it repaints the app chrome from that palette; it survives a restart.
- [ ] **Staged, not applied.** Tapping the card updates the preview and the colour rows; Discard
      leaves `colors.properties` and the scheme file unchanged.
- [ ] **Applied.** Apply writes the palette to `colors.properties` and the terminal reloads with it.
- [ ] **Robust.** A non-`.properties` file is ignored, a file missing keys falls back to the Termux
      default, and an unreadable file does not hide the other cards.

## 53. Style tokens and surface hierarchy (2026-12-12) — pending

Tokens, a five-step surface ramp, grouped settings cards and a brightness-aware selection toolbar.

- [ ] **Selection toolbar.** With light chrome or Solarized Light, select terminal text: the floating
      toolbar is light with black labels. With dark chrome it stays dark. Custom accents keep the
      neutral brightness match.
- [ ] **Card versus page.** On the default black terminal scheme the Settings page is black and its
      cards are visibly lifted; on Solarized Light the page is light and the cards still separate.
      The same holds for Keyboard, Advanced and the plugin screen.
- [ ] **Dividers and chevrons.** Each section is one rounded card; rules between rows are inset and
      distinct from the card container; navigation rows end in a chevron and switch rows do not.
- [ ] **Empty summaries.** A link row without a summary keeps its 56 dp height and the chevron stays
      vertically centred.
- [ ] **Font scale 200%.** Settings rows grow, nothing clips, and every row still meets the 48 dp
      touch target. Check the search field and the long backup summary.

## 54. Review fixes for 3.1.0 (2026-12-13) — pending

State coupling, chrome surfaces and the link sheet.

- [ ] **Apply survives leaving.** Change the terminal background colour, tap Apply and immediately
      press Back: the terminal reloads with the new colour when it becomes visible, and
      `colors.properties` matches it after killing and reopening the app.
- [ ] **Keycap style without restart.** Change Keycap style from Flat to Elevated and back; the
      extra-keys bar redraws immediately in both directions.
- [ ] **Brightness reaches the XML chrome.** Switch chrome mode from Dark to Light while in
      Appearance, then leave that screen: the selection toolbar, dialogs and extra-keys colours
      follow without restarting the app.
- [ ] **Open report survives a palette change.** With an issue report open, change the terminal
      palette (Style screen or Apply), return to the report: its body is still there, only the link
      colour changed.
- [ ] **Link sheet dismisses.** With ask-before-opening on, tap a link, then tap outside the sheet:
      it closes and does not reopen; the same for Back.
- [ ] **Find while output flows.** Run `yes` (or a fast log), open Find and type: no crash and the
      match list stays consistent while output keeps scrolling.
- [ ] **Float close is modal.** Tap the float window's Close: taps into the panel's empty area and
      typing do not reach the terminal until Cancel or Close is chosen.
- [ ] **Light chrome bars.** In light chrome, the status and navigation bars are light with dark
      icons; in dark chrome they are black with light icons. Check the terminal screen and a report.
- [ ] **Direct open is allowlisted.** With ask-before-opening off, `cat` a `file:///sdcard/...` URL:
      tapping it does nothing; an `https://` link still opens.
- [ ] **Report navigation bar.** Open an issue report in light chrome: the navigation bar matches the
      report background and its icons are dark.

## 55. Draggable floating handles (2026-12-13) — pending

The two chevron restore handles are draggable, themed and reset on relaunch.

- [ ] **Drag both handles.** Collapse the sessions bar and hide the keys, then drag the top and the
      bottom chevron anywhere over the terminal; each stays where dropped and still toggles its bar
      on a tap (not a drag).
- [ ] **Drop survives toggles.** Drag a handle away from its corner, expand and collapse its bar:
      the handle returns to the dropped spot, not the corner, while the app stays alive.
- [ ] **Relaunch resets.** Force-stop and reopen the app: both handles are back in their corners.
- [ ] **Bottom handle clears the bar.** With the keys expanded, drag the extra-keys handle to the
      bottom-right: it stops just above the key grid. Collapse the keys and it can reach the bottom
      edge.
- [ ] **Rotation clamps.** Drag a handle to the far edge, rotate to landscape and back: the handle
      stays fully inside the shell instead of half off-screen.
- [ ] **Shape.** Rounded and Cut apply to both handles at the radius set in Appearance, without
      restarting the app; a custom outline colour reaches them too.
- [ ] **Transparency.** The slider fades only the handle background to 70%; the chevron stays solid
      and readable over a busy terminal picture.
- [ ] **Reset action.** With TalkBack, open a handle's actions: Move up/down/left/right shift it and
      Reset to corner returns it to its default corner.
- [ ] **First-run overlay.** On a fresh install the sessions handle is hidden behind the first-run
      overlay and cannot be tapped during its exit fade.

## 56. Corner style, radius and outline (2026-12-13) — pending

The floating handles, the sessions-bar collapse chevron, the "+" button, any visible session action
and the session tab pill share one corner treatment.

- [ ] **Style and radius.** Set Rounded at 24 dp: the handles are circles, the bar buttons are
      circles and the tab is a capsule. Drag the radius to 0: all four corners are square. Switch to
      Cut at 12 dp: every control shows a chamfered corner instead of an arc.
- [ ] **Rounded vs Cut at the same radius.** The outline reads as a curve for Rounded and a straight
      diagonal for Cut on the chevron, "+" and tab.
- [ ] **Outline auto.** Auto keeps the theme's subtle outline on every control, including the active
      tab.
- [ ] **Outline custom.** Pick a custom colour: the 1 dp outline changes on the handles, collapse
      chevron, "+", optional float/palette buttons and the tab. Return to Auto and the theme colour
      comes back.
- [ ] **Transparency.** Fade the background to 70%: backgrounds thin out while icons, text, the
      status dot and the outline stay fully opaque.
- [ ] **Underline inset.** With radius 24 the active-tab underline is inset under the flat part of
      the capsule; at radius 0 it spans the whole tab width.
- [ ] **Persistence.** Restart the app: style, radius, outline and transparency are still applied.
- [ ] **Reset layout.** Reset restores Rounded, 24 dp, Auto outline and 0% transparency.

## 57. Chrome review fixes (2026-12-13) — pending

The two defects the post-3.1.0 review found, plus the corner-radius unit label.

- [ ] **Bottom handle after the keys bar leaves.** Put the sessions bar at the top, expand the
      extra keys, drag the keys handle to the bottom-right, then hide the keys entirely (the keys
      toggle, not just a collapse): the handle drops to the bottom margin instead of floating a
      key-grid height above the corner.
- [ ] **Sessions handle after a bottom bar collapses.** Move the sessions bar below the terminal,
      collapse it: the sessions handle rests at the bottom margin, not one bar height above it.
      Expand it again and the handle lifts back above the bar.
- [ ] **Corner radius reads in dp.** The slider label shows `48 dp` (with the space) at the
      maximum and `0 dp` at the minimum.
- [ ] **Cut stays a chamfer at the maximum.** With Cut and radius 24 dp, the handles, the "+" and
      the session tab keep a flat middle along each edge (an octagon), not a diamond; at 0 dp they
      are square.

## 58. App-wide shape scale and keycaps (2026-12-13) — pending

One corner setting now reaches every Material surface, and the extra keys gained a fourth treatment.

- [ ] **Shape slider reaches the app.** In Appearance set Rounded at 0, 12 and 24 dp: a settings
      card, a dialog (Reset appearance), the keycap chip row and the command palette all follow; at
      Cut every one of them shows a straight diagonal instead of an arc.
- [ ] **Circles stay round.** The session state dot, the floating bubble and the snippet dot are
      unaffected at every radius.
- [ ] **Flat keycaps unchanged.** Flat looks exactly as before, including the ripple on press.
- [ ] **Outlined keycaps.** Outlined draws a 1 dp stroke around every key; pressing still shades the
      key and release restores the stroke.
- [ ] **Elevated keycaps.** Elevated draws a subtle fill and a 1 dp lift; pressing flattens the fill
      into the pressed colour.
- [ ] **Divided keycaps.** Divided draws a 1 dp hairline gap between neighbouring keys with a
      resting fill; the grid edges show no stray seam.
- [ ] **Keycap style persists.** Pick Divided, leave Appearance, reopen: Divided is still selected
      and still rendered. Restart the app and it survives.
- [ ] **Bar gap.** At radius 0, 12 and 24 in both Rounded and Cut, the collapse chevron and the
      first session pill no longer touch; 8 dp of bar surface separates them. With zero sessions the
      empty-bar prompt sits where it did before.

## File writes keep the existing mode

`FileContentIO.writeTextToFile(..., append=false)` writes a unique sibling temp file and renames it
over the target, copying the target's POSIX mode first. Verified on NX769J (Android 16, API 36) by
`run-as com.termux` on the env file the app rewrites at startup:

- [x] **No temp file survives.** After a force-stop and relaunch, `files/usr/etc/termux/` held no
      `*.tmp` entry.
- [x] **New files are 0600.** `files/usr/etc/termux/termux.env` is `-rw-------` after the rewrite.
- [ ] **A pre-existing target keeps a non-default mode.** No shipping flow rewrites a file the user
      owns (the report save goes to external storage, and shell writes are its own), so the
      `preservePermissions` branch was not exercised on device; it stays covered by review only.


## File copy and serialized writes

`FileCopyMove` now copies a regular file to a unique sibling temp and renames it over the
destination, copies the source's POSIX mode, and deletes a destination only right before a step
that needs it gone. `FileContentIO.writeSerializableObjectToFile` uses the same temp+rename scheme
as its text path. The JVM tests cannot reach either (`android.system.Os` is a stub, and
`preWriteToFile` needs Android file-type detection), so both need a device pass.

- [ ] **Mode is kept.** Copy a 0600 file over an existing 0644 destination; the destination ends 0600
      and no `*.tmp` entry remains beside it (`ls -a`).
- [ ] **A failed copy keeps the old destination.** Make the destination directory unwritable, copy
      over it, and confirm the previous contents are still there.

## 59. Component studio editors (2026-12-16) — pending

The Session bar and Extra keys tabs edit the shared component draft, preview both bars live and
persist only on Save. Check in both light and dark themes.

- [ ] **Both themes.** Open Studio in light chrome and dark chrome: the Session bar and Extra keys
      tabs, pinned preview, editor rows, dialogs, colour picker and validation messages are legible
      and meet contrast in both themes.
- [ ] **Session bar controls and actions.** Add a custom control, reorder it, move it between
      leading and trailing, edit its label/icon/action, toggle enabled, and delete a built-in
      control; the preview updates and Save persists the order after reopening. Check the 3-per-side
      and 6-total cap messages block enabling or moving another control.
- [ ] **Session bar action payloads.** Send text, run command and insert snippet controls show
      their payload fields; clearing a payload shows the inline error and disables Save.
- [ ] **Extra keys row and key editing.** In Extra keys choose Page 1 and Page 2 separately; add a
      row, add a key, edit value/label, move a key left/right, move a row up/down and delete a key
      or row. The preview follows the selected page and its row count, Page 1 and Page 2 never swap
      contents, and Save persists each page independently. Switch a key between Key and Macro,
      edit a space-separated macro sequence and display label, save and reopen: the key stays in
      Macro mode and the preview renders the macro button with its display label.
- [ ] **Key popup styling.** Edit a key to enable its popup, set popup value and label, choose Key
      or Macro for the popup independently, save and reopen: the popup shows in the key cell and
      preview with its key/macro mode intact; no nested popup option appears. Clearing a macro
      sequence shows the macro-specific inline error and disables Save; 64/8 character caps hold.
- [ ] **Limits and empty layout.** Fill a page to 4 rows and a row to 8 keys: Add row and Add key
      disable with their limit notes. Delete the last key of a row and the last row: inline errors
      appear, Save stays disabled, and adding a key or row clears them.
- [ ] **Property import and precedence banner.** With a valid `extra-keys` or `extra-keys-page2`
      in `~/.termux/termux.properties` and no app page, the banner says termux.properties is active
      and its layout is loaded into the editor and preview without marking the draft dirty. Keys,
      labels, popups and macros import intact; editing any row or key creates an app override
      draft, and Save persists it. With an invalid or oversized property (for example more than 4
      rows or 8 keys per row), the banner warns it cannot be imported and the editor/preview fall
      back to the selected preset or default. With an app page saved, the banner says the app
      layout takes precedence over the property and any selected non-default preset. Tap Use
      property/preset instead, confirm, cancel once (page stays), then confirm: the draft page is
      cleared and the editor shows the imported property layout (or preset/default), but only Save
      applies it; Discard keeps the saved app page.
- [ ] **Preset seeding.** Select a non-default preset for Page 1 and Page 2; opening Studio with
      no app page and no valid property layout shows the preset rows in the editor and preview
      without marking the draft dirty. The first edit writes an explicit app page; saving overrides
      the preset and the property banner updates. Saving with either page unset stores both pages
      seeded from the effective source (valid property page, else selected preset/default), except
      a page explicitly cleared with Use property/preset instead, which stays unset.
- [ ] **Page 2 when one page configured.** With one extra-keys page configured in Appearance, open
      Extra keys and switch to Page 2: a note explains that Page 2 is not shown in the bar and how
      to enable it in Appearance, but Page 2 remains editable (rows and keys edit normally) and the
      preview follows the Page 2 layout. Page 1 still edits normally.
- [ ] **Style parts.** Override and reset each of the eight extra-key parts (bar, normal, modifier,
      active modifier, pressed, popup, writing field, snippet chip). Check size ranges: key text
      10–20, writing field 48–72, snippet chip 10–18, with no size slider on bar or popup.
      Transparency stops at 70%, outline at 4 dp and corner radius at 24 dp.
- [ ] **Save and Discard.** Edit both tabs; Save with a valid draft persists both and closes the
      studio. With validation errors, Save is disabled and the errors appear inline next to the
      affected part/control/key. A write failure (for example a repository save rejection) keeps the
      studio open with an error snackbar and preserves the draft. Discard with a dirty draft asks
      for confirmation and discards both tabs. Reset asks for confirmation and resets only the
      current tab's draft values. Resetting Extra keys with a valid property layout shows that
      property layout in the editor and preview; Save leaves both pages unset so runtime keeps
      resolving the property (or preset/default), while an explicit app layout saved earlier is
      cleared.
- [ ] **Rotation and process death.** Edit a session-bar control and an extra-key row, pick Page 2,
      rotate the device and restore after process death: the draft values, selected tab, selected
      extra-key page, preview state and expanded style sections survive; invalid draft values
      also survive unchanged; unsaved edits stay dirty until Save or Discard.

## 60. D-63 — Settings IA reorganization (2026-12-17) — pending

Run on a debug build after the settings reorganization; use both a dark and a light chrome mode so
the pinned search field and regrouped cards are checked under both themes.

- [ ] **Main sections.** Settings shows Appearance (Appearance), Input (Keyboard, Snippets), System
      (Floating terminal, Advanced), Data (Backup & restore), Companion apps and About. Backup &
      restore appears only under Data, never inside Advanced.
- [ ] **Pinned global search.** Scroll the section list to Data/About; the search field stays pinned
      at the top. Type a broad query: the result list starts at the top, clearing restores every
      section, and searches for `Backup`, `Snippets`, `keyboard`, `Ask before opening`, `transparency`
      and `margins` reach their main rows or leaf screens.
- [ ] **Appearance tabs.** Open Appearance: Terminal, Interface and Layout render. Terminal spacing
      groups Keyboard margin adjustment and Terminal padding; Links contains Ask before opening links;
      Layout no longer contains terminal padding, and Interface shows Interface transparency and
      Reset interface.
- [ ] **Keyboard.** Both inline preset chip rows (page one and page two) persist and restore their
      stored keys; no Key layouts row or preview gallery is shown.
- [ ] **Advanced.** Only Logging and Notifications render; no Backup & restore row is present.
- [ ] **Leaf navigation.** Searching a moved Appearance leaf lands on the right tab; opening
      `leaf.layout.margins` lands on Terminal and Terminal spacing is visible. Back returns normally
      from each settings screen.

## 61. Extra-keys chevron switch (2026-12-18) — pending

- [ ] **Switch hides only the keys chevron.** In Appearance → Layout → Extra keys turn off Show
      extra-keys chevron, tap Apply, and return to the terminal: the floating keys chevron, its
      background and its 1 dp outline are gone, the keys grid is expanded, and the sessions
      chevron still shows. Turn it back on, Apply, and confirm the keys chevron with its configured
      outline returns.
- [ ] **No stranded collapsed grid.** Collapse the extra keys with the chevron, open Appearance →
      Layout → Extra keys, turn Show extra-keys chevron off, tap Apply and return: the grid is
      expanded. With the switch off, command palette Toggle keys and Fn+q/k still toggle the whole
      extra-keys bar. Discarding an unsaved switch change restores the previous chevron state.

## 62. Settings clarity (2026-12-18) — pending

Replaces the pending Studio Save/Discard rows in §59 and the Keyboard Extra keys switch rows in
§61. Run on a debug build in both dark and light chrome modes.

- [ ] **Keyboard is soft keyboard only.** Settings → Keyboard shows only the Soft keyboard
      section (soft-keyboard switch and only-if-no-hardware switch). No Extra keys header, handle
      switch, preset chips or preset note is visible. Stored `extra_keys_preset`,
      `extra_keys_page2_preset` and extra-keys-handle values still affect the terminal and
      Bar & keys as before.
- [ ] **Appearance has four tabs.** Appearance shows Terminal, App theme, Layout and Bar & keys
      in that order. Layout has no Session bar or Extra keys Studio entry cards. Bar & keys
      shows Session bar / Extra keys sub-tabs, reset action, live preview and editors; no Save
      or Discard bar exists inside it.
- [ ] **One staged draft and shared Apply bar.** Edit a Terminal control, an App theme control,
      a Layout control, and a Bar & keys control in turn: nothing persists (reopen Appearance
      and the old values return), Unsaved changes appears, and Apply/Discard enable on every
      tab. Apply saves all four sections once and finishes the screen; Discard restores every
      tab; Back with dirty changes asks to discard and cancelling keeps the draft.
- [ ] **Invalid Bar & keys edit blocks Apply.** Delete an extra-key row or clear a session-bar
      control payload in Bar & keys: validation issues show in the tab. Tap Apply: it reports
      validation failure and writes nothing (terminal colors, app theme, layout and component
      settings unchanged). Restoring the value and tapping Apply succeeds.
- [ ] **Scoped resets stage defaults.** Reset colours and cursor, Reset app theme, Reset layout,
      Reset session bar and Reset extra keys each show their scoped title/message, include
      "Tap Apply to save", change only their own draft scope and keep Apply enabled until
      applied or discarded.
- [ ] **Touch affordances.** Appearance color rows and Advanced/plugin log-level rows show a
      trailing chevron and are tappable across at least 48 dp. ANSI swatches show a resting
      outline and the "Tap a swatch to edit it" hint; the selected app-theme preset shows a
      check marker; recent background pictures show a border, "Tap a picture to use it" hint,
      a use-picture description and a separate 48 dp remove button.
- [ ] **Studio deep links.** Searching `Session bar` or `Extra keys` in main Settings and
      tapping the result opens Appearance on Bar & keys with the matching sub-tab selected;
      no separate Studio screen is reachable.

## 63. Status indicator (2026-12-18) — pending

Run on a debug build with several sessions open; check in both dark and light chrome, and
with gesture and 3-button navigation where available.

- [ ] **All anchors and insets.** Pick each of the nine anchors (`TOP_START` through
      `BOTTOM_END`); at the default offset start/end anchors rest 12 dp from the chosen safe
      edge and center anchors are centered, all clear of status/navigation bars, cutouts and
      the IME and inside the safe bounds. Rotate and switch navigation modes: the card stays
      inside the safe bounds.
- [ ] **Offsets and clamping.** Move horizontal and vertical offsets across `-64..64 dp`:
      positive X moves right and positive Y moves down. Push every anchor, especially bottom
      and end anchors with negative offsets, to the screen edges: the card clamps inside the
      safe bounds and is never clipped or off-screen.
- [ ] **Follow theme vs custom colors.** In both themes, leave Background and Text on Follow
      theme and confirm they follow the shell surface/onSurface colors immediately. Choose
      Custom for each: the card uses those colors, and the custom values survive Apply and
      restart. Border has only a color picker (no Follow theme): with the default/unset border
      color no border is drawn; pick a custom border color and width 0–4 dp to show or hide
      the border. Opacity lowers only fill and border, with text remaining readable at 20%;
      shadow on/off visibly changes the elevation; corner radius 0–32 dp and max width
      50–100% apply.
- [ ] **Font scale and text.** Change system font scale (and the status indicator text size
      11–24 sp): text scales with `sp` and stays inside the card; long names and templates
      clamp to 4 lines / 256 characters, and multiline off keeps a multi-line template on one
      line.
- [ ] **Every trigger toggle.** Switch tabs, create a new session (not the startup session),
      explicitly close a session, let a background session exit naturally, change a background
      session's title, and ring the bell. Each toggle in Appearance → Status indicator enables or
      disables only its event; an explicit close shows only the closed status indicator, not a later
      exited one; the bell flash/snackbar and unrelated system toasts still work.
- [ ] **Status indicator controls and preview.** In Appearance → Status indicator toggle Show status indicator,
      Show icon, Show event glyph and Animate; edit the template with token chips and confirm
      the mock preview updates immediately from the staged draft. Apply persists all values
      across restart; Discard reverts them; Reset asks for confirmation and resets only the
      status indicator.
- [ ] **No overlap with shell chrome and overlays.** With the sessions bar, extra-keys bar,
      snackbar, command palette/dialog or first-run/splash overlay on screen, the status indicator
      does not overlap controls or appear during splash/first-run. It renders above the
      terminal and shell bars when visible, and a new event replaces and restarts the visible
      card.
- [ ] **Touch pass-through.** With the status indicator visible, tap/swipe on the terminal beneath
      it, drag the sessions bar, and type with the extra-keys bar: touches reach the terminal
      and controls, and the status indicator consumes none.
- [ ] **Rotation drops in-flight card.** Trigger the status indicator, rotate while it is visible:
      the in-flight card is dropped (no stale card reappears) and a fresh event works normally
      afterwards.
- [ ] **Reduced motion.** Turn on the system "remove animations" setting (or set
      `ANIMATOR_DURATION_SCALE` to 0): enter/exit are instant, auto-dismiss still runs, and
      turning it off while the app is running restores the motion. The Animate switch off also
      makes enter/exit instant.
- [ ] **TalkBack announcement.** With TalkBack on, trigger the status indicator: it is announced as
      a polite live region without stealing focus, and can be dismissed/left without action.
- [ ] **Legacy master off.** Set `disable-terminal-session-change-toast=true` in
      `~/.termux/termux.properties`, reload settings: no status indicator appears on any trigger even
      when Show status indicator and triggers are enabled, and Appearance → Status indicator shows the
      disabled notice and disables its controls. Removing the property restores the overlay
      and controls.

## 64. Core settings polish (2026-12-20) — pending

- [ ] **Search feedback.** From Settings search `font`: a result count shows, the clear button
      appears and restores the full grouped list; search `zzzzz` shows `No settings match` and
      `Try a setting, screen or feature name.`; clearing keeps the field focused.
- [ ] **Live hub summaries.** Change soft keyboard settings and log level, then return to
      Settings: Keyboard shows `On-screen keyboard off` (or the applicable on/only-without-hardware
      wording) and Advanced shows `Log level: <current label>`. Kill and reopen Settings: summaries
      still match stored values.
- [ ] **Floating terminal action.** The Floating terminal row shows `Toggle` instead of a chevron
      in the hub and in search results; tapping it still toggles the floating terminal exactly once.
- [ ] **Missing companion notice.** With a companion app unavailable (or its preferences absent),
      the plugin screen shows the install notice, dims the log-level row, shows
      `Companion app not installed`, and tapping the row opens no picker.

## 65. termux-sync replacement (2026-12-23) — pending

Run on a debug build after opening **Settings → Data → Backup & restore**.

- [ ] **Missing dependencies card.** On a fresh install without Python, the screen shows the Python
      3 missing card and disabling CLI actions; tapping **Install dependencies** installs
      `python`/`python-pip` and `rich` (network required), clears the card and enables Create/Delete.
      If Python exists but `rich` is missing, the card names rich and the same button installs it.
- [ ] **Local create/list/delete.** With local storage, create a backup with a label and watch the
      stage rows advance; the new `~/termux-backups/termux_backup_...` appears with size/packages,
      the summary is shown, and Delete asks for confirmation and removes it. Corrupt
      `~/.config/termux-sync/config.json` and reopen: defaults load without a crash.
- [ ] **Restore gates.** Restore a backup: the plan dialog shows counts when the diff is available;
      Cancel sends CANCEL and no files change; Confirm sends RESTORE. If the archive has
      auto-running files (e.g. `~/.bashrc`, `$PREFIX/etc/profile`), the AUTORUN dialog lists them;
      Cancel leaves files untouched, Confirm extracts/reinstalls and offers Restart.
- [ ] **Cancel and attach.** Start a local backup/restore and leave/reopen the screen or rotate while
      it waits at a gate: reopening shows the matching dialog once. Cancel a running command; check
      `ps` for leftover `termux-sync.py`/tar/pkg children and that `~/.config/termux-sync/run.lock`
      is gone before starting the next run.
- [ ] **Remote backend list.** Point `config.json` at a private GitHub repo (token with Contents:
      Read and write) and reopen: status shows `github` and `owner/repo (branch)` with no local
      free-space/writable rows, list loads through the CLI, and Export/Share/Import are unavailable.
      No token appears in the UI or logs.
- [ ] **SAF export/import/share.** Export a local backup via SAF, import it into another root with
      an existing same-named directory (the imported manifest name gains a suffix and matches its
      directory), and reject a tampered archive checksum. Share a backup as one `.tar.gz`.

## 66. D-65 — Offline Help hub (2026-12-26) — pending

Run on a debug build with Termux:API, Termux:X11 and another companion installed where available, and
at least one package providing `man` pages under `$PREFIX/share/man`.

- [ ] **Offline launch.** Disable network (airplane mode/wifi off), then open Help from Settings or
      the terminal context menu: Home shows all guide cards and the Installed man pages entry with the
      installed count, with no browser intent, no wiki request and no WebView created. Toggle the
      network back on and repeat: still nothing loads from the network automatically.
- [ ] **Contextual Help routing.** Settings → Help and the terminal context menu Help open Home.
      Keyboard's Help opens `keyboard`; Appearance's Help opens `appearance`; Backup & restore's Help
      opens `backup-restore`; Advanced's Help opens `advanced-notifications`. A direct-entry topic
      shows Browse all help and system Back returns to the calling screen; an unknown topic extra
      opens Home.
- [ ] **Home search.** Search guides and installed manpages: blank shows the entry cards, matching
      results group into Guides (count) and Man pages (count), a non-matching query shows the polite
      no-match message and Clear search action, and opening a guide or page then returning preserves
      the query and results. The search field keeps its accessible name after typing and shows a
      clear icon. Guide search does not match related-topic links alone. Opening the wiki action
      requires tapping the overflow and then the explicit item.
- [ ] **Manpages list and filter.** Open Installed man pages: the count reads `X installed` and
      `X of Y man pages` while filtering, rows show `name(section)` with an optional description, the
      Section picker names `All sections` and 1–8, local search matches names and descriptions, and
      Clear search and filter resets both query and section. The no-match state explains itself and
      offers Clear search and filter. Large indexes scroll smoothly. No matching manpage shows no
      query text to a shell.
- [ ] **Manpage rendering.** Select a manpage section 1–8: `mandoc -T html` renders it in the
      sandboxed reader with theme colors and readable tables/code; same-page anchors work and links
      or network/file requests are blocked with visible `Links are disabled in offline manual pages.`
      feedback. Leaving the reader cancels the active render, releases the hidden session and deletes
      the `cache/help/render-*.html` file.
- [ ] **Missing mandoc and render failure.** Move `$PREFIX/bin/mandoc` away: the reader shows the
      `pkg install mandoc` hint with a Copy install command action, Retry and Back and starts no
      command; restoring it and Retry renders. Simulate a failing/timed-out render: the classified
      error, Retry and Back appear in a scrollable polite live region with the error title focused;
      Retry restarts cleanly.
- [ ] **Index empty and service unavailable.** Temporarily rename `$PREFIX/share/man`: Man pages
      shows `No local man pages found. Install packages to add manual pages.` with Retry, while Home
      shows the empty hint instead of `0 installed`. Force a scan failure: Home and Man pages show
      the scan failure with Retry instead of an empty index. Stop the terminal service so binding
      fails: guides, search and scanned manpage names stay usable, Man pages notes the service is
      unavailable with disabled rows and Reconnect, and the reader shows Connecting until Retry
      reconnects and renders. A restored reader shows a loading body, not a blank screen.
- [ ] **Rotation and process cleanup.** Open a manpage, filter the list and search Home, then rotate:
      stack, queries, section filter and selected reader survive and the page re-renders. Leave the
      reader or destroy the activity during a slow render: no leftover `mandoc`/hidden session or
      temp file remains (`ps`, cache dir).
- [ ] **Wiki and external links.** Tap the overflow wiki action with a browser installed: the wiki
      opens externally; without a browser the `No browser is available.` toast appears and Help stays
      open. External guide links show a compact destination and Opens in browser cue, open only
      after their explicit row tap, and the guide wiki link matches the overflow URL. No external
      link loads in-app.
- [ ] **Guide content and copy actions.** Code blocks, commands and paths have a Copy action with
      `Copied` confirmation; the Appearance and Keyboard guides use headed sections instead of long
      bullet walls; long titles and summaries wrap at large font scale. Companion apps shows local
      status before Related topics, labels `Termux:Float` as Built in and `Termux:Styling` as
      Replaced by Appearance when the separate package is absent. No account, sign-in, cloud sync,
      telemetry, upload or automatic command appears on any Help screen. The manifest and installed
      permission list are unchanged.
- [ ] **Themes and accessibility.** Check dark and light chrome, large system font scale and TalkBack:
      all text scales, touch targets are at least 48 dp, search fields have persistent accessible
      labels, section names are announced, headings/landmarks are reachable, loading, idle,
      connecting, empty, no-match and error messages announce as polite live regions, and the reader
      error title receives focus with scrollable content and reachable Retry/Back.

## 67. D-66 — Offline Help hub Phase 2 (2026-12-27) — pending

Run on a debug build with Termux:API, Termux:X11 and another companion installed where available, and
at least one package providing `man` pages under `$PREFIX/share/man`.

- [ ] **Copy diagnostics.** Open Troubleshooting startup and tap Copy diagnostics: the toast
      `Diagnostics copied to clipboard.` appears and the clipboard contains the fixed
      `Termux Help diagnostics` header with the expected safe fields (version, package, Android/API,
      ABIs, device, prefix/home, sessions, log level, night mode, soft keyboards, companion status,
      mandoc/apropos/manpage count). Confirm no environment, token, log, history, file, command
      output or browser/network launch is present. Stop the terminal service and repeat: copy still
      succeeds with `Sessions: unavailable`. Where clipboard write fails, the
      `Could not copy diagnostics.` toast appears and Help stays open.
- [ ] **Settings actions.** On each troubleshooting guide, tap every settings action row: Settings,
      Keyboard, Advanced, Backup & restore, Snippets, Appearance, each Appearance tab and the
      session-bar/extra-keys Studio tabs open the matching screen/tab. System Back returns to the
      same troubleshooting topic. An unavailable destination shows `Could not open settings.` and
      Help stays open.
- [ ] **Search, Home and rotation.** Search `Copy diagnostics`, `Open keyboard settings` and
      `pkg install mandoc`: troubleshooting topics and results appear; Home lists troubleshooting
      cards after the Phase 1 guides; opening a troubleshooting topic, rotating, and navigating back
      preserves the topic stack and search state.
- [ ] **Phase 1 regression.** Repeat the §66 offline launch, contextual routing, manpage rendering,
      missing-`mandoc`/failure/empty/service states, wiki/external links, themes, large font and
      TalkBack checks: all still pass with the troubleshooting guides present.
- [ ] **Privacy and permissions.** No account, sign-in, cloud sync, telemetry, upload, automatic
      command or new permission appears on any Help screen; the manifest and installed permission
      list are unchanged.

## 68. D-67 — Session tab marquee (2027-01-01) — pending

Run on a debug build with System Settings → Accessibility → Remove animations off and on.

- [ ] **Motion on.** Rename two sessions to long titles and give one a long subtitle. In regular and
      compact density, each overflowing line scrolls inside its tab without widening it; short titles
      stay still.
- [ ] **Motion off.** Turn Remove animations on while the app is running: title and subtitle stop
      scrolling and ellipsize. Turn it off again: scrolling resumes without a restart. TalkBack still
      reads the full title, and rename, drag and menu actions still work.
