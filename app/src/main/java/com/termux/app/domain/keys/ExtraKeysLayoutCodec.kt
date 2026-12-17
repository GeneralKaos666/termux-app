package com.termux.app.domain.keys

import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysPage

/**
 * Serializes a saved extra-keys page into the matrix JSON accepted by the shared `ExtraKeysInfo`.
 *
 * A non-macro key with no label and no popup is a plain JSON string; otherwise it is an object
 * with `key` or `macro`, optional `display` and optional single-level `popup`. Macros always use
 * the object form (`{macro: ...}`). Popups use the same shape and preserve their own display label.
 */
fun ExtraKeysPage.toExtraKeysJson(): String = buildString {
    append('[')
    rows.forEachIndexed { rowIndex, row ->
        if (rowIndex > 0) append(',')
        append('[')
        row.forEachIndexed { keyIndex, key ->
            if (keyIndex > 0) append(',')
            append(key.toExtraKeysJsonValue())
        }
        append(']')
    }
    append(']')
}

private fun ExtraKeySpec.toExtraKeysJsonValue(): String {
    if (!isMacro && label == null && popup == null) return value.toJsonString()
    return buildString {
        append('{').append(if (isMacro) "\"macro\":" else "\"key\":")
            .append(value.toJsonString())
        label?.let { append(",\"display\":").append(it.toJsonString()) }
        popup?.let { append(",\"popup\":").append(it.toPopupJsonValue()) }
        append('}')
    }
}

private fun ExtraKeySpec.toPopupJsonValue(): String {
    // Popups are single level: any nested popup on this spec is intentionally not serialized.
    if (!isMacro && label == null) return value.toJsonString()
    return buildString {
        append('{').append(if (isMacro) "\"macro\":" else "\"key\":")
            .append(value.toJsonString())
        label?.let { append(",\"display\":").append(it.toJsonString()) }
        append('}')
    }
}

private fun String.toJsonString(): String = buildString(length + 2) {
    append('"')
    for (ch in this@toJsonString) {
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch < ' ') {
                append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                append(ch)
            }
        }
    }
    append('"')
}
