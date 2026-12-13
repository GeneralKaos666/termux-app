# App shape scale, keycap treatments and sessions-bar gap — implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Drive the Material shape scale from the Appearance corner setting, make the four keycap styles real, and separate the sessions-bar collapse control from the first pill.

**Architecture:** One pure shape factory feeds `MaterialTheme`; `ExtraKeysView` gains one render switch keyed on the style constant, with a pure gutter helper; the sessions bar gets an 8 dp spacer and two diagnostic tags.

**Tech Stack:** Kotlin + Jetpack Compose (Material 3), Java `ExtraKeysView` in `:termux-shared`, Robolectric + Compose UI tests, Gradle.

**Spec:** `docs/specs/2026-12-13-app-shape-scale-and-keycaps-design.md`

## Global Constraints

- minSdk 28, targetSdk 28, compileSdk 37, JDK 21; `:app` arm64-v8a only.
- `:termux-shared` is published: additions only, existing constant values, signatures and package identity unchanged.
- Commit types: `Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security` with a capitalised description.
- 4-space Kotlin/Java indent, LF, final newline.
- `./gradlew test` is the gate.

## Review Focus

- A stored `divided` keycap style read by an older build: must fall back to Flat, never crash.
- Radius 0 with `CornerStyle.CUT`: `ChamferCornerShape(0)` must collapse to a rectangle, not throw.
- Divided gutters on the last row/column: a trailing 1 px gap at the bar edge must not leave a visible seam.
- Elevated keys after a style switch: the view is recreated on reload, but elevation must be 0 for other styles.
- Sessions bar with zero sessions: the 8 dp spacer must not shift the empty-state prompt's layout.

---

### Task 1: Material shape scale from the corner setting

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/theme/Shape.kt`
- Modify: `app/src/main/java/com/termux/app/ui/theme/Theme.kt:279`
- Test: `app/src/test/java/com/termux/app/ui/theme/ShapeScaleTest.kt` (create)
- Test: `app/src/test/java/com/termux/app/ui/theme/TermuxShellThemeTest.kt` (update expected shape)

**Interfaces:**
- Consumes: `com.termux.app.ui.cornerShape(style: CornerStyle, radiusDp: Int): Shape`
- Produces: `internal fun termuxShapes(style: CornerStyle, radiusDp: Int): Shapes`

- [ ] **Step 1: Write the failing test** — `ShapeScaleTest`: `termuxShapes(ROUNDED, 24)` has `RoundedCornerShape(24.dp)` in all five roles; `termuxShapes(CUT, 8)` has `ChamferCornerShape(8)` in all five; `termuxShapes(CUT, 0)` is `ChamferCornerShape(0)`.
- [ ] **Step 2: Run it** — `./gradlew :app:testDebugUnitTest --tests "com.termux.app.ui.theme.ShapeScaleTest"`; expect unresolved `termuxShapes`.
- [ ] **Step 3: Implement** — replace `TermuxShapes` with `termuxShapes`; in `TermuxShellTheme` compute `val layout = customization.layout` and `remember(layout.cornerStyle, layout.cornerRadiusDp) { termuxShapes(...) }`, pass to `MaterialTheme`.
- [ ] **Step 4: Update the theme test** — default `AppCustomization()` is 24 dp, so `MaterialTheme.shapes.large` must be `RoundedCornerShape(24.dp)` (was 12).
- [ ] **Step 5: Run both test classes; commit** — `Added(ui): Drive the Material shape scale from the corner setting`.

### Task 2: Keycap styles — Outlined, Elevated, Divided

**Files:**
- Modify: `app/src/main/java/com/termux/app/domain/customization/CustomizationModel.kt` (enum)
- Modify: `termux-shared/.../extrakeys/ExtraKeysView.java`
- Modify: `app/src/main/java/com/termux/app/TermuxActivity.kt` (constant map)
- Modify: `app/src/main/java/com/termux/app/ui/appearance/LayoutSection.kt` (label)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `termux-shared/src/test/java/com/termux/shared/termux/extrakeys/ExtraKeysViewKeycapTest.kt` (create)

**Interfaces:**
- Produces: `ExtraKeysView.KEYCAP_STYLE_DIVIDED = 3`; `static int keycapGutterPx(int keycapStyle, float density)`; `KeycapStyle.DIVIDED`; `R.string.appearance_layout_keycap_divided`.

- [ ] **Step 1: Write the failing test** — `keycapGutterPx(DIVIDED, 3f) == 3`, `keycapGutterPx(FLAT/ELEVATED/OUTLINED, 3f) == 0`; a Robolectric `ExtraKeysView` reload with a one-row `ExtraKeysInfo` in Elevated sets a child `elevation > 0`, in Outlined the child background is a `GradientDrawable` with `getStrokeWidth() > 0`, in Divided the child has a positive `rightMargin`. If `ExtraKeysInfo` cannot be built in a unit test, keep the gutter test and record the view-level gap in the ledger.
- [ ] **Step 2: Run it** — expect missing symbol/behaviour.
- [ ] **Step 3: Implement** — enum value appended; `KEYCAP_STYLE_DIVIDED = 3` appended; `applyKeycapStyle(MaterialButton)` switch (Outlined stroke, Elevated fill + `setElevation(dpToPx(1))`, Divided fill); `GridLayout.LayoutParams.setMargins(0, 0, gutter, gutter)`; map and label plus string.
- [ ] **Step 4: Run the test and `:app` unit tests; commit** — `Added(ui): Add a divided keycap and make outlined and elevated real`.

### Task 3: Sessions-bar gap between collapse control and first pill

**Files:**
- Modify: `app/src/main/java/com/termux/app/ui/sessions/SessionsBar.kt`
- Test: `app/src/test/java/com/termux/app/ui/sessions/SessionsBarGapTest.kt` (create)

**Interfaces:**
- Produces: `SessionsBarTags.COLLAPSE = "sessions_collapse"`, `SessionsBarTags.TABS = "sessions_tabs"`; constant `SESSION_CONTROL_GAP = 8.dp`.

- [ ] **Step 1: Write the failing test** — Compose test renders `SessionsBar` with one session inside `TermuxShellTheme`; asserts `tabs.left - collapse.right == 8.dp` in px at the test density.
- [ ] **Step 2: Run it** — expect a 0 gap.
- [ ] **Step 3: Implement** — tag the collapse box and the strip container; insert `Spacer(Modifier.width(SESSION_CONTROL_GAP))` between them.
- [ ] **Step 4: Run the test; commit** — `Fixed(ui): Separate the collapse control from the first session pill`.

### Task 4: Docs and full gate

**Files:**
- Modify: `docs/ledger/manual-checks.md` (new section)
- Modify: `docs/ledger/outstanding-work.md` (record the change under §1.6 or a new entry)

- [ ] **Step 1: Add manual rows** — shape slider 0/12/24 on card, dialog, chips, palette; four keycap styles; restart persistence; 8 dp gap at three radii in both styles.
- [ ] **Step 2: Run the full gate** — `./gradlew test`; expect BUILD SUCCESSFUL.
- [ ] **Step 3: Commit docs** — `Changed(docs): Record the shape scale, keycaps and bar gap checks`.
- [ ] **Step 4: Review** — run the `compose-review` skill over `55565485..HEAD` (or the task's first commit) and fix Critical/Important findings.
