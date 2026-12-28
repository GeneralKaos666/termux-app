# Offline Help Hub Phase 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extend the offline Help hub with searchable troubleshooting guides, a clipboard-only safe Copy diagnostics action, and typed actions that open existing app settings screens/tabs.

**Architecture:** Extend the existing immutable `HelpBlock` model with one typed `HelpBlock.Action` backed by a sealed `HelpAction`. Troubleshooting guides live in `data/help/content` and flow through the existing catalog, search, Home cards, Topic screen and navigation stack. Pure `domain/help` models own action/target IDs and deterministic diagnostics formatting; `HelpActivity` remains the only composition root for local fact collection, clipboard writes, toasts and settings intents.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Robolectric/JUnit, Gradle, existing `TermuxConstants` and preference wrappers. No new dependency or permission.

**Spec:** `docs/specs/2026-12-27-offline-help-hub-phase-2-design.md`

## Global Constraints

- No accounts, sign-in, cloud sync, telemetry, upload, network requests or background fetching from Help.
- No automatic command execution, package installation or settings mutation from Help actions. Phase 2 actions are clipboard copy and local activity launch only.
- Copy diagnostics uses only the fixed safe summary in the spec; never read environment variables, tokens/secrets, logs/logcat, shell history, clipboard contents, command output, file contents, URLs with query strings, build fingerprint or user/account identifiers into the payload.
- Preserve `HelpActivity` manifest identity, label `Help`, `Theme_TermuxSecondaryActivity`, no action bar, night-mode/theme setup and existing Phase 1 offline/manpage behavior.
- Preserve arm64-only rules; never add another ABI. Do not add dependencies or permissions.
- Layering rules stay green: `domain` has no Android/AndroidX or app UI/data/activity/service imports; `data` imports no Compose/UI/Activity/service/app-root; `ui` imports no activities/services/preferences/events and performs no clipboard/file/package work.
- Add used strings to `app/src/main/res/values/strings.xml`; leave no unused new string resources.
- All commits are GPG-signed: unlock if needed with `sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"`, use `git commit -S -m "<CapitalizedType>(help): ..."`, then verify with `git verify-commit HEAD`.
- Run targeted `./gradlew :app:testDebugUnitTest --tests "..."` after each task; final gate is `./gradlew test` and `./gradlew lint`.

## Review Focus

- Clipboard service unavailable or write failure: Copy diagnostics must show a failure toast, never crash, and leave the guide open — covered in Task 3 (`HelpActionFlowTest` with a failing clipboard hook).
- Diagnostic values containing CR/LF or control line breaks (device/version strings): formatter must collapse them so each fact stays one line — covered in Task 1 (`HelpDiagnosticsTest`).
- Service, preferences or tools unavailable: affected diagnostics fields must read `unavailable`/`not present`, and copy must still succeed — covered in Task 3 (`HelpDiagnosticsCollectorTest` and Activity copy test).
- Settings destination cannot be launched (`ActivityNotFoundException`): help must show a toast and stay on the same topic — covered in Task 4 (`HelpActionFlowTest` failing launcher hook).
- Appearance/Studio deep link opens the wrong tab/subtab or loses the Help topic stack: every target must map to exact extras and Back must return to Help — covered in Tasks 3–4 (`HelpSettingsIntentsTest`, `HelpActionFlowTest`, `HelpRoutingTest`).
- Action text search and 48 dp action rows: queries for action labels/summaries find troubleshooting guides, and rows are tappable by tag with one callback — covered in Task 1 (`HelpSearchTest`, `HelpTopicScreenTest`).

---

