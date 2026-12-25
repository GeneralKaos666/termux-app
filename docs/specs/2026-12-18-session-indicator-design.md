# Customizable status indicator design

**Status:** implemented. **Decision owner:** maintainer. **Date:** 2026-12-18.

## Problem

Switching terminal sessions shows a fixed Android `Toast`: `[<index>] <name>` and optionally
the terminal title on a second line, always at the top centre, for the system toast duration.
Users can only suppress it with `disable-terminal-session-change-toast=true` in
`~/.termux/termux.properties`; they cannot change its position, look, content, or when it
appears. The same fixed toast path also reports background title changes and background
session exits.

## Goals

- Replace session-specific toasts with an in-app Compose status indicator rendered inside
  the Termux shell.
- Let users customize when it appears, what it shows, where it appears, and its visual style.
- Edit it in Appearance with a live preview, staged through the existing Appearance
  Apply/Discard flow.
- Preserve existing defaults and the legacy `disable-terminal-session-change-toast` master
  switch.
- Keep the feature within the `:app` module; no package, companion-app, or
  `:termux-shared` public-API change.

## Non-goals

- No tap/swipe actions or interactive controls on the status indicator in this version.
- No custom fonts, images, icon packs, or arbitrary external drawables.
- No display outside `TermuxActivity` (no system-wide overlay or WindowManager permission).
- No changes to unrelated system toasts (terminal reset, link errors, etc.).
- No backup archive changes; status indicator settings stay in app-private preferences like the
  existing layout/chrome settings.

## Current state

- `TermuxTerminalSessionActivityClient.notifyOfSessionChange()` calls
  `mActivity.showToast(toToastTitle(session), false)` on tab switch.
- `onTitleChanged()` shows `toToastTitle(updatedSession)` for non-current sessions and
  `onSessionFinished()` shows `toToastTitle(finishedSession) + " - exited"` for non-current
  sessions.
- `TermuxActivity.showToast()` creates an Android `Toast` with `Gravity.TOP`; generic toasts
  and these session notifications share it.
- `toToastTitle()` builds `[<index>]`, optional `mSessionName`, and optional terminal title.
- `TermuxTerminalSessionActivityClient` checks
  `TermuxSharedProperties.areTerminalSessionChangeToastsDisabled()` only on session switch.
- `AppCustomization` (`ChromeThemeSettings`, `LayoutSettings`) is persisted by
  `AndroidCustomizationStore` in the app-private `termux_appearance` preferences and edited
  through the staged `AppearanceState` / `AppearanceCommitter` flow.
- `TerminalShellHost` owns the Compose shell; `ShellChromeState`, `SnackbarState`, and other
  Compose-observable state objects are mutated from the Java/Kotlin activity.
- `AppearanceActivity` currently hosts Terminal, Interface, Layout and Bar & keys tabs.
  `LeafSettings` registers searchable leaf controls; `SettingsCatalog`/search tests pin the
  navigation contract.

## Architecture

### Domain model

New pure package `com.termux.app.domain.customization.statusindicator` (no Android or Compose
imports), matching `LayeringTest` rules:

```kotlin
enum class StatusIndicatorAnchor {
    TOP_START, TOP_CENTER, TOP_END,
    CENTER_START, CENTER, CENTER_END,
    BOTTOM_START, BOTTOM_CENTER, BOTTOM_END,
}

enum class StatusIndicatorEvent {
    SWITCH, CREATED, CLOSED, EXITED, TITLE_CHANGED, BELL,
}

data class StatusIndicatorTriggers(
    val switch: Boolean = true,
    val created: Boolean = false,
    val closed: Boolean = false,
    val exited: Boolean = true,
    val titleChanged: Boolean = true,
    val bell: Boolean = false,
)

data class StatusIndicatorSettings(
    val enabled: Boolean = true,
    val template: String = "[{index}] {name}",
    val triggers: StatusIndicatorTriggers = StatusIndicatorTriggers(),
    val anchor: StatusIndicatorAnchor = StatusIndicatorAnchor.TOP_CENTER,
    val offsetXdp: Int = 0,
    val offsetYdp: Int = 0,
    val maxWidthPercent: Int = 90,
    val textSizeSp: Int = 14,
    val paddingHorizontalDp: Int = 16,
    val paddingVerticalDp: Int = 8,
    val backgroundArgb: Int? = null, // null = follow shell surface
    val textArgb: Int? = null,       // null = follow shell onSurface
    val opacityPercent: Int = 100,
    val cornerRadiusDp: Int = 24,
    val borderWidthDp: Int = 0,
    val borderArgb: Int? = null,
    val shadow: Boolean = true,
    val durationMs: Int = 2000,
    val animate: Boolean = true,
    val showIcon: Boolean = true,
    val showEventGlyph: Boolean = true,
    val multiline: Boolean = true,
)
```

`StatusIndicatorPayload` captures one event for rendering:

```kotlin
data class StatusIndicatorPayload(
    val index: Int,
    val id: Int,
    val count: Int,
    val name: String?,
    val title: String?,
    val cwd: String?,
    val event: StatusIndicatorEvent,
    val timestampMs: Long,
)
```

`AppCustomization` gains `val statusIndicator: StatusIndicatorSettings = StatusIndicatorSettings()`.
`sanitized()` clamps every value on load and before save:

| Field | Range / rule |
|---|---|
| `template` | at most 256 chars |
| `offsetXdp`, `offsetYdp` | `-64..64` dp |
| `maxWidthPercent` | `50..100` |
| `textSizeSp` | `11..24` sp |
| `paddingHorizontalDp`, `paddingVerticalDp` | `4..32` dp |
| `opacityPercent` | `20..100` |
| `cornerRadiusDp` | `0..32` dp |
| `borderWidthDp` | `0..4` dp |
| `durationMs` | `500..8000` ms |
| `backgroundArgb`, `textArgb`, `borderArgb` | forced opaque ARGB when non-null |
| enum values | unknown names fall back to defaults |

### Template rendering

Pure function `renderStatusIndicatorTemplate(template, payload, multiline)`:

- Supported tokens: `{index}`, `{id}`, `{name}`, `{title}`, `{cwd}`, `{count}`, `{event}`,
  `{time}`. `{event}` renders a localized event label. `{time}` renders local `HH:mm` from
  `timestampMs`.
- Unknown tokens stay literal (for example `{unknown}`) so typos are visible in the preview.
- Empty optional values (`name`, `title`, `cwd`) render empty; whitespace around a removed
  token collapses and empty lines are dropped when formatting.
- When `multiline` is false, line breaks in the template render as single spaces.
- Final output is limited to 4 lines / 256 characters.

`showIcon` controls a Termux/session glyph; `showEventGlyph` controls a small event glyph
(closed set mapped per `StatusIndicatorEvent`, falling back to the session glyph). Both are extra
content around the rendered text, not template tokens.

### Persistence

- Extend `CustomizationStore` with `saveStatusIndicator(settings)` and load `status_indicator` inside
  `load(defaultMode)`.
- `AndroidCustomizationStore` stores the status indicator settings in the existing app-private
  `termux_appearance` preferences, encoded as one version-less JSON value under a
  `status_indicator` key; malformed or missing JSON falls back to defaults, then sanitizes.
- `CustomizationRepository` gains `updateStatusIndicator(settings)`, writing first and then
  emitting the sanitized state, matching `updateChrome`/`updateLayout`.
- Existing installs default to the model above. Settings saved under the legacy `indicator` key
  are loaded as a fallback and migrated to `status_indicator` on the next save.

### Runtime flow

- New `StatusIndicatorState` (Compose-observable, like `SnackbarState`) is owned by
  `TermuxActivity` and passed into `installTerminalShellHost` / `TerminalShellHost`.
  It holds the current `StatusIndicatorPayload` and a monotonic `sequence`.
- Activity helper `showStatusIndicator(event, session)` checks:
  1. the legacy master switch `areTerminalSessionChangeToastsDisabled()`,
  2. `StatusIndicatorSettings.enabled`, and
  3. the matching `StatusIndicatorTriggers` flag.

  It then captures `index`, `id`, `count`, `name`, `title`, `cwd` (guarded, empty on failure),
  `event`, and `timestampMs` into a payload and posts it to the state. Posting increments
  `sequence`; a new event replaces a visible status indicator and restarts its timer.
- Emit sites:
  - `SWITCH`: `TermuxTerminalSessionActivityClient.notifyOfSessionChange()` replaces the
    session-change toast.
  - `TITLE_CHANGED`: `onTitleChanged()` for non-current sessions replaces the current toast.
  - `EXITED`: `onSessionFinished()` for non-current sessions replaces the current toast.
  - `CREATED`: user-created sessions after the initial/startup session only.
  - `CLOSED`: explicit user close/finish paths. An explicit user close suppresses the
    follow-on `EXITED` for that session so only one status indicator shows.
  - `BELL`: existing `showBellFlash()` path; the existing chrome flash and snackbar remain
    unchanged and the status indicator is an additional optional signal.
- Generic `Toast` paths remain as they are. Session events arriving while the activity is not
  visible, or while the splash or first-run overlay is showing, are dropped. Rotation drops an
  in-flight status indicator because the transient state belongs to the activity instance.

### Rendering

- `StatusIndicatorOverlay` is composed at the root of `TerminalShellHost` above the terminal
  and shell bars, non-interactive (no pointer handling, does not block touches). It reads the
  current status indicator settings from `LocalAppCustomization.current.statusIndicator` and renders only
  when there is a payload and the shell is past splash/first-run.
- Anchor geometry is a pure helper: a fixed `12 dp` resting inset from the chosen safe-area
  edge, then signed `offsetXdp`/`offsetYdp` with positive X = right and positive Y = down,
  then clamping inside safe bounds. `maxWidthPercent` caps the card width relative to the
  available safe width.
