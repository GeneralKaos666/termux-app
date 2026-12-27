# Offline Help hub — implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the wiki-only `HelpActivity` with an offline Help hub: searchable fork-specific guides, contextual Help routing, an installed-manpage browser, and an explicit external-only wiki link.

**Architecture:** Pure Kotlin `domain/help` owns topic IDs, content models, navigation, search, manpage parsing and reader states. `data/help` owns the fork's guide catalog, manpage scanner, fixed command builders and companion package metadata. `ui/help` owns Compose screens and the sandboxed manpage WebView. `HelpActivity` is the composition root: it owns navigation/state restoration, scans local files off the main thread, binds `TermuxService` for hidden `apropos`/`mandoc` commands, and opens external links.

**Tech Stack:** Kotlin 2.4.21, Jetpack Compose Material 3, `ScreenScaffold`, Android WebView, Robolectric + Compose UI tests, JUnit 4, Gradle/AGP toolchain already pinned in the repo.

**Spec:** `docs/specs/2026-12-26-offline-help-hub-design.md`

## Global Constraints

- Phase 1 only: no accounts, sign-in, cloud sync, telemetry, upload, automatic commands or Help network traffic.
- Help works offline by default. The wiki is opened only through `Intent.ACTION_VIEW` after the user taps **Open Termux wiki in browser** or an explicit external guide link.
- Keep the existing `HelpActivity` manifest entry, label `Help`, `Theme_TermuxSecondaryActivity`, no ActionBar, night-mode/theme setup, and arm64 / SDK / dependency rules in `AGENTS.md`.
- No new runtime dependency, permission, Markdown/HTML parser or bundled wiki copy.
- Guide text describes this fork's shipped UI and workflows; it must not promise upstream-only or nonexistent features.
- Topic IDs are stable strings in `HelpTopicId`; intents carry only a topic ID, never routes or filesystem paths. Unknown, missing or removed IDs open Home.
- Manpage paths come only from the local scanned index. Accept regular `<name>.<section>` / `<name>.<section>.gz` files in `$PREFIX/share/man/man1`…`man8`, verify canonical paths stay under the man root, and render with fixed argv `mandoc -T html <validated path>`.
- Commands use fixed executable paths and argument arrays. Never interpolate search text or paths into shell syntax except through positional parameters in a constant wrapper script.
- WebView hardening: JavaScript off, DOM storage/database off, file and content URL access off, universal file access off, mixed content never allowed, cache disabled, network loads blocked, only same-document anchors allowed; destroy the WebView when leaving the reader or Activity.
- Every interactive control has a semantic test tag, at least a 48 dp target, and readable content description; error/loading content is scrollable, focuses the title and announces politely.
- Keep layering: `domain/help` imports no Android/AndroidX or app layers; `data/help` imports no Compose/UI/Activity/service/TermuxActivity/TermuxService/terminal-app layers; `ui/help` imports no activities/services/preferences/events/settings/terminal layers.
- Commit types are capitalized (`Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security`) with a present-tense description. 4-space Kotlin/Java indent, LF, final newline.
- Run `./gradlew test` and `./gradlew lint` before claiming completion.

## Review Focus

- All nine guide IDs exist, related-topic links resolve, each guide describes the fork's actual UI, and `companion-apps` shows local installed/not-installed state without any network query.
- Contextual Help routes exactly: Keyboard → `keyboard`; Appearance → `appearance`; Backup → `backup-restore`; Advanced → `advanced-notifications`; Termux/Settings/context-menu Help → Home; unknown IDs → Home.
- Back behavior: direct-topic launch has a one-entry stack and Back finishes Help; Home pushes topics/manpages; Man pages pushes reader; root Back finishes. Rotation preserves stack, search text, filter and selected page.
- Reader lifecycle: missing `mandoc` shows `pkg install mandoc` with Retry/Back; render failure/timeout shows Retry/Back; leaving the reader or destroying Help cancels the hidden session and releases it; no hidden session or temp file survives.
- Service bind/start failure leaves guides, guide search and scanned manpage names usable; only descriptions/rendering show unavailable with Retry.
- WebView blocks scripts, file/content URLs and network navigation; non-anchor navigation is rejected. No wiki load happens on launch.
- Accessibility states (focus, polite live region, scrollability) and theme colors survive light/dark and large font scale.

---