### Task 1: Action model, diagnostics formatter, search and action rows

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/help/HelpModels.kt`
- Create: `app/src/main/java/com/termux/app/domain/help/HelpActions.kt`
- Create: `app/src/main/java/com/termux/app/domain/help/HelpDiagnostics.kt`
- Modify: `app/src/main/java/com/termux/app/domain/help/HelpSearch.kt`
- Modify: `app/src/main/java/com/termux/app/ui/help/HelpTags.kt`
- Modify: `app/src/main/java/com/termux/app/ui/help/HelpComponents.kt`
- Modify: `app/src/main/java/com/termux/app/ui/help/HelpTopicScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/test/java/com/termux/app/data/help/HelpCatalogTest.kt` (exhaustive `HelpBlock` helper only)
- Create: `app/src/test/java/com/termux/app/domain/help/HelpDiagnosticsTest.kt`
- Modify: `app/src/test/java/com/termux/app/domain/help/HelpSearchTest.kt`
- Modify: `app/src/test/java/com/termux/app/ui/help/HelpTopicScreenTest.kt`

**Interfaces:**
- Consumes: existing `HelpBlock`, `HelpTopicId`, `HelpSearch`, `HelpTags.block(index)`, `HelpLinkRow`, `helpTopicTitle`.
- Produces:
  - `HelpTopicId` entries `TROUBLESHOOTING_STARTUP("troubleshooting-startup")`, `TROUBLESHOOTING_INPUT_DISPLAY("troubleshooting-input-display")`, `TROUBLESHOOTING_BACKUP("troubleshooting-backup")`, `TROUBLESHOOTING_COMPANIONS_SERVICE("troubleshooting-companions-service")`, `TROUBLESHOOTING_MANPAGES("troubleshooting-manpages")`.
  - `HelpBlock.Action(val label: String, val summary: String = "", val action: HelpAction) : HelpBlock`.
  - `sealed interface HelpAction { data object CopyDiagnostics : HelpAction; data class OpenSettings(val target: HelpSettingsTarget) : HelpAction }`.
  - `enum class HelpSettingsTarget { SETTINGS, KEYBOARD, ADVANCED, BACKUP_RESTORE, SNIPPETS, APPEARANCE, APPEARANCE_TERMINAL, APPEARANCE_INTERFACE, APPEARANCE_LAYOUT, APPEARANCE_STATUS_INDICATOR, APPEARANCE_BAR_KEYS, APPEARANCE_SESSION_BAR, APPEARANCE_EXTRA_KEYS }`.
  - `data class HelpDiagnosticFact(val label: String, val value: String)` and `object HelpDiagnosticsFormatter { const val HEADER = "Termux Help diagnostics"; fun format(facts: List<HelpDiagnosticFact>): String }`.
  - `HelpTopicScreen(..., onAction: (HelpAction) -> Unit = {}, modifier: Modifier = Modifier)`.
  - `HelpTags.action(index: Int): String` -> `"help_topic_action_$index"`.
  - String resources: `help_topic_troubleshooting_startup`, `help_topic_troubleshooting_input_display`, `help_topic_troubleshooting_backup`, `help_topic_troubleshooting_companions_service`, `help_topic_troubleshooting_manpages`.

- [ ] **Step 1: Write the failing tests**

Create `HelpDiagnosticsTest.kt`:

```kotlin
@Test
fun `formats fixed facts with header and collapses line breaks`() {
    val facts = listOf(
        HelpDiagnosticFact("App version", "Termux 3.6.4 (364)"),
        HelpDiagnosticFact("Device\r\nModel", "Pixel\n8"),
        HelpDiagnosticFact("   ", "ignored"),
    )
    assertEquals(
        "Termux Help diagnostics\nApp version: Termux 3.6.4 (364)\nDevice Model: Pixel 8",
        HelpDiagnosticsFormatter.format(facts),
    )
    assertEquals("Termux Help diagnostics", HelpDiagnosticsFormatter.format(emptyList()))
}
```

Add to `HelpSearchTest.kt`:

```kotlin
@Test
fun `guide search matches action labels and summaries`() {
    val topics = listOf(
        topic(
            id = HelpTopicId.TROUBLESHOOTING_STARTUP,
            title = "Troubleshooting startup",
            blocks = listOf(
                HelpBlock.Action(
                    label = "Copy diagnostics",
                    summary = "Copies local facts to the clipboard",
                    action = HelpAction.CopyDiagnostics,
                ),
            ),
        ),
    )
    for (query in listOf("diagnostics", "local facts", "clipboard")) {
        assertEquals("query: $query", 1, HelpSearch.search(query, topics, emptyList()).guides.size)
    }
    assertTrue(HelpSearch.search("unrelated", topics, emptyList()).guides.isEmpty())
}
```

Add to `HelpTopicScreenTest.kt`:

```kotlin
@Test
fun `topic renders action rows with labels summaries and callbacks`() {
    val actionTopic = HelpTopic(
        id = HelpTopicId.TROUBLESHOOTING_STARTUP,
        title = "Troubleshooting startup",
        summary = "Startup help",
        keywords = emptyList(),
        blocks = listOf(
            HelpBlock.Action(
                label = "Copy diagnostics",
                summary = "Local summary only",
                action = HelpAction.CopyDiagnostics,
            ),
            HelpBlock.Action(
                label = "Open keyboard settings",
                summary = "",
                action = HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD),
            ),
        ),
    )
    val clicked = mutableListOf<HelpAction>()
    compose.setContent {
        TermuxShellTheme {
            HelpTopicScreen(
                topic = actionTopic,
                directEntry = false,
                companionStatuses = emptyList(),
                onRelatedTopic = {},
                onExternalLink = {},
                onBrowseAllHelp = {},
                onBack = {},
                onAction = { clicked += it },
            )
        }
    }
    compose.waitForIdle()

    compose.onNodeWithTag(HelpTags.action(0)).assertExists()
        .assertTextContains("Copy diagnostics", substring = true)
        .assertTextContains("Local summary only", substring = true)
        .performScrollTo().performClick()
    compose.onNodeWithTag(HelpTags.action(1)).performScrollTo().performClick()
    assertEquals(
        listOf(
            HelpAction.CopyDiagnostics,
            HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD),
        ),
        clicked,
    )
    assertTrue(
        compose.onNodeWithTag(HelpTags.action(0)).getUnclippedBoundsInRoot().height >= 48.dp,
    )
}
```

Add `import androidx.compose.ui.unit.height` to the test.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.HelpDiagnosticsTest" --tests "com.termux.app.domain.help.HelpSearchTest" --tests "com.termux.app.ui.help.HelpTopicScreenTest"`
Expected: compilation fails with unresolved `HelpBlock.Action`, `HelpAction`, `HelpSettingsTarget`, `HelpDiagnosticFact`, `HelpDiagnosticsFormatter`, `HelpTags.action`.

- [ ] **Step 3: Implement the model, formatter, search and action row**

In `HelpActions.kt`, define `HelpAction` and `HelpSettingsTarget` with exactly the enum values above. In `HelpDiagnostics.kt`, implement `format` as `HEADER` plus one line per fact with a non-blank trimmed label: each label/value replaces `\r` and `\n` with spaces, trims, and formats `"$label: $value"`; join lines with `\n`. In `HelpModels.kt`, add the five `HelpTopicId` entries and `HelpBlock.Action`. Update `HelpSearch.containsInBody`:

```kotlin
is HelpBlock.Action -> block.label.contains(needle, ignoreCase = true) ||
    block.summary.contains(needle, ignoreCase = true)
```

Add `action(index)` to `HelpTags`. In `HelpComponents.helpTopicTitle`, map the five new IDs to the new title strings; add strings with exact values:
- `Troubleshooting startup, packages and storage`
- `Troubleshooting keyboard and display`
- `Troubleshooting backup and restore`
- `Troubleshooting companion apps and service`
- `Troubleshooting Help and man pages`

In `HelpTopicScreen`, add `onAction: (HelpAction) -> Unit = {}`, pass it into `HelpBlockView`, and add:

```kotlin
is HelpBlock.Action -> HelpLinkRow(
    title = block.label,
    summary = block.summary,
    tag = HelpTags.action(index),
    onClick = { onAction(block.action) },
)
```

