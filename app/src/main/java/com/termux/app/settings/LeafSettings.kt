package com.termux.app.settings

import androidx.annotation.StringRes
import com.termux.R
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.SettingsTarget
import com.termux.app.activities.AdvancedActivity
import com.termux.app.activities.KeyboardActivity
import com.termux.app.ui.appearance.AppearanceActivity
import com.termux.app.ui.backup.BackupActivity
import com.termux.app.ui.snippets.SnippetsActivity

/**
 * One setting that lives inside a leaf screen rather than on the hub.
 *
 * The hub's own index can only offer the rows the hub shows, so a query for a leaf control such as
 * "font size" found nothing. These entries make the leaf controls searchable; opening one starts
 * the activity that owns it.
 *
 * @property key a stable identifier, unique across the catalog.
 * @property titleRes the row's title.
 * @property summaryRes the screen it opens, so the result says where the setting lives.
 * @property target the activity to start.
 */
data class LeafSetting(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val target: SettingsTarget,
)

/**
 * Every searchable leaf control, in screen order.
 *
 * Only controls that exist on those screens are listed. The list is static because the Compose
 * screens declare their rows in code, so there is no hierarchy to walk; a new row is added here in
 * the same change that adds it to its screen.
 */
val LEAF_SETTINGS: List<LeafSetting> = listOf(
    // Display.
    LeafSetting(
        "leaf.display.scheme", R.string.appearance_section_scheme,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.colors", R.string.appearance_section_colors,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.cursor", R.string.appearance_section_cursor,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.font", R.string.appearance_section_font,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.font_size", R.string.appearance_font_size,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.font_weight", R.string.appearance_font_weight,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.palette", R.string.appearance_section_extended,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.margin", R.string.termux_terminal_view_terminal_margin_adjustment_title,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.display.snippets", R.string.termux_display_snippets_title,
        R.string.termux_display_preferences_title, SettingsTarget.Activity(SnippetsActivity::class.java),
    ),
    LeafSetting(
        "leaf.chrome.source", R.string.appearance_chrome_source,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.chrome.mode", R.string.appearance_chrome_mode,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.chrome.theme", R.string.appearance_chrome_gallery,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.chrome.accent", R.string.appearance_chrome_accent,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.chrome.contrast", R.string.appearance_chrome_contrast_title,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.chrome.transparency", R.string.termux_display_interface_transparency_title,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.placement", R.string.appearance_layout_placement,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.density", R.string.appearance_layout_density,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.actions", R.string.appearance_layout_actions,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.studio.session_bar", R.string.studio_session_bar_title,
        R.string.studio_session_bar_summary,
        SettingsTarget.Destination(SettingsDestination.STUDIO_SESSION_BAR),
    ),
    LeafSetting(
        "leaf.studio.extra_keys", R.string.studio_extra_keys_title,
        R.string.studio_extra_keys_summary,
        SettingsTarget.Destination(SettingsDestination.STUDIO_EXTRA_KEYS),
    ),
    LeafSetting(
        "leaf.layout.extra_keys_scale", R.string.appearance_layout_scale,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.keycap_style", R.string.appearance_layout_keycap_style,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.extra_keys_pages", R.string.appearance_layout_pages,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.margins", R.string.appearance_layout_margins,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.palette_trigger", R.string.appearance_layout_palette_trigger,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.bubble_size", R.string.appearance_layout_bubble,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.layout.handles", R.string.appearance_layout_corners,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.terminal.fit", R.string.appearance_background_fit,
        R.string.termux_display_preferences_title, appearance(),
    ),
    LeafSetting(
        "leaf.terminal.tint", R.string.appearance_background_tint,
        R.string.termux_display_preferences_title, appearance(),
    ),

    // Keyboard.
    LeafSetting(
        "leaf.keyboard.soft_keyboard", R.string.termux_keyboard_soft_keyboard_header,
        R.string.termux_keyboard_preferences_title, keyboard(),
    ),
    LeafSetting(
        "leaf.keyboard.soft_keyboard_enabled", R.string.termux_soft_keyboard_enabled_title,
        R.string.termux_keyboard_preferences_title, keyboard(),
    ),
    LeafSetting(
        "leaf.keyboard.soft_keyboard_only_if_no_hardware",
        R.string.termux_soft_keyboard_enabled_only_if_no_hardware_title,
        R.string.termux_keyboard_preferences_title, keyboard(),
    ),
    LeafSetting(
        "leaf.keyboard.extra_keys", R.string.termux_keyboard_extra_keys_header,
        R.string.termux_keyboard_preferences_title, keyboard(),
    ),
    LeafSetting(
        "leaf.keyboard.key_layouts", R.string.termux_keyboard_key_layouts_title,
        R.string.termux_keyboard_preferences_title, keyboard(),
    ),

    // Advanced.
    LeafSetting(
        "leaf.advanced.logging", R.string.termux_logging_header,
        R.string.termux_advanced_preferences_title, advanced(),
    ),
    LeafSetting(
        "leaf.advanced.key_logging", R.string.termux_terminal_view_key_logging_enabled_title,
        R.string.termux_advanced_preferences_title, advanced(),
    ),
    LeafSetting(
        "leaf.advanced.notifications", R.string.termux_notifications_header,
        R.string.termux_advanced_preferences_title, advanced(),
    ),
    LeafSetting(
        "leaf.advanced.plugin_notifications", R.string.termux_plugin_error_notifications_enabled_title,
        R.string.termux_advanced_preferences_title, advanced(),
    ),
    LeafSetting(
        "leaf.advanced.crash_notifications", R.string.termux_crash_report_notifications_enabled_title,
        R.string.termux_advanced_preferences_title, advanced(),
    ),
    LeafSetting(
        "leaf.advanced.backup", R.string.termux_backup_preferences_title,
        R.string.termux_advanced_preferences_title, SettingsTarget.Activity(BackupActivity::class.java),
    ),
)

/** The catalog as search rows, with the strings resolved for display. */
fun leafSettings(resolve: (Int) -> String): List<SettingsEntry> = LEAF_SETTINGS.map { leaf ->
    SettingsEntry(
        key = leaf.key,
        title = resolve(leaf.titleRes),
        summary = resolve(leaf.summaryRes),
        target = leaf.target,
    )
}

private fun appearance() = SettingsTarget.Activity(AppearanceActivity::class.java)
private fun keyboard() = SettingsTarget.Activity(KeyboardActivity::class.java)
private fun advanced() = SettingsTarget.Activity(AdvancedActivity::class.java)