### Task 1: Domain topic model, navigation stack and intent parsing

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/help/HelpModels.kt`
- Create: `app/src/main/java/com/termux/app/domain/help/HelpNavigation.kt`
- Test: `app/src/test/java/com/termux/app/domain/help/HelpNavigationTest.kt`

**Interfaces:**
- Produces `enum class HelpTopicId(val wire: String)` with all nine spec IDs and `HelpTopicId.fromWire(value: String?): HelpTopicId?` (member `entries` are `GETTING_STARTED`, `SESSIONS_AND_FLOAT`, `KEYBOARD`, `TERMINAL_CONTROLS`, `APPEARANCE`, `SNIPPETS_AND_COMMAND_PALETTE`, `BACKUP_RESTORE`, `ADVANCED_NOTIFICATIONS`, `COMPANION_APPS`).
- Produces `sealed interface HelpBlock` variants `Heading(text)`, `Paragraph(text)`, `Bullets(items)`, `Code(text)`, `Note(text)`, `RelatedTopics(topics: List<HelpTopicId>)`, `ExternalLink(label, url)`; `data class HelpTopic(id, title, summary, keywords, blocks)`.
- Produces `sealed interface HelpRoute`: `Home`, `Topic(id, directEntry: Boolean = false)`, `ManPages`, `ManPageReader(key: ManPageKey)`; `data class HelpNavState(stack: List<HelpRoute>)` with `current`, `canPop`, `push(route)`, `pop()`, `openTopic(id)`, `openHomeRoot()`, and `companion object { fun forLaunch(rawTopic: String?): HelpNavState; fun forTopic(id: HelpTopicId): HelpNavState }`.

**Checklist:**
- [ ] **Step 1: Write failing tests** in `HelpNavigationTest`: every wire ID round-trips; `null`, empty and removed IDs return `null`; `forLaunch(null)` and `forLaunch("old-topic")` both yield `[Home]`; `forLaunch("keyboard")` yields one `Topic(KEYBOARD, directEntry = true)` entry so `canPop == false`; `openTopic` from Home pushes and `pop()` returns Home; `push(ManPages)` then `ManPageReader` pops in order; `openHomeRoot()` replaces the stack with Home; `Topic` related links use non-direct entries.
- [ ] **Step 2: Run the failing test** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.HelpNavigationTest"`; expect unresolved symbols.
- [ ] **Step 3: Implement models and navigation** with immutable lists, no Android imports. `forTopic(id)` creates the direct-entry stack; `forLaunch` parses only through `fromWire`.
- [ ] **Step 4: Run the test; commit** — `Added(help): Add offline help topic model and navigation state`.

---

### Task 2: Manpage parsing, path policy, apropos parser and fixed command builders

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/help/ManPageModels.kt`
- Create: `app/src/main/java/com/termux/app/domain/help/ManPageParsing.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpCommandBuilder.kt`
- Test: `app/src/test/java/com/termux/app/domain/help/ManPageParsingTest.kt`
- Test: `app/src/test/java/com/termux/app/data/help/HelpCommandBuilderTest.kt`

**Interfaces:**
- Produces `data class ManPageKey(name: String, section: Int)`, `data class ManPageEntry(key: ManPageKey, path: String, description: String? = null)`.
- Produces `ManPageFileName.parse(fileName: String): ManPageKey?`: accepts `name.1`…`name.8` and optional `.gz`, rejects directories, dotfiles, empty names, sections outside 1–8 and extra suffixes.
- Produces `ManPagePathPolicy.isInside(rootCanonicalPath: String, candidateCanonicalPath: String): Boolean` using normalized path-boundary checks (a sibling `man1-evil` is outside `man1`; `..` escapes are rejected).
- Produces `AproposParser.parse(output: String): Map<ManPageKey, String>`: parses `<name>[, <alias>] (<section>) - <description>`, handles repeated lines/sections, trims whitespace, skips malformed/blank lines and skips entries whose description is missing or blank without throwing; no query text is involved.
- Produces `data class HelpCommand(val executable: String, val args: List<String>)`.
- Produces `class HelpCommandBuilder(prefixDir: File)` with `fun apropos(): HelpCommand` (`bin/apropos`, argv `["."]`), `fun mandoc(path: String): HelpCommand` (`bin/mandoc`, argv `["-T", "html", path]`), and `fun withRedirectedStdout(command: HelpCommand, outputPath: String): HelpCommand` returning the repo's fixed `$PREFIX/bin/bash -c <constant script>` wrapper with `outputPath` and the executable/args passed as positional parameters only.

**Checklist:**
- [ ] **Step 1: Write failing tests**: filename table including `foo.1`, `foo.1.gz`, `my-tool.8`, reject `foo.0`, `foo.9`, `foo.1.bz2`, `.1`, `dir/foo.1`; canonical path boundary cases; apropos sample with aliases, `(1)` and `(3)` entries, missing descriptions, garbage lines and empty output; command builder equality with a temp prefix, exact argv, spaces/metacharacters in a manpage path remain one argument, and the redirect script contains no interpolated path/query.
- [ ] **Step 2: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.ManPageParsingTest" --tests "com.termux.app.data.help.HelpCommandBuilderTest"`.
- [ ] **Step 3: Implement pure parsing/policy and data command builders**. `HelpCommandBuilder` must not import Android, Compose, Activity or service classes.
- [ ] **Step 4: Run tests; commit** — `Added(help): Add safe manpage parsing and fixed help commands`.