Update both exhaustive `when (block)` sites in `HelpCatalogTest`: `textFor` appends `block.label` and `block.summary` for `is HelpBlock.Action`, and the content-validity loop adds `is HelpBlock.Action -> { assertTrue(block.label.isNotBlank()); assertTrue(block.summary.isNotBlank()) }` so the test compiles.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.help.HelpDiagnosticsTest" --tests "com.termux.app.domain.help.HelpSearchTest" --tests "com.termux.app.ui.help.HelpTopicScreenTest" --tests "com.termux.app.data.help.HelpCatalogTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
sh "$HOME/.config/opencode/skills/gpg-commit/scripts/unlock-gpg.sh"
git add app/src/main/java/com/termux/app/domain/help/HelpModels.kt \
  app/src/main/java/com/termux/app/domain/help/HelpActions.kt \
  app/src/main/java/com/termux/app/domain/help/HelpDiagnostics.kt \
  app/src/main/java/com/termux/app/domain/help/HelpSearch.kt \
  app/src/main/java/com/termux/app/ui/help/HelpTags.kt \
  app/src/main/java/com/termux/app/ui/help/HelpComponents.kt \
  app/src/main/java/com/termux/app/ui/help/HelpTopicScreen.kt \
  app/src/main/res/values/strings.xml \
  app/src/test/java/com/termux/app/data/help/HelpCatalogTest.kt \
  app/src/test/java/com/termux/app/domain/help/HelpDiagnosticsTest.kt \
  app/src/test/java/com/termux/app/domain/help/HelpSearchTest.kt \
  app/src/test/java/com/termux/app/ui/help/HelpTopicScreenTest.kt
git commit -S -m "Added(help): Add Help action model and diagnostics formatter"
git verify-commit HEAD
```

---

### Task 2: Troubleshooting guide content and catalog

**Files:**
- Create: `app/src/main/java/com/termux/app/data/help/content/TroubleshootingStartupGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/TroubleshootingInputDisplayGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/TroubleshootingBackupGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/TroubleshootingCompanionsServiceGuide.kt`
- Create: `app/src/main/java/com/termux/app/data/help/content/TroubleshootingManpagesGuide.kt`
- Modify: `app/src/main/java/com/termux/app/data/help/HelpCatalog.kt`
- Modify: `app/src/test/java/com/termux/app/data/help/HelpCatalogTest.kt`

**Interfaces:**
- Consumes: Task 1 `HelpTopicId`, `HelpBlock.Action`, `HelpAction`, `HelpSettingsTarget`, `HelpSearch.search`, existing `HelpTopic`/`HelpBlock` variants and `HelpCatalog`.
- Produces: internal guide vals `troubleshootingStartupGuide`, `troubleshootingInputDisplayGuide`, `troubleshootingBackupGuide`, `troubleshootingCompanionsServiceGuide`, `troubleshootingManpagesGuide` in `com.termux.app.data.help.content`; `HelpCatalog.topics` contains 14 topics in the spec order.

- [ ] **Step 1: Write the failing catalog/content tests**

Update `expectedOrder` in `HelpCatalogTest` to append the five IDs in spec order. Extend the block validity loop for `HelpBlock.Action`:

```kotlin
is HelpBlock.Action -> {
    assertTrue("${topic.id} action label", block.label.isNotBlank())
    assertTrue("${topic.id} action summary", block.summary.isNotBlank())
}
```

Add tests:

```kotlin
@Test
fun `troubleshooting topics offer copy diagnostics and all settings targets`() {
    val troubleshootingIds = listOf(
        HelpTopicId.TROUBLESHOOTING_STARTUP,
        HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
        HelpTopicId.TROUBLESHOOTING_BACKUP,
        HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
        HelpTopicId.TROUBLESHOOTING_MANPAGES,
    )
    val offered = HashSet<HelpSettingsTarget>()
    for (id in troubleshootingIds) {
        val topic = requireNotNull(HelpCatalog.find(id))
        val actions = topic.blocks.filterIsInstance<HelpBlock.Action>()
        assertTrue("$id should copy diagnostics", actions.any { it.action == HelpAction.CopyDiagnostics })
        val settings = actions.mapNotNull { (it.action as? HelpAction.OpenSettings)?.target }
        assertTrue("$id should open settings", settings.isNotEmpty())
        offered += settings
    }
    assertEquals(HelpSettingsTarget.entries.toSet(), offered)
}

@Test
fun `troubleshooting topics describe fork recovery paths and are searchable by action`() {
    val startup = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_STARTUP).lowercase()
    assertTrue(startup.contains("bootstrap"))
    assertTrue(startup.contains("storage"))
    assertTrue(startup.contains("pkg"))

    val input = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY).lowercase()
    assertTrue(input.contains("extra keys"))
    assertTrue(input.contains("keyboard"))
    assertTrue(input.contains("appearance"))
    assertTrue(input.contains("snippet"))

    val backup = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_BACKUP).lowercase()
    assertTrue(backup.contains("termux-sync"))
    assertTrue(backup.contains("python"))
    assertTrue(backup.contains("rich"))
    assertTrue(backup.contains("restore"))

    val companions = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE).lowercase()
    assertTrue(companions.contains("companion"))
    assertTrue(companions.contains("service"))
    assertTrue(companions.contains("logging"))
    assertTrue(companions.contains("session bar"))

    val manpages = HelpCatalog.textFor(HelpTopicId.TROUBLESHOOTING_MANPAGES).lowercase()
    assertTrue(manpages.contains("pkg install mandoc"))
    assertTrue(manpages.contains("apropos"))
    assertTrue(manpages.contains("timeout"))

    val copyMatches = HelpSearch.search("Copy diagnostics", HelpCatalog.topics, emptyList()).guides
    assertTrue(copyMatches.map { it.id }.containsAll(listOf(
        HelpTopicId.TROUBLESHOOTING_STARTUP,
        HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY,
        HelpTopicId.TROUBLESHOOTING_BACKUP,
        HelpTopicId.TROUBLESHOOTING_COMPANIONS_SERVICE,
        HelpTopicId.TROUBLESHOOTING_MANPAGES,
    )))
    assertTrue(HelpSearch.search("Open keyboard settings", HelpCatalog.topics, emptyList()).guides
        .any { it.id == HelpTopicId.TROUBLESHOOTING_INPUT_DISPLAY })
    assertTrue(HelpSearch.search("pkg install mandoc", HelpCatalog.topics, emptyList()).guides
        .any { it.id == HelpTopicId.TROUBLESHOOTING_MANPAGES })
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.help.HelpCatalogTest"`
Expected: FAIL — expected 14 topics, found 9; missing troubleshooting topics/actions.

