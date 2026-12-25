# Component customization design: session bar and extra keys

**Status:** implemented. **Decision owner:** maintainer. **Date:** 2026-12-16.

## Problem

The app already exposes global layout knobs in Appearance → Layout: session-bar placement,
density and visible actions, extra-keys scale, keycap style and page count, and shared corner
tokens. Those controls are shared across pieces. Users cannot style an individual part of the
session bar or extra-keys bar, and they cannot build either bar's contents in the app.

This spec covers the first two pieces: the session bar and the extra keys. Users can style each
part independently, design the session-bar controls including custom actions, and edit extra-key
layouts visually.

## Goals

- Element-level style overrides for session bar and extra keys: fill, content, outline, shape,
  transparency and size where applicable, with per-token inheritance and reset.
- Full session-bar designer: reorder, show/hide, relabel, re-icon and resize controls; add custom
  actions that send text, run a command, insert a snippet, or perform a built-in action.
- Visual extra-keys layout editor: add, remove, reorder rows and keys; edit key value, display
  label, and optional single popup.
- Dedicated Studio with live previews and staged Save/Discard.
- Keep existing presets, `termux.properties` extra-key layouts, global themes, terminal
  behavior, companion-app compatibility and `:termux-shared` public API compatibility.

## Non-goals

- Other chrome pieces (floating handles/bubble, palette, dialogs, shell screens) do not get
  per-piece controls in this iteration; they keep the global theme.
- No image skins, textures, uploaded icons, icon packs, custom fonts, or typography packs.
- No export/import format or customization profile packs.
- No macro editing in the visual extra-keys editor; macros remain a `termux.properties` feature.
- No `termux.properties` extra-key layout auto-import into the visual editor.
- No per-light/dark variant for an explicit color override.
- No package identity, companion-app or ABI changes.

This supersedes the older customization spec's non-goal "No arbitrary user-defined toolbar
buttons" for the session bar and its limit "only existing session-bar actions" for this scope.

## Current state

- `domain/customization` holds `AppCustomization`, `ChromeThemeSettings`, `LayoutSettings`,
  `SessionAction` (`FLOAT`, `PALETTE`) and pure style helpers. `CustomizationRepository` owns a
  single `StateFlow<AppCustomization>` backed by `AndroidCustomizationStore` in the app-private
  `termux_appearance` preferences.
- `SessionsBar` is Compose. Collapse chevron and `+` are fixed; `FLOAT`/`PALETTE` actions come
  from `LayoutSettings.visibleSessionActions`. Corner style, radius, outline and transparency
  come from `LayoutSettings` and apply to every `cornerControl`.
- `ExtraKeysBar` is Compose (pager, writing field, snippets row). The two key grids are native
  `ExtraKeysView` instances from published `:termux-shared`. `ExtraKeysView` has keycap style
  constants and additive style setters such as `setButtonTextColor`,
  `setButtonBackgroundColor`, `setKeycapVisuals` and `setKeycapStyle`.
- `TermuxTerminalExtraKeys` resolves layouts in this order: explicit `extra-keys` /
  `extra-keys-page2` in `termux.properties`, then the selected preset, then the shared default.
- `TermuxShellTheme` collects customization and terminal colors and publishes the Material
  scheme plus `LocalAppCustomization`. `TermuxThemeBridge` mirrors colors to `:termux-shared`.

## Architecture

Use a separate component-customization subsystem so the existing global theme and Layout tab
stay small and component models remain pure and testable.

- **Domain** (`domain/customization/component`): pure Kotlin data models and resolvers for
  session-bar and extra-keys configuration and style.
- **Data** (`data/customization`): `ComponentStore` / `AndroidComponentStore`,
  `ComponentCustomizationRepository`, versioned JSON codec and property/preset resolver.
- **Theme/render** (`ui/theme`, `ui/sessions`, `ui/keys`): `TermuxShellTheme` resolves component
  styles and provides them to Compose; `SessionsBar` consumes a composed control plan.
- **Native bridge**: additive `ExtraKeysStyle` DTO and `ExtraKeysView.setExtraKeysStyle(...)` in
  `:termux-shared`; app-side mapping from resolved domain style.
- **Studio** (`ui/studio`): one dedicated Compose screen with two tabs, live previews, staged
  editor state, Save/Discard.

Rejected alternatives:

- Extending `LayoutSettings` and the Layout tab in place: fastest, but mixes content designers
  with quick settings and makes staged editing and previews awkward.
