# UI motion and consistency design

**Status:** approved 2026-12-11. **Decision owner:** maintainer.

## Problem

The app has nine activities and many Compose overlays. In-shell chrome uses bespoke springs and
fades, while activity navigation uses OEM defaults and most dialogs, tabs and lists switch
instantly. An audit found 24 concrete defects: unreachable fades, missing exits, teleporting float
transitions, inconsistent back affordances, lost tab state, wrong settings-search destination,
inset/dim errors, and two dialog visual languages.

## Goals

1. One motion contract for every user-visible surface.
2. One screen scaffold for secondary Compose screens, including a fixed back control.
3. Fix every defect in the audit without replacing the multi-activity structure.
4. Respect reduced motion everywhere.

## Motion contract

`ui/theme/Motion.kt` owns the durations, easings and specs:

- short exit / micro: 120 ms
- medium enter: 200 ms
- long surface: 300 ms
- `ShellEaseOut` stays the shared easing
- `shellSpringSpec()` and `shellSettleSpec()` stay for pop/settle motion

Every helper observes `LocalShellAnimationsEnabled`; when false it returns `None`/`snap`.

Transitions:

- **Activities:** `android:windowAnimationStyle` on secondary themes. Incoming fades and slides
  24 dp from the end; outgoing fades. Return reverses. Same duration both ways.
- **Dialogs/overlays:** one `ShellDialog` wrapper. Content fades and scales 0.96 → 1; on close it
  plays the reverse before the caller removes it. Platform dim only; no manual extra scrim.
- **Tabs:** `AnimatedContent` with `SaveableStateHolder`, so each Appearance tab keeps its scroll.
- **Lists:** `Modifier.animateItem()` on changing rows.
- **Chrome:** sessions bar, extra keys, snippet chips and handles fade. The extra-keys fade
  finishes before its single height collapse. State dots and unseen halos animate colour/alpha.

## Screen chrome

`ScreenScaffold` provides a fixed `TopAppBar`: 48 dp back button, title and optional actions, with
the body below it. Used by Keyboard, Advanced, Appearance, Snippets, Backup and Key Gallery.
Settings keeps its XML toolbar. File Receiver gets the dark secondary theme. Help gets the same
window animation.

Back handling moves to `OnBackPressedDispatcher`; the manifest enables predictive back where the
platform supports it.

## Defect fixes

| Audit item | Fix |
|---|---|
| Extra-keys hard cut | fade content for 120 ms, then collapse height once |
| First run hides splash / pops out | skip splash while onboarding is visible; animate onboarding out |
| Link sheet no hide | keep the sheet composed until `hide()` finishes |
| Float collapse teleport | animate the window out; show the bubble at the window position |
| Key gallery no confirmation | render the selected card, delay finish, add back control |
| No activity transitions | shared window animation style |
| Back affordance inconsistent | `ScreenScaffold` on every secondary Compose screen |
| Settings search wrong Appearance tab | pass tab and target key through the intent |
| Appearance tab scroll lost | `SaveableStateHolder` around tab content |
| Bottom bar handle overlap/wrong chevron | place the handle by bar placement; use the matching chevron |
| Log-level dialog contradiction | local selection; OK commits, Cancel reverts |
| Two dialog languages | app dialogs route through the shared Material dialog styling |
| Palette insets / double dim | safe-drawing + IME insets; platform dim only |
| File Receiver light flash | dark secondary theme in the manifest |
| Dead pager alpha | remove after the fade-before-collapse change |
| Handle asymmetry | both handles use the same fade |
| Snippet chips pop | animate visibility and size |
| Float close panel pops | scrim + `AnimatedVisibility` |
| State dot snaps | animate colour and halo |
| Secondary transparency over black | opaque shell background on secondary screens |
| Meaningless `snippetsRowVisible` | remove the parameter or wire it to the real state |
| Palette double-dim | covered by the dialog change; verify on device |
| Doc drift | update outstanding-work and manual-checks |
| Legacy back | `OnBackPressedDispatcher` + predictive-back opt-in |

## Testing

Unit tests cover motion policy, Appearance target routing, log-level commit/cancel, bottom-bar
handle placement and float bubble placement. Compose tests cover tab switching, More menu, dialog
visibility, and list animation state. The gate is `./gradlew test`, `:app:lintDebug` and
`:app:assembleDebug`; the device pass covers both bar placements, reduced motion, every secondary
screen, back, dialogs and float collapse.
