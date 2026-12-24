package com.termux.app.data.customization

import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ExtraKeysStyle
import com.termux.app.domain.customization.component.PartStyle
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.customization.component.SessionBarControl
import com.termux.app.domain.customization.component.SessionBarCustomization
import com.termux.app.domain.customization.component.SessionBarIcon
import com.termux.app.domain.customization.component.SessionBarSlot
import com.termux.app.domain.customization.component.SessionBarStyle
import com.termux.app.domain.customization.component.SessionStatusAppearance
import com.termux.app.domain.customization.component.SessionStatusCustomization
import com.termux.app.domain.customization.component.SessionStatusGlyph
import com.termux.app.domain.customization.component.sanitized
import com.termux.shared.logger.Logger
import org.json.JSONArray
import org.json.JSONObject

/** Versioned JSON codec for component customization preferences. */
object ComponentCodec {
    const val VERSION = 1

    private const val LOG_TAG = "ComponentCodec"

    fun encodeSessionBar(value: SessionBarCustomization): String =
        encodeSessionBarValue(value.sanitized())

    fun decodeSessionBar(json: String?): SessionBarCustomization =
        decodeSessionBarValue(json).sanitized()

    /**
     * Encodes an unsanitized Studio draft for saved-instance state. Unlike [encodeSessionBar],
     * invalid values are kept so they survive rotation and process death until Save validates
     * them instead of silently disappearing.
     */
    fun encodeSessionBarDraft(value: SessionBarCustomization): String =
        encodeSessionBarValue(value)

    /** Decodes saved-instance draft state without sanitizing invalid values. */
    fun decodeSessionBarDraft(json: String?): SessionBarCustomization =
        decodeSessionBarValue(json)

    private fun encodeSessionBarValue(value: SessionBarCustomization): String {
        val root = JSONObject()
        root.put("style", encodeSessionBarStyle(value.style))
        val controls = value.controls
        if (controls == null) {
            root.put("controls", JSONObject.NULL)
        } else {
            root.put("controls", JSONArray().apply { controls.forEach { put(encodeControl(it)) } })
        }
        root.put("status", encodeSessionStatus(value.status))
        return root.toString()
    }

    private fun decodeSessionBarValue(json: String?): SessionBarCustomization {
        if (json.isNullOrBlank()) return SessionBarCustomization()
        return runCatching {
            val root = JSONObject(json)
            SessionBarCustomization(
                style = decodeSessionBarStyle(root.optJSONObject("style")),
                controls = root.optJSONArray("controls")?.let { array ->
                    buildList {
                        for (index in 0 until array.length()) {
                            decodeControl(array.optJSONObject(index))?.let { add(it) }
                        }
                    }
                },
                status = decodeSessionStatus(root.optJSONObject("status")),
            )
        }.getOrElse {
            Logger.logDebug(LOG_TAG, "Ignoring unreadable session bar preferences; using defaults")
            SessionBarCustomization()
        }
    }

    fun encodeExtraKeys(value: ExtraKeysCustomization): String =
        encodeExtraKeysValue(value.sanitized())

    fun decodeExtraKeys(json: String?): ExtraKeysCustomization =
        decodeExtraKeysValue(json).sanitized()

    /**
     * Encodes an unsanitized Studio draft for saved-instance state. Invalid pages, empty rows,
     * overlong labels and nested popups stay intact until Save validates them.
     */
    fun encodeExtraKeysDraft(value: ExtraKeysCustomization): String =
        encodeExtraKeysValue(value)

    /** Decodes saved-instance draft state without sanitizing invalid values. */
    fun decodeExtraKeysDraft(json: String?): ExtraKeysCustomization =
        decodeExtraKeysValue(json)

    private fun encodeExtraKeysValue(value: ExtraKeysCustomization): String {
        val root = JSONObject()
        root.put("style", encodeExtraKeysStyle(value.style))
        value.glyphSet?.let { root.put("glyph_set", it.styleName) }
        root.put("page1", encodePage(value.page1))
        root.put("page2", encodePage(value.page2))
        return root.toString()
    }

