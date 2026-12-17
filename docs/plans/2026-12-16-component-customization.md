# Component Customization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add element-level styling and visual content editors for the session bar and extra keys, delivered in a dedicated Studio.

**Architecture:** Separate pure component models and resolvers feed a new SharedPreferences-backed repository, a data-driven Compose session bar, and an additive native `ExtraKeysView` style bridge. A staged Studio with live previews edits both pieces.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Java 8 (`:termux-shared`), Robolectric/JUnit, SharedPreferences + `org.json`.

**Spec:** `docs/specs/2026-12-16-component-customization-design.md`

## Global Constraints

- No new dependencies; Java 21 tests, `:termux-shared` stays `enableKotlin = false` and Java 8 source/target.
- Domain code under `app/src/main/java/com/termux/app/domain` may not import Android, AndroidX, Compose, `ui`, or `data` (`LayeringTest`); `data` may not import Compose or `ui`.
- `:termux-shared` changes are additive only; existing `ExtraKeysView` setters, fields, constants and null-style behavior stay compatible.
- Never change package identity, `TermuxConstants` companion names, ABI filters, or `:terminal-emulator`.
- Limits: label ≤ 32 chars; action payload ≤ 4096; extra key value ≤ 64; key label ≤ 8; max 4 rows × 8 keys per page; one popup level; max 3 enabled controls per slot / 6 total; outline width 0–4 dp; transparency 0–70%; corner radius 0–24 dp.
- Studio edits stay in draft until Save; other quick settings keep immediate writes. All strings in `strings.xml`; 48 dp touch targets; no color-only state; reduced motion honored.
- Commit messages use exact repo types (`Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security`) with capital type and signed commits per repo workflow.

## Review Focus

1. Corrupt/partial `termux_components` preferences and bad JSON must fall back per component, never crash — pinned in Task 3.
2. `termux.properties` custom layouts (including macros) and property precedence must stay intact when no app layout exists — pinned in Task 4 and Task 10.
3. Disabled built-ins, empty sessions, non-running sessions and deleted snippets must not dead-end or crash custom actions — pinned in Task 6 and Task 8.
4. Rotation/process death and a failed Studio Save must retain the draft or previous state safely — pinned in Task 3 and Task 8.
5. Legacy/plugin `ExtraKeysView` callers with no style, and special modifier restore under a custom style, must keep working — pinned in Task 5.

---

### Task 1: Component domain models and sanitization

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/component/ComponentStyle.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/component/SessionBarCustomization.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/component/ExtraKeysCustomization.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/component/ComponentSanitizer.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/component/ComponentSanitizerTest.kt`

**Interfaces:**
- Produces:
```kotlin
enum class ComponentPart {
    SESSION_BAR, SESSION_TAB_ACTIVE, SESSION_TAB_INACTIVE, SESSION_INDICATOR,
    SESSION_CONTROL, EXTRA_BAR, EXTRA_KEY_NORMAL, EXTRA_KEY_MODIFIER,
    EXTRA_KEY_MODIFIER_ACTIVE, EXTRA_KEY_PRESSED, EXTRA_KEY_POPUP,
    EXTRA_WRITING_FIELD, EXTRA_SNIPPET_CHIP,
}
data class PartStyle(
    val fill: Int? = null, val content: Int? = null, val outline: Int? = null,
    val outlineWidthDp: Int? = null, val transparencyPercent: Int? = null,
    val cornerStyle: CornerStyle? = null, val cornerRadiusDp: Int? = null,
    val size: Float? = null,
)
fun PartStyle.sanitized(part: ComponentPart): PartStyle

enum class SessionBarSlot { LEADING, TRAILING }
enum class SessionBarIcon { COLLAPSE, PLUS, TERMINAL, PROMPT, PLAY, STOP, FOLDER, KEYBOARD, SETTINGS, SNIPPET, MORE }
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
    val id: String, val action: SessionBarAction, val slot: SessionBarSlot,
    val enabled: Boolean = true, val label: String? = null,
    val icon: SessionBarIcon? = null, val style: PartStyle? = null,
)
data class SessionBarStyle(
    val bar: PartStyle = PartStyle(), val tabActive: PartStyle = PartStyle(),
    val tabInactive: PartStyle = PartStyle(), val indicator: PartStyle = PartStyle(),
    val collapse: PartStyle = PartStyle(), val newSession: PartStyle = PartStyle(),
    val actionButton: PartStyle = PartStyle(),
)
data class SessionBarCustomization(
    val style: SessionBarStyle = SessionBarStyle(),
    val controls: List<SessionBarControl>? = null,
)
fun defaultSessionBarControls(): List<SessionBarControl>
fun SessionBarCustomization.sanitized(): SessionBarCustomization

data class ExtraKeySpec(val value: String, val label: String? = null, val popup: ExtraKeySpec? = null)
data class ExtraKeysPage(val rows: List<List<ExtraKeySpec>>)
data class ExtraKeysStyle(
    val bar: PartStyle = PartStyle(), val keyNormal: PartStyle = PartStyle(),
    val keyModifier: PartStyle = PartStyle(), val keyModifierActive: PartStyle = PartStyle(),
    val keyPressed: PartStyle = PartStyle(), val keyPopup: PartStyle = PartStyle(),
    val writingField: PartStyle = PartStyle(), val snippetChip: PartStyle = PartStyle(),
)
data class ExtraKeysCustomization(
    val style: ExtraKeysStyle = ExtraKeysStyle(),
    val page1: ExtraKeysPage? = null, val page2: ExtraKeysPage? = null,
)
fun ExtraKeysCustomization.sanitized(): ExtraKeysCustomization