---

### Task 3: Guide catalog, fork content, search ranking and manpage scanner

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/help/HelpSearch.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpCatalog.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/GettingStartedGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/SessionsAndFloatGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/KeyboardGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/TerminalControlsGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/AppearanceGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/SnippetsPaletteGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/BackupRestoreGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/AdvancedNotificationsGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/CompanionAppsGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpManPageScanner.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpCompanions.kt`
- Test: `app/src/test/java/com/termux/app/domain/help/HelpSearchTest.kt`
- Test: `app/src/test/java/com/termux/app/data/help/HelpCatalogTest.kt`
- Test: `app/src/test/java/com/termux/app/data/help/HelpManPageScannerTest.kt`

**Interfaces:**
- Produces `data class HelpSearchResults(query: String, guides: List<HelpTopic>, manPages: List<ManPageEntry>)`; `object HelpSearch { fun search(query: String, topics: List<HelpTopic>, pages: List<ManPageEntry>): HelpSearchResults; fun searchManPages(query: String, section: Int?, pages: List<ManPageEntry>): List<ManPageEntry> }`.
- Produces `object HelpCatalog { val topics: List<HelpTopic>; fun find(id: HelpTopicId): HelpTopic? }` in spec order. Every content file defines one `internal val ...Guide: HelpTopic` with title, summary, keywords, headings, paragraphs, bullets, notes/code and related topic IDs. Content describes shipped fork behaviour, including sessions/float, extra-keys swipe popup and presets, command palette, snippets, termux-sync backup/restore, Appearance studio, notifications/advanced controls and all companion apps. No mention of accounts or unsupported features; code examples use only local shell commands and never claim help performs them.
- Produces `class HelpManPageScanner(prefixDir: File) { fun scan(): List<ManPageEntry> }`: scans `share/man/man1`…`man8`, accepts regular files via `ManPageFileName`, canonicalizes root and candidate with `canonicalFile` and verifies `ManPagePathPolicy`, rejects symlinks escaping the man root and duplicates, tolerates missing directories/non-files, returns sorted entries by section then case-insensitive name. No descriptions in the scan.
- Produces `data class HelpCompanionApp(val id: HelpCompanion, val label: String, val packageName: String)` and `object HelpCompanions { val apps: List<HelpCompanionApp> }`; package names derive from `TermuxConstants` (`API`, `BOOT`, `FLOAT`, `STYLING`, `TASKER`, `WIDGET`) and `TermuxConstants.TERMUX_PACKAGE_NAME + ".x11"` for X11. `enum class HelpCompanion { API, X11, WIDGET, BOOT, STYLING, FLOAT, TASKER }` lives in domain.

**Checklist:**
- [ ] **Step 1: Write failing domain tests** in `HelpSearchTest`: exact title beats prefix beats substring; case-insensitive; keyword/heading/paragraph/bullet matches; blank query returns empty result; guides sort alphabetically on equal rank; manpages match name and description, section filter works with blank and non-blank query, alphabetical tie-breaks include section.
- [ ] **Step 2: Write failing data tests**: `HelpCatalogTest` asserts all nine IDs in spec order, unique IDs, valid non-empty content and all related/external links resolve or have https URLs; assertions cover key fork topics (session/float, extra keys, command palette, snippets, termux-sync, companion package names). `HelpManPageScannerTest` builds temp `share/man/man1`/`man3` trees with `.1`, `.3.gz`, invalid extension/section, directory entries, duplicate names and escaping symlink (if symlink creation unsupported, assert through path-policy test and keep boundary logic covered); assertions cover sorting, missing root → empty, canonical rejection, and no description field.
- [ ] **Step 3: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.HelpSearchTest" --tests "com.termux.app.data.help.HelpCatalogTest" --tests "com.termux.app.data.help.HelpManPageScannerTest"`.
- [ ] **Step 4: Implement search, catalog/content and scanner**. Rank guide matches using title rank first, body/keyword matches as substring rank; rank manpages on name match (description-only match is substring rank). Use `File.canonicalFile` only in data scanner; domain remains Android-free.
- [ ] **Step 5: Run all domain/data help tests; commit** — `Added(help): Add fork guide catalog, search and manpage index`.

---

