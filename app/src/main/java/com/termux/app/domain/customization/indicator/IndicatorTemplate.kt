package com.termux.app.domain.customization.indicator

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val TOKEN_PATTERN = Regex("\\{(index|id|name|title|cwd|count|event|time)\\}")
private val SPACE_RUN = Regex("[ \\t]+")

/** Formats the payload timestamp as local hours and minutes. */
fun indicatorTimeLabel(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    TIME_FORMATTER.format(Instant.ofEpochMilli(timestampMs).atZone(zone))

/** Renders the indicator template with payload values, bounded to the output limits. */
fun renderIndicatorTemplate(
    template: String,
    payload: IndicatorPayload,
    eventLabel: String,
    multiline: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val values = mapOf(
        "index" to payload.index.toString(),
        "id" to payload.id.toString(),
        "name" to payload.name.orEmpty(),
        "title" to payload.title.orEmpty(),
        "cwd" to payload.cwd.orEmpty(),
        "count" to payload.count.toString(),
        "event" to eventLabel,
        "time" to indicatorTimeLabel(payload.timestampMs, zone),
    )
    val replaced = TOKEN_PATTERN.replace(template) { match -> values[match.groupValues[1]].orEmpty() }
    val unified = replaced.replace("\r\n", "\n").replace('\r', '\n')
    val normalized = if (multiline) unified else unified.replace('\n', ' ')
    val lines = normalized
        .split('\n')
        .map { it.replace(SPACE_RUN, " ").trim() }
        .filter { it.isNotEmpty() }
        .take(IndicatorLimits.OUTPUT_MAX_LINES)
    val joined = lines.joinToString(if (multiline) "\n" else " ")
    return joined.take(IndicatorLimits.OUTPUT_MAX_CHARS)
}