- File-based config packs under `~/.termux`: adds a schema/parser and conflicts with existing
  preferences and `termux.properties`; deferred.

## Domain model

All models live in `domain/customization/component` with no Android or Compose imports so
`LayeringTest` covers them.

### Style overrides

```kotlin
data class PartStyle(
    val fill: Int? = null,              // opaque ARGB
    val content: Int? = null,           // opaque ARGB: text/icon
    val outline: Int? = null,           // opaque ARGB
    val outlineWidthDp: Int? = null,       // 0..4
    val transparencyPercent: Int? = null,  // 0..70: 0 opaque, 70 leaves 30% alpha
    val cornerStyle: CornerStyle? = null,
    val cornerRadiusDp: Int? = null,    // 0..24
    val size: Float? = null,            // unit and range depend on the part
)
```

Every token is nullable: `null` inherits. Resolution is per token, not per part. A resolved model
has non-null values and is produced by pure functions:

- `resolveSessionBarStyle(chrome, layout, sessionBarOverrides): ResolvedSessionBarStyle`
- `resolveExtraKeysStyle(chrome, layout, extraKeysOverrides): ResolvedExtraKeysStyle`

Inherited defaults come from the resolved chrome palette and global `LayoutSettings` (corner
style/radius/outline/transparency, keycap style, scale). Extra-key modifier, pressed and popup
roles inherit the resolved normal key role, and the active modifier role inherits the resting
modifier role, so an unset role token follows the normal keycap unless the role overrides it.
Explicit size token semantics:

| Piece | Part | `size` meaning | Range |
|---|---|---|---|
| Session bar | bar | minimum bar height | 48..72 dp |
| Session bar | active/inactive tab | horizontal padding | 4..16 dp |
| Session bar | indicator | indicator thickness | 1..6 dp |
| Session bar | collapse, new session, action button, per-control override | glyph size | 16..32 dp |
| Extra keys | key parts | key label text size | 10..20 sp |
| Extra keys | writing field | minimum field height | 48..72 dp |
| Extra keys | snippet chip | chip label text size | 10..18 sp |
| Extra keys | bar, popup | not applicable | — |

Content stays fully opaque; `transparencyPercent` affects only the background fill and maps
through the existing `cornerBackgroundAlpha` rule (70 leaves 30% alpha). Colors are stored
without alpha; colors read from storage are forced opaque. `cornerStyle` reuses existing
`CornerStyle` (`ROUNDED`, `CUT`). Sanitization clamps values and replaces invalid enum values
with `null` (inherit).

Style parts:

- **Session bar**: `bar`, `tabActive`, `tabInactive`, `indicator`, `collapse`, `newSession`,
  `actionButton` (default for custom/visible actions). Each `SessionBarControl` may carry its
  own `PartStyle` override which takes precedence over `actionButton` for that control only.
  Session state dots keep their semantic colours so state is never conveyed by user styling
  alone.
- **Extra keys**: `bar`, `keyNormal`, `keyModifier` (CTRL/ALT/SHIFT/FN resting),
  `keyModifierActive`, `keyPressed`, `keyPopup`, `writingField`, `snippetChip`.

### Session bar configuration

```kotlin
enum class SessionBarSlot { LEADING, TRAILING }

sealed interface SessionBarAction {
    data object Collapse : SessionBarAction
    data object NewSession : SessionBarAction
    data object NewFloat : SessionBarAction
    data object OpenPalette : SessionBarAction
    data class SendText(val text: String, val submit: Boolean) : SessionBarAction
    data class RunCommand(val command: String) : SessionBarAction
    data class InsertSnippet(val snippetId: String, val submit: Boolean) : SessionBarAction
}

data class SessionBarControl(
    val id: String,                     // stable built-in id or generated custom id
    val action: SessionBarAction,
    val slot: SessionBarSlot,
    val enabled: Boolean = true,
    val label: String? = null,          // null: localized built-in label / action summary
    val icon: SessionIconId? = null,    // bundled catalogue; null: built-in default
    val style: PartStyle? = null,       // optional per-control override
)

data class SessionBarCustomization(
    val style: SessionBarStyle = SessionBarStyle(),
    val controls: List<SessionBarControl>? = null,
)
```

`SessionBarStyle` holds the seven nullable `PartStyle` parts.

