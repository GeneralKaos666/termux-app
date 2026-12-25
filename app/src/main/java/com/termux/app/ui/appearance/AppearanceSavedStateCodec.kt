package com.termux.app.ui.appearance

import com.termux.app.data.customization.StatusIndicatorCodec
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.domain.appearance.DisplaySettings
import com.termux.app.domain.appearance.INDEXED_COLOR_COUNT
import com.termux.app.domain.appearance.TerminalAppearance
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.domain.appearance.WallpaperFit
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.MarginMode
import com.termux.app.domain.customization.SessionAction
import com.termux.app.domain.customization.SessionBarDensity
import com.termux.app.domain.customization.SessionBarPlacement
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.json.JSONArray
import org.json.JSONObject

/** Complete staged Appearance draft plus pending-file flags, for saved-instance state. */
internal data class SavedAppearanceDraft(
    val draft: TerminalAppearance,
    val display: DisplaySettings,
    val chrome: ChromeThemeSettings,
    val layout: LayoutSettings,
    val showExtraKeysHandle: Boolean,
    val statusIndicator: StatusIndicatorSettings,
    val pendingFontPath: String?,
    val removeInstalledFont: Boolean,
    val pendingBackgroundPath: String?,
    val removeBackgroundImagePending: Boolean,
)

/** Lossless JSON codec for the Appearance draft; only the Studio component draft uses its own codec. */
internal object AppearanceSavedStateCodec {

    fun encode(state: AppearanceState): String {
        val draft = state.draft
        val display = state.display
        val chrome = state.chrome
        val layout = state.layout
        val root = JSONObject()
        root.put("terminal", encodeTerminal(draft))
        root.put("display", encodeDisplay(display))
        root.put("chrome", encodeChrome(chrome))
        root.put("layout", encodeLayout(layout))
        root.put("show_extra_keys_handle", state.showExtraKeysHandle)
        root.put("status_indicator", StatusIndicatorCodec.encode(state.statusIndicator))
        putNullable(root, "pending_font", state.pendingFontSource?.absolutePath)
        root.put("remove_installed_font", state.removeInstalledFont)
        putNullable(root, "pending_background", state.pendingBackgroundImage?.absolutePath)
        root.put("remove_background_image", state.removeBackgroundImagePending)
        return root.toString()
    }

