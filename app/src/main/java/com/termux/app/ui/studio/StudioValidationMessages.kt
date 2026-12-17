package com.termux.app.ui.studio

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.termux.R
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
