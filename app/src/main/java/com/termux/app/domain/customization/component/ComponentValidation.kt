package com.termux.app.domain.customization.component

/** Why a component draft cannot be saved. */
enum class ValidationKind {
    EMPTY_PAYLOAD,
    EMPTY_KEY_VALUE,
    EMPTY_ROW,
    EMPTY_PAGE,
    TOO_MANY_ROWS,
    TOO_MANY_KEYS,
    TOO_MANY_ENABLED,
    NESTED_POPUP,
}

/** One invalid value in a draft, addressed by its stable [path]. */
data class ValidationIssue(val path: String, val kind: ValidationKind)

private fun SessionBarAction.isBlankPayload(): Boolean = when (this) {
    is SessionBarAction.SendText -> text.isBlank()
    is SessionBarAction.RunCommand -> command.isBlank()
    is SessionBarAction.InsertSnippet -> snippetId.isBlank()
    SessionBarAction.Collapse,
    SessionBarAction.NewSession,
    SessionBarAction.NewFloat,
    SessionBarAction.OpenPalette -> false
}

/** Validates the session-bar controls; an unset control list means the legacy seed and is valid. */
fun validateSessionBar(customization: SessionBarCustomization): List<ValidationIssue> {
    val controls = customization.controls ?: return emptyList()
    val issues = mutableListOf<ValidationIssue>()
    val perSlot = mutableMapOf<SessionBarSlot, Int>()
    var totalEnabled = 0
    for (control in controls) {
        val path = "sessionBar.control.${control.id}"
        if (control.action.isBlankPayload()) {
            issues += ValidationIssue(path, ValidationKind.EMPTY_PAYLOAD)
        }
        if (!control.enabled) continue
        val slotCount = perSlot[control.slot] ?: 0
        if (slotCount >= ComponentLimits.MAX_ENABLED_CONTROLS_PER_SLOT ||
            totalEnabled >= ComponentLimits.MAX_ENABLED_CONTROLS_TOTAL
        ) {
            issues += ValidationIssue(path, ValidationKind.TOO_MANY_ENABLED)
        } else {
            perSlot[control.slot] = slotCount + 1
            totalEnabled += 1
        }
    }
    return issues
}

private fun validateExtraKeysPage(page: ExtraKeysPage, pagePath: String): List<ValidationIssue> {
    val issues = mutableListOf<ValidationIssue>()
    if (page.rows.isEmpty()) {
        issues += ValidationIssue(pagePath, ValidationKind.EMPTY_PAGE)
        return issues
    }
    if (page.rows.size > ComponentLimits.MAX_KEY_ROWS) {
        issues += ValidationIssue(pagePath, ValidationKind.TOO_MANY_ROWS)
    }
    page.rows.forEachIndexed { rowIndex, row ->
        if (row.isEmpty()) {
            issues += ValidationIssue(pagePath, ValidationKind.EMPTY_ROW)
        }
        if (row.size > ComponentLimits.MAX_KEYS_PER_ROW) {
            issues += ValidationIssue(pagePath, ValidationKind.TOO_MANY_KEYS)
        }
        row.forEachIndexed { keyIndex, key ->
            val path = "$pagePath.row.$rowIndex.key.$keyIndex"
            if (key.value.isBlank()) {
                issues += ValidationIssue(path, ValidationKind.EMPTY_KEY_VALUE)
            }
            val popup = key.popup
            if (popup != null) {
                if (popup.value.isBlank()) {
                    issues += ValidationIssue(path, ValidationKind.EMPTY_KEY_VALUE)
                }
                if (popup.popup != null) {
                    issues += ValidationIssue(path, ValidationKind.NESTED_POPUP)
                }
            }
        }
    }
    return issues
}

/** Validates both optional extra-keys pages; an unset page is valid. */
fun validateExtraKeys(customization: ExtraKeysCustomization): List<ValidationIssue> = buildList {
    customization.page1?.let { addAll(validateExtraKeysPage(it, "extraKeys.page1")) }
    customization.page2?.let { addAll(validateExtraKeysPage(it, "extraKeys.page2")) }
}

/** Validates every component in [customization]. */
fun validateComponentCustomization(customization: ComponentCustomization): List<ValidationIssue> =
    validateSessionBar(customization.sessionBar) + validateExtraKeys(customization.extraKeys)