### Task 4: Reader states, HTML wrapper and sandboxed WebView control

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/help/ManPageReaderState.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpManPageHtml.kt`
- Create: `app/src/main/java/com/termux/app/ui/help/ManPageWebView.kt`
- Test: `app/src/test/java/com/termux/app/domain/help/ManPageReaderStateTest.kt`
- Test: `app/src/test/java/com/termux/app/data/help/HelpManPageHtmlTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/help/ManPageWebViewTest.kt`

**Interfaces:**
- Produces `sealed interface ManPageReaderState`: `Idle`, `Loading`, `Ready(html: String)`, `MissingTool`, `EmptyIndex`, `Failed(reason: ManPageFailure)`; `enum class ManPageFailure { RENDER_FAILED, TIMED_OUT, EMPTY_OUTPUT, SERVICE_UNAVAILABLE }`.
- Produces `object ManPageReaderTransitions` with `fun start(hasPages: Boolean, selectedExists: Boolean, serviceAvailable: Boolean, mandocAvailable: Boolean): ManPageReaderState`, `fun complete(exitStatus: Int?, html: String?, timedOut: Boolean): ManPageReaderState` and `fun retry(current): ManPageReaderState`/classification helpers. Exit 0 + non-empty HTML → `Ready`; exit 0 + empty/blank → `Failed(EMPTY_OUTPUT)`; non-zero → `Failed(RENDER_FAILED)`; timeout → `Failed(TIMED_OUT)`; missing tool is `MissingTool`; unavailable service → `Failed(SERVICE_UNAVAILABLE)`; empty index/selected missing path → `EmptyIndex`.
- Produces `object HelpManPageHtml { fun wrap(manPageHtml: String, backgroundArgb: Int, foregroundArgb: Int, accentArgb: Int): String }` with UTF-8 meta viewport and inline CSS using only the three passed shell colors, readable code/pre/tables and no script tags.
- Produces `Sealed`/data values for WebView: `@Composable internal fun ManPageWebView(html: String, title: String, onNavigationBlocked: (String) -> Unit = {})`. Applies all WebView settings above and loads only with `loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)`; `WebViewClient.shouldOverrideUrlLoading` allows only same-document `about:blank#...` anchors, rejects every other URL and calls `onNavigationBlocked`; `shouldInterceptRequest` refuses non-document requests; `DisposableEffect` stops/destroys the WebView on leave; update `settings.textZoom` from `LocalDensity.current.fontScale` (100 at scale 1). No filesystem/service work in this file.
- Add test tags `HelpReaderTags.READER_WEBVIEW`, error/loading tags in `HelpTags.kt` later.

**Checklist:**
- [ ] **Step 1: Write failing domain/data tests** for every transition above, retry from failed/missing-tool/empty, HTML wrapper contains passed colors and lacks scripts, and error classification.
- [ ] **Step 2: Write failing Robolectric WebView test** (`ManPageWebViewTest`): render a `ManPageWebView`; inspect `WebSettings` flags (`javaScriptEnabled == false`, DOM storage/database/network/file/content access off, mixed content never, cache `LOAD_NO_CACHE`, `blockNetworkLoads == true`); invoke the client's URL handler with an anchor vs `https://example.com`/`file:///...` and assert only `about:blank#...` is allowed and blocked callback fires; assert `onDispose`/destroy is called on leaving composition (use a test-visible wrapper or shadow).
- [ ] **Step 3: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.ManPageReaderStateTest" --tests "com.termux.app.data.help.HelpManPageHtmlTest" --tests "com.termux.app.ui.help.ManPageWebViewTest"`.
- [ ] **Step 4: Implement state transitions, HTML wrapper and WebView control**. Keep `ui/help/ManPageWebView.kt` free of Activity/service imports and run all mutation of WebView settings on the UI thread from the factory/update.
- [ ] **Step 5: Run tests; commit** — `Added(help): Add sandboxed manpage reader control and states`.

---