    private fun decodeExtraKeysValue(json: String?): ExtraKeysCustomization {
        if (json.isNullOrBlank()) return ExtraKeysCustomization()
        return runCatching {
            val root = JSONObject(json)
            ExtraKeysCustomization(
                style = decodeExtraKeysStyle(root.optJSONObject("style")),
                glyphSet = ExtraKeysGlyphSet.fromStyle(root.optStringOrNull("glyph_set")),
                page1 = decodePage(root.optJSONObject("page1"), nestedPopups = true),
                page2 = decodePage(root.optJSONObject("page2"), nestedPopups = true),
            )
        }.getOrElse {
            Logger.logDebug(LOG_TAG, "Ignoring unreadable extra keys preferences; using defaults")
            ExtraKeysCustomization()
        }
    }

    private fun encodePartStyle(style: PartStyle): JSONObject = JSONObject().apply {
        style.fill?.let { put("fill", it) }
        style.content?.let { put("content", it) }
        style.outline?.let { put("outline", it) }
        style.outlineWidthDp?.let { put("outline_width_dp", it) }
        style.transparencyPercent?.let { put("transparency_percent", it) }
        style.cornerStyle?.let { put("corner_style", it.name.lowercase()) }
        style.cornerRadiusDp?.let { put("corner_radius_dp", it) }
        style.size?.takeIf { it.isFinite() }?.let { put("size", it.toDouble()) }
    }

    private fun JSONObject?.toPartStyle(): PartStyle {
        if (this == null) return PartStyle()
        return PartStyle(
            fill = optIntOrNull("fill"),
            content = optIntOrNull("content"),
            outline = optIntOrNull("outline"),
            outlineWidthDp = optIntOrNull("outline_width_dp"),
            transparencyPercent = optIntOrNull("transparency_percent"),
            cornerStyle = parseEnum(optStringOrNull("corner_style"), CornerStyle.entries),
            cornerRadiusDp = optIntOrNull("corner_radius_dp"),
            size = optFloatOrNull("size"),
        )
    }

    private fun encodeSessionBarStyle(style: SessionBarStyle): JSONObject = JSONObject().apply {
        put("bar", encodePartStyle(style.bar))
        put("tab_active", encodePartStyle(style.tabActive))
        put("tab_inactive", encodePartStyle(style.tabInactive))
        put("indicator", encodePartStyle(style.indicator))
        put("collapse", encodePartStyle(style.collapse))
        put("new_session", encodePartStyle(style.newSession))
        put("action_button", encodePartStyle(style.actionButton))
    }

    private fun decodeSessionBarStyle(obj: JSONObject?): SessionBarStyle = SessionBarStyle(
        bar = obj?.optJSONObject("bar").toPartStyle(),
        tabActive = obj?.optJSONObject("tab_active").toPartStyle(),
        tabInactive = obj?.optJSONObject("tab_inactive").toPartStyle(),
        indicator = obj?.optJSONObject("indicator").toPartStyle(),
        collapse = obj?.optJSONObject("collapse").toPartStyle(),
        newSession = obj?.optJSONObject("new_session").toPartStyle(),
        actionButton = obj?.optJSONObject("action_button").toPartStyle(),
    )

    private fun encodeStatusAppearance(appearance: SessionStatusAppearance): JSONObject = JSONObject().apply {
        appearance.glyph?.let { put("glyph", it.name.lowercase()) }
        appearance.color?.let { put("color", it) }
    }

    private fun JSONObject?.toStatusAppearance(): SessionStatusAppearance {
        if (this == null) return SessionStatusAppearance()
        return SessionStatusAppearance(
            glyph = parseEnum(optStringOrNull("glyph"), SessionStatusGlyph.entries),
            color = optIntOrNull("color"),
        )
    }

    private fun encodeSessionStatus(status: SessionStatusCustomization): JSONObject = JSONObject().apply {
        put("idle", encodeStatusAppearance(status.idle))
        put("busy", encodeStatusAppearance(status.busy))
        put("unseen", encodeStatusAppearance(status.unseen))
        put("exited", encodeStatusAppearance(status.exited))
        put("error", encodeStatusAppearance(status.error))
    }

