# Settings consolidation and chrome surfaces design

**Status:** approved 2026-12-12. **Decision owner:** maintainer.
**Settings IA note (2026-12-17):** the settings information-architecture sections below are
superseded by `2026-12-17-settings-ia-reorg-design.md`; the chrome-surface, theme-bridge and
XML-removal decisions remain valid.
**Supersedes:** `2026-12-09-settings-consolidation-design.md` (the "root and plugin screens stay
XML" decision).

## Problem

Two settings stacks still exist. The XML root (`root_preferences.xml`) opens a second XML hub
(`termux_preferences.xml`, key `termux`), which then opens the Compose Display, Keyboard, Advanced,
Snippets and Backup screens. The plugin rows (`termux_api`, `termux_tasker`, `termux_widget`) open
XML preference fragments: the nested root, the Termux hub, three plugin screens and three plugin
debug screens. The result is two hub levels for one app, eight XML preference fragments, and a
search implementation bound to `PreferenceScreen`.

Separately, several surfaces never receive the chrome palette and stay at the fixed black/white
theme: `ReportActivity` (the About screen and every crash/log report), `TextIOActivity`, the
FileReceiver "Save file" dialog and any other `TextInputDialogUtils` or `AlertDialog.Builder`
caller that was not re-tinted by the 2026-12-11 `9dbbc4f2` commit. Secondary Compose screens paint
`colorScheme.background`, which a near-black terminal scheme (for example Tokyo Night or the default
black) renders as black, unlike the lifted surface the More menu already uses.

## Goals

1. One Compose Settings entry: no middle hub, no XML preference screens left in `:app`.
2. Companion-app settings stay available and keep reading the companion apps' preferences.
3. One backdrop language: secondary screens sit on a lifted chrome surface, dialogs one step
   higher, regardless of whether the terminal scheme is black.
4. Every remaining legacy surface (Report, TextIO, FileReceiver, dialogs) follows the chrome palette.
5. No preference-key migration, no package-identity change, published `:termux-shared` API stays
   backward compatible.

## Settings information architecture

`SettingsActivity` stays the single entry (terminal More → Settings) and hosts one Compose tree in
`TermuxShellTheme`. Internal state: `Main` and `Plugin(kind)`; `AnimatedContent` switches between
them and `OnBackPressedDispatcher` pops back to `Main`. About and Donate stay intents/Rows on Main.

Main screen, top to bottom:

| Section | Rows |
|---|---|
| — | Search field (persistent, filters live) |
| Appearance | Display → `AppearanceActivity`; Snippets → `SnippetsActivity` |
| Input | Keyboard → `KeyboardActivity` |
| Advanced | Advanced → `AdvancedActivity` |
| Data | Backup & restore → `BackupActivity` |
| Companion apps | Termux:API / Termux:Tasker / Termux:Widget → `Plugin(kind)`, only when installed |
| About | About → `ReportActivity`; Donate → donate URL (hidden on Play Store builds) |

Additional rules:

- Floating terminal is an action row that keeps the current `TermuxService.ACTION_TOGGLE_FLOAT`
  behavior; it is not a nested screen.
- Plugin rows use the existing availability check:
  `TermuxAPIAppSharedPreferences.build(context, false) != null` and the Tasker/Widget equivalents.
- A plugin screen shows the plugin title and its controls. Today all three expose the same content:
  a Logging header and a Log level row that opens the shared selection dialog. A plugin screen
  reuses `LogLevelRow`/`LogLevelDialog` extracted from `AdvancedScreen` and writes through
  `TermuxAPIAppSharedPreferences` / `TermuxTaskerAppSharedPreferences` /
  `TermuxWidgetAppSharedPreferences`. Missing (null) preferences render disabled, never crash.

### Search

The search field queries the declarative catalog plus `LEAF_SETTINGS`, using the existing
`filterSettings` matcher. Results replace the section list while the query is non-blank. Opening a
result navigates exactly as its row would, including the `AppearanceActivity.EXTRA_INITIAL_TAB`
extra for leaf entries under `leaf.chrome.*` / `leaf.layout.*`.

`SettingsEntry.fragment` is removed (nothing navigates by fragment name anymore).
`SettingsTarget` gains `Destination(kind: SettingsDestination)` for the app's own screens and
`Plugin(kind: PluginKind)` for companion screens; `SettingsTarget.Activity` is unchanged.
The catalog is built in the activity (composition root), which resolves the resource ids and the
search entries, because `ui` may not import `com.termux.app.settings` and `domain` may not import
activities.

## New and changed files

New:

- `ui/settings/SettingsScreen.kt` — Main list, search, sections, plugin navigation.
- `ui/settings/PluginSettingsScreen.kt` — one screen for all three plugins, driven by `PluginKind`.
- `ui/settings/LogLevelControl.kt` — `LogLevelRow` and `LogLevelDialog` moved out of
  `AdvancedScreen`.
- `domain/settings/SettingsCatalog.kt` — sectioned, declarative rows (`SettingsEntry` values) for
  Main, replacing the XML index. Domain code: plain resource ids and destination enums, no Android
  or activity imports.
- `domain/settings/PluginPreferences.kt` — the two-method read/write contract for a plugin's log
  level.
- `data/settings/AndroidPluginPreferences.kt` — maps `PluginKind` to the companion app shared
  preference wrappers and exposes availability.
- `ui/settings/SettingsState.kt` — Compose state for the query plus the resolved plugin and
  donation visibility; the search entries are passed in, already resolved.

Changed:

- `activities/SettingsActivity.kt` — Compose host, no fragment, no R.layout, chrome palette window.
- `ui/theme/Theme.kt` — `TermuxShellTheme` repaints the activity window and registers the shared
  theme bridge.
- `ui/ScreenScaffold.kt` — page background becomes `surfaceContainerHigh`.
- `:termux-shared` — `TermuxThemeColors` + `TermuxThemeProvider` bridge; `ReportActivity` and
  `TextIOActivity` repaint from it.
- `api/file/FileReceiverActivity.kt` — dialog through `ShellDialogTheming`, window from the palette.
- `app/src/main/AndroidManifest.xml` — Settings moves to the secondary theme; File Receiver keeps
  its secondary theme from the motion work.
- `res/values/themes.xml` — fixed-black values become neutral fallbacks; no final surface is #000.
- `domain/settings/SettingsIndex.kt` — drop `fragment`; keep `filterSettings`.

Deleted:

- `res/xml/root_preferences.xml`, `termux_preferences.xml`, `termux_api_preferences.xml`,
  `termux_tasker_preferences.xml`, `termux_widget_preferences.xml`,
  `termux_api_debugging_preferences.xml`, `termux_tasker_debugging_preferences.xml`,
  `termux_widget_debugging_preferences.xml`, `res/layout/activity_settings.xml`.
- `fragments/settings/`: `TermuxPreferencesFragment`, `TermuxAPIPreferencesFragment`,
  `TermuxTaskerPreferencesFragment`, `TermuxWidgetPreferencesFragment`, the `termux_api` /
  `termux_tasker` / `termux_widget` debug fragments and data stores, `LogLevelPreference`,
  `LogLevelPreferenceDataStore`.
- `ui/settings/ThemedPreferenceFragment.kt`, `ui/settings/PreferenceTheming.kt`,
  `settings/SettingsIndexBuilder.kt`.

## Chrome surfaces

### Runtime bridge (`:termux-shared`, additive)

`TermuxThemeColors` carries `background`, `surface`, `surfaceContainer`, `onBackground`,
`onSurface`, `onSurfaceVariant`, `primary` as ARGB ints. `TermuxThemeProvider` holds a nullable
palette plus listeners. `:app` registers an adapter in `TermuxApplication` and refreshes it from
`CustomizationProvider`; `shellColors()` supplies the values. A `null` palette keeps the existing
theme values, so JitPack consumers and older callers see no change.

`ReportActivity` and `TextIOActivity` apply the palette in `onCreate`/`onResume`:
window background, toolbar and navigation/overflow icons, title, body text, secondary text and
links. A palette change while a report is open repaints on the next resume; it must not recreate
or crash the activity.

### Backdrop roles

- Page: `colorScheme.surfaceContainerHigh` (the current 10% foreground lift over the scheme
  background), so a Tokyo Night or black terminal still shows a visibly lighter page.
- Cards and dialogs: their normal `surface` container plus Material tonal elevation; no second
  custom role is introduced.
- Terminal shell: unchanged.
- Activity pre-draw backgrounds become neutral dark instead of `@color/black`; the theme repaints
  them on create, so the pre-draw no longer flashes pure black before content.

### Fixed themes

`Theme.TermuxDialog.Framework` and `Theme.TermuxReportActivity` remain as pre-bridge fallbacks with
neutral dark values. No code path ends at a fixed black/white surface.

## Constraints

- `:app` layering (`LayeringTest`): Main/plugin screens are `ui`; they receive a state holder and
  callbacks and do not touch `SharedPreferences`. Preference reads/writes stay in `data/settings`
  and the existing shared preference wrappers.
- `:termux-shared` public API stays backward compatible: new types are additive, existing methods
  and signatures are unchanged.
- Companion package identity and `sharedUserId` behavior stay untouched.
- Every frozen preference key still resolves; no migration code.
- Dialog-only actions (log level) keep the 2026-12-11 rule: local selection, OK commits, Cancel
  reverts.

## Acceptance

- Settings opens one Compose screen with the six sections above; no XML preference screen exists in
  `:app`; no `PreferenceFragment` remains.
- Search finds hub rows, leaf settings and plugin rows; a plugin row is absent when its app is not
  installed.
- Termux:API / Tasker / Widget screens read and write the companion prefs and keep working when the
  companion app is missing (disabled, no crash).
- About/Report, TextIO, FileReceiver and its dialogs, and every secondary screen render with the
  chrome palette under Tokyo Night, dynamic colour and light mode; none shows a pure-black page.
- A fresh-install device pass confirms the screenshots' remaining black surfaces are gone; the
  rename dialog and XML settings-root items are re-checked because they may already be fixed in
  `HEAD`.

## Testing

- Compose/Robolectric: section order and row targets, Appearance tab extras, search filtering of
  hub + leaf + plugin entries, plugin visibility on/off, Donate visibility per signing digest,
  Floating terminal action, plugin screen commit/cancel, back from plugin screen to Main.
- Domain: `SettingsCatalog` keys are unique, every section has rows, `filterSettings` still matches
  titles and summaries (existing cases, updated fixture).
- `:termux-shared`: provider defaults to null, listener registration/removal, ReportActivity applies
  and re-applies the palette (Robolectric).
- Delete/replace: `PreferenceThemingTest`, `SettingsActivityThemeTest`,
  `SettingsIndexBuilderTest`, `SettingsPreferencesXmlTest`, `LogLevelPreferenceTest` with the
  corresponding Compose/catalog tests.
- Gates: `./gradlew test`, `:app:lintDebug`, `:app:assembleDebug`.
- Manual: `docs/ledger/manual-checks.md` gets a fresh-install pass for both chrome modes, all
  secondary screens, About, Save file, rename, three plugin screens, search, predictive back.

## Non-goals

- HelpActivity web content colours (wiki page), terminal status bar (stays black with light icons),
  wallpaper/transparency under secondary screens.
- Renaming or repackaging the app; changing companion-app integration surfaces.
- Reworking the terminal More menu items.
