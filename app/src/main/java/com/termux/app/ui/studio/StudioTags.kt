package com.termux.app.ui.studio

/** Test tags for the Bar & keys tab controls. */
internal object StudioTags {
    const val PREVIEW = "studio_preview"
    const val VALIDATION_COUNT = "studio_validation_count"
    const val RESET = "studio_reset"
    const val RESET_CONFIRM = "studio_reset_confirm"
    const val RESET_CANCEL = "studio_reset_cancel"
    const val TAB_SESSION_BAR = "studio_tab_session_bar"
    const val TAB_EXTRA_KEYS = "studio_tab_extra_keys"

    /** Tag for the validation row of [path]. */
    fun validationIssue(path: String): String = "studio_validation_$path"
}