`controls == null` means "legacy seed": derive the bar from
`LayoutSettings.visibleSessionActions` as `LEADING collapse`, `TRAILING newSession`, then each
visible action in list order (`FLOAT` → `NewFloat`, `PALETTE` → `OpenPalette`). This preserves
existing installs. Any Studio save writes a non-null list, which becomes authoritative; the old
Layout-tab action toggles are replaced by the Studio entry.

Rules:

- Order within a slot is the list order of enabled controls in that slot.
- At most 3 enabled controls per slot; at most 6 total. Controls beyond a slot cap may exist
  disabled/flagged but cannot be enabled until moved or another control is disabled.
- Touch box stays at least 48 dp. `size` changes the glyph size, not the touch target.
- Built-in actions may be duplicated by custom controls. Deleting all built-ins is allowed.
- If the bar is empty of sessions, the empty-state start-session action remains available
  independent of the `+` control, so startup cannot dead-end.
- Default controls: built-in collapse leading; built-in new-session, float and palette trailing.
  Built-in labels come from localized strings; custom labels are optional overrides used as the
  accessible description and shown only in the editor/preview metadata, not as extra bar text.
- Icon catalogue is a closed set of bundled vector icons (`SessionIconId` values plus a default
  fallback glyph). Unknown persisted ids fall back to the action default.
- Payload limits: label ≤ 32 characters; text/command ≤ 4096 characters; snippet ids are bounded
  to existing snippet id format.

### Extra keys configuration

```kotlin
data class ExtraKeySpec(
    val value: String,                  // key name (ESC, CTRL, ...) or literal text
    val label: String? = null,          // optional display override
    val popup: ExtraKeySpec? = null,    // single level only
)

data class ExtraKeysPage(
    val rows: List<List<ExtraKeySpec>>,
)

data class ExtraKeysCustomization(
    val style: ExtraKeysStyle = ExtraKeysStyle(),
    val page1: ExtraKeysPage? = null,
    val page2: ExtraKeysPage? = null,
)
```

`ExtraKeysStyle` holds the eight nullable `PartStyle` parts.

Limits and validation:

- `page1`/`page2` nullable: null means use property/preset/default for that page. Saving the
  editor stores both pages, starting from the selected preset when unset.
- A page has 1–4 non-empty rows; each row has 1–8 keys; each key has 0–1 popup level.
- `value` is trimmed and non-empty (≤ 64 characters), `label` ≤ 8 characters; popup has its own
  value and optional label under the same rules and must not carry a nested popup.
- Page visibility still follows `LayoutSettings.extraKeysPages` (1 or 2). Page 2 is editable even
  while page count is 1 and is noted as inactive.
- Editor edits value, label and popup only; macro entries in existing `termux.properties` remain
  untouched and are used whenever that property is the active source.

## Persistence and precedence

- New `ComponentStore` interface and `AndroidComponentStore` over a dedicated app-private
  preferences file `termux_components`. Keys: `components_version` (int, current `1`),
  `session_bar` (JSON string), `extra_keys` (JSON string).
- JSON codec lives in `data/customization` (framework `org.json`, no new dependency). Each
  component is decoded independently; missing or corrupt JSON/version yields defaults for that
  component only and never throws. Sanitization runs on both read and write.
- `ComponentCustomizationRepository` owns `MutableStateFlow<ComponentCustomization>` and atomic
  update methods. It is created in `TermuxApplication` alongside `CustomizationRepository` and
  exposed through `CustomizationProvider`. Save wraps persistence and state publication; a write
  failure leaves prior state and reports failure to Studio.
- Older app versions ignore the new preferences file. No terminal keys move; existing
  `termux.properties`, `colors.properties`, presets and `termux_appearance` keys are untouched.

Style precedence per token:

1. control-level override (session bar only)
2. component part override
3. global `LayoutSettings` / resolved chrome palette default

Extra-key layout precedence per page:

1. app layout saved in the visual editor (`ExtraKeysCustomization.pageN != null`)
2. explicit `extra-keys` / `extra-keys-page2` in `termux.properties`
3. selected preset
4. built-in default

Existing installs have no app layout, so current property > preset behavior is unchanged. Once
the user saves an app layout, it takes precedence; the Studio source banner states this and
offers a confirmed reset that clears the app layout in the draft, returning to
property/preset/default once Save persists it.
`keycap-visuals`, page count, keycap style and scale remain inherited defaults; explicit element
overrides win over them, except grid height still comes from the global scale and property height
so keys cannot clip.

## Rendering

### Compose theme and session bar