data class ComponentCustomization(
    val sessionBar: SessionBarCustomization = SessionBarCustomization(),
    val extraKeys: ExtraKeysCustomization = ExtraKeysCustomization(),
)
fun ComponentCustomization.sanitized(): ComponentCustomization
```
- Default controls: `builtin.collapse` (`Collapse`, `LEADING`), trailing `builtin.new-session`, `builtin.float`, `builtin.palette` (`NewSession`, `NewFloat`, `OpenPalette`).
- Sanitize rules: colors force `0xFF000000`; transparency clamp 0..70; outline width 0..4; corner radius 0..24; size clamp by `ComponentPart` using spec table (drop size where unsupported); trim/blank-to-null labels, truncate labels to 32, payloads to 4096; drop controls with blank id or blank required custom payload; cap enabled controls to 3 per slot and 6 total by disabling overflow; trim/truncate key values to 64, labels to 8; drop blank values/rows; cap 4 rows and 8 keys; drop nested popup's own popup; empty page becomes null.

- [ ] **Step 1: Write failing sanitizer tests**

Create `ComponentSanitizerTest.kt` with plain JUnit tests:
```kotlin
@Test fun `part style clamps fields and forces opaque colours`() {
    val s = PartStyle(fill = 0x00123456, outlineWidthDp = 9, transparencyPercent = 90,
        cornerRadiusDp = 99, size = 99f).sanitized(ComponentPart.SESSION_CONTROL)
    assertEquals(0xFF123456.toInt(), s.fill)
    assertEquals(4, s.outlineWidthDp)
    assertEquals(70, s.transparencyPercent)
    assertEquals(24, s.cornerRadiusDp)
    assertEquals(32f, s.size)
}
@Test fun `size is clamped per part and dropped where unsupported`() {
    assertEquals(6f, PartStyle(size = 99f).sanitized(ComponentPart.SESSION_INDICATOR).size)
    assertEquals(null, PartStyle(size = 4f).sanitized(ComponentPart.EXTRA_KEY_POPUP).size)
}
@Test fun `invalid controls are dropped and enabled slots are capped`() {
    val controls = listOf(
        SessionBarControl("", SessionBarAction.Collapse, SessionBarSlot.LEADING),
        SessionBarControl("a", SessionBarAction.SendText("  ", false), SessionBarSlot.LEADING),
        SessionBarControl("b", SessionBarAction.Collapse, SessionBarSlot.LEADING),
        SessionBarControl("c", SessionBarAction.NewSession, SessionBarSlot.LEADING),
        SessionBarControl("d", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
        SessionBarControl("e", SessionBarAction.OpenPalette, SessionBarSlot.LEADING),
    )
    val out = SessionBarCustomization(controls = controls).sanitized().controls!!
    assertEquals(listOf("b", "c", "d"), out.filter { it.enabled }.map(SessionBarControl::id))
    assertEquals(4, out.size)
}
@Test fun `labels and payloads trim and truncate`() {
    val huge = "x".repeat(5000)
    val out = SessionBarCustomization(controls = listOf(
        SessionBarControl("id", SessionBarAction.SendText(huge, true), SessionBarSlot.TRAILING,
            label = "  ${"l".repeat(40)}  "),
    )).sanitized().controls!!.single()
    assertEquals(32, out.label!!.length)
    assertEquals(4096, (out.action as SessionBarAction.SendText).text.length)
}
@Test fun `extra keys drop blank keys, strip nested popups and cap matrix`() {
    val rows = List(6) { List(10) { i ->
        if (i == 0) ExtraKeySpec(" ") else ExtraKeySpec(
            "K$i", label = "toolonglabel",
            popup = if (i == 1) ExtraKeySpec("P", popup = ExtraKeySpec("N")) else null,
        )
    } }
    val page = ExtraKeysCustomization(page1 = ExtraKeysPage(rows)).sanitized().page1!!
    assertEquals(4, page.rows.size)
    assertTrue(page.rows.all { it.size == 8 })
    assertEquals("K1", page.rows[0][0].value)
    assertNull(page.rows[0][0].popup!!.popup)
    assertNull(page.rows[0][1].popup)
    assertEquals("toolongl", page.rows[0][1].label)
    assertNull(ExtraKeysCustomization(page1 = ExtraKeysPage(emptyList())).sanitized().page1)
}
@Test fun `default controls keep the built-in layout`() {
    assertEquals(listOf("builtin.collapse", "builtin.new-session", "builtin.float", "builtin.palette"),
        defaultSessionBarControls().map { it.id })
    assertEquals(SessionBarSlot.LEADING, defaultSessionBarControls().first().slot)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.component.ComponentSanitizerTest"`
Expected: FAIL because the component files/types do not exist.

- [ ] **Step 3: Implement models and sanitizer**

Add the types and functions in the four domain files. Keep all files dependency-free (no Android/Compose imports). Use range constants per part exactly as in the spec and tests.

- [ ] **Step 4: Run tests to verify they pass**

Run the command from Step 2. Expected: PASS. Also run `./gradlew :app:testDebugUnitTest --tests "com.termux.app.LayeringTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization/component app/src/test/java/com/termux/app/domain/customization/component docs/specs/2026-12-16-component-customization-design.md
git commit -m "Added(customization): Add component customization models"
```

---

### Task 2: Component style resolver and session-bar composer

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/customization/component/ComponentStyleResolver.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/component/SessionBarComposer.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/component/ComponentStyleResolverTest.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/component/SessionBarComposerTest.kt`

**Interfaces:**
- Consumes: Task 1 models, `ChromePalette`, `LayoutSettings`, `paletteBarEnabled`, `cornerBackgroundAlpha` semantics.
- Produces:
```kotlin
data class ResolvedPartStyle(
    val fill: Int, val content: Int, val outline: Int, val outlineWidthDp: Int,
    val transparencyPercent: Int, val cornerStyle: CornerStyle,
    val cornerRadiusDp: Int, val size: Float,
)
fun ResolvedPartStyle.backgroundArgb(): Int

data class ResolvedSessionBarStyle(
    val bar: ResolvedPartStyle, val tabActive: ResolvedPartStyle,
    val tabInactive: ResolvedPartStyle, val indicator: ResolvedPartStyle,
    val collapse: ResolvedPartStyle, val newSession: ResolvedPartStyle,
    val actionButton: ResolvedPartStyle,
)
data class ResolvedExtraKeysStyle(
    val bar: ResolvedPartStyle, val keyNormal: ResolvedPartStyle,
    val keyModifier: ResolvedPartStyle, val keyModifierActive: ResolvedPartStyle,
    val keyPressed: ResolvedPartStyle, val keyPopup: ResolvedPartStyle,
    val writingField: ResolvedPartStyle, val snippetChip: ResolvedPartStyle,
)
data class ResolvedComponentStyles(
    val sessionBar: ResolvedSessionBarStyle,
    val extraKeys: ResolvedExtraKeysStyle,
)
fun resolveComponentStyles(
    chrome: ChromePalette, layout: LayoutSettings, customization: ComponentCustomization,
): ResolvedComponentStyles
fun resolveControlStyle(base: ResolvedPartStyle, override: PartStyle?): ResolvedPartStyle

data class SessionBarPlan(
    val leading: List<SessionBarControl>,
    val trailing: List<SessionBarControl>,
)
fun composeSessionBarControls(
    customization: SessionBarCustomization, layout: LayoutSettings,
): SessionBarPlan
```
- Resolution defaults: inherited fields map to existing renderer roles (session bar: surface/surfaceVariant/onSurfaceVariant/secondaryContainer/onSecondaryContainer/onSurfaceVariant outlineVariant; inactive tab fill transparent `0x00000000`; extra keys: theme surface/onSurface/outlineVariant and existing keycap style/radius; sizes: bar 48, tab padding 12, indicator 2, controls 24, key text 14, writing field 56, snippet chip 14). `layout.cornerStyle/radius/transparency` and `layout.outlineColor` supply inherited shape/opacity/outline. `backgroundArgb()` applies `alpha = round(255 * (1 - transparencyPercent / 100f))` to `fill`.
- Composer: `controls == null` seeds `builtin.collapse` leading, then `builtin.new-session` plus `layout.visibleSessionActions` mapped in order (`FLOAT`→NewFloat, `PALETTE`→OpenPalette) trailing. Explicit controls preserve order, drop `enabled == false`, hide all `OpenPalette` actions when `!paletteBarEnabled(layout.paletteTrigger)`, and preserve sanitizer caps.

- [ ] **Step 1: Write failing resolver and composer tests**

`ComponentStyleResolverTest.kt`:
```kotlin
@Test fun `null tokens inherit palette and layout values`() {
    val palette = ThemePalette.build(ChromeThemeSettings(), ColorSchemes.TERMUX_DEFAULT.colors, true)
    val layout = LayoutSettings(cornerStyle = CornerStyle.CUT, cornerRadiusDp = 7, cornerTransparencyPercent = 40)
    val resolved = resolveComponentStyles(palette, layout, ComponentCustomization())
    assertEquals(CornerStyle.CUT, resolved.sessionBar.bar.cornerStyle)
    assertEquals(7, resolved.sessionBar.bar.cornerRadiusDp)
    assertEquals(40, resolved.sessionBar.bar.transparencyPercent)
    assertEquals(48f, resolved.sessionBar.bar.size)
    assertEquals(palette.surface, resolved.sessionBar.bar.fill)
}
@Test fun `component override wins per token while other tokens inherit`() {
    val style = SessionBarStyle(tabActive = PartStyle(fill = 0xFF112233.toInt(), cornerRadiusDp = 3))
    val resolved = resolveComponentStyles(palette, LayoutSettings(cornerRadiusDp = 20),
        ComponentCustomization(sessionBar = SessionBarCustomization(style = style)))
    assertEquals(0xFF112233.toInt(), resolved.sessionBar.tabActive.fill)
    assertEquals(3, resolved.sessionBar.tabActive.cornerRadiusDp)
    assertEquals(20, resolved.sessionBar.tabInactive.cornerRadiusDp)
}
@Test fun `control override layers over its base part`() {
    val base = ResolvedPartStyle(1, 2, 3, 1, 0, CornerStyle.ROUNDED, 24, 24f)
    val out = resolveControlStyle(base, PartStyle(fill = 0xFF00FF00.toInt()))
    assertEquals(0xFF00FF00.toInt(), out.fill)
    assertEquals(base.content, out.content)
}
@Test fun `background alpha follows transparency percent`() {
    val part = ResolvedPartStyle(0xFF102030.toInt(), 0, 0, 0, 70, CornerStyle.ROUNDED, 0, 0f)
    assertEquals(0x4D102030, part.backgroundArgb())
}
```
`SessionBarComposerTest.kt`:
```kotlin
@Test fun `null controls preserve legacy action order`() {
    val layout = LayoutSettings(visibleSessionActions = listOf(SessionAction.PALETTE, SessionAction.FLOAT))
    val plan = composeSessionBarControls(SessionBarCustomization(), layout)
    assertEquals(listOf("builtin.collapse"), plan.leading.map { it.id })
    assertEquals(listOf("builtin.new-session", "builtin.palette", "builtin.float"), plan.trailing.map { it.id })
}
@Test fun `hardware-only palette trigger hides palette actions`() {
    val custom = SessionBarCustomization(controls = listOf(
        SessionBarControl("p", SessionBarAction.OpenPalette, SessionBarSlot.LEADING),
        SessionBarControl("n", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
    ))
    val plan = composeSessionBarControls(custom, LayoutSettings(paletteTrigger = PaletteTrigger.HARDWARE_SHORTCUT))
    assertTrue(plan.leading.isEmpty())
    assertEquals(listOf("n"), plan.trailing.map { it.id })
}
@Test fun `explicit controls keep order and hide disabled entries`() {
    val controls = listOf(
        SessionBarControl("b", SessionBarAction.SendText("hi", false), SessionBarSlot.TRAILING),
        SessionBarControl("a", SessionBarAction.NewSession, SessionBarSlot.TRAILING, enabled = false),
        SessionBarControl("c", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
    )
    val plan = composeSessionBarControls(SessionBarCustomization(controls = controls), LayoutSettings())
    assertEquals(listOf("c"), plan.leading.map { it.id })
    assertEquals(listOf("b"), plan.trailing.map { it.id })
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.customization.component.ComponentStyleResolverTest" --tests "com.termux.app.domain.customization.component.SessionBarComposerTest"`
Expected: FAIL due to missing resolver/composer.

- [ ] **Step 3: Implement resolver and composer**

Implement the signatures above using pure Kotlin and existing `ChromePalette`/`LayoutSettings`. `resolveComponentStyles` resolves each part by merging every non-null override token over the inherited value, then sanitizing.

- [ ] **Step 4: Run tests to verify they pass**

Run the command from Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/customization/component app/src/test/java/com/termux/app/domain/customization/component
git commit -m "Added(customization): Resolve component styles and session bar plan"
```

---

### Task 3: Component persistence, repository and provider wiring

**Files:**
- Create: `app/src/main/java/com/termux/app/data/customization/ComponentStore.kt`
- Create: `app/src/main/java/com/termux/app/data/customization/ComponentCodec.kt`
- Create: `app/src/main/java/com/termux/app/data/customization/AndroidComponentStore.kt`
- Create: `app/src/main/java/com/termux/app/data/customization/ComponentCustomizationRepository.kt`
- Modify: `app/src/main/java/com/termux/app/data/customization/CustomizationProvider.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxApplication.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/ComponentCodecTest.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/AndroidComponentStoreTest.kt`
- Test: `app/src/test/java/com/termux/app/data/customization/ComponentCustomizationRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 models/sanitizer.
- Produces:
```kotlin
interface ComponentStore {
    fun load(): ComponentCustomization
    fun save(customization: ComponentCustomization): Boolean
}
object ComponentCodec {
    const val VERSION = 1
    fun encodeSessionBar(value: SessionBarCustomization): String
    fun decodeSessionBar(json: String?): SessionBarCustomization
    fun encodeExtraKeys(value: ExtraKeysCustomization): String
    fun decodeExtraKeys(json: String?): ExtraKeysCustomization
}
class AndroidComponentStore(context: Context) : ComponentStore
class ComponentCustomizationRepository(private val store: ComponentStore) {
    val state: StateFlow<ComponentCustomization>
    fun replace(customization: ComponentCustomization): Boolean
    fun updateSessionBar(settings: SessionBarCustomization): Boolean
    fun updateExtraKeys(settings: ExtraKeysCustomization): Boolean
}
object CustomizationProvider {
    var repository: CustomizationRepository?
    var componentRepository: ComponentCustomizationRepository?
}
```
- `AndroidComponentStore`: preferences file `termux_components`, keys `components_version`, `session_bar`, `extra_keys`; wrong/missing version returns defaults; each component decoded independently; save writes version + both JSON with `commit()` and returns its result.
- `TermuxApplication`: add `lateinit var componentCustomizationRepository`, create `ComponentCustomizationRepository(AndroidComponentStore(context))` in `onCreate`, assign `CustomizationProvider.componentRepository`.
- Repository `state` starts `runCatching { store.load() }.getOrDefault(ComponentCustomization())`; `replace` sanitizes, returns false without changing state if `store.save` returns false or throws; returns true after updating state.

- [ ] **Step 1: Write failing tests**

`ComponentCodecTest.kt` assertions:
- `session bar codec roundtrips styles and custom actions` — build customization with every part override, custom lead/trail controls, labels/icons, SendText/RunCommand/InsertSnippet; `decodeSessionBar(encodeSessionBar(x)) == x`.
- `extra keys codec roundtrips pages, labels and popups` — 2 pages with labels/popups.
- `corrupt json decodes to defaults without throwing` — `decodeSessionBar("{bad") == SessionBarCustomization()`, `decodeExtraKeys("null") == ExtraKeysCustomization()`.
- `wrong types decode to defaults` — `decodeSessionBar("[1,2]") == SessionBarCustomization()`.

`AndroidComponentStoreTest.kt` (Robolectric like `AndroidCustomizationStoreTest`):
- `missing preferences load defaults`
- `saved customization roundtrips through preferences`
- `wrong version ignores stored keys and returns defaults` — write version 99 + JSON, load defaults.
- `one corrupt component does not break the other` — write bad `session_bar` and valid `extra_keys`, session bar default, extra keys loaded.

`ComponentCustomizationRepositoryTest.kt`:
- `replace sanitizes and persists before emitting`
- `failed save leaves previous state unchanged` — fake `ComponentStore` returns false.
- `save exception is contained and previous state stays` — fake store throws; repository returns false.
- `updateSessionBar and updateExtraKeys preserve the other component`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.data.customization.ComponentCodecTest" --tests "com.termux.app.data.customization.AndroidComponentStoreTest" --tests "com.termux.app.data.customization.ComponentCustomizationRepositoryTest"`
Expected: FAIL because classes do not exist.

- [ ] **Step 3: Implement store, codec, repository and application wiring**

Implement JSON encoding/decoding using `org.json` in the data layer. Decode every field with defensive defaults and call `.sanitized()`. Implement repository and provider/application wiring.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command. Expected: PASS. Run `./gradlew :app:testDebugUnitTest --tests "com.termux.app.TermuxApplicationTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/data/customization app/src/main/java/com/termux/app/TermuxApplication.kt app/src/test/java/com/termux/app/data/customization
git commit -m "Added(customization): Persist component customization"
```

---

### Task 4: Extra-key layout codec, precedence resolver and loader

**Files:**
- Create: `app/src/main/java/com/termux/app/domain/keys/ExtraKeysLayoutCodec.kt`
- Create: `app/src/main/java/com/termux/app/domain/keys/ExtraKeysLayoutResolver.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/io/TermuxTerminalExtraKeys.kt`
- Test: `app/src/test/java/com/termux/app/domain/keys/ExtraKeysLayoutCodecTest.kt`
- Test: `app/src/test/java/com/termux/app/domain/keys/ExtraKeysLayoutResolverTest.kt`

**Interfaces:**
- Consumes: Task 1 `ExtraKeysPage`/`ExtraKeysCustomization`; existing `KeySetPresets`, `ExtraKeysPage2Presets`, `TermuxPropertyConstants`.
- Produces:
```kotlin
fun ExtraKeysPage.toExtraKeysJson(): String
enum class ExtraKeysLayoutSource { APP_LAYOUT, PROPERTY, PRESET, DEFAULT }
data class ResolvedExtraKeysPage(val json: String, val source: ExtraKeysLayoutSource)
data class ExtraKeysLayoutResolution(
    val page1: ResolvedExtraKeysPage,
    val page2: ResolvedExtraKeysPage,
)
fun resolveExtraKeysLayouts(
    customization: ExtraKeysCustomization,
    propertyPage1: String?,
    propertyPage2: String?,
    presetPage1: String?,
    presetPage2: String?,
    defaultPage1: String,
    defaultPage2: String,
): ExtraKeysLayoutResolution
```
- Serialization emits matrix JSON accepted by `ExtraKeysInfo`: plain `"value"` when no label/popup, otherwise `{key, display?, popup: {key, display?}}` (popup object or plain string is acceptable but must preserve display). Null label omitted.
- Resolver: saved page → `APP_LAYOUT` serialized page; else non-null property string → `PROPERTY` raw; else non-null preset string → `PRESET` raw; else default → `DEFAULT` raw.
- `TermuxTerminalExtraKeys.setExtraKeys()` reads `CustomizationProvider.componentRepository?.state?.value?.extraKeys ?: ExtraKeysCustomization()`, passes existing explicit-property checks and preset strings (pass preset string only when its selected id is not `"default"`), and feeds the resolved JSON into `ExtraKeysInfo` per page. Keep existing display style map, aliases and JSON error fallback.

- [ ] **Step 1: Write failing tests**

`ExtraKeysLayoutCodecTest.kt`:
```kotlin
@Test fun `serialized page parses through ExtraKeysInfo with labels and popups`() {
    val page = ExtraKeysPage(listOf(listOf(
        ExtraKeySpec("ESC"), ExtraKeySpec("CTRL"),
        ExtraKeySpec("-", label = "MINUS", popup = ExtraKeySpec("|", "PIPE")),
    )))
    val info = ExtraKeysInfo(page.toExtraKeysJson(), "none", ExtraKeysConstants.CONTROL_CHARS_ALIASES)
    val row = info.matrix[0]
    assertEquals("ESC", row[0].key)
    assertEquals("MINUS", row[2].display)
    assertEquals("|", row[2].popup!!.key)
    assertEquals("PIPE", row[2].popup!!.display)
}
```
`ExtraKeysLayoutResolverTest.kt`:
- `saved app page wins over property preset and default` — source `APP_LAYOUT`, JSON contains app key.
- `explicit property wins over preset when no app page` — source `PROPERTY`.
- `property raw macro JSON is returned unchanged with source PROPERTY` — macro object string returned identical.
- `preset wins over default when property absent` — source `PRESET`.
- `default is used when all optional sources absent` — source `DEFAULT` and default JSON.
- `pages resolve independently`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.keys.ExtraKeysLayoutCodecTest" --tests "com.termux.app.domain.keys.ExtraKeysLayoutResolverTest"`
Expected: FAIL due to missing functions.

- [ ] **Step 3: Implement codec, resolver and loader wiring**

Implement codec/resolver in domain. Update `TermuxTerminalExtraKeys` to use resolved JSON and current config. Keep existing error handling path and default fallback intact.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command. Expected: PASS. Also run `./gradlew :app:testDebugUnitTest --tests "com.termux.app.domain.keys.KeySetPresetsTest" --tests "com.termux.app.domain.keys.ExtraKeysPage2PresetsTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/domain/keys app/src/main/java/com/termux/app/terminal/io/TermuxTerminalExtraKeys.kt app/src/test/java/com/termux/app/domain/keys
git commit -m "Added(extra-keys): Resolve visual extra-key layouts"
```

---

### Task 5: Resolved style theme, native `ExtraKeysStyle` bridge and reload wiring

**Files:**
- Create: `termux-shared/src/main/java/com/termux/shared/termux/extrakeys/ExtraKeysStyle.java`
- Modify: `termux-shared/src/main/java/com/termux/shared/termux/extrakeys/ExtraKeysView.java`
- Create: `app/src/main/java/com/termux/app/ui/theme/ComponentStyles.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/ChromeScheme.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt`
- Modify: `app/src/main/java/com/termux/app/terminal/ShellChromeController.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Test: `app/src/test/java/com/termux/app/ui/keys/ExtraKeysViewStyleTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/theme/ComponentStylesTest.kt`
- Test: `app/src/test/java/com/termux/app/terminal/ShellChromeControllerTest.kt` (extend)

**Interfaces:**
- Consumes: Task 2 `ResolvedComponentStyles`/`ResolvedPartStyle.backgroundArgb()`, Task 3 repository, existing `CustomizationProvider`.
- Produces:
```java
// termux-shared
public final class ExtraKeysStyle {
    public static final class KeyStyle {
        public final int fillColor, contentColor, outlineColor;
        public final float outlineWidthDp, cornerRadiusDp, textSizeSp;
        public final boolean cutCorners;
        public KeyStyle(int fillColor, int contentColor, int outlineColor,
            float outlineWidthDp, boolean cutCorners, float cornerRadiusDp, float textSizeSp);
    }
    public final KeyStyle normalKey, modifierKey, modifierActiveKey, pressedKey, popupKey;
    public ExtraKeysStyle(KeyStyle normalKey, KeyStyle modifierKey, KeyStyle modifierActiveKey,
        KeyStyle pressedKey, KeyStyle popupKey);
}
// ExtraKeysView additions
public void setExtraKeysStyle(@Nullable ExtraKeysStyle style)
@Nullable public ExtraKeysStyle getExtraKeysStyle()
```
```kotlin
// app ui/theme
val LocalChromePalette = staticCompositionLocalOf<ChromePalette> { /* ThemePalette default dark */ }
val LocalResolvedComponentStyles = staticCompositionLocalOf<ResolvedComponentStyles> { ... }
fun ColorScheme.toChromePalette(): ChromePalette
fun ResolvedExtraKeysStyle.toNativeExtraKeysStyle(): com.termux.shared.termux.extrakeys.ExtraKeysStyle
fun currentResolvedComponentStyles(context: Context): ResolvedComponentStyles
```
- `TermuxShellTheme` collects `CustomizationProvider.componentRepository?.state` (fallback default flow), computes palette from the resolved Compose `colorScheme`, resolves `ComponentCustomization` with current `LayoutSettings` and provides both locals.
- `ExtraKeysStyle` semantics: null style preserves current flat/default path and all existing setters/fields. Non-null style applies role colors/text size/caps to normal keys, modifier keys, active modifier state, pressed fill/text and popup key; supports rounded and chamfered caps (`cutCorners`). Special-button restore remembers styled caps. Old `ButtonTextColor` etc. remain source when style null.
- `ShellChromeController` stores `appliedExtraKeysStyle: ExtraKeysStyle?`, applies it in `applyStylingTo(view)`, and accepts `extraKeysStyle: com.termux.shared.termux.extrakeys.ExtraKeysStyle? = null` in `applyStyling`/`applyStylingAndReload` before reload.
- `TermuxActivity` computes `currentResolvedComponentStyles(this).extraKeys.toNativeExtraKeysStyle()` in `onExtraKeysViewCreated` and `reloadExtraKeysViews`, pushes it before reload, and tracks last applied `ComponentCustomization`; on resume if it changed (Studio Save), reloads properties/extra-key layouts and style. Existing layout setting change path also includes component style.

- [ ] **Step 1: Write failing tests**

`ExtraKeysViewStyleTest.kt` (Robolectric, mirror `ExtraKeysViewKeycapTest` setup):
- `normal key receives style fill content and text size` — non-null style; assert `button.currentTextColor`, `button.textSize`, custom background exists.
- `modifier key uses modifier style and active state uses modifier-active style` — layout `[["CTRL","A"]]`; assert CTRL text/background differs from normal key; `specialButtons.getValue(SpecialButton.CTRL).setIsActive(true)` changes text color to modifier-active.
- `clearing a styled modifier restores its styled resting cap` — set active then false; background is capped drawable, not stock pill; text color returns modifier style.
- `pressed style applies while touch is down` — dispatch/intercept ACTION_DOWN and assert pressed fill/content; ACTION_UP restores normal cap.
- `null style keeps stock flat behavior` — no `setExtraKeysStyle`; existing stock background assertion unchanged.
- `popup key uses popup style` — simulate swipe-up popup and inspect popup button content/fill via Robolectric popup window/content view.

`ComponentStylesTest.kt`:
- `chrome palette maps from color scheme roles`
- `background alpha maps transparency 0 and 70 to FF and 4D`
- `native mapper copies every role and cut flag`

Extend `ShellChromeControllerTest`:
- `extra keys style survives replacement` — attach view, apply non-null style, attach replacement, assert `getExtraKeysStyle()` equals style on both.
- `extra keys style lands before reload` — anonymous `ExtraKeysView` records `extraKeysStyle` in `reload`; assert non-null and same instance.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysViewStyleTest" --tests "com.termux.app.ui.theme.ComponentStylesTest" --tests "com.termux.app.terminal.ShellChromeControllerTest"`
Expected: FAIL because the style class, locals and methods do not exist.

- [ ] **Step 3: Implement native DTO/view styling, theme locals, mapper and reload wiring**

Add the Java DTO and view role styling without changing any existing public signature. Apply opacity alpha in DTO colors from `backgroundArgb()`/content colors opaque. Add Compose locals and mapper. Wire `ShellChromeController` and `TermuxActivity`.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command. Expected: PASS. Also run `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysViewKeycapTest"` and `./gradlew :termux-shared:test` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add termux-shared/src/main/java/com/termux/shared/termux/extrakeys app/src/main/java/com/termux/app/ui/theme app/src/main/java/com/termux/app/terminal/ShellChromeController.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/test/java/com/termux/app/ui/keys/ExtraKeysViewStyleTest.kt app/src/test/java/com/termux/app/ui/theme/ComponentStylesTest.kt app/src/test/java/com/termux/app/terminal/ShellChromeControllerTest.kt
git commit -m "Added(extra-keys): Style native extra keys from component settings"
```

---

### Task 6: Data-driven styled session bar and custom action dispatch

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/sessions/SessionBarStyle.kt`
- Create: `app/src/main/java/com/termux/app/ui/sessions/SessionBarIcons.kt`
- Create: `app/src/main/java/com/termux/app/terminal/SessionBarActionRunner.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionTab.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellChrome.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHost.kt`
- Modify: `app/src/main/java/com/termux/app/ui/ShellHostActions.kt`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/terminal/SessionBarActionRunnerTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionsBarCustomizationTest.kt`

**Interfaces:**
- Consumes: Task 2 composer/styles, Task 5 `LocalResolvedComponentStyles`, existing `ShellHostCallbacks`, `SessionsBar`, `SessionTab`.
- Produces:
```kotlin
// ShellHostCallbacks addition (default no-op so existing test callbacks compile)
fun onSessionBarAction(action: SessionBarAction) {}

// ShellHostActions.Host addition
fun handleSessionBarAction(action: SessionBarAction)

// SessionBarActionRunner.kt
internal sealed interface SessionBarDispatchResult {
    data object Written : SessionBarDispatchResult
    data object MissingSnippet : SessionBarDispatchResult
    data object NoRunningSession : SessionBarDispatchResult
    data object NotCustomAction : SessionBarDispatchResult
}
internal fun dispatchSessionBarWrite(
    action: SessionBarAction,
    snippets: List<Snippet>,
    hasRunningSession: Boolean,
    write: (String) -> Unit,
): SessionBarDispatchResult
```
- `dispatchSessionBarWrite`: `SendText`/`RunCommand`/`InsertSnippet` are custom actions; missing snippet returns `MissingSnippet` without writing; if `!hasRunningSession` returns `NoRunningSession` without writing; otherwise writes `text + if (submit) "\r" else ""` (`RunCommand` always submits; `InsertSnippet` uses matching `Snippet.command` + submit) and returns `Written`. Built-ins return `NotCustomAction`.
- `TermuxActivity` handles custom actions via `mShellHostCallbacks`: calls `dispatchSessionBarWrite(action, mSnippetChipsState?.items.orEmpty(), getCurrentSession()?.isRunning() == true) { getCurrentSession()?.write(it) }`; `MissingSnippet` posts snackbar `R.string.session_bar_snippet_missing`, `NoRunningSession` posts `R.string.session_bar_no_running_session`. Add both strings plus editor strings as needed.
- Renderer: `SessionsBar` renders leading controls, tabs/empty state, trailing controls from `composeSessionBarControls`; built-ins invoke existing callbacks, custom invoke `onSessionBarAction`. Resolve each control style from `LocalResolvedComponentStyles.sessionBar` (collapse/newSession/actionButton) overridden by `control.style`; apply `backgroundArgb`, corner shape (rounded/cut), outline and opacity; icon size from resolved `size` while touch box remains 48 dp. Tab active/inactive style, indicator style, bar style applied from resolved model. Default labels for custom actions come from new strings; explicit label overrides contentDescription. Icon catalog maps enum values to vectors with fallback `MORE`.
- `SessionBarStyle.kt` exposes composable modifiers/converters for `ResolvedPartStyle` using existing `ChromePalette`/`cornerShape`/`ChamferCornerShape`; no color-only state changes to status dots.

- [ ] **Step 1: Write failing tests**

`SessionBarActionRunnerTest.kt`:
```kotlin
@Test fun `send text and run command write with submit semantics`() {
    val writes = mutableListOf<String>()
    assertEquals(SessionBarDispatchResult.Written,
        dispatchSessionBarWrite(SessionBarAction.SendText("hi", false), emptyList(), true) { writes += it })
    assertEquals(SessionBarDispatchResult.Written,
        dispatchSessionBarWrite(SessionBarAction.RunCommand("ls"), emptyList(), true) { writes += it })
    assertEquals(listOf("hi", "ls\r"), writes)
}
@Test fun `snippet action finds snippet or reports missing`() {
    val s = Snippet(id = "id1", label = "Build", command = "gradle build")
    val writes = mutableListOf<String>()
    assertEquals(SessionBarDispatchResult.Written,
        dispatchSessionBarWrite(SessionBarAction.InsertSnippet("id1", true), listOf(s), true) { writes += it })
    assertEquals(listOf("gradle build\r"), writes)
    assertEquals(SessionBarDispatchResult.MissingSnippet,
        dispatchSessionBarWrite(SessionBarAction.InsertSnippet("gone", false), listOf(s), true) {})
}
@Test fun `custom writes are refused without a running session`() {
    var wrote = false
    assertEquals(SessionBarDispatchResult.NoRunningSession,
        dispatchSessionBarWrite(SessionBarAction.SendText("hi", true), emptyList(), false) { wrote = true })
    assertFalse(wrote)
}
@Test fun `built-ins are not custom writes`() {
    assertEquals(SessionBarDispatchResult.NotCustomAction,
        dispatchSessionBarWrite(SessionBarAction.OpenPalette, emptyList(), true) {})
}
```
`SessionsBarCustomizationTest.kt` (Compose rule + `TermuxShellTheme`): use `SessionsBar` directly with sample `SessionItem`s and controls from `SessionBarCustomization`:
- `custom leading and trailing controls render and dispatch callbacks` — click custom label node; assert callback action received; click built-in tags.
- `disabled and hidden palette controls do not render` — explicit controls with disabled and palette trigger; nodes absent.
- `custom icon size does not shrink the 48dp touch target` — assert unclipped bounds width/height >= 48dp for custom control tag.
- `empty sessions keep a start action when new-session control is hidden` — no sessions, controls only custom `SendText`; empty-state start button still exists.
- `legacy layout still renders collapse plus and visible actions` — `controls = null`, `LayoutSettings(visibleActions=[FLOAT])`, tags present/absent.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.terminal.SessionBarActionRunnerTest" --tests "com.termux.app.ui.sessions.SessionsBarCustomizationTest"`
Expected: FAIL due to missing runner and renderer behavior.

- [ ] **Step 3: Implement renderer, style helpers, icons and action dispatch**

Update `SessionsBar`, `SessionTab`, `ShellChrome`, `ShellHost`/callbacks and `TermuxActivity`. Preserve existing drag/reorder, tab menus, edge fades, indicator animation, bell flash, empty state and fade motion. Add test tags for controls (`sessions_control_<id>`) via `SessionsBarTags`.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command. Expected: PASS. Run existing session tests:
`./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.sessions.*" --tests "com.termux.app.terminal.SessionActionsTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/sessions app/src/main/java/com/termux/app/ui/ShellChrome.kt app/src/main/java/com/termux/app/ui/ShellHost.kt app/src/main/java/com/termux/app/ui/ShellHostActions.kt app/src/main/java/com/termux/app/terminal/SessionBarActionRunner.kt app/src/main/java/com/termux/app/TermuxActivity.kt app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/sessions/SessionsBarCustomizationTest.kt app/src/test/java/com/termux/app/terminal/SessionBarActionRunnerTest.kt
git commit -m "Added(sessions): Customize and style session bar controls"
```

---

### Task 7: Extra-keys Compose chrome styling

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt`
- Modify: `app/src/main/java/com/termux/app/ui/snippets/SnippetsScreen.kt`
- Test: `app/src/test/java/com/termux/app/ui/keys/ExtraKeysBarStyleTest.kt`

**Interfaces:**
- Consumes: Task 5 `LocalResolvedComponentStyles`, Task 2 `ResolvedPartStyle`/`backgroundArgb()`.
- Produces:
```kotlin
@Composable
fun SnippetChipsRow(
    items: List<Snippet>,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: ResolvedPartStyle? = null,
)
```
- `ExtraKeysBar` reads `LocalResolvedComponentStyles.current.extraKeys`: bar background uses `bar` fill/opacity/outline/corner shape; min height from `bar.size` (48–72 dp) where applicable; writing field wrapper uses `writingField` fill/content/outline/shape/opacity/min height, sets EditText text color to content and transparent background; snippet row passes `snippetChip` style; `SnippetChipsRow` with `style == null` keeps current AssistChip appearance, with style applies fill/content/opacity/corner shape/text size. Keys remain native; no Compose keycap duplication.
- Keep current `ExtraKeysBar` collapse/pager/IME behavior unchanged.

- [ ] **Step 1: Write failing test**

`ExtraKeysBarStyleTest.kt`:
```kotlin
@Test fun `styled bar background maps transparency`() {
    val palette = ThemePalette.build(ChromeThemeSettings(), ColorSchemes.TERMUX_DEFAULT.colors, true)
    val custom = ComponentCustomization(extraKeys = ExtraKeysCustomization(
        style = ExtraKeysStyle(bar = PartStyle(fill = 0xFF010203.toInt(), transparencyPercent = 70)),
    ))
    val styles = resolveComponentStyles(palette, LayoutSettings(), custom)
    assertEquals(0x4D010203, styles.extraKeys.bar.backgroundArgb())
}
@Test fun `compose bar renders with custom style without changing key creation contract`() {
    var createdPage = -1
    // Render ExtraKeysBar under CompositionLocalProvider(LocalResolvedComponentStyles provides styles)
    // with a recording ShellHostCallbacks whose onExtraKeysViewCreated sets createdPage = page.
    assertEquals(ExtraKeysState.PAGE_KEYS, createdPage)
}
```
Add a Compose smoke test that `SnippetChipsRow` with null style and with a resolved `snippetChip` style both render supplied labels.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysBarStyleTest"`
Expected: FAIL until style parameter/application is added (or compile failure for missing test dependencies).

- [ ] **Step 3: Implement Compose chrome styling**

Apply the resolved parts in `ExtraKeysBar` and `SnippetChipsRow`, keeping existing default appearance when defaults resolve. Do not modify native key behavior here.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command and `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.keys.ExtraKeysBarCollapseTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/keys/ExtraKeysBar.kt app/src/main/java/com/termux/app/ui/snippets/SnippetsScreen.kt app/src/test/java/com/termux/app/ui/keys/ExtraKeysBarStyleTest.kt
git commit -m "Added(extra-keys): Style extra-keys bar chrome"
```

---

### Task 8: Studio entry, activity, draft state, previews and layout cards

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/studio/StudioActivity.kt`
- Create: `app/src/main/java/com/termux/app/ui/studio/StudioState.kt`
- Create: `app/src/main/java/com/termux/app/ui/studio/StudioScreen.kt`
- Create: `app/src/main/java/com/termux/app/domain/customization/component/ComponentValidation.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceScreen.kt`
- Modify: `app/src/main/java/com/termux/app/ui/appearance/AppearanceActivity.kt`
- Modify: `app/src/main/java/com/termux/app/domain/settings/SettingsIndex.kt` (add `STUDIO_SESSION_BAR`/`STUDIO_EXTRA_KEYS` to `SettingsDestination`)
- Modify: `app/src/main/java/com/termux/app/activities/SettingsActivity.kt`
- Modify: `app/src/main/java/com/termux/app/settings/LeafSettings.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/studio/StudioStateTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/studio/StudioActivityTest.kt`
- Test: `app/src/test/java/com/termux/app/domain/customization/component/ComponentValidationTest.kt`
- Test: `app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt`
- Test: `app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt`

**Interfaces:**
- Consumes: Task 3 repository/codec, Task 2 resolver, Task 5 locals, Task 6 `SessionsBar`, Task 7 `ExtraKeysBar`.
- Produces:
```kotlin
enum class StudioTab { SESSION_BAR, EXTRA_KEYS }
class StudioActivity : ComponentActivity() // companion start(context, tab)
internal class StudioState(saved: ComponentCustomization) {
    var saved: ComponentCustomization
    var draft: ComponentCustomization
    val isDirty: Boolean
    fun update(transform: (ComponentCustomization) -> ComponentCustomization)
    fun discard()
    fun resetSessionBar() // default controls + SessionBarStyle(), not legacy seed
    fun resetExtraKeys()  // ExtraKeysCustomization()
    fun save(repository: ComponentCustomizationRepository): Boolean
}
enum class ValidationKind {
    EMPTY_PAYLOAD, EMPTY_KEY_VALUE, EMPTY_ROW, EMPTY_PAGE, TOO_MANY_ROWS,
    TOO_MANY_KEYS, TOO_MANY_ENABLED, NESTED_POPUP,
}
data class ValidationIssue(val path: String, val kind: ValidationKind)
fun validateSessionBar(customization: SessionBarCustomization): List<ValidationIssue>
fun validateExtraKeys(customization: ExtraKeysCustomization): List<ValidationIssue>
fun validateComponentCustomization(customization: ComponentCustomization): List<ValidationIssue>
@Composable internal fun StudioScreen(
    state: StudioState, tab: StudioTab, onTabChange: (StudioTab) -> Unit,
    onSave: () -> Unit, onDiscard: () -> Unit, onBack: () -> Unit,
)
```
- `StudioActivity`: reads `EXTRA_TAB`, restores draft from `onSaveInstanceState` using `ComponentCodec.encode/decode`, saves draft on `onSaveInstanceState`; exposes `CustomizationProvider.componentRepository` for Save; uses `TermuxShellTheme`; returns result; back/discard with dirty shows existing confirmation pattern; Save failure shows error snackbar and keeps screen.
- `LayoutSection`: remove old session action toggle/reorder block; replace with **Session bar** entry card (keep `TargetAnchor(targetKey, "leaf.layout.actions")` on this card) and **Extra keys** entry card; clicking launches `StudioActivity.start` for piece. Keep all other quick controls and reset layout intact.
- Add `SettingsDestination.STUDIO_SESSION_BAR` and `STUDIO_EXTRA_KEYS`; add leaf settings `leaf.studio.session_bar` and `leaf.studio.extra_keys` targeting `SettingsTarget.Destination(...)`; `SettingsActivity` handles both destinations by launching `StudioActivity` with the matching tab.
- `StudioScreen`: top app bar with back/title/reset, `SecondaryTabRow` Session bar/Extra keys, preview pinned above scrollable body (with `imePadding`), bottom Save/Discard. Preview shell renders real `SessionsBar` sample (for session tab) or real `ExtraKeysBar`/`ExtraKeysView` inert sample (for extra keys tab); draft overlays resolved styles computed with `LocalChromePalette`/current layout via `resolveComponentStyles`. Editor panes are supplied by Tasks 9/10; this task provides the shared preview column, Save/Discard, reset confirmation and the tab shell.
- `StudioState.save` calls `validateComponentCustomization(draft)` and returns false without saving when issues exist; `StudioScreen` renders validation issues next to their paths.
- `AppearanceActivity` passes `onOpenStudio` to `AppearanceScreen` that calls `StudioActivity.start(this, tab)`.
- Validation paths: controls by id (`"sessionBar.control.<id>"`), extra keys `"extraKeys.page1.row.<r>.key.<c>"`, `"extraKeys.page1"`. Detection: blank custom payloads, empty key value, empty row/page, over limits, >3 enabled per slot/6 total, nested popup.
- `AndroidManifest.xml` register `StudioActivity` with app theme consistent with `AppearanceActivity`.

- [ ] **Step 1: Write failing tests**

`StudioStateTest.kt`:
```kotlin
@Test fun `edits stay in draft until save`() {
    val store = FakeComponentStore(); val repo = ComponentCustomizationRepository(store)
    val state = StudioState(ComponentCustomization())
    state.update { it.copy(sessionBar = it.sessionBar.copy(controls = defaultSessionBarControls())) }
    assertTrue(state.isDirty); assertNull(store.saved)
    assertTrue(state.save(repo))
    assertEquals(state.draft, repo.state.value)
}
@Test fun `discard restores saved and reset restores defaults`() {
    val state = StudioState(ComponentCustomization(sessionBar = SessionBarCustomization(controls = emptyList())))
    state.resetSessionBar()
    assertEquals(defaultSessionBarControls(), state.draft.sessionBar.controls)
    state.discard(); assertEquals(emptyList<SessionBarControl>(), state.draft.sessionBar.controls)
    state.resetExtraKeys(); assertNull(state.draft.extraKeys.page1); assertNull(state.draft.extraKeys.page2)
}
@Test fun `failed save keeps draft`() {
    val repo = ComponentCustomizationRepository(FakeStore(saveOk = false))
    val state = StudioState(ComponentCustomization())
    state.update { it.copy(extraKeys = ExtraKeysCustomization(page1 = ExtraKeysPage(listOf(listOf(ExtraKeySpec("A")))))) }
    assertFalse(state.save(repo)); assertTrue(state.isDirty)
}
```
`ComponentValidationTest.kt`:
- `blank custom payloads and empty keys are rejected with paths`
- `extra key limits detect too many rows keys and nested popups`
- `session enabled cap detects overflow on a slot`
- `valid default customization has no issues`

`StudioActivityTest.kt` (Robolectric, like AppearanceActivityTest):
- `activity opens and renders Studio with requested tab`
- `save persists repository and finishes`
- `save with invalid draft stays open and shows error`
- `rotation retains draft values and selected tab` — `Robolectric.buildActivity(StudioActivity::class.java, intent).setup()`, edit a field, `recreate()` or save instance state; verify draft remains.
- `component reset asks for confirmation before staging defaults` — tap Reset, cancel keeps draft; confirm resets draft. Uses `StudioScreen` shared top reset.

`SettingsActivityTargetsTest`: assert `SettingsDestination.STUDIO_SESSION_BAR` maps to `StudioTab.SESSION_BAR` and `STUDIO_EXTRA_KEYS` maps to `StudioTab.EXTRA_KEYS` via a pure helper `studioTabFor(destination)` and that the studio launch intent carries the tab extra.
`AppearanceHubTest`: add `layout tab shows session bar and extra keys entry cards` and clicking invokes entry callbacks (pass lambdas into `AppearanceScreen` / `LayoutSection` signature; add `onOpenStudio: (StudioTab) -> Unit = {}`).

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.studio.StudioStateTest" --tests "com.termux.app.ui.studio.StudioActivityTest" --tests "com.termux.app.domain.customization.component.ComponentValidationTest" --tests "com.termux.app.activities.SettingsActivityTargetsTest" --tests "com.termux.app.settings.LeafSettingsTest"`
Expected: FAIL until studio/settings target exists.

- [ ] **Step 3: Implement Studio shell, state, previews, validation, entries and settings target**

Implement files and wiring. Use `ComponentCodec` for rotation state; use a single shared draft for both tabs; implement `validateSessionBar`/`validateExtraKeys`/`validateComponentCustomization` in `ComponentValidation.kt`; Studio Save rejects invalid draft and shows errors. Add strings for Studio title/tabs/Save/Discard/reset/cards.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command plus `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.appearance.AppearanceHubTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/studio app/src/main/java/com/termux/app/domain/customization/component/ComponentValidation.kt app/src/main/java/com/termux/app/ui/appearance app/src/main/java/com/termux/app/domain/settings/SettingsIndex.kt app/src/main/java/com/termux/app/activities/SettingsActivity.kt app/src/main/java/com/termux/app/settings/LeafSettings.kt app/src/main/AndroidManifest.xml app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/studio app/src/test/java/com/termux/app/domain/customization/component/ComponentValidationTest.kt app/src/test/java/com/termux/app/activities/SettingsActivityTargetsTest.kt app/src/test/java/com/termux/app/settings/LeafSettingsTest.kt app/src/test/java/com/termux/app/ui/appearance/AppearanceHubTest.kt
git commit -m "Added(studio): Add component customization studio shell"
```

---

### Task 9: Session bar editor

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/studio/SessionBarEditor.kt`
- Modify: `app/src/main/java/com/termux/app/ui/studio/StudioScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/termux/app/ui/studio/SessionBarEditorTest.kt`

**Interfaces:**
- Consumes: Task 1 models/sanitizer, Task 2 `resolveControlStyle`/`Compose`, Task 8 `StudioState`/`StudioScreen`/`ComponentValidation`, existing `ColorPickerDialog`, `ColorMath`.
- Produces:
```kotlin
@Composable internal fun SessionBarEditor(
    state: StudioState, errors: List<ValidationIssue>, onPickColor: (Int, (Int) -> Unit) -> Unit,
)
```
- Session bar editor: style sections (Bar, Active tab, Inactive tab, Indicator, Collapse, New session, Action button) each with inherited-vs-overridden indicator, color pickers via existing `ColorPickerDialog`, sliders 0–70 transparency, 0–24 radius, 0–4 outline width, part size control, Rounded/Cut chips, per-part Reset. Control rows split Leading/Trailing, move up/down between/within, enabled switch, edit, delete; add picker for built-ins/custom actions; control edit sheet fields label/icon/size/behavior payload, snippet picker, submit toggle; per-control style override section; contrast warning for content/fill pair (4.5 text, 3.0 icon) with accessible color action using `ColorMath`; caps enforced in controls and messages.

- [ ] **Step 1: Write failing tests**

`SessionBarEditorTest.kt` (Compose):
- `style part override exposes controls and reset clears override` — click part, edit fill via color picker confirm, assert draft override non-null; click Reset assert null.
- `adding and reordering a control changes draft leading and trailing order`
- `enabling a fourth control in a slot is blocked with a cap flag`
- `empty payload blocks save` — open detail, blank command, assert Save disabled / validation message.
- `contrast warning appears for low contrast override and accessible color fixes it` — use `ColorMath` known black-on-black fill/content, click suggestion, warning gone and Save allowed.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.studio.SessionBarEditorTest"`
Expected: FAIL until editor implemented.

- [ ] **Step 3: Implement session bar editor**

Add editor composable, control edit sheet, color picker reuse, icon catalog picker, contrast warning and inline errors wired to Task 8 validation.

- [ ] **Step 4: Run tests to verify they pass**

Run Step 2 command plus `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.studio.StudioStateTest"` — expected PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/studio app/src/main/res/values/strings.xml app/src/test/java/com/termux/app/ui/studio/SessionBarEditorTest.kt
git commit -m "Added(studio): Add session bar customization editor"
```

---

### Task 10: Extra keys editor, source banner and final gates

**Files:**
- Create: `app/src/main/java/com/termux/app/ui/studio/ExtraKeysEditor.kt`
- Create: `app/src/main/java/com/termux/app/data/keys/ExtraKeysSourceReader.kt`
- Modify: `app/src/main/java/com/termux/app/ui/studio/StudioScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `docs/ledger/manual-checks.md`
- Test: `app/src/test/java/com/termux/app/data/keys/ExtraKeysSourceReaderTest.kt`
- Test: `app/src/test/java/com/termux/app/ui/studio/ExtraKeysEditorTest.kt`

**Interfaces:**
- Consumes: Task 1 `ExtraKeysPage`/`ExtraKeySpec`, Task 4 layout resolver/codec/source, Task 8 `StudioState`/`ComponentValidation`, Task 5/7 preview locals.
- Produces:
```kotlin
data class ExtraKeysSourceSnapshot(
    val propertyPage1Present: Boolean,
    val propertyPage2Present: Boolean,
    val presetPage1Selected: Boolean,
    val presetPage2Selected: Boolean,
)
fun extraKeysSourceFor(
    customization: ExtraKeysCustomization,
    page: Int,
    snapshot: ExtraKeysSourceSnapshot,
): ExtraKeysLayoutSource
class ExtraKeysSourceReader(context: Context) {
    fun snapshot(): ExtraKeysSourceSnapshot
}
@Composable internal fun ExtraKeysEditor(
    state: StudioState, errors: List<ValidationIssue>, pageCount: Int,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    sourceSnapshot: ExtraKeysSourceSnapshot,
)
```
- `ExtraKeysSourceReader` reads explicit property presence via `TermuxAppSharedProperties.getProperties().getPropertyValue(KEY_EXTRA_KEYS/KEY_EXTRA_KEYS_PAGE2, null, true) != null` and preset selection via `TermuxAppSharedPreferences.build(context)` (`extraKeysPreset`/`extraKeysPage2Preset` not `"default"`). `StudioScreen`/`StudioActivity` passes its snapshot to `ExtraKeysEditor`.
- Source banner shows per-page active source (App layout/termux.properties/preset/default); when property present and app page absent, says saving here overrides it; when app page exists and property present, says app layout takes precedence; action `Use property/preset instead` clears page in draft (confirmation) pending Save. Existing custom properties not auto-imported; banner explains.
- Layout editor: Page 1/Page 2 tabs; page 2 inactive note when `pageCount == 1`; rows of key cells; add/remove/reorder row up/down; add/remove/reorder key left/right; tap key opens sheet with value, optional label, optional popup toggle + popup value/label; bounds enforced; empty rows/pages show inline errors and block Save. Style sections for all eight extra-key parts with same part controls/reset as session bar. Editor seeds saved pages or selected preset pages (convert `KeySetPresets.ALL.find{id}?.rows`/default rows to `ExtraKeysPage`; fallback default `KeySet.DEFAULT`/`DEFAULT_PAGE2`).
- Preview uses real `ExtraKeysView` with draft layout/style, inert client; preview follows the selected editor page. Ensure page 1 and page 2 edit/reload state never swap.
- Add manual-check rows to `docs/ledger/manual-checks.md` for both themes, rotation/process death, session-bar controls/actions, extra-key row/key editing, popup styling, property precedence banner, and Save/Discard.

- [ ] **Step 1: Write failing tests**

`ExtraKeysEditorTest.kt` (Compose):
- `source banner reports property override and app layout precedence` — pure `extraKeysSourceFor` assertions for APP_LAYOUT/PROPERTY/PRESET/DEFAULT; banner text nodes shown in compose.
- `add edit and reorder key updates draft and preview state` — add row/key, edit value/label/popup, reorder, assert draft structure order.
- `row and key limits disable add actions and flag overflow` — fill 4×8, assert add disabled/no new node.
- `empty row blocks save with inline message` — delete last key, Save disabled/error.
- `use property preset clears app page only after confirmation and save` — confirm button sets draft page null; repository not called until Save.
- `page 2 shows inactive note when one page configured` — compose state pageCount 1, assert note.
- `color style part and reset update draft override` — pick color for key normal, Reset clears.

`ExtraKeysSourceReaderTest.kt` (Robolectric): with empty prefs/properties snapshot reflects no property/preset; after setting preset preferences snapshot reports selected preset; explicit properties marked present where loaded values exist (use `TermuxAppSharedProperties` initialized or a passed property lookup lambda).

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.studio.ExtraKeysEditorTest"`
Expected: FAIL until editor and source helpers exist.

- [ ] **Step 3: Implement extra keys editor, source banner and manual-check rows**

Implement editor and preview with exact limits/validation; add strings and manual-check rows.

- [ ] **Step 4: Run tests and full gates**

Run:
```bash
./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.studio.*"
./gradlew test
./gradlew lint
```
Expected: PASS, lint clean with no new warnings. If full test requires network bootstrap download on cold cache, allow the build to fetch pinned assets.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/termux/app/ui/studio app/src/main/java/com/termux/app/data/keys/ExtraKeysSourceReader.kt app/src/main/res/values/strings.xml docs/ledger/manual-checks.md app/src/test/java/com/termux/app/ui/studio/ExtraKeysEditorTest.kt app/src/test/java/com/termux/app/data/keys/ExtraKeysSourceReaderTest.kt
git commit -m "Added(studio): Add extra keys visual editor"
```
