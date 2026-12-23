package com.termux.app.data.customization

import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorTriggers
import com.termux.app.domain.customization.statusindicator.sanitized
import com.termux.shared.logger.Logger
import org.json.JSONObject

/** JSON codec for the session status indicator preference. */
object StatusIndicatorCodec {
    private const val LOG_TAG = "StatusIndicatorCodec"

    fun encode(settings: StatusIndicatorSettings): String {
        val value = settings.sanitized()
        val root = JSONObject()
        root.put("enabled", value.enabled)
        root.put("template", value.template)
        root.put("triggers", encodeTriggers(value.triggers))
        root.put("anchor", value.anchor.name.lowercase())
        root.put("offset_x_dp", value.offsetXdp)
        root.put("offset_y_dp", value.offsetYdp)
        root.put("max_width_percent", value.maxWidthPercent)
        root.put("text_size_sp", value.textSizeSp)
        root.put("padding_horizontal_dp", value.paddingHorizontalDp)
        root.put("padding_vertical_dp", value.paddingVerticalDp)
        value.backgroundArgb?.let { root.put("background_argb", it) }
        value.textArgb?.let { root.put("text_argb", it) }
        root.put("opacity_percent", value.opacityPercent)
        root.put("corner_radius_dp", value.cornerRadiusDp)
        root.put("border_width_dp", value.borderWidthDp)
        value.borderArgb?.let { root.put("border_argb", it) }
        root.put("shadow", value.shadow)
        root.put("duration_ms", value.durationMs)
        root.put("animate", value.animate)
        root.put("show_icon", value.showIcon)
        root.put("show_event_glyph", value.showEventGlyph)
        root.put("icon_glyph", value.iconGlyph.name.lowercase())
        root.put("event_glyph_set", value.eventGlyphSet.name.lowercase())
        root.put("multiline", value.multiline)
        return root.toString()
    }

    fun decode(json: String?): StatusIndicatorSettings {
        if (json.isNullOrBlank()) return StatusIndicatorSettings()
        val defaults = StatusIndicatorSettings()
        return runCatching {
            val root = JSONObject(json)
            StatusIndicatorSettings(
                enabled = root.optBooleanOrDefault("enabled", defaults.enabled),
                template = root.optStringOrNull("template") ?: defaults.template,
                triggers = decodeTriggers(root.optJSONObject("triggers"), defaults.triggers),
                anchor = parseEnum(root.optStringOrNull("anchor"), StatusIndicatorAnchor.entries)
                    ?: defaults.anchor,
                offsetXdp = root.optIntOrDefault("offset_x_dp", defaults.offsetXdp),
                offsetYdp = root.optIntOrDefault("offset_y_dp", defaults.offsetYdp),
                maxWidthPercent = root.optIntOrDefault("max_width_percent", defaults.maxWidthPercent),
                textSizeSp = root.optIntOrDefault("text_size_sp", defaults.textSizeSp),
                paddingHorizontalDp = root.optIntOrDefault(
                    "padding_horizontal_dp",
                    defaults.paddingHorizontalDp,
                ),
                paddingVerticalDp = root.optIntOrDefault(
                    "padding_vertical_dp",
                    defaults.paddingVerticalDp,
                ),
                backgroundArgb = root.optIntOrNull("background_argb"),
                textArgb = root.optIntOrNull("text_argb"),
                opacityPercent = root.optIntOrDefault("opacity_percent", defaults.opacityPercent),
                cornerRadiusDp = root.optIntOrDefault("corner_radius_dp", defaults.cornerRadiusDp),
                borderWidthDp = root.optIntOrDefault("border_width_dp", defaults.borderWidthDp),
                borderArgb = root.optIntOrNull("border_argb"),
                shadow = root.optBooleanOrDefault("shadow", defaults.shadow),
                durationMs = root.optIntOrDefault("duration_ms", defaults.durationMs),
                animate = root.optBooleanOrDefault("animate", defaults.animate),
                showIcon = root.optBooleanOrDefault("show_icon", defaults.showIcon),
                showEventGlyph = root.optBooleanOrDefault("show_event_glyph", defaults.showEventGlyph),
                iconGlyph = parseEnum(root.optStringOrNull("icon_glyph"), StatusIndicatorIconGlyph.entries)
                    ?: defaults.iconGlyph,
                eventGlyphSet = parseEnum(
                    root.optStringOrNull("event_glyph_set"),
                    StatusIndicatorEventGlyphSet.entries,
                ) ?: defaults.eventGlyphSet,
                multiline = root.optBooleanOrDefault("multiline", defaults.multiline),
            ).sanitized()
        }.getOrElse {
            Logger.logDebug(LOG_TAG, "Ignoring unreadable status indicator preferences; using defaults")
            defaults
        }
    }

    private fun encodeTriggers(triggers: StatusIndicatorTriggers): JSONObject = JSONObject().apply {
        put("switch", triggers.switch)
        put("created", triggers.created)
        put("closed", triggers.closed)
        put("exited", triggers.exited)
        put("title_changed", triggers.titleChanged)
        put("bell", triggers.bell)
    }

    private fun decodeTriggers(obj: JSONObject?, defaults: StatusIndicatorTriggers): StatusIndicatorTriggers {
        if (obj == null) return defaults
        return StatusIndicatorTriggers(
            switch = obj.optBooleanOrDefault("switch", defaults.switch),
            created = obj.optBooleanOrDefault("created", defaults.created),
            closed = obj.optBooleanOrDefault("closed", defaults.closed),
            exited = obj.optBooleanOrDefault("exited", defaults.exited),
            titleChanged = obj.optBooleanOrDefault("title_changed", defaults.titleChanged),
            bell = obj.optBooleanOrDefault("bell", defaults.bell),
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return opt(key) as? String
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val number = opt(key) as? Number ?: return null
        val value = number.toDouble()
        if (!value.isFinite() || value != Math.rint(value)) return null
        if (value < Int.MIN_VALUE.toDouble() || value > Int.MAX_VALUE.toDouble()) return null
        return value.toInt()
    }

    private fun JSONObject.optIntOrDefault(key: String, default: Int): Int =
        optIntOrNull(key) ?: default

    private fun JSONObject.optBooleanOrDefault(key: String, default: Boolean): Boolean {
        if (!has(key) || isNull(key)) return default
        return opt(key) as? Boolean ?: default
    }

    private fun <T : Enum<T>> parseEnum(raw: String?, entries: List<T>): T? =
        raw?.let { value -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
}
