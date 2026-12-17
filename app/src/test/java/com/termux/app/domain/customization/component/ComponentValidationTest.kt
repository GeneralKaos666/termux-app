package com.termux.app.domain.customization.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentValidationTest {

    @Test
    fun `blank custom payloads and empty keys are rejected with paths`() {
        val sessionBar = SessionBarCustomization(
            controls = listOf(
                SessionBarControl("send", SessionBarAction.SendText("  ", false), SessionBarSlot.TRAILING),
                SessionBarControl("run", SessionBarAction.RunCommand(""), SessionBarSlot.TRAILING),
                SessionBarControl("snippet", SessionBarAction.InsertSnippet(" ", true), SessionBarSlot.TRAILING),
                SessionBarControl(
                    "ok",
                    SessionBarAction.SendText("ls", true),
                    SessionBarSlot.TRAILING,
                    enabled = false,
                ),
            ),
        )
        val sessionIssues = validateSessionBar(sessionBar)
        assertEquals(
            listOf(
                ValidationIssue("sessionBar.control.send", ValidationKind.EMPTY_PAYLOAD),
                ValidationIssue("sessionBar.control.run", ValidationKind.EMPTY_PAYLOAD),
                ValidationIssue("sessionBar.control.snippet", ValidationKind.EMPTY_PAYLOAD),
            ),
            sessionIssues,
        )

        val extraKeys = ExtraKeysCustomization(
            page1 = ExtraKeysPage(
                rows = listOf(
                    listOf(ExtraKeySpec("A"), ExtraKeySpec("   ")),
                    emptyList(),
                ),
            ),
        )
        val extraIssues = validateExtraKeys(extraKeys)
        assertTrue(
            "blank key must point at its key path",
            ValidationIssue(
                "extraKeys.page1.row.0.key.1",
                ValidationKind.EMPTY_KEY_VALUE,
            ) in extraIssues,
        )
        assertTrue(
            "empty row must be reported on the page path",
            ValidationIssue("extraKeys.page1", ValidationKind.EMPTY_ROW) in extraIssues,
        )

        val emptyPageIssues = validateExtraKeys(
            ExtraKeysCustomization(page1 = ExtraKeysPage(rows = emptyList())),
        )
        assertTrue(
            ValidationIssue("extraKeys.page1", ValidationKind.EMPTY_PAGE) in emptyPageIssues,
        )
    }

    @Test
    fun `extra key limits detect too many rows keys and nested popups`() {
        val tooManyRows = ExtraKeysPage(
            rows = List(ComponentLimits.MAX_KEY_ROWS + 1) { listOf(ExtraKeySpec("A")) },
        )
        assertTrue(
            validateExtraKeys(ExtraKeysCustomization(page2 = tooManyRows)).contains(
                ValidationIssue("extraKeys.page2", ValidationKind.TOO_MANY_ROWS),
            ),
        )

        val tooManyKeys = ExtraKeysPage(
            rows = listOf(List(ComponentLimits.MAX_KEYS_PER_ROW + 1) { ExtraKeySpec("A") }),
        )
        assertTrue(
            validateExtraKeys(ExtraKeysCustomization(page1 = tooManyKeys)).contains(
                ValidationIssue("extraKeys.page1", ValidationKind.TOO_MANY_KEYS),
            ),
        )

        val nested = ExtraKeysPage(
            rows = listOf(
                listOf(
                    ExtraKeySpec(
                        "A",
                        popup = ExtraKeySpec("B", popup = ExtraKeySpec("C")),
                    ),
                ),
            ),
        )
        val nestedIssues = validateExtraKeys(ExtraKeysCustomization(page1 = nested))
        assertEquals(
            listOf(ValidationIssue("extraKeys.page1.row.0.key.0", ValidationKind.NESTED_POPUP)),
            nestedIssues,
        )
    }

    @Test
    fun `blank macro key value is rejected with its key path`() {
        val issues = validateExtraKeys(
            ExtraKeysCustomization(
                page1 = ExtraKeysPage(
                    rows = listOf(
                        listOf(
                            ExtraKeySpec("   ", isMacro = true),
                            ExtraKeySpec("A", popup = ExtraKeySpec(" ", isMacro = true)),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(
            listOf(
                ValidationIssue("extraKeys.page1.row.0.key.0", ValidationKind.EMPTY_KEY_VALUE),
                ValidationIssue("extraKeys.page1.row.0.key.1", ValidationKind.EMPTY_KEY_VALUE),
            ),
            issues,
        )
    }

    @Test
    fun `session enabled cap detects overflow on a slot`() {
        val controls = List(ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT + 1) { index ->
            SessionBarControl("c$index", SessionBarAction.NewFloat, SessionBarSlot.TRAILING)
        }
        val issues = validateSessionBar(SessionBarCustomization(controls = controls))
        assertEquals(
            listOf(
                ValidationIssue(
                    "sessionBar.control.c${ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT}",
                    ValidationKind.TOO_MANY_ENABLED,
                ),
            ),
            issues,
        )
    }

    @Test
    fun `total enabled cap detects seventh enabled control across slots`() {
        val controls = listOf(
            SessionBarControl("l1", SessionBarAction.Collapse, SessionBarSlot.LEADING),
            SessionBarControl("l2", SessionBarAction.NewSession, SessionBarSlot.LEADING),
            SessionBarControl("l3", SessionBarAction.NewFloat, SessionBarSlot.LEADING),
            SessionBarControl("t1", SessionBarAction.NewSession, SessionBarSlot.TRAILING),
            SessionBarControl("t2", SessionBarAction.NewFloat, SessionBarSlot.TRAILING),
            SessionBarControl("t3", SessionBarAction.OpenPalette, SessionBarSlot.TRAILING),
            SessionBarControl("extra", SessionBarAction.SendText("hi", false), SessionBarSlot.TRAILING),
        )
        val issues = validateSessionBar(SessionBarCustomization(controls = controls))
        assertEquals(
            listOf(
                ValidationIssue(
                    "sessionBar.control.extra",
                    ValidationKind.TOO_MANY_ENABLED,
                ),
            ),
            issues,
        )
        assertEquals(ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL, 6)
    }

    @Test
    fun `valid default customization has no issues`() {
        assertEquals(emptyList<ValidationIssue>(), validateComponentCustomization(ComponentCustomization()))
        val explicitDefaults = ComponentCustomization(
            sessionBar = SessionBarCustomization(controls = defaultSessionBarControls()),
        )
        assertEquals(emptyList<ValidationIssue>(), validateComponentCustomization(explicitDefaults))
    }

    @Test
    fun `unset extra keys pages are not issues`() {
        assertEquals(
            emptyList<ValidationIssue>(),
            validateExtraKeys(ExtraKeysCustomization(page1 = null, page2 = null)),
        )
    }
}
