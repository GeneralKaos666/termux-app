package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysPage
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Result of parsing a raw `extra-keys` property value into an editable page. */
sealed interface ExtraKeysPropertyParseResult {
    /** The property is not set. */
    data object Absent : ExtraKeysPropertyParseResult

    /** The property parses and fits the visual editor limits. */
    data class Parsed(val page: ExtraKeysPage) : ExtraKeysPropertyParseResult

    /** The property is present but malformed or has an unsupported value. */
    data class Invalid(val reason: String) : ExtraKeysPropertyParseResult

    /** The property is structurally valid but exceeds the visual editor limits. */
    data class Oversized(val reason: String) : ExtraKeysPropertyParseResult
}

/**
 * Parses a raw `extra-keys` / `extra-keys-page2` property value into [ExtraKeysPage] using the
 * same lenient JSON forms accepted by the shared `ExtraKeysInfo` parser.
 *
 * Values and labels are validated, never truncated: anything malformed or beyond the editor limits
 * returns [ExtraKeysPropertyParseResult.Invalid] or [ExtraKeysPropertyParseResult.Oversized] so
 * callers can warn and fall back instead of silently losing part of the user's layout.
 */
fun parseExtraKeysProperty(raw: String?): ExtraKeysPropertyParseResult {
    if (raw == null) return ExtraKeysPropertyParseResult.Absent
    val matrix = try {
        JSONArray(raw)
    } catch (e: JSONException) {
        return ExtraKeysPropertyParseResult.Invalid("Invalid JSON")
    }
    if (matrix.length() == 0) {
        return ExtraKeysPropertyParseResult.Invalid("Empty page")
    }
    if (matrix.length() > ComponentLimits.MAX_KEY_ROWS) {
        return ExtraKeysPropertyParseResult.Oversized("Too many rows")
    }
    val rows = ArrayList<List<ExtraKeySpec>>(matrix.length())
    for (rowIndex in 0 until matrix.length()) {
        val row = matrix.optJSONArray(rowIndex)
            ?: return ExtraKeysPropertyParseResult.Invalid("Row ${rowIndex + 1} is not an array")
        if (row.length() == 0) {
            return ExtraKeysPropertyParseResult.Invalid("Row ${rowIndex + 1} is empty")
        }
        if (row.length() > ComponentLimits.MAX_KEYS_PER_ROW) {
            return ExtraKeysPropertyParseResult.Oversized(
                "Too many keys in row ${rowIndex + 1}",
            )
        }
        val keys = ArrayList<ExtraKeySpec>(row.length())
        for (keyIndex in 0 until row.length()) {
            val parsed = parseEntry(row.opt(keyIndex), allowPopup = true)
                ?: return ExtraKeysPropertyParseResult.Invalid(
                    "Invalid key at row ${rowIndex + 1}, key ${keyIndex + 1}",
                )
            keys += parsed
        }
        rows += keys
    }
    return ExtraKeysPropertyParseResult.Parsed(ExtraKeysPage(rows))
}

private fun parseEntry(entry: Any?, allowPopup: Boolean): ExtraKeySpec? = when (entry) {
    is String -> validateValue(entry)?.let { ExtraKeySpec(it) }
    is JSONObject -> parseObject(entry, allowPopup)
    else -> null
}

private fun parseObject(obj: JSONObject, allowPopup: Boolean): ExtraKeySpec? {
    val hasKey = obj.has("key") && !obj.isNull("key")
    val hasMacro = obj.has("macro") && !obj.isNull("macro")
    if (hasKey == hasMacro) return null
    val rawValue = if (hasKey) obj.opt("key") else obj.opt("macro")
    if (rawValue !is String) return null
    val value = validateValue(rawValue) ?: return null
    val (labelValid, label) = parseLabel(obj)
    if (!labelValid) return null
    val rawPopup = obj.opt("popup")
    val popup = if (allowPopup && obj.has("popup") && !obj.isNull("popup")) {
        if (rawPopup is String) {
            validateValue(rawPopup)?.let { ExtraKeySpec(it) } ?: return null
        } else if (rawPopup is JSONObject) {
            parseObject(rawPopup, allowPopup = false) ?: return null
        } else {
            return null
        }
    } else {
        null
    }
    return ExtraKeySpec(
        value = value,
        label = label,
        popup = popup,
        isMacro = hasMacro,
    )
}

private fun validateValue(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.length > ComponentLimits.MAX_KEY_VALUE_LENGTH) return null
    return trimmed
}

private fun parseLabel(obj: JSONObject): Pair<Boolean, String?> {
    if (!obj.has("display") || obj.isNull("display")) return true to null
    val raw = obj.opt("display")
    if (raw !is String) return false to null
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return true to null
    if (trimmed.length > ComponentLimits.MAX_KEY_LABEL_LENGTH) return false to null
    return true to trimmed
}