### Task 5: Compose Home, Topic and Man pages screens

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/help/HelpTags.kt`
- Create: `app/src/main/java/com/termux/app/ui/help/HelpHomeScreen.kt`
- Create: `app/src/main/java/com/termux/app/ui/help/HelpTopicScreen.kt`
- Create: `app/src/main/java/com/termux/app/ui/help/HelpManPagesScreen.kt`
- Create: `app/src/main/java/com/termux/app/ui/help/HelpComponents.kt`
- Test: `app/src/test/java/com/termux/app/ui/help/HelpHomeScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/help/HelpTopicScreenTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/help/HelpManPagesScreenTest.kt`

**Interfaces:**
- Tags in `HelpTags` for root/back/search/guide cards/manpages entry/overflow/wiki action/guide result/manpage result/topic blocks/browse-all/retry/error/empty/section filter/loading/manpage reader; every interactive row gets a distinct tag and 48 dp minimum height.
- `@Composable internal fun HelpHomeScreen(topics: List<HelpTopic>, query: String, searchResults: HelpSearchResults, installedManPageCount: Int, manPageScanLoading: Boolean, onQueryChange: (String) -> Unit, onTopicClick: (HelpTopicId) -> Unit, onOpenManPages: () -> Unit, onOpenWiki: () -> Unit, onRetryScan: () -> Unit, onBack: () -> Unit)`: `ScreenScaffold` titled `Help` with back test tag; search field preserves text; blank query shows guide cards and **Commands & man pages** entry with installed count/loading note; non-blank query groups **Guides** and **Man pages** with counts, tappable rows, no-match state; overflow menu exposes only **Open Termux wiki in browser** and invokes `onOpenWiki` after the explicit tap.
- `@Composable internal fun HelpTopicScreen(topic: HelpTopic, directEntry: Boolean, companionStatuses: List<HelpCompanionStatus>, onRelatedTopic: (HelpTopicId) -> Unit, onExternalLink: (String) -> Unit, onBrowseAllHelp: () -> Unit, onBack: () -> Unit)`: renders all `HelpBlock` variants in order; code uses monospace/surface; notes are distinct; related links and external links are tappable rows; **Browse all help** action appears only when `directEntry`; companion topic renders installed/not-installed rows from passed local statuses (labels/status strings resolved in UI resources, no package query here).
- `@Composable internal fun HelpManPagesScreen(pages: List<ManPageEntry>, query: String, section: Int?, loading: Boolean, scanFailed: Boolean, serviceAvailable: Boolean, onQueryChange: (String) -> Unit, onSectionChange: (Int?) -> Unit, onPageClick: (ManPageEntry) -> Unit, onRetryScan: () -> Unit, onBack: () -> Unit)`: `ScreenScaffold` titled `Commands & man pages`, local search + section filter 1–8/all, installed count, list rows with `name(section)` and optional description, empty index message (no install attempt), scan failure/retry, and section/filter state kept by caller. Search calls only local `HelpSearch.searchManPages`.
- Shared components use `TermuxShellTheme` colors, `liveRegionPolite()` for loading/empty/error status, scrollable `Column` with `verticalScroll`, and focusable headings.

**Checklist:**
- [ ] **Step 1: Write failing Compose tests** using `createComposeRule`/`TermuxShellTheme`: Home renders all guide titles, Commands & man pages count, search input changes callback, nonblank search groups guides/manpages with counts, no-match message, overflow requires tap then invokes wiki callback once; blank query has no wiki launch. Topic renders heading/paragraph/bullet/code/note blocks, related topic callback, external link callback, browse-all only for direct entry, and companion installed/not-installed rows. Man pages renders list/descriptions, filters by section/query, empty state, loading and retry; all relevant nodes are scrollable and labels are reachable.
- [ ] **Step 2: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.help.HelpHomeScreenTest" --tests "com.termux.app.ui.help.HelpTopicScreenTest" --tests "com.termux.app.ui.help.HelpManPagesScreenTest"`.
- [ ] **Step 3: Implement screens and shared components** using `ScreenScaffold` and existing shell components/theme; add needed strings in `app/src/main/res/values/strings.xml` (Keep `settings_help_title`, `settings_back`, update `settings_help_summary`; remove obsolete wiki-only `help_error_message`/`help_open_browser_action` only once no references remain; keep `help_no_browser` and shared Retry).
- [ ] **Step 4: Run tests; commit** — `Added(help): Add offline help home, topic and manpage screens`.

---

### Task 6: Manpage reader screen with failure, retry and accessibility states

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/help/HelpReaderScreen.kt`
- Create/extend: `app/src/main/java/com/termux/app/ui/help/HelpComponents.kt`
- Test: `app/src/test/java/com/termux/app/ui/help/HelpReaderScreenTest.kt`

**Interfaces:**
- `@Composable internal fun HelpReaderScreen(title: String, state: ManPageReaderState, backgroundArgb: Int, foregroundArgb: Int, accentArgb: Int, onRetry: () -> Unit, onBack: () -> Unit)` uses `ScreenScaffold` with title and back tag.
- `Loading` shows progress + polite live region; `Ready` wraps `HelpManPageHtml.wrap` and hosts `ManPageWebView`; `MissingTool` shows the clear message containing `pkg install mandoc` plus Retry and Back; `Failed` shows classified message plus Retry and Back; `EmptyIndex` shows the empty-index message; error content is a scrollable column, title gets `liveRegionPolite()` and `FocusRequester` focus on entry, Retry/Back are 48 dp tagged buttons.

**Checklist:**
- [ ] **Step 1: Write failing Compose tests** for loading semantics, Ready loading WebView wrapper, MissingTool text contains `pkg install mandoc` and Retry/Back callbacks, each `ManPageFailure` message, scrollability and polite live region/focus on error title.
- [ ] **Step 2: Run failing test** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.help.HelpReaderScreenTest"`.
- [ ] **Step 3: Implement reader screen**, reusing focus/live-region helpers and theme colors; no Activity/service imports.
- [ ] **Step 4: Run tests; commit** — `Added(help): Add manpage reader failure, retry and accessibility states`.

---

### Task 7: HelpActivity composition root, restartable state, routing helper and call sites

