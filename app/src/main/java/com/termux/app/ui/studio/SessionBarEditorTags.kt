package com.termux.app.ui.studio

import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.sessions.SessionStatus
import com.termux.R

/** The seven styleable session-bar parts, in editor order. */
internal enum class SessionBarStylePart(val part: ComponentPart, val labelRes: Int) {
    BAR(ComponentPart.SESSION_BAR, R.string.studio_style_part_bar),
    TAB_ACTIVE(ComponentPart.SESSION_TAB_ACTIVE, R.string.studio_style_part_tab_active),
    TAB_INACTIVE(ComponentPart.SESSION_TAB_INACTIVE, R.string.studio_style_part_tab_inactive),
    INDICATOR(ComponentPart.SESSION_INDICATOR, R.string.studio_style_part_indicator),
    COLLAPSE(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_collapse),
    NEW_SESSION(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_new_session),
    ACTION_BUTTON(ComponentPart.SESSION_CONTROL, R.string.studio_style_part_action_button),
}

/** Test tags for the session-bar editor. */
internal object StudioEditorTags {
    const val ADD_CONTROL = "studio_editor_add_control"
    const val ADD_DIALOG = "studio_editor_add_dialog"
    const val CAP_MESSAGE = "studio_editor_cap_message"
    const val CONTROL_DIALOG = "studio_editor_control_dialog"
    const val LABEL_FIELD = "studio_editor_label"
    const val PAYLOAD_FIELD = "studio_editor_payload"
    const val SUBMIT_TOGGLE = "studio_editor_submit"
    const val CONTROL_DONE = "studio_editor_control_done"
    const val CONTROL_STYLE_RESET = "studio_editor_control_style_reset"
    const val BEHAVIOR_FIXED = "studio_editor_behavior_fixed"
    const val STATUS_RESET_ALL = "studio_editor_status_reset_all"

    fun part(part: SessionBarStylePart): String = "studio_editor_part_${part.name.lowercase()}"

    fun partReset(part: SessionBarStylePart): String = resetTag(part(part))

    fun resetTag(base: String): String = "${base}_reset"

    fun partColor(part: SessionBarStylePart, token: String): String =
        color(part.name.lowercase(), token)

    fun color(prefix: String, token: String): String = "studio_editor_color_${prefix}_$token"

    fun styleSlider(prefix: String, token: String): String = "studio_editor_slider_${prefix}_$token"

    fun cornerStyle(prefix: String, cut: Boolean): String =
        "studio_editor_corner_${prefix}_${if (cut) "cut" else "rounded"}"

    fun contrastWarning(part: SessionBarStylePart): String = contrastWarning(part.name.lowercase())

    fun contrastWarning(prefix: String): String = "studio_editor_contrast_warning_$prefix"

    fun contrastFix(part: SessionBarStylePart): String = contrastFix(part.name.lowercase())

    fun contrastFix(prefix: String): String = "studio_editor_contrast_fix_$prefix"

    fun control(id: String): String = "studio_editor_control_$id"

    fun controlEnable(id: String): String = "studio_editor_control_${id}_enabled"

    fun controlUp(id: String): String = "studio_editor_control_${id}_up"

    fun controlDown(id: String): String = "studio_editor_control_${id}_down"

    fun controlSlot(id: String): String = "studio_editor_control_${id}_slot"

    fun controlEdit(id: String): String = "studio_editor_control_${id}_edit"

    fun controlDelete(id: String): String = "studio_editor_control_${id}_delete"

    fun controlError(id: String): String = "studio_editor_control_${id}_error"

    fun addOption(kind: String): String = "studio_editor_add_$kind"

    fun icon(icon: SessionBarIcon?): String =
        "studio_editor_icon_${icon?.name?.lowercase() ?: "default"}"

    fun behavior(kind: String): String = "studio_editor_behavior_$kind"

    fun snippet(id: String): String = "studio_editor_snippet_$id"

    fun statusRow(status: SessionStatus): String =
        "studio_editor_status_${status.name.lowercase()}"

    fun statusGlyph(status: SessionStatus, glyph: SessionStatusGlyph?): String =
        "studio_editor_status_${status.name.lowercase()}_glyph_${glyph?.name?.lowercase() ?: "default"}"

    fun statusGlyphPreview(status: SessionStatus, glyph: SessionStatusGlyph?): String =
        statusGlyph(status, glyph) + "_preview"

    fun statusColor(status: SessionStatus): String =
        "studio_editor_status_${status.name.lowercase()}_color"

    fun statusReset(status: SessionStatus): String =
        "studio_editor_status_${status.name.lowercase()}_reset"
}