- `TermuxShellTheme` collects `ComponentCustomizationRepository.state` alongside the existing
  chrome/layout/terminal-color flows, resolves component styles, and provides them through
  composition locals (for example `LocalSessionBarStyle` and `LocalExtraKeysStyle`). Style edits
  update Compose live without recreating the activity.
- Pure `SessionBarComposer` turns `SessionBarCustomization` + `LayoutSettings` into a render plan:
  enabled leading controls, tabs strip, enabled trailing controls. Legacy `controls == null`
  produces the same plan as today's fixed bar.
- `SessionsBar` renders the plan. Leading/trailing controls use the resolved part style (with
  per-control override) and control icon/size; built-in actions call existing `ShellHostCallbacks`
  (`onCollapse`, `onNewSession`, `onNewFloatSession`, `onOpenPalette`). Custom actions call a new
  shell callback carrying `SessionBarAction`; the activity executes them.
- Tab strip, drag/reorder, tab menu, empty state, active indicator, bell flash, edge fades and
  motion remain unchanged. Bar height follows the tallest control/bar minimum and is never
  animated; it changes in one frame to preserve the "no per-frame terminal resize" rule.
- Built-in controls retain their existing haptic behavior. Custom controls use the same key-tap
  haptic as existing bar buttons.
- Custom action behavior against the current session:
  - `SendText`: write `text`, plus newline carriage return when `submit` is true.
  - `RunCommand`: write `command` followed by carriage return.
  - `InsertSnippet`: look up the snippet by id and insert its text, submitting when `submit` is
    true; missing snippet shows a snackbar and does nothing.
  - If no active running session exists, show a snackbar error and write nothing.

### Extra keys

- `ExtraKeysBar` Compose chrome applies the resolved extra-key style to the bar background,
  writing field and snippet chips. The key grids stay native `ExtraKeysView`.
- `:termux-shared` gains one additive immutable Java DTO `ExtraKeysStyle` containing resolved role
  styles for normal, modifier, modifier-active, pressed and popup keys (fill ARGB, content ARGB,
  outline ARGB, outline width, corner style/cut flag, radius, text size in sp). It adds
  `ExtraKeysView.setExtraKeysStyle(@Nullable ExtraKeysStyle)`; passing null restores the existing
  default path. Existing setters, fields, keycap constants and behavior remain intact, and old
  callers that never set a style see no change.
- When a style is set, `ExtraKeysView` applies role caps to normal/special keys, pressed state,
  active modifier state and the popup window. Corner shapes support rounded and chamfered caps
  with an internal drawable (the current non-flat styles already replace the Material ripple).
  Existing special-button "off" drawable capture and restore paths are extended to preserve the
  styled cap. Default flat styling without custom overrides keeps today's ripple path.
- App-side mapper (`ui/theme/ExtraKeysStyleMapper`, called by `ShellChromeController`) converts the
  resolved domain style to `ExtraKeysStyle` and pushes it before reload. Style push also updates
  existing buttons where possible, matching existing setter behavior.
- `TermuxTerminalExtraKeys` resolves layouts per page using the precedence above. A saved
  `ExtraKeysPage` serializes to the `ExtraKeysInfo` JSON shape (`key`, optional `display`, optional
  `popup` object); no new native parser is added. `reload` receives the resulting `ExtraKeysInfo`
  and the existing scaled height.
- `ShellChromeController`/`TermuxActivity` pushes the current style and reloads both grids when
  the terminal resumes after Studio saved, mirroring preset/property reload behavior. Both
  grids' special button state maps are preserved through the same styling path; modifier state is
  not leaked between pages.

## Studio UI

### Entry and navigation

- Appearance → Layout keeps all existing quick controls. Its old session action toggle/reorder
  block is replaced by a **Session bar** entry card opening Studio on the Session bar tab; an
  **Extra keys** entry card opens Studio on the Extra keys tab. Quick extra-key scale/style/page
  controls stay in Layout and act as inherited defaults.
- Add settings-search leaf entries for both Studio entries; selecting one opens Appearance on the
  Layout tab and launches Studio for that piece (or directly launches Studio).
- New `StudioActivity` in `ui/studio`, Compose, wrapped in `TermuxShellTheme`. Top tabs:
  Session bar | Extra keys. Launch intent chooses the initial tab.
- Screen layout: preview pinned above scrollable editor; bottom Save/Discard bar; top app bar with
  back and per-component Reset.

### Draft behavior

