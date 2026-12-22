package com.termux.app.domain.customization.statusindicator

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusIndicatorTemplateTest {
    private val utc = ZoneOffset.UTC

    private fun payload(
        index: Int = 1,
        id: Int = 7,
        count: Int = 3,
        name: String? = "shell",
        title: String? = "title",
        cwd: String? = "/home",
        event: StatusIndicatorEvent = StatusIndicatorEvent.SWITCH,
        timestampMs: Long = 0L,
    ) = StatusIndicatorPayload(
        index = index,
        id = id,
        count = count,
        name = name,
        title = title,
        cwd = cwd,
        event = event,
        timestampMs = timestampMs,
    )

    @Test
    fun `all tokens render`() {
        val output = renderStatusIndicatorTemplate(
            template = "[{index}] {id} {name} {title} {cwd} {count} {event} {time}",
            payload = payload(),
            eventLabel = "switch",
            zone = utc,
        )
        assertEquals("[1] 7 shell title /home 3 switch 00:00", output)
    }

    @Test
    fun `empty tokens collapse spacing and unknown tokens stay literal`() {
        val output = renderStatusIndicatorTemplate(
            template = "[{index}] {name} {title} {bogus}",
            payload = payload(name = null, title = "shell"),
            eventLabel = "switch",
            zone = utc,
        )
        assertEquals("[1] shell {bogus}", output)
    }

    @Test
    fun `name token falls back to the numbered session label`() {
        val output = renderStatusIndicatorTemplate(
            template = "[{index}] {name}",
            payload = payload(id = 7, name = null, title = null),
            eventLabel = "switch",
            zone = utc,
        )
        assertEquals("[1] Session 7", output)
    }

    @Test
    fun `multiline false joins lines and drops blank lines`() {
        val output = renderStatusIndicatorTemplate(
            template = "[{index}]\n\n  {name}  ",
            payload = payload(),
            eventLabel = "switch",
            multiline = false,
            zone = utc,
        )
        assertEquals("[1] shell", output)
    }

    @Test
    fun `output clamps to four lines and 256 characters`() {
        val output = renderStatusIndicatorTemplate(
            template = "x".repeat(300),
            payload = payload(),
            eventLabel = "switch",
            zone = utc,
        )
        assertTrue(output.length <= StatusIndicatorLimits.OUTPUT_MAX_CHARS)
        assertEquals(StatusIndicatorLimits.OUTPUT_MAX_CHARS, output.length)
        assertTrue(output.lines().size <= StatusIndicatorLimits.OUTPUT_MAX_LINES)

        val manyLines = renderStatusIndicatorTemplate(
            template = (1..10).joinToString("\n") { "line$it" },
            payload = payload(),
            eventLabel = "switch",
            zone = utc,
        )
        assertEquals(StatusIndicatorLimits.OUTPUT_MAX_LINES, manyLines.lines().size)
        assertTrue(manyLines.length <= StatusIndicatorLimits.OUTPUT_MAX_CHARS)
    }

    @Test
    fun `multiline true preserves one newline between content lines`() {
        val output = renderStatusIndicatorTemplate(
            template = "[{index}]\n{name}",
            payload = payload(),
            eventLabel = "switch",
            zone = utc,
        )
        assertEquals("[1]\nshell", output)
    }

    @Test
    fun `time label formats timestamp in zone as hours and minutes`() {
        val timestamp = 3_723_000L
        assertEquals("01:02", statusIndicatorTimeLabel(timestamp, utc))
        assertEquals("03:02", statusIndicatorTimeLabel(timestamp, ZoneOffset.ofHours(2)))
    }
}
