package com.termux.app.ui.studio

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.customization.component.ValidationKind

/** Localized user-facing message for a validation issue, shared by the studio shell and editors. */
@Composable
internal fun validationMessage(issue: ValidationIssue): String = when (issue.kind) {
    ValidationKind.EMPTY_PAYLOAD -> stringResource(R.string.studio_validation_empty_payload)
    ValidationKind.EMPTY_KEY_VALUE -> stringResource(R.string.studio_validation_empty_key_value)
    ValidationKind.EMPTY_ROW -> stringResource(R.string.studio_validation_empty_row)
    ValidationKind.EMPTY_PAGE -> stringResource(R.string.studio_validation_empty_page)
    ValidationKind.TOO_MANY_ROWS -> pluralStringResource(
        R.plurals.studio_validation_too_many_rows,
        ComponentLimits.MAX_KEY_ROWS,
        ComponentLimits.MAX_KEY_ROWS,
    )
    ValidationKind.TOO_MANY_KEYS -> pluralStringResource(
        R.plurals.studio_validation_too_many_keys,
        ComponentLimits.MAX_KEYS_PER_ROW,
        ComponentLimits.MAX_KEYS_PER_ROW,
    )
    ValidationKind.TOO_MANY_ENABLED -> stringResource(R.string.studio_validation_too_many_enabled)
    ValidationKind.NESTED_POPUP -> stringResource(R.string.studio_validation_nested_popup)
}

private val EXTRA_KEY_PATH = Regex("""extraKeys\.page([12])(?:\.row\.(\d+)(?:\.key\.(\d+))?)?""")

/**
 * User-facing location for a validation issue. [ValidationIssue.path] stays the stable internal
 * lookup key; this maps it to localized labels and 1-based row/key numbers for display.
 */
@Composable
internal fun validationLocation(
    issue: ValidationIssue,
    customization: ComponentCustomization,
): String {
    val path = issue.path
    val controlPrefix = "sessionBar.control."
    if (path.startsWith(controlPrefix)) {
        val id = path.removePrefix(controlPrefix)
        val control = customization.sessionBar.controls?.firstOrNull { it.id == id }
        val label = control?.displayLabel() ?: id
        return stringResource(R.string.studio_validation_location_control, label)
    }
    val match = EXTRA_KEY_PATH.matchEntire(path) ?: return stringResource(
        R.string.studio_validation_location_unknown,
    )
    val page = match.groupValues[1].toInt()
    val row = match.groupValues[2].toIntOrNull()
    val key = match.groupValues[3].toIntOrNull()
    return when {
        key != null && row != null -> stringResource(
            R.string.studio_validation_location_extra_keys_key,
            page,
            row + 1,
            key + 1,
        )
        row != null -> stringResource(
            R.string.studio_validation_location_extra_keys_row,
            page,
            row + 1,
        )
        else -> stringResource(R.string.studio_validation_location_extra_keys_page, page)
    }
}