**Files:**
- Modify: `app/src/main/java/com/termux/app/activities/HelpActivity.kt` — replace wiki-only Activity with Compose composition root (`AppCompatActivity` retained for existing lifecycle/theme identity).
- Create: `app/src/main/java/com/termux/app/ui/help/HelpStateHolder.kt`
- Create: `app/src/main/java/com/termux/app/data/help/HelpDefaults.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`, `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`, `KeyboardActivity.kt`, `AdvancedActivity.kt`, `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`, `app/src/main/java/com/termux/app/ui/backup/BackupActivity.kt`.
- Modify: `app/src/main/java/com/termux/app/ui/settings/SettingsCatalog.kt` only if summary string resource reference changes.
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/activities/HelpActivityTest.kt` (rewrite old assertions)
- Test: `app/src/test/java/com/termux/app/ui/help/HelpStateHolderTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/HelpRoutingTest.kt` (or Robolectric activity tests)

**Interfaces:**
- `HelpActivity` companion:
  - `const val EXTRA_HELP_TOPIC = "com.termux.app.help.EXTRA_TOPIC"`
  - `fun intent(context: Context, topic: HelpTopicId? = null): Intent` — only puts the wire ID when non-null.
  - `fun start(context: Context, topic: HelpTopicId? = null)` — single helper every call site uses.
- `internal class HelpStateHolder(savedState: Bundle?)` with observable `navigation: HelpNavState`, `homeQuery: String`, `manPageQuery: String`, `manPageSection: Int?`; methods `openTopic`, `openManPages`, `openManPage`, `openHomeRoot`, `back(): Boolean` (false at root), `save(outState: Bundle)`. Save/restore stack route kinds/IDs/flags plus query/section; malformed saved routes fall back to Home; a saved reader route restores the key and is resolved against the freshly scanned index; no filesystem paths or HTML are saved.
- `HelpActivity.onCreate` retains night mode/theme setup, sets `window` background/status/nav bar colors and light-icon flags from `shellColors(this)` as today, then `setContent { TermuxShellTheme { ... } }`. Activity title remains manifest label. Compose shell dispatches to Home/Topic/Man pages/Reader from `stateHolder.navigation.current`; `OnBackPressedDispatcher` pops the stack if `back()` returns true, otherwise finishes. Direct topic launch creates one-entry stack. Unknown extra opens Home.
- Home search results computed with `HelpSearch.search` from catalog + current scanned pages; Home blank renders guides/manpages count; topic `directEntry` receives `Topic` flag; companion statuses computed locally once from `HelpCompanions.apps` via `packageManager.getPackageInfo(packageName, 0)` catching `NameNotFoundException` (no internet/permission).
- Wiki/external links: `openExternal(url)` uses `Intent(Intent.ACTION_VIEW, Uri.parse(url))`, catches `ActivityNotFoundException` and shows existing `R.string.help_no_browser` toast. Only explicit callbacks invoke it; no launch call.
- Call site routes: `KeyboardActivity` → `HelpActivity.start(this, HelpTopicId.KEYBOARD)`; `AppearanceActivity` → `APPEARANCE`; `BackupActivity` → `BACKUP_RESTORE`; `AdvancedActivity` → `ADVANCED_NOTIFICATIONS`; `TermuxActivity` context menu, `SettingsActivity`/catalog HELP and context-menu paths → `HelpActivity.start(this)` / `HelpActivity.start(this, null)` (Home). Replace old `Intent(this, HelpActivity::class.java)` usages so all construction goes through the helper.
- Update `settings_help_summary` to describe offline guides/manual pages (remove wiki wording). Add `help_*` strings for home/search/reader/errors/companion statuses as needed, remove unused obsolete wiki-only strings, keep `settings_help_title` and `settings_help_back`/`settings_back` conventions.

**Checklist:**
- [ ] **Step 1: Write failing state holder tests** for save/restore of stack, home/man query, section filter, unknown/malformed restore fallback, root back false, direct-topic stack back false.
- [ ] **Step 2: Write failing Activity/Robolectric tests** updating old `HelpActivityTest`: title `Help`, manifest label/theme, no ActionBar remain; launch shows UI offline and starts no `ACTION_VIEW`; no WebView/wiki URL exists before reader; direct topic extra opens that topic, Back finishes; unknown topic opens Home; overflow action invokes external browser intent only after explicit click; `ActivityNotFoundException` shows `No browser is available.` toast; rotation retains navigation/search state. Add routing assertions/tests that each call-site helper intent carries the spec topic ID (or Home for null) and Settings summary updated.
- [ ] **Step 3: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.help.HelpStateHolderTest" --tests "com.termux.app.activities.HelpActivityTest" --tests "com.termux.app.activities.HelpRoutingTest"`; also run existing `SettingsCatalogTest`.
- [ ] **Step 4: Implement activity shell, state holder, helper/call sites and strings**; leave manpage scan/service execution hooks as explicit placeholders/state objects for Task 8 (e.g. initial empty index + retry callback) if needed to keep this commit compiling.
- [ ] **Step 5: Run tests; commit** — `Changed(help): Replace wiki-only Help with offline hub routing`.

