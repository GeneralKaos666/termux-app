package com.termux.app.domain.customization.component

import com.termux.app.domain.customization.CornerStyle

/** Every styled piece of the session bar and extra-keys bar. */
enum class ComponentPart {
    SESSION_BAR,
    SESSION_TAB_ACTIVE,
    SESSION_TAB_INACTIVE,
    SESSION_INDICATOR,
    SESSION_CONTROL,
    EXTRA_BAR,
    EXTRA_KEY_NORMAL,
    EXTRA_KEY_MODIFIER,
    EXTRA_KEY_MODIFIER_ACTIVE,
    EXTRA_KEY_PRESSED,
    EXTRA_KEY_POPUP,
    EXTRA_WRITING_FIELD,
    EXTRA_SNIPPET_CHIP,
    EXTRA_PAGE_DOTS,
}

/** Per-token style override; a null token inherits from the next level. */
data class PartStyle(
    val fill: Int? = null,
    val content: Int? = null,
    val outline: Int? = null,
    val outlineWidthDp: Int? = null,
    val transparencyPercent: Int? = null,
    val cornerStyle: CornerStyle? = null,
    val cornerRadiusDp: Int? = null,
    val size: Float? = null,
)