- Studio owns one shared draft `ComponentCustomization` for both tabs. Preview reacts to draft;
  runtime shell and persistence do not change until Save.
- Save validates both components, applies sanitization, writes through the repository
  atomically, then finishes. Validation errors block Save and show inline messages. Write failure
  keeps the screen and draft open with an error snackbar.
- Back/Discard with unsaved changes opens the existing discard-confirmation pattern. Switching
  tabs keeps the draft. Rotation retains draft and selected tab; process death reopens from
  persisted values without crashing.
- Reset per part clears that part's override to inherited; Reset component opens a confirmation
  and sets the component to defaults inside the draft: session bar gets the explicit default
  controls and style (not the legacy seed); extra keys clears saved pages and style back to
  property/preset/default. Resets stay in draft until Save.

### Previews

- Session bar preview uses the real `SessionsBar` composable with sample sessions (active,
  inactive, exited error, unseen output, long title) and no-op callbacks.
- Extra keys preview embeds a real `ExtraKeysView` with the draft resolved style and draft layout
  behind an inert client, plus the real writing-field/snippet-chip Compose pieces. Tapping preview
  keys performs no terminal writes.
- Previews use the current app theme, terminal colors and inherited global settings; updates are
  immediate. Motion follows reduced-motion policy.

### Session bar editor

- **Style** sections: Bar, Active tab, Inactive tab, Indicator, Collapse, New session, Action
  button. Each part shows inherited vs overridden state and offers:
  - fill/content/outline color pickers using existing `ColorPickerDialog`
  - outline width slider (0–4 dp), background transparency 0–70%
  - corner style chips (Rounded/Cut), corner radius 0–24 dp
  - size control using the table range where applicable
  - per-part Reset
- A control's editor also exposes an optional per-control style override for the applicable
  tokens (same controls, with Reset back to the Action-button default).
- Contrast warning: when overridden text/content and fill fall below WCAG AA 4.5:1 for text or
  3:1 for non-text icons, show an inline warning using existing `ColorMath`; offer a one-tap
  accessible color suggestion. Warnings never block Save.
- **Controls** section: two ordered lists, Leading and Trailing. Each row shows icon, label,
  enabled state and behavior summary. Actions: move up/down, move between zones, enable/disable,
  edit, delete. Add button opens a picker for built-ins (Collapse, New session, New float, Palette)
  or custom Send text / Run command / Insert snippet. Built-in actions can be edited for
  label/icon/style and disabled but their behavior kind is fixed. Custom action editor fields:
  label, icon picker over the bundled catalog, size, behavior kind, payload. Insert snippet uses a
  snippet picker and optional submit toggle; Send text has text and submit toggle; Run command has
  command. Empty/whitespace payload blocks Save with inline error. Controls exceeding a slot's
  3-enabled cap show a flag and cannot be enabled until moved/disabled. Deleting is allowed with
  no special confirmation; Reset restores defaults.

### Extra keys editor

- **Style** sections: Bar, Normal key, Modifier key, Modifier active, Pressed key, Popup key,
  Writing field, Snippet chip. Same part controls as the session bar where applicable (color,
  outline, transparency, shape/radius, text/field size, per-part Reset), with inherited values shown.
- **Source banner**: shows active layout source for each page: App layout,
  `termux.properties`, preset name, or default. When a property exists and no app layout is saved,
  explain that saving here overrides it; when an app layout is saved, note that it takes
  precedence over `termux.properties` and the selected preset. "Use property/preset instead"
  clears the app layout in the draft after confirmation; Save persists the clear.
- Editor seeding: saved app layout if present, otherwise the selected preset (default when none).
  Existing custom `termux.properties` layouts are not auto-imported; the banner says so.
- **Layout editor**: page tabs Page 1 / Page 2. Page 2 shows an inactive note when page count is
  1. Each page displays rows; each row displays key cells.
  - Row actions: add row (up to 4), reorder row up/down, delete row.
  - Key actions: add key to row (up to 8), reorder key left/right, delete key.
  - Tap key opens key editor sheet: value, optional display label, optional popup toggle with
    popup value and optional popup display label. Save key validates non-empty value and limits;
    duplicate values are allowed.
  - Deleting the last key of a row or the last row of a page is allowed in the draft; the empty
    row/page shows an inline error and blocks Save until fixed or reset.
  - Editor preview matches the real keycap style (normal, modifier, active/pressed, popup) and
    never swaps the two pages' state.

### Shared UI quality