---

### Task 8: Manpage scan, service binding, apropos enrichment and hidden mandoc lifecycle

**Files:**
- Create: `app/src/main/java/com/termux/app/data/help/HelpSessionClient.kt` (or reuse existing hidden-session client pattern; records `finished`, `exitStatus`, `shellPid`; no UI imports)
- Modify: `app/src/main/java/com/termux/app/data/help/HelpCommandBuilder.kt` (only if a wrapper helper is needed; keep fixed argv)
- Modify: `app/src/main/java/com/termux/app/activities/HelpActivity.kt`
- Modify: `app/src/main/java/com/termux/app/ui/help/HelpStateHolder.kt` (indices/selection only; no Android service references)
- Test: `app/src/test/java/com/termux/app/activities/HelpManPageFlowTest.kt`
- Test: `app/src/test/java/com/termux/app/data/help/HelpSessionClientTest.kt` (if new client)

**Interfaces:**
- `HelpActivity` binds `TermuxService` using `startService(Intent(this, TermuxService::class.java))` then `bindService(..., Context.BIND_AUTO_CREATE)`; tracks `bound`/`service` and unbinds in `onDestroy`. Bind/start failure sets a service-unavailable state; guides/search/scanned names remain usable, description loading and reader show unavailable with Retry.
- On create and on retry, launch an IO coroutine scanning `HelpManPageScanner(File(TermuxConstants.TERMUX_SHARE_PREFIX_DIR_PATH, "man"))`; publish sorted pages on main thread, preserve query/filter/selected key; scan failure yields empty/error state with Retry. Cancel scan jobs on destroy.
- After scan succeeds and service is available, run one fixed-argument `apropos .` via `HelpCommandBuilder`/`HelpSessionClient` with stdout redirected to a private cache file under `cacheDir/help/`, bounded timeout (choose constant, e.g. 10 s), parse with `AproposParser`, merge descriptions onto scanned entries, clear temp file; missing `apropos`/`mandoc.db`/bad output leaves names searchable with no descriptions. Retry is allowed if service later connects. `HelpActivity` passes loaded pages/descriptions to UI; search never calls shell.
- Selecting a reader entry starts `mandoc -T html <path>` through the same hidden-session path using the validated scanned `ManPageEntry.path`; output is redirected by the fixed wrapper to a private cache file (`cacheDir/help/render-*.html`). Check `File(mandocExecutable).isFile` before starting; missing → `MissingTool` (no command). Use `MainThreadGate` or equivalent main-thread gate for `service.createBackupSession(ExecutionCommand(...), client)` and release with `service.releaseHiddenSession` if creation/gate fails. Build `ExecutionCommand` with `Runner.TERMINAL_SESSION`, `isFixingShebang=false`, working directory `TermuxConstants.TERMUX_HOME_DIR_PATH`, fixed shell name; set geometry/session via existing service API. Wait for `finished`/`exitStatus` with timeout off main thread; exit 0 + non-empty read → `Ready(html)`, otherwise `Failed`/`MissingTool` as classified. On timeout call `finishIfRunning()` and release hidden session, delete output file, set `Failed(TIMED_OUT)`.
- Reader job lifecycle: one active render job/session per Activity. Moving away from reader (`back`, Home/Browse all, topic/manpages push) cancels the job, terminates/releases any active hidden session, clears temp output, and transitions state to `Idle`; Activity destroy does the same, unbinds service (after release attempt), cancels scope. Retry restarts cleanly. Rotation saves only route/query/filter/selected key; old Activity cancels/releases, new Activity rescans index and restarts selected reader. Missing selected key after rescan pops back to Man pages with notice/empty state rather than crashing.
- All UI callbacks route through Activity; screens still receive state/callbacks only. No new permission or service API beyond existing `createBackupSession`/`releaseHiddenSession` hidden-session functions (do not rename public shared APIs).

**Checklist:**
- [ ] **Step 1: Write failing flow tests** using Robolectric/Compose and test service/runner fakes or shadows: scan publishes pages off main thread; bind failure leaves guides and names usable and reader shows unavailable with Retry; missing mandoc path gives `MissingTool` containing `pkg install mandoc`; successful fake hidden render reads HTML and reaches Ready; timeout/render failure shows Retry/Back; leaving reader and destroying Activity cancels/releases session and deletes temp file; apropos parse enriches descriptions when usable and silently omits descriptions on failure; rotation preserves stack/query/selected entry and re-scans. Keep tests deterministic with injected lambdas/fakes (constructor/internal seams) rather than sleeping for command completion.
- [ ] **Step 2: Run failing tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.HelpManPageFlowTest" --tests "com.termux.app.data.help.HelpSessionClientTest"`.
- [ ] **Step 3: Implement scan binding and command lifecycle** using existing `BackupActivity`/`BackupRunner` patterns, fixed paths `TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH`, `TermuxConstants.TERMUX_SHARE_PREFIX_DIR_PATH`, and only scanned validated paths. Ensure no main-thread IO and no leaked `TermuxSession`; release on all failure/cancel paths.
- [ ] **Step 4: Run flow tests and existing `BackupActivity` tests; commit** — `Added(help): Browse local manual pages with bounded hidden rendering`.