    private fun decodeSessionStatus(obj: JSONObject?): SessionStatusCustomization = SessionStatusCustomization(
        idle = obj?.optJSONObject("idle").toStatusAppearance(),
        busy = obj?.optJSONObject("busy").toStatusAppearance(),
        unseen = obj?.optJSONObject("unseen").toStatusAppearance(),
        exited = obj?.optJSONObject("exited").toStatusAppearance(),
        error = obj?.optJSONObject("error").toStatusAppearance(),
    )

    private fun encodeExtraKeysStyle(style: ExtraKeysStyle): JSONObject = JSONObject().apply {
        put("bar", encodePartStyle(style.bar))
        put("key_normal", encodePartStyle(style.keyNormal))
        put("key_modifier", encodePartStyle(style.keyModifier))
        put("key_modifier_active", encodePartStyle(style.keyModifierActive))
        put("key_pressed", encodePartStyle(style.keyPressed))
        put("key_popup", encodePartStyle(style.keyPopup))
        put("writing_field", encodePartStyle(style.writingField))
        put("snippet_chip", encodePartStyle(style.snippetChip))
        put("page_dots", encodePartStyle(style.pageDots))
    }

    private fun decodeExtraKeysStyle(obj: JSONObject?): ExtraKeysStyle = ExtraKeysStyle(
        bar = obj?.optJSONObject("bar").toPartStyle(),
        keyNormal = obj?.optJSONObject("key_normal").toPartStyle(),
        keyModifier = obj?.optJSONObject("key_modifier").toPartStyle(),
        keyModifierActive = obj?.optJSONObject("key_modifier_active").toPartStyle(),
        keyPressed = obj?.optJSONObject("key_pressed").toPartStyle(),
        keyPopup = obj?.optJSONObject("key_popup").toPartStyle(),
        writingField = obj?.optJSONObject("writing_field").toPartStyle(),
        snippetChip = obj?.optJSONObject("snippet_chip").toPartStyle(),
        pageDots = obj?.optJSONObject("page_dots").toPartStyle(),
    )

    private fun encodeAction(action: SessionBarAction): JSONObject = when (action) {
        SessionBarAction.Collapse -> JSONObject().put("type", "collapse")
        SessionBarAction.NewSession -> JSONObject().put("type", "new_session")
        SessionBarAction.NewFloat -> JSONObject().put("type", "new_float")
        SessionBarAction.OpenPalette -> JSONObject().put("type", "open_palette")
        is SessionBarAction.SendText -> JSONObject()
            .put("type", "send_text")
            .put("text", action.text)
            .put("submit", action.submit)
        is SessionBarAction.RunCommand -> JSONObject()
            .put("type", "run_command")
            .put("command", action.command)
        is SessionBarAction.InsertSnippet -> JSONObject()
            .put("type", "insert_snippet")
            .put("snippet_id", action.snippetId)
            .put("submit", action.submit)
    }

    private fun decodeAction(obj: JSONObject): SessionBarAction? =
        when (obj.optStringOrNull("type")?.lowercase()) {
            "collapse" -> SessionBarAction.Collapse
            "new_session" -> SessionBarAction.NewSession
            "new_float" -> SessionBarAction.NewFloat
            "open_palette" -> SessionBarAction.OpenPalette
            "send_text" -> {
                val text = obj.optStringOrNull("text") ?: return null
                SessionBarAction.SendText(text, obj.optBooleanOrDefault("submit", false))
            }
            "run_command" -> {
                val command = obj.optStringOrNull("command") ?: return null
                SessionBarAction.RunCommand(command)
            }
            "insert_snippet" -> {
                val snippetId = obj.optStringOrNull("snippet_id") ?: return null
                SessionBarAction.InsertSnippet(snippetId, obj.optBooleanOrDefault("submit", false))
            }
            else -> null
        }