- All user-facing strings go to `strings.xml`. Touch targets ≥ 48 dp. Controls have content
  descriptions; state uses text/icon/border, not color alone. Text scales to 200% without clipping
  key controls. Layout works in portrait/landscape, long titles truncate as in the shell, and
  keyboard/IME does not cover Save (imePadding). Motion honors reduced-motion. No new
  dependencies; follow existing style tokens and `TermuxShellTheme`.

## Error handling

- Corrupt/unsupported component preferences: per-component defaults; log, never crash.
- Invalid sanitized values clamp; color alpha forced opaque; invalid icon ids fall back.
- Studio validation blocks Save for missing required payloads, empty key values, empty pages/rows
  and limit violations. Save failure keeps draft and shows error.
- Missing snippet or non-running session on a custom action: snackbar, no terminal write.
- Unreadable properties or invalid saved layout: precedence falls through to next source; log.
- Style push/reload failures are contained to the extra-keys styling path; existing defaults
  remain usable and the terminal stays responsive.
- Explicit colors apply to both light and dark modes unless reset/inherited; this is a documented
  limit rather than silently generating a second color.

## Testing

Unit tests (pure domain/data):

- Sanitization bounds for style tokens, controls, actions, keys, rows and pages.
- Per-token inheritance resolution for both pieces, control override precedence, legacy seeding
  from `visibleSessionActions`, and `controls == null` vs saved behavior.
- `PartStyle` resolution into resolved styles, transparency to alpha conversion, contrast warnings.
- JSON codec roundtrip, unknown fields, missing version, corrupt JSON fallback and per-component
  isolation.
- Extra-keys layout serialization matches the `ExtraKeysInfo` JSON shape including `display` and
  `popup`; layout precedence saved layout > property > preset > default; saved layout clearing.
- Action validation and payload limits; config defaults.

Compose/Robolectric tests:

- Studio draft behavior: preview changes without repository writes; Save persists; Discard/back
  confirmation; rotation retains draft/tab; reset part/component confirmation.
- Session bar: legacy bar matches current layout; leading/trailing ordering and slot moves;
  enable caps; label/icon/size rendering; 48 dp touch targets; custom action dispatch; empty
  state safety; contrast warning.
- Extra keys: editor row/key add/remove/reorder, key editor value/label/popup validation, page
  inactive note, source banner, preview inertness.
- Settings entry cards and search entries route to Studio; existing Layout quick controls remain.

Native tests (`:termux-shared` plus `:app` view tests):

- `ExtraKeysStyle` roles for normal, modifier, modifier-active, pressed and popup keys; rounded
  and cut caps; text size; outline/transparency.
- Old setters/default behavior unchanged when style is null; existing keycap tests remain green;
  special-button restore works under custom style; popup styling; reload picks up pushed style.
- Saved visual layout reloads through `TermuxTerminalExtraKeys` in preference order, preserving
  property/preset behavior when no app layout exists.

Gates: `./gradlew test` and `./gradlew lint`. No new dependencies. Device/manual checks are added
to `docs/ledger/manual-checks.md` when implementation starts, covering both themes, rotation,
session-bar controls/actions, extra-key row/key editing, popup styling, property override banner,
and Studio Save/Discard.

## Implementation phases

1. Domain models, sanitization, style resolvers, component codec/store/repository, tests.
2. Native `ExtraKeysStyle` additive bridge, layout serialization, precedence resolver and
   reload wiring, native tests.
3. Session bar composition/rendering, styles, control actions and custom action dispatch.
4. Studio activity, previews, editors, validation, reset/save, entry cards and settings search.
5. Docs, manual-check rows, final `./gradlew test` and `./gradlew lint`.

Each phase compiles and passes `./gradlew test` independently.

## Acceptance

- Existing installs see the same session bar and extra-key behavior until they use Studio.
- Session-bar and extra-keys styles can be overridden per part, inherit unset tokens, reset per
  part/component, and apply immediately after Save/next terminal resume; inherited tokens follow
  theme changes.
- Session-bar controls support leading/trailing ordering, enable caps, label/icon/size editing,
  and custom text/command/snippet actions with safe failure behavior.
- Extra-key pages support visual row/key editing with labels and single popups, enforce limits,
  and resolve in the documented precedence order.
- Studio previews are live, staged, rotatable and safe; Save/Discard/Reset work as described.
- Existing companion-app compatibility, `:termux-shared` public behavior, terminal rendering and
  all current tests remain intact.