- [ ] **Step 3: Implement the five guides and catalog entries**

Each guide is immutable `HelpTopic` data with non-empty `summary`, `keywords`, at least one `Heading`, `Paragraph`, `RelatedTopics` (valid non-self IDs), at least one `Action` with non-blank label/summary, and one `CopyDiagnostics` plus the settings actions below. Titles must match the Task 1 string values exactly.

| Topic | Required actions (`HelpSettingsTarget` unless Copy) | Required content |
|---|---|---|
| `troubleshooting-startup` | Copy diagnostics; `SETTINGS`; `ADVANCED` | Bootstrap/prefix, `pkg update`/`pkg install`, HOME/prefix paths, storage permission and `~/storage` links, logging via Advanced, no automatic fix/upload. Related: `GETTING_STARTED`, `TERMINAL_CONTROLS`, `ADVANCED_NOTIFICATIONS`. |
| `troubleshooting-input-display` | Copy diagnostics; `KEYBOARD`; `APPEARANCE`; `APPEARANCE_INTERFACE`; `APPEARANCE_TERMINAL`; `APPEARANCE_LAYOUT`; `APPEARANCE_STATUS_INDICATOR`; `SNIPPETS` | Soft/hardware keyboard, extra keys/presets, Appearance interface/terminal/layout/status indicator, snippets and command palette, staged Apply/Discard reminder. Related: `KEYBOARD`, `APPEARANCE`, `SNIPPETS_AND_COMMAND_PALETTE`. |
| `troubleshooting-backup` | Copy diagnostics; `BACKUP_RESTORE` | Missing Python/rich install, termux-sync config/status, local vs remote limits, restore/AUTORUN gates, SAF export/import/share only local backend. Related: `BACKUP_RESTORE`, `GETTING_STARTED`. |
| `troubleshooting-companions-service` | Copy diagnostics; `SETTINGS`; `ADVANCED`; `APPEARANCE_BAR_KEYS`; `APPEARANCE_SESSION_BAR`; `APPEARANCE_EXTRA_KEYS` | Local companion status (API/X11/Widget/Boot/Styling/Float/Tasker), missing companion/package visibility, service binding unavailable, notifications/wake lock/log level, session bar/extra keys customization. Related: `COMPANION_APPS`, `ADVANCED_NOTIFICATIONS`, `SESSIONS_AND_FLOAT`, `KEYBOARD`. |
| `troubleshooting-manpages` | Copy diagnostics; `ADVANCED` | Empty `$PREFIX/share/man`, missing `mandoc` with `pkg install mandoc`, missing `apropos`/`mandoc.db` descriptions, render failure/timeout, service-unavailable reader, no-browser toast; Help never installs or starts anything automatically. Related: `GETTING_STARTED`, `TERMINAL_CONTROLS`, `ADVANCED_NOTIFICATIONS`. |

Action labels must be exactly:
- `Copy diagnostics`
- `Open Settings`
- `Open advanced settings`
- `Open keyboard settings`
- `Open Appearance`
- `Open interface settings`
- `Open terminal settings`
- `Open layout settings`
- `Open status indicator settings`
- `Open snippets settings`
- `Open Backup & restore`
- `Open bar & keys settings`
- `Open session bar settings`
- `Open extra keys settings`

Add the five guides to `HelpCatalog.topics` after `companionAppsGuide` in the spec order. Keep existing content and external wiki URL unchanged.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.help.HelpCatalogTest" --tests "com.termux.app.domain.help.HelpSearchTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/data/help/content/Troubleshooting*Guide.kt \
  app/src/main/java/com/termux/app/data/help/HelpCatalog.kt \
  app/src/test/java/com/termux/app/data/help/HelpCatalogTest.kt