- Visuals use `RoundedCornerShape(cornerRadiusDp)`, optional border and shadow, padding, and
  `textSizeSp` via `sp` (honours font scaling). Default background/text follow Material
  `surfaceContainerHigh`/`onSurface`; custom ARGB overrides replace them. `opacityPercent`
  applies alpha to the fill and border only, keeping text readable. Text uses the monospace
  font.
- Motion: enter fade/scale, exit fade; disabled when `animate` is false or shell animations
  are off. Auto-dismiss after `durationMs`. Screen-reader semantics mark the card as a polite
  live region; it remains non-focusable and non-interactive.

### Settings UI

- Add **Status indicator** as a tab in Appearance, positioned after Layout. Routing and tab
  restoration use `AppearanceTab.STATUS_INDICATOR` through `AppearanceActivity`.
- Add `statusIndicator` to `AppearanceSnapshot`, `AppearanceState` (draft + dirty tracking) and
  `AppearanceCommitter`; `AppearanceCustomizationWriter` gains `writeStatusIndicator`, wired to
  `CustomizationRepository.updateStatusIndicator`. Layout reset stays layout-only; the Status indicator
  tab has its own reset confirmation.
- Tab layout:
  1. **Preview**: mock terminal strip using the real overlay renderer with a sample payload;
     updates immediately from the staged draft.
  2. **When it appears**: `Show status indicator` master switch and switches for `Tab switch`,
     `New session`, `Closed session`, `Exited session`, `Title changed`, `Bell`. When
     `disable-terminal-session-change-toast=true` is present in `termux.properties`, show a
     notice and disable the controls because the legacy property is the master off.
  3. **Content**: `Template` field with token insert chips; `Show icon`, `Show event glyph`,
     `Multiline` switches.
  4. **Position**: 3×3 anchor picker with accessible labels; horizontal and vertical signed
     offset sliders (`-64..64 dp`).
  5. **Look**: sliders for max width, text size, horizontal/vertical padding, opacity, corner
     radius, border width and duration; `Background` and `Text` color rows toggling between
     **Follow theme** and **Custom** using the existing color picker; border color; shadow and
     animate switches.
- Add `leaf.appearance.status_indicator` to `LeafSettings` so Settings search opens Appearance on the
  Status indicator tab. Update navigation/catalog tests for the new tab and target.

## Compatibility and edge cases

- `disable-terminal-session-change-toast=true` remains the legacy master off. The new
  `enabled` switch also hides the overlay. Unrelated toasts, the bell flash/snackbar, and
  session-bar behavior are unchanged.
- Initial/startup session creation does not fire `CREATED`.
- Explicit close emits `CLOSED` only; natural background exit emits `EXITED`.
- `{cwd}` capture is guarded (`runCatching`, null/empty fallback).
- Unknown enum values, malformed stored JSON, stale payloads, and missing session fields never
  crash; all stored values are sanitized on load.
- Domain remains Android/Compose-free; data owns persistence only; UI reads via repository
  state/`LocalAppCustomization` and never preferences; activity/client owns event gating.
- No changes to `:terminal-emulator`, `:terminal-view`, `:termux-shared`, package identity, or
  companion-app behavior.

## Testing

- Domain: sanitization clamps/color alpha; template tokens, unknown tokens, empty values,
  multiline off, output limits; anchor/safe-inset/offset geometry and clamping; trigger
  mapping.
- Data: store round-trip, malformed JSON fallback, legacy `indicator` key migration, repository
  emits sanitized state.
- UI/state: `StatusIndicatorState` sequence/replacement; Robolectric Compose tests for
  overlay visibility, anchors, follow-theme vs custom colors, opacity/shape/text, timer and
  dismiss, reduced motion, and touch pass-through; `StatusIndicatorTab` preview/controls/reset.
- Integration: Appearance staging, Apply/Discard persistence, Layout reset does not change
  status indicator; session-client event tests for trigger gating, initial-session suppression,
  CLOSED suppressing EXITED, legacy property disabling controls/events; Settings search and
  target navigation tests.
- Gates: `./gradlew test`, `./gradlew :app:lintDebug`.

## Manual checks

Add rows to `docs/ledger/manual-checks.md` covering: every anchor and offset with safe
insets; theme-follow vs custom colors, opacity, border, shadow, font scale; all trigger
toggles; no overlap with bars, snackbars, dialogs or splash; touch pass-through to terminal;
rotation drop; reduced motion; TalkBack live-region announcement.

## Acceptance

- Switching sessions shows the status indicator at the configured anchor, style and position
  instead of the fixed Android toast, with touch pass-through.
- Template tokens, icon/event extras, all look/position controls and all trigger toggles work
  from Appearance → Status indicator and persist across restart after Apply.
- Defaults preserve existing session-switch/title/exit behavior, and
  `disable-terminal-session-change-toast=true` still suppresses the status indicator.
- Settings search finds the Status indicator tab; all unit/Compose tests and app lint pass.
