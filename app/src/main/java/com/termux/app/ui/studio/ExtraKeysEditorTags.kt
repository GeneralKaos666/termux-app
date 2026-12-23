package com.termux.app.ui.studio

import com.termux.R
import com.termux.app.domain.customization.component.ComponentPart
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet

/** The eight styleable extra-keys parts, in editor order. */
internal enum class ExtraKeysStylePart(val part: ComponentPart, val labelRes: Int) {
    BAR(ComponentPart.EXTRA_BAR, R.string.studio_extra_keys_style_part_bar),
    KEY_NORMAL(ComponentPart.EXTRA_KEY_NORMAL, R.string.studio_extra_keys_style_part_key_normal),
    KEY_MODIFIER(ComponentPart.EXTRA_KEY_MODIFIER, R.string.studio_extra_keys_style_part_key_modifier),
    KEY_MODIFIER_ACTIVE(
        ComponentPart.EXTRA_KEY_MODIFIER_ACTIVE,
        R.string.studio_extra_keys_style_part_key_modifier_active,
    ),
    KEY_PRESSED(ComponentPart.EXTRA_KEY_PRESSED, R.string.studio_extra_keys_style_part_key_pressed),
    KEY_POPUP(ComponentPart.EXTRA_KEY_POPUP, R.string.studio_extra_keys_style_part_key_popup),
    WRITING_FIELD(
        ComponentPart.EXTRA_WRITING_FIELD,
        R.string.studio_extra_keys_style_part_writing_field,
    ),
    PAGE_DOTS(ComponentPart.EXTRA_PAGE_DOTS, R.string.studio_extra_keys_style_part_page_dots),
}

/** Test tags for the extra-keys editor. */
internal object ExtraKeysEditorTags {
    const val PAGE_1 = "studio_extra_keys_page_1"
    const val PAGE_2 = "studio_extra_keys_page_2"
    const val PAGE2_INACTIVE = "studio_extra_keys_page2_inactive"
    const val SOURCE_BANNER = "studio_extra_keys_source_banner"
    const val SOURCE_TEXT = "studio_extra_keys_source_text"
    const val SOURCE_NOTE = "studio_extra_keys_source_note"
    const val USE_SOURCE = "studio_extra_keys_use_source"
    const val USE_SOURCE_CONFIRM = "studio_extra_keys_use_source_confirm"
    const val USE_SOURCE_CANCEL = "studio_extra_keys_use_source_cancel"
    const val ADD_ROW = "studio_extra_keys_add_row"
    const val GLYPH_SET_TITLE = "studio_extra_keys_glyph_set_title"
    const val ROW_LIMIT = "studio_extra_keys_row_limit"
    const val KEY_LIMIT = "studio_extra_keys_key_limit"
    const val KEY_DIALOG = "studio_extra_keys_key_dialog"
    const val KEY_VALUE = "studio_extra_keys_key_value"
    const val KEY_LABEL = "studio_extra_keys_key_label"
    const val KEY_MODE_KEY = "studio_extra_keys_key_mode_key"
    const val KEY_MODE_MACRO = "studio_extra_keys_key_mode_macro"
    const val KEY_POPUP_TOGGLE = "studio_extra_keys_key_popup_toggle"
    const val KEY_POPUP_VALUE = "studio_extra_keys_key_popup_value"
    const val KEY_POPUP_LABEL = "studio_extra_keys_key_popup_label"
    const val KEY_POPUP_MODE_KEY = "studio_extra_keys_key_popup_mode_key"
    const val KEY_POPUP_MODE_MACRO = "studio_extra_keys_key_popup_mode_macro"
    const val KEY_SAVE = "studio_extra_keys_key_save"
    const val KEY_CANCEL = "studio_extra_keys_key_cancel"
    const val KEY_MOVE_LEFT = "studio_extra_keys_key_move_left"
    const val KEY_MOVE_RIGHT = "studio_extra_keys_key_move_right"
    const val KEY_DELETE = "studio_extra_keys_key_delete"
    const val KEY_VALUE_ERROR = "studio_extra_keys_key_value_error"
    const val KEY_POPUP_ERROR = "studio_extra_keys_key_popup_error"

    fun row(rowIndex: Int): String = "studio_extra_keys_row_$rowIndex"

    fun rowUp(rowIndex: Int): String = "${row(rowIndex)}_up"

    fun rowDown(rowIndex: Int): String = "${row(rowIndex)}_down"

    fun rowDelete(rowIndex: Int): String = "${row(rowIndex)}_delete"

    fun addKey(rowIndex: Int): String = "studio_extra_keys_add_key_$rowIndex"

    fun key(rowIndex: Int, keyIndex: Int): String =
        "studio_extra_keys_key_${rowIndex}_$keyIndex"

    fun error(path: String): String = "studio_extra_keys_error_$path"

    fun stylePart(part: ExtraKeysStylePart): String =
        "studio_editor_extra_part_${part.name.lowercase()}"

    fun stylePartReset(part: ExtraKeysStylePart): String = StudioEditorTags.resetTag(stylePart(part))

    fun styleColor(part: ExtraKeysStylePart, token: String): String =
        StudioEditorTags.color(part.name.lowercase(), token)

    fun glyphSet(glyphSet: ExtraKeysGlyphSet?): String =
        "studio_extra_keys_glyph_set_${glyphSet?.styleName ?: "follow"}"
}