git commit -S -m "Added(help): Add troubleshooting guides and settings actions"
git verify-commit HEAD
```

---

### Task 3: Local diagnostics collection and Copy diagnostics action

**Files:**
- Create: `app/src/main/java/com/termux/app/data/help/HelpDiagnosticsCollector.kt`
- Modify: `app/src/main/java/com/termux/app/data/help/HelpCommandRunner.kt` (`HelpActivityHooks` only)
- Modify: `app/src/main/java/com/termux/app/activities/HelpActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/test/java/com/termux/app/data/help/HelpDiagnosticsCollectorTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/HelpActivityTest.kt`
- Create: `app/src/test/java/com/termux/app/activities/HelpActionFlowTest.kt`

**Interfaces:**
- Consumes: Task 1 `HelpDiagnosticFact`, `HelpDiagnosticsFormatter`, `HelpAction`; existing `HelpCompanions.apps`, `HelpCompanionStatus`, `HelpDefaults`, `HelpActivityHooks`, `HelpActivity.testHooks`, `HelpActivity.performHelpAction`.
- Produces:
  - `class HelpDiagnosticsCollector(private val context: Context, private val mandocPath: File = HelpDefaults.mandocPath, private val aproposPath: File = HelpDefaults.aproposPath) { fun collect(sessionCount: Int?, manPageCount: Int?, manPageScanFailed: Boolean, companionStatuses: List<HelpCompanionStatus>, nightMode: String?): List<HelpDiagnosticFact> }`
  - `HelpActivityHooks.clipboardWriter: ((String, String) -> Boolean)? = null`
  - `internal fun HelpActivity.performHelpAction(action: HelpAction)`
  - strings: `help_diagnostics_copied` = `Diagnostics copied to clipboard.`, `help_diagnostics_copy_failed` = `Could not copy diagnostics.`

- [ ] **Step 1: Write the failing tests**

Create `HelpDiagnosticsCollectorTest.kt`:

```kotlin
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpDiagnosticsCollectorTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `collects only fixed safe facts in order and reports unavailable data`() {
        val context = RuntimeEnvironment.getApplication()
        val mandoc = File(temp.root, "mandoc").apply { writeText("#!/bin/sh\n") }
        val apropos = File(temp.root, "apropos").apply { writeText("#!/bin/sh\n") }
        val statuses = HelpCompanions.apps.map { app ->
            HelpCompanionStatus(app.id, installed = app.id == HelpCompanion.API)
        }

        val facts = HelpDiagnosticsCollector(context, mandoc, apropos).collect(
            sessionCount = null,
            manPageCount = null,
            manPageScanFailed = true,
            companionStatuses = statuses,
            nightMode = null,
        )

        assertEquals(
            listOf(
                "App version", "Package", "Android", "ABIs", "Device", "Prefix", "Home",
                "Sessions", "Log level", "Night mode", "Soft keyboard",
                "Soft keyboard only without hardware", "Companions", "mandoc", "apropos",
                "Man pages",
            ),
            facts.map { it.label },
        )
        val byLabel = facts.associate { it.label to it.value }
        assertEquals(context.packageName, byLabel.getValue("Package"))
        assertEquals(TermuxConstants.TERMUX_PREFIX_DIR_PATH, byLabel.getValue("Prefix"))
        assertEquals(TermuxConstants.TERMUX_HOME_DIR_PATH, byLabel.getValue("Home"))
        assertEquals("unavailable", byLabel.getValue("Sessions"))
        assertEquals("unavailable", byLabel.getValue("Night mode"))
        assertEquals("present", byLabel.getValue("mandoc"))
        assertEquals("present", byLabel.getValue("apropos"))
        assertEquals("unavailable (scan failed)", byLabel.getValue("Man pages"))
        assertTrue(byLabel.getValue("Companions").contains("Termux:API: installed"))
        assertTrue(byLabel.getValue("Companions").contains("Termux:X11: not installed"))
        val text = HelpDiagnosticsFormatter.format(facts)
        assertTrue(text.startsWith("Termux Help diagnostics\n"))
        assertFalse(text.contains(Build.FINGERPRINT))
        assertTrue(facts.none { it.label.contains('\n') || it.value.contains('\n') })
    }

    @Test
    fun `reads preference flags and reports tool and count state`() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = TermuxAppSharedPreferences.build(context, true)!!
        TermuxKeyboardPreferences(prefs).setSoftKeyboardEnabled(false)
        TermuxKeyboardPreferences(prefs).setSoftKeyboardEnabledOnlyIfNoHardware(true)
        val advanced = TermuxAdvancedPreferences(context, prefs)
        advanced.setLogLevel(2)

        val facts = HelpDiagnosticsCollector(
            context,
            File(temp.root, "missing-mandoc"),
            File(temp.root, "missing-apropos"),
        ).collect(
            sessionCount = 2,
            manPageCount = 5,
            manPageScanFailed = false,
            companionStatuses = emptyList(),
            nightMode = "dark",
        ).associate { it.label to it.value }

        assertEquals("2", facts.getValue("Sessions"))
        assertEquals("dark", facts.getValue("Night mode"))
        assertEquals("disabled", facts.getValue("Soft keyboard"))
        assertEquals("enabled", facts.getValue("Soft keyboard only without hardware"))
        assertEquals(Logger.getLogLevelLabel(context, 2, true), facts.getValue("Log level"))
        assertEquals("not present", facts.getValue("mandoc"))
        assertEquals("not present", facts.getValue("apropos"))
        assertEquals("5", facts.getValue("Man pages"))
    }
}
```

Add `HelpActionFlowTest.kt`:

```kotlin
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpActionFlowTest {
    @After fun tearDown() { HelpActivity.testHooks = null }

    @Test
    fun `clipboard failure shows toast and keeps the troubleshooting topic open`() {
        HelpActivity.testHooks = HelpActivityHooks(clipboardWriter = { _, _ -> false })
        val controller = Robolectric.buildActivity(
            HelpActivity::class.java,
            HelpActivity.intent(RuntimeEnvironment.getApplication(), HelpTopicId.TROUBLESHOOTING_STARTUP),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        activity.performHelpAction(HelpAction.CopyDiagnostics)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(
            activity.getString(R.string.help_diagnostics_copy_failed),
            ShadowToast.getTextOfLatestToast(),
        )
        assertEquals(
            HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
            activity.stateHolder.navigation.current,
        )
        assertFalse(activity.isFinishing)
        assertNull(shadowOf(activity).nextStartedActivity)
    }
}
```

Add to `HelpActivityTest`:

```kotlin
@Test
fun `copy diagnostics writes safe summary to clipboard and shows toast`() {
    compose.waitForIdle()
    val topic = requireNotNull(HelpCatalog.find(HelpTopicId.TROUBLESHOOTING_STARTUP))
    val copyIndex = topic.blocks.indexOfFirst {
        it is HelpBlock.Action && it.action == HelpAction.CopyDiagnostics
    }
    compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.TROUBLESHOOTING_STARTUP))
        .performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(HelpTags.action(copyIndex)).performScrollTo().performClick()
    compose.waitForIdle()

    val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
    val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
    assertTrue(text.startsWith("Termux Help diagnostics\n"))
    assertTrue(text.contains("Package: ${compose.activity.packageName}"))
    assertTrue(text.contains("Android:"))
    assertEquals(
        compose.activity.getString(R.string.help_diagnostics_copied),
        ShadowToast.getTextOfLatestToast(),
    )
    assertNull(shadowOf(compose.activity).nextStartedActivity)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.help.HelpDiagnosticsCollectorTest" --tests "com.termux.app.activities.HelpActivityTest" --tests "com.termux.app.activities.HelpActionFlowTest"`
Expected: compilation fails with unresolved `HelpDiagnosticsCollector`, `clipboardWriter`, `performHelpAction`.

- [ ] **Step 3: Implement collection and Copy diagnostics**

In `HelpDiagnosticsCollector.collect`, build the 16 facts in the exact label order above:

1. `App version`: package info versionName + `" (" + longVersionCode + ")"`; `"unavailable"` on failure.
2. `Package`: `context.packageName`.
3. `Android`: `"${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"`.
4. `ABIs`: `Build.SUPPORTED_ABIS.joinToString(", ")`.
5. `Device`: trimmed `"${Build.MANUFACTURER} ${Build.MODEL}"`.
6. `Prefix`: `TermuxConstants.TERMUX_PREFIX_DIR_PATH`.
7. `Home`: `TermuxConstants.TERMUX_HOME_DIR_PATH`.
8. `Sessions`: `sessionCount?.toString() ?: "unavailable"`.
9. `Log level`: label from `Logger.getLogLevelLabel(context, level, true)` using `TermuxAppSharedPreferences.build(context)` + `TermuxAdvancedPreferences`; `"unavailable"` when prefs null.
10. `Night mode`: `nightMode?.takeIf { it.isNotBlank() } ?: "unavailable"`.
11. `Soft keyboard`: `enabled`/`disabled` from `TermuxKeyboardPreferences` or `"unavailable"`.
12. `Soft keyboard only without hardware`: same for only-without-hardware flag.
13. `Companions`: join `HelpCompanions.apps` in order as `"${app.label}: installed"` or `"${app.label}: not installed"` using statuses matched by `companion` id; missing status = not installed.
14. `mandoc`: `if (mandocPath.isFile) "present" else "not present"`.
15. `apropos`: same for `aproposPath`.
16. `Man pages`: `"unavailable (scan failed)"` when scan failed, `manPageCount?.toString()` or `"unavailable"` when null.

Add `clipboardWriter` to `HelpActivityHooks` (default null). In `HelpActivity`, create `private lateinit var diagnosticsCollector: HelpDiagnosticsCollector` initialized in `onCreate` with `runtimeHooks.mandocPath` and `runtimeHooks.aproposPath`. Pass `onAction = ::performHelpAction` to `HelpTopicScreen`. Implement:

```kotlin
internal fun performHelpAction(action: HelpAction) {
    when (action) {
        HelpAction.CopyDiagnostics -> copyDiagnostics()
        is HelpAction.OpenSettings -> Unit // wired in Task 4
    }
}

private fun copyDiagnostics() {
    val facts = diagnosticsCollector.collect(
        sessionCount = service?.getTermuxSessionsSize(),
        manPageCount = if (manPageScanLoading) null else manPages.size,
        manPageScanFailed = manPageScanFailed,
        companionStatuses = companionStatuses,
        nightMode = (application as? TermuxApplication)?.customizationRepository
            ?.state?.value?.chrome?.mode?.nightModeName(),
    )
    val text = HelpDiagnosticsFormatter.format(facts)
    val label = HelpDiagnosticsFormatter.HEADER
    val copied = runtimeHooks.clipboardWriter?.invoke(label, text) ?: runCatching {
        val clipboard = getSystemService(ClipboardManager::class.java)
            ?: return@runCatching false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    }.getOrDefault(false)
    Toast.makeText(
        this,
        if (copied) R.string.help_diagnostics_copied else R.string.help_diagnostics_copy_failed,
        Toast.LENGTH_SHORT,
    ).show()
}
```

Add the two string resources and required imports (`ClipData`, `ClipboardManager`). Do not add network/browser code.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.help.HelpDiagnosticsCollectorTest" --tests "com.termux.app.activities.HelpActivityTest" --tests "com.termux.app.activities.HelpActionFlowTest" --tests "com.termux.app.domain.help.HelpDiagnosticsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/data/help/HelpDiagnosticsCollector.kt \
  app/src/main/java/com/termux/app/data/help/HelpCommandRunner.kt \
  app/src/main/java/com/termux/app/activities/HelpActivity.kt \
  app/src/main/res/values/strings.xml \
  app/src/test/java/com/termux/app/data/help/HelpDiagnosticsCollectorTest.kt \
  app/src/test/java/com/termux/app/activities/HelpActivityTest.kt \
  app/src/test/java/com/termux/app/activities/HelpActionFlowTest.kt
git commit -S -m "Added(help): Add local diagnostics collection and copy action"
git verify-commit HEAD
```

---

### Task 4: Settings action routing and final Activity wiring

**Files:**
- Create: `app/src/main/java/com/termux/app/activities/HelpSettingsIntents.kt`
- Modify: `app/src/main/java/com/termux/app/activities/HelpActivity.kt`
- Modify: `app/src/main/java/com/termux/app/data/help/HelpCommandRunner.kt` (`HelpActivityHooks`)
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/test/java/com/termux/app/activities/HelpSettingsIntentsTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/HelpActionFlowTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/HelpActivityTest.kt`
- Modify: `app/src/test/java/com/termux/app/activities/HelpRoutingTest.kt`

**Interfaces:**
- Consumes: Task 1 `HelpSettingsTarget`, Task 3 `performHelpAction`/`HelpActivityHooks`; existing `AppearanceActivity.EXTRA_INITIAL_TAB`, `AppearanceTab`, `StudioTab`, `appearanceStudioIntent`.
- Produces:
  - `internal fun helpSettingsIntent(context: Context, target: HelpSettingsTarget): Intent`
  - `HelpActivityHooks.launchActivity: ((Intent) -> Unit)? = null`
  - string `help_settings_unavailable` = `Could not open settings.`
  - `HelpActivity.performHelpAction` handles `OpenSettings`.

- [ ] **Step 1: Write the failing tests**

Create `HelpSettingsIntentsTest.kt`:

```kotlin
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpSettingsIntentsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `maps every settings target to its explicit local activity and extras`() {
        val expectedActivities = mapOf(
            HelpSettingsTarget.SETTINGS to SettingsActivity::class.java,
            HelpSettingsTarget.KEYBOARD to KeyboardActivity::class.java,
            HelpSettingsTarget.ADVANCED to AdvancedActivity::class.java,
            HelpSettingsTarget.BACKUP_RESTORE to BackupActivity::class.java,
            HelpSettingsTarget.SNIPPETS to SnippetsActivity::class.java,
            HelpSettingsTarget.APPEARANCE to AppearanceActivity::class.java,
        )
        for ((target, activity) in expectedActivities) {
            val intent = helpSettingsIntent(context, target)
            assertEquals(activity.name, intent.component?.className)
            assertFalse(intent.hasExtra(AppearanceActivity.EXTRA_INITIAL_TAB))
        }
        val tabs = mapOf(
            HelpSettingsTarget.APPEARANCE_TERMINAL to AppearanceTab.TERMINAL,
            HelpSettingsTarget.APPEARANCE_INTERFACE to AppearanceTab.INTERFACE,
            HelpSettingsTarget.APPEARANCE_LAYOUT to AppearanceTab.LAYOUT,
            HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR to AppearanceTab.STATUS_INDICATOR,
            HelpSettingsTarget.APPEARANCE_BAR_KEYS to AppearanceTab.BAR_KEYS,
        )
        for ((target, tab) in tabs) {
            val intent = helpSettingsIntent(context, target)
            assertEquals(AppearanceActivity::class.java.name, intent.component?.className)
            assertEquals(tab.name, intent.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB))
            assertFalse(intent.hasExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB))
        }
        val sessionBar = helpSettingsIntent(context, HelpSettingsTarget.APPEARANCE_SESSION_BAR)
        assertEquals(AppearanceActivity::class.java.name, sessionBar.component?.className)
        assertEquals(
            AppearanceTab.BAR_KEYS.name,
            sessionBar.getStringExtra(AppearanceActivity.EXTRA_INITIAL_TAB),
        )
        assertEquals(
            StudioTab.SESSION_BAR.name,
            sessionBar.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )
        val extraKeys = helpSettingsIntent(context, HelpSettingsTarget.APPEARANCE_EXTRA_KEYS)
        assertEquals(
            StudioTab.EXTRA_KEYS.name,
            extraKeys.getStringExtra(AppearanceActivity.EXTRA_INITIAL_STUDIO_TAB),
        )
    }
}
```

Add to `HelpActionFlowTest`:

```kotlin
@Test
fun `settings action launches mapped intent and keeps the Help topic`() {
    val launched = mutableListOf<Intent>()
    HelpActivity.testHooks = HelpActivityHooks(launchActivity = { launched += it })
    val controller = Robolectric.buildActivity(
        HelpActivity::class.java,
        HelpActivity.intent(RuntimeEnvironment.getApplication(), HelpTopicId.TROUBLESHOOTING_STARTUP),
    ).setup()
    shadowOf(Looper.getMainLooper()).idle()
    val activity = controller.get()

    activity.performHelpAction(HelpAction.OpenSettings(HelpSettingsTarget.KEYBOARD))
    shadowOf(Looper.getMainLooper()).idle()

    val started = launched.single()
    assertEquals(KeyboardActivity::class.java.name, started.component?.className)
    assertEquals(
        HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
        activity.stateHolder.navigation.current,
    )
    assertNull(shadowOf(activity).nextStartedActivity)
}

@Test
fun `settings launch failure shows toast and keeps Help open`() {
    HelpActivity.testHooks = HelpActivityHooks(
        launchActivity = { throw ActivityNotFoundException("missing") },
    )
    val controller = Robolectric.buildActivity(
        HelpActivity::class.java,
        HelpActivity.intent(RuntimeEnvironment.getApplication(), HelpTopicId.TROUBLESHOOTING_STARTUP),
    ).setup()
    shadowOf(Looper.getMainLooper()).idle()
    val activity = controller.get()

    activity.performHelpAction(HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS))
    shadowOf(Looper.getMainLooper()).idle()

    assertEquals(
        activity.getString(R.string.help_settings_unavailable),
        ShadowToast.getTextOfLatestToast(),
    )
    assertFalse(activity.isFinishing)
    assertEquals(
        HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_STARTUP, directEntry = true),
        activity.stateHolder.navigation.current,
    )
}
```

Add to `HelpActivityTest`:

```kotlin
@Test
fun `settings action row opens the mapped screen`() {
    compose.waitForIdle()
    val topic = requireNotNull(HelpCatalog.find(HelpTopicId.TROUBLESHOOTING_STARTUP))
    val settingsIndex = topic.blocks.indexOfFirst {
        it is HelpBlock.Action &&
            it.action == HelpAction.OpenSettings(HelpSettingsTarget.SETTINGS)
    }
    compose.onNodeWithTag(HelpTags.guideCard(HelpTopicId.TROUBLESHOOTING_STARTUP))
        .performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(HelpTags.action(settingsIndex)).performScrollTo().performClick()
    compose.waitForIdle()

    assertEquals(
        SettingsActivity::class.java.name,
        shadowOf(compose.activity).nextStartedActivity?.component?.className,
    )
}
```

Add to `HelpRoutingTest`:

```kotlin
@Test
fun `direct troubleshooting topic survives rotation and back finishes`() {
    val intent = HelpActivity.intent(context, HelpTopicId.TROUBLESHOOTING_MANPAGES)
    val controller = Robolectric.buildActivity(HelpActivity::class.java, intent).setup()
    shadowOf(Looper.getMainLooper()).idle()
    val state = Bundle()
    controller.saveInstanceState(state)

    val restored = Robolectric.buildActivity(HelpActivity::class.java, intent)
        .setup(state).get()
    shadowOf(Looper.getMainLooper()).idle()
    val expected = HelpRoute.Topic(HelpTopicId.TROUBLESHOOTING_MANPAGES, directEntry = true)
    assertEquals(expected, restored.stateHolder.navigation.current)

    restored.onBackPressedDispatcher.onBackPressed()
    shadowOf(Looper.getMainLooper()).idle()
    assertTrue(restored.isFinishing)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.HelpSettingsIntentsTest" --tests "com.termux.app.activities.HelpActionFlowTest" --tests "com.termux.app.activities.HelpActivityTest" --tests "com.termux.app.activities.HelpRoutingTest"`
Expected: compilation fails with unresolved `helpSettingsIntent`, `launchActivity`.

- [ ] **Step 3: Implement intent mapping and Activity dispatch**

In `HelpSettingsIntents.kt`:

```kotlin
internal fun helpSettingsIntent(context: Context, target: HelpSettingsTarget): Intent =
    when (target) {
        HelpSettingsTarget.SETTINGS -> Intent(context, SettingsActivity::class.java)
        HelpSettingsTarget.KEYBOARD -> Intent(context, KeyboardActivity::class.java)
        HelpSettingsTarget.ADVANCED -> Intent(context, AdvancedActivity::class.java)
        HelpSettingsTarget.BACKUP_RESTORE -> Intent(context, BackupActivity::class.java)
        HelpSettingsTarget.SNIPPETS -> Intent(context, SnippetsActivity::class.java)
        HelpSettingsTarget.APPEARANCE -> Intent(context, AppearanceActivity::class.java)
        HelpSettingsTarget.APPEARANCE_TERMINAL ->
            appearanceTabIntent(context, AppearanceTab.TERMINAL)
        HelpSettingsTarget.APPEARANCE_INTERFACE ->
            appearanceTabIntent(context, AppearanceTab.INTERFACE)
        HelpSettingsTarget.APPEARANCE_LAYOUT ->
            appearanceTabIntent(context, AppearanceTab.LAYOUT)
        HelpSettingsTarget.APPEARANCE_STATUS_INDICATOR ->
            appearanceTabIntent(context, AppearanceTab.STATUS_INDICATOR)
        HelpSettingsTarget.APPEARANCE_BAR_KEYS ->
            appearanceTabIntent(context, AppearanceTab.BAR_KEYS)
        HelpSettingsTarget.APPEARANCE_SESSION_BAR ->
            appearanceStudioIntent(context, StudioTab.SESSION_BAR)
        HelpSettingsTarget.APPEARANCE_EXTRA_KEYS ->
            appearanceStudioIntent(context, StudioTab.EXTRA_KEYS)
    }

private fun appearanceTabIntent(context: Context, tab: AppearanceTab): Intent =
    Intent(context, AppearanceActivity::class.java)
        .putExtra(AppearanceActivity.EXTRA_INITIAL_TAB, tab.name)
```

Add `launchActivity: ((Intent) -> Unit)? = null` to `HelpActivityHooks`. In `HelpActivity`, replace the `OpenSettings` no-op branch:

```kotlin
is HelpAction.OpenSettings -> openHelpSettings(action.target)
```

Add:

```kotlin
private fun openHelpSettings(target: HelpSettingsTarget) {
    val intent = helpSettingsIntent(this, target)
    try {
        runtimeHooks.launchActivity?.invoke(intent) ?: startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.help_settings_unavailable, Toast.LENGTH_SHORT).show()
    }
}
```

Add `help_settings_unavailable` string. Do not modify settings activities or add navigation APIs.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.activities.HelpSettingsIntentsTest" --tests "com.termux.app.activities.HelpActionFlowTest" --tests "com.termux.app.activities.HelpActivityTest" --tests "com.termux.app.activities.HelpRoutingTest" --tests "com.termux.app.ui.ScreenScaffoldTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/activities/HelpSettingsIntents.kt \
  app/src/main/java/com/termux/app/activities/HelpActivity.kt \
  app/src/main/java/com/termux/app/data/help/HelpCommandRunner.kt \
  app/src/main/res/values/strings.xml \
  app/src/test/java/com/termux/app/activities/HelpSettingsIntentsTest.kt \
  app/src/test/java/com/termux/app/activities/HelpActionFlowTest.kt \
  app/src/test/java/com/termux/app/activities/HelpActivityTest.kt \
  app/src/test/java/com/termux/app/activities/HelpRoutingTest.kt
git commit -S -m "Added(help): Open settings from Help actions"
git verify-commit HEAD
```

---

### Task 5: Docs, manual checks and full verification

**Files:**
- Modify: `docs/ledger/outstanding-work.md`
- Modify: `docs/ledger/manual-checks.md`

**Interfaces:**
- Consumes: all shipped Phase 2 code/tests from Tasks 1–4.
- Produces: updated ledger status and pending device/manual check section for Phase 2.

- [ ] **Step 1: Add manual checks and ledger status**

In `manual-checks.md`, add status row `D-66` pointing to a new `§67 Offline Help hub Phase 2 (2026-12-27) — pending` section. Checklist items:
- Copy diagnostics from a troubleshooting topic: toast `Diagnostics copied to clipboard.`; clipboard contains the fixed header and expected safe fields; no environment/token/log/history/file/command content; no browser/network launch; works with terminal service unavailable (`Sessions: unavailable`).
- Every settings action row opens the matching screen or Appearance/Studio tab; Back returns to the same troubleshooting topic; unavailable destination shows `Could not open settings.` toast and Help stays open.
- Search finds troubleshooting topics and actions (`Copy diagnostics`, `Open keyboard settings`, `pkg install mandoc`); Home cards appear after Phase 1 guides; rotation keeps the troubleshooting topic.
- Offline launch and all Phase 1 manual checks still pass (network off, no wiki load, no WebView before reader, manpage rendering, themes, large font, TalkBack/live regions, companion status).
- No accounts/network/upload/automatic command or new permission appears anywhere in Help.

In `outstanding-work.md` §5.9, record Phase 2 shipped with links to `docs/specs/2026-12-27-offline-help-hub-phase-2-design.md` and this plan, note the new troubleshooting guides, diagnostics collector/formatter, clipboard-only action and settings intents, and that Phase 3 remains future. Update the work-order line from Phase 1 only to Phase 1+2 shipped with Phase 3 future and manual checks pending.

- [ ] **Step 2: Run the full gates**

Run: `./gradlew test`
Expected: `BUILD SUCCESSFUL` for all modules.

Run: `./gradlew lint`
Expected: `BUILD SUCCESSFUL`; fix any errors in new strings/accessibility/layering before proceeding.

- [ ] **Step 3: Record results and commit docs**

Add exact gate commands/results and manual-check reference to `outstanding-work.md` §5.9, then:

```bash
git add docs/ledger/outstanding-work.md docs/ledger/manual-checks.md
git commit -S -m "Changed(docs): Record offline Help Phase 2 checks and status"
git verify-commit HEAD
```