    fun decode(raw: String?): SavedAppearanceDraft? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            SavedAppearanceDraft(
                draft = decodeTerminal(root.getJSONObject("terminal")),
                display = decodeDisplay(root.getJSONObject("display")),
                chrome = decodeChrome(root.getJSONObject("chrome")),
                layout = decodeLayout(root.getJSONObject("layout")),
                showExtraKeysHandle = root.optBoolean("show_extra_keys_handle", true),
                statusIndicator = StatusIndicatorCodec.decode(
                    if (root.has("status_indicator")) {
                        root.optString("status_indicator")
                    } else {
                        root.optString("indicator")
                    },
                ),
                pendingFontPath = optStringOrNull(root, "pending_font"),
                removeInstalledFont = root.optBoolean("remove_installed_font", false),
                pendingBackgroundPath = optStringOrNull(root, "pending_background"),
                removeBackgroundImagePending = root.optBoolean("remove_background_image", false),
            )
        }.getOrNull()
    }

    private fun encodeTerminal(value: TerminalAppearance): JSONObject = JSONObject().apply {
        put("foreground", value.colors.foreground)
        put("background", value.colors.background)
        put("cursor", value.colors.cursor)
        put("ansi", JSONArray().apply { value.colors.ansi.forEach { put(it) } })
        putNullable(this, "font_path", value.fontPath)
        put("font_size", value.fontSize)
        putNullable(this, "cursor_style", value.cursorStyle?.name)
        putNullable(this, "cursor_blink", value.cursorBlinkRate)
        put("ligatures", value.ligatures)
        put("font_weight", value.fontWeight)
        put("cursor_is_derived", value.cursorIsDerived)
    }

    private fun decodeTerminal(value: JSONObject): TerminalAppearance {
        val colors = value.getJSONArray("ansi")
        require(colors.length() == INDEXED_COLOR_COUNT) { "wrong indexed palette size" }
        val background = value.getInt("background")
        val cursor = value.getInt("cursor")
        return TerminalAppearance(
            colors = TerminalColorSet(
                foreground = value.getInt("foreground"),
                background = background,
                cursor = cursor,
                ansi = List(INDEXED_COLOR_COUNT) { colors.getInt(it) },
            ),
            fontPath = optStringOrNull(value, "font_path"),
            fontSize = value.getInt("font_size"),
            cursorStyle = optStringOrNull(value, "cursor_style")?.let { raw ->
                CursorStyle.entries.firstOrNull { it.name == raw }
            },
            cursorBlinkRate = optIntOrNull(value, "cursor_blink"),
            ligatures = value.optBoolean("ligatures", true),
            fontWeight = value.optInt("font_weight", 400),
            cursorIsDerived = value.optBoolean(
                "cursor_is_derived",
                cursor == com.termux.app.data.appearance.cursorColorForBackground(background),
            ),
        )
    }

    private fun encodeDisplay(value: DisplaySettings): JSONObject = JSONObject().apply {
        put("mode", value.mode)
        put("image_present", value.imagePresent)
        put("dim", value.dim)
        put("blur", value.blur)
        put("opacity", value.opacity)
        put("margin_enabled", value.marginEnabled)
        put("link_action_sheet", value.linkActionSheet)
        put("interface_transparency", value.interfaceTransparency)
        putNullable(this, "image_path", value.imagePath)
        put("fit", value.fit.name)
        put("tint_color", value.tintColor)
        put("tint_alpha", value.tintAlpha)
    }

    private fun decodeDisplay(value: JSONObject): DisplaySettings = DisplaySettings(
        mode = value.getString("mode"),
        imagePresent = value.optBoolean("image_present", false),
        dim = value.optInt("dim", 60),
        blur = value.optInt("blur", 0),
        opacity = value.optInt("opacity", 100),
        marginEnabled = value.optBoolean(
            "margin_enabled",
            com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP.DEFAULT_TERMINAL_MARGIN_ADJUSTMENT,
        ),
        linkActionSheet = value.optBoolean("link_action_sheet", true),
        interfaceTransparency = value.optInt("interface_transparency", 30),
        imagePath = optStringOrNull(value, "image_path"),
        fit = enumOr(value.optString("fit"), WallpaperFit.entries, WallpaperFit.CROP),
        tintColor = value.optInt("tint_color", 0xFF000000.toInt()),
        tintAlpha = value.optInt("tint_alpha", 0),
    )

    private fun encodeChrome(value: ChromeThemeSettings): JSONObject = JSONObject().apply {
        put("source", value.source.name)
        put("mode", value.mode.name)
        put("preset_name", value.presetName)
        putNullable(this, "accent", value.accent)
    }

    private fun decodeChrome(value: JSONObject): ChromeThemeSettings = ChromeThemeSettings(
        source = enumOr(value.optString("source"), ChromeThemeSource.entries, ChromeThemeSource.FOLLOW_TERMINAL),
        mode = enumOr(value.optString("mode"), AppearanceMode.entries, AppearanceMode.DARK),
        presetName = value.optString("preset_name", ChromeThemeSettings().presetName),
        accent = optIntOrNull(value, "accent"),
    )

    private fun encodeLayout(value: LayoutSettings): JSONObject = JSONObject().apply {
        put("session_bar_placement", value.sessionBarPlacement.name)
        put("session_bar_density", value.sessionBarDensity.name)
        put(
            "visible_session_actions",
            JSONArray().apply { value.visibleSessionActions.forEach { put(it.name) } },
        )
        put("extra_keys_scale_percent", value.extraKeysScalePercent)
        put("keycap_style", value.keycapStyle.name)
        put("extra_keys_pages", value.extraKeysPages)
        put("margin_mode", value.marginMode.name)
        putNullable(this, "margin_horizontal_dp", value.marginHorizontalDp)
        putNullable(this, "margin_vertical_dp", value.marginVerticalDp)
        put("palette_trigger", value.paletteTrigger.name)
        put("bubble_size", value.bubbleSize.name)
        put("corner_style", value.cornerStyle.name)
        put("corner_radius_dp", value.cornerRadiusDp)
        putNullable(this, "outline_color", value.outlineColor)
        put("corner_transparency_percent", value.cornerTransparencyPercent)
    }

    private fun decodeLayout(value: JSONObject): LayoutSettings {
        val actions = value.optJSONArray("visible_session_actions")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val raw = array.optString(index)
                    SessionAction.entries.firstOrNull { it.name == raw }?.let { add(it) }
                }
            }
        }
        return LayoutSettings(
            sessionBarPlacement = enumOr(
                value.optString("session_bar_placement"),
                SessionBarPlacement.entries,
                SessionBarPlacement.TOP,
            ),
            sessionBarDensity = enumOr(
                value.optString("session_bar_density"),
                SessionBarDensity.entries,
                SessionBarDensity.REGULAR,
            ),
            visibleSessionActions = actions ?: LayoutSettings().visibleSessionActions,
            extraKeysScalePercent = value.optInt("extra_keys_scale_percent", 100),
            keycapStyle = enumOr(value.optString("keycap_style"), KeycapStyle.entries, KeycapStyle.FLAT),
            extraKeysPages = value.optInt("extra_keys_pages", 2),
            marginMode = enumOr(value.optString("margin_mode"), MarginMode.entries, MarginMode.FOLLOW_PROPERTIES),
            marginHorizontalDp = optIntOrNull(value, "margin_horizontal_dp"),
            marginVerticalDp = optIntOrNull(value, "margin_vertical_dp"),
            paletteTrigger = enumOr(
                value.optString("palette_trigger"),
                com.termux.app.domain.customization.PaletteTrigger.entries,
                com.termux.app.domain.customization.PaletteTrigger.BOTH,
            ),
            bubbleSize = enumOr(
                value.optString("bubble_size"),
                com.termux.app.domain.customization.BubbleSize.entries,
                com.termux.app.domain.customization.BubbleSize.MEDIUM,
            ),
            cornerStyle = enumOr(value.optString("corner_style"), CornerStyle.entries, CornerStyle.ROUNDED),
            cornerRadiusDp = value.optInt("corner_radius_dp", 24),
            outlineColor = optIntOrNull(value, "outline_color"),
            cornerTransparencyPercent = value.optInt("corner_transparency_percent", 0),
        )
    }

    private fun <T : Enum<T>> enumOr(raw: String?, entries: List<T>, fallback: T): T =
        entries.firstOrNull { it.name == raw } ?: fallback

    private fun putNullable(target: JSONObject, key: String, value: String?) {
        if (value == null) target.put(key, JSONObject.NULL) else target.put(key, value)
    }

    private fun putNullable(target: JSONObject, key: String, value: Int?) {
        if (value == null) target.put(key, JSONObject.NULL) else target.put(key, value)
    }

    private fun optStringOrNull(source: JSONObject, key: String): String? =
        if (!source.has(key) || source.isNull(key)) null else source.optString(key)

    private fun optIntOrNull(source: JSONObject, key: String): Int? =
        if (!source.has(key) || source.isNull(key)) null else source.optInt(key)
}