    private fun encodeControl(control: SessionBarControl): JSONObject = JSONObject().apply {
        put("id", control.id)
        put("action", encodeAction(control.action))
        put("slot", control.slot.name.lowercase())
        put("enabled", control.enabled)
        control.label?.let { put("label", it) }
        control.icon?.let { put("icon", it.name.lowercase()) }
        control.style?.let { put("style", encodePartStyle(it)) }
    }

    private fun decodeControl(obj: JSONObject?): SessionBarControl? {
        if (obj == null) return null
        val id = obj.optStringOrNull("id") ?: run {
            Logger.logDebug(LOG_TAG, "Ignoring session bar control without an id")
            return null
        }
        val actionObj = obj.optJSONObject("action") ?: run {
            Logger.logDebug(LOG_TAG, "Ignoring session bar control without an action")
            return null
        }
        val action = decodeAction(actionObj) ?: run {
            Logger.logDebug(LOG_TAG, "Ignoring session bar control with an unsupported action")
            return null
        }
        return SessionBarControl(
            id = id,
            action = action,
            slot = parseEnum(obj.optStringOrNull("slot"), SessionBarSlot.entries)
                ?: SessionBarSlot.LEADING,
            enabled = obj.optBooleanOrDefault("enabled", true),
            label = obj.optStringOrNull("label"),
            icon = parseEnum(obj.optStringOrNull("icon"), SessionBarIcon.entries),
            style = obj.optJSONObject("style")?.toPartStyle(),
        )
    }

    private fun encodePage(page: ExtraKeysPage?): Any {
        if (page == null) return JSONObject.NULL
        val rows = JSONArray()
        page.rows.forEach { row ->
            rows.put(JSONArray().apply {
                row.forEach { key -> put(encodeKeySpec(key)) }
            })
        }
        return JSONObject().put("rows", rows)
    }

    private fun encodeKeySpec(key: ExtraKeySpec): JSONObject = JSONObject().apply {
        put("value", key.value)
        if (key.isMacro) put("macro", true)
        key.label?.let { put("label", it) }
        key.popup?.let { put("popup", encodeKeySpec(it)) }
    }

    private fun decodePage(obj: JSONObject?, nestedPopups: Boolean = false): ExtraKeysPage? {
        if (obj == null) return null
        val rowsArray = obj.optJSONArray("rows") ?: return null
        val rows = buildList {
            for (rowIndex in 0 until rowsArray.length()) {
                val rowArray = rowsArray.optJSONArray(rowIndex) ?: continue
                val keys = buildList {
                    for (keyIndex in 0 until rowArray.length()) {
                        decodeKeySpec(
                            rowArray.optJSONObject(keyIndex),
                            allowPopup = true,
                            nestedPopups = nestedPopups,
                        )?.let { add(it) }
                    }
                }
                add(keys)
            }
        }
        return ExtraKeysPage(rows)
    }

    private fun decodeKeySpec(
        obj: JSONObject?,
        allowPopup: Boolean,
        nestedPopups: Boolean = false,
    ): ExtraKeySpec? {
        if (obj == null) return null
        val value = obj.optStringOrNull("value") ?: return null
        return ExtraKeySpec(
            value = value,
            label = obj.optStringOrNull("label"),
            popup = if (allowPopup) {
                decodeKeySpec(
                    obj.optJSONObject("popup"),
                    allowPopup = nestedPopups,
                    nestedPopups = nestedPopups,
                )
            } else {
                null
            },
            isMacro = obj.opt("macro") as? Boolean ?: false,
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

    private fun JSONObject.optFloatOrNull(key: String): Float? {
        if (!has(key) || isNull(key)) return null
        val number = opt(key) as? Number ?: return null
        return number.toFloat().takeIf { it.isFinite() }
    }

    private fun JSONObject.optBooleanOrDefault(key: String, default: Boolean): Boolean {
        if (!has(key) || isNull(key)) return default
        return opt(key) as? Boolean ?: default
    }

    private fun <T : Enum<T>> parseEnum(raw: String?, entries: List<T>): T? =
        raw?.let { value -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
}