---

### Task 9: Layer rules, integration coverage and full verification

**Files:**
- Modify: `app/src/test/java/com/termux/app/LayeringTest.kt` only if new layer assertions are needed (existing real-tree test must stay green; do not add bypasses).
- Extend: `app/src/test/java/com/termux/app/activities/HelpActivityTest.kt`
- Extend: `app/src/test/java/com/termux/app/ui/help/*Test.kt`
- Test: any new pure tests needed for `HelpCompanion` metadata / error classification.

**Checklist:**
- [ ] **Step 1: Add any missing integration assertions** from the spec: Home launch has no network/wiki load; search grouping/no-match/query preservation on back; direct-topic Back finishes; Man pages empty index/section filter/missing-mandoc/render-error reachable; WebView sandbox settings and blocked navigation; external link only after tap; no-browser toast; old wiki-only tests removed/replaced; guides all reachable by ID. Check no `HelpActivity` call site still constructs its Intent directly.
- [ ] **Step 2: Run targeted tests** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.*help*" --tests "com.termux.app.activities.Help*" --tests "com.termux.app.LayeringTest"` (or the exact class list added in this plan).
- [ ] **Step 3: Run full gate** — `./gradlew test`; expect BUILD SUCCESSFUL for all modules. Then `./gradlew lint`; fix reported errors (especially unused strings/accessibility regressions).
- [ ] **Step 4: Check diff and commit tests/fixes** — `Fixed(help): Cover offline help flows and layering` if fixes were needed, or `Changed(help): Add offline help integration coverage`.

---

### Task 10: Documentation, manual checks, ledger and self-review

**Files:**
- Modify: `docs/ledger/outstanding-work.md` §5.9 (record shipped plan/implementation, linked spec/plan, tests and manual checks; no `[needs plan]`).
- Modify: `docs/ledger/manual-checks.md` (add Offline Help hub section; update/replace old wiki Help check).

**Checklist:**
- [ ] **Step 1: Add manual checks** covering: launch Help offline with network off and confirm no wiki request; each contextual Help button opens correct guide/Home; search guides and manpages with grouping/no-match/back; manpage list/count/filter/description and missing `mandoc` hint `pkg install mandoc`; render failure/timeout Retry/Back and leaving reader cancels/releases; rotation preserves stack/search/filter/selected page; empty man dir; service unavailable keeps guides/names usable; wiki action opens external browser only on tap and shows no-browser toast; dark/light themes, large font scale and TalkBack focus/live-region/error states; companion installed/not-installed rows; no accounts/network/automatic command on any screen.
- [ ] **Step 2: Update ledger §5.9** with implementation summary and links to `docs/plans/2026-12-26-offline-help-hub.md`; note Phase 2/3 remain future work.
- [ ] **Step 3: Run final gate** — `./gradlew test` and `./gradlew lint`; expect success. Record exact commands/results in final report.
- [ ] **Step 4: Review and commit docs** — inspect `git diff` against the spec, run `compose-review` over the implementation range if required by workspace practice, fix Critical/Important findings; commit `Changed(docs): Record offline help hub checks and status`.

---

## Verification commands

```bash
# Domain/data/search/manpage model tests
./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.*" --tests "com.termux.app.data.help.*"

# Compose screens and reader
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.help.*"

# Activity, routing, lifecycle and layering
./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.Help*" --tests "com.termux.app.LayeringTest"

# Full gate before completion
./gradlew test
./gradlew lint
```

## Self-review checklist

- [ ] Every Phase 1 requirement in `docs/specs/2026-12-26-offline-help-hub-design.md` maps to a task, test or manual check above.
- [ ] Fork edition content is accurate to the shipped UI (no upstream-only promises); companion status is local-only; no accounts/network/automatic commands exist.
- [ ] No new dependency/permission; HelpActivity identity/theme/title/no-ActionBar preserved; all Help entry points use the single intent helper with correct topic IDs.
- [ ] No path/query reaches shell syntax; scanned canonical path validation and WebView sandbox tests pass; hidden sessions release on all cancel/failure/destroy paths.
- [ ] All tasks have failing-test-first steps, exact file paths/interfaces, commits and verification commands.
