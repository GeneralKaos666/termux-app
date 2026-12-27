package com.termux.app.domain.help

import org.junit.Assert.assertEquals
import org.junit.Test

class ManPageReaderStateTest {

    @Test
    fun `start returns EmptyIndex when the index or selection is missing`() {
        assertEquals(
            ManPageReaderState.EmptyIndex,
            ManPageReaderTransitions.start(
                hasPages = false,
                selectedExists = true,
                serviceAvailable = true,
                mandocAvailable = true,
            ),
        )
        assertEquals(
            ManPageReaderState.EmptyIndex,
            ManPageReaderTransitions.start(
                hasPages = true,
                selectedExists = false,
                serviceAvailable = true,
                mandocAvailable = true,
            ),
        )
    }

    @Test
    fun `start reports service unavailable before missing tool or loading`() {
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE),
            ManPageReaderTransitions.start(
                hasPages = true,
                selectedExists = true,
                serviceAvailable = false,
                mandocAvailable = true,
            ),
        )
    }

    @Test
    fun `start reports missing tool when mandoc is unavailable`() {
        assertEquals(
            ManPageReaderState.MissingTool,
            ManPageReaderTransitions.start(
                hasPages = true,
                selectedExists = true,
                serviceAvailable = true,
                mandocAvailable = false,
            ),
        )
    }

    @Test
    fun `start enters Loading when index, service and tool are available`() {
        assertEquals(
            ManPageReaderState.Loading,
            ManPageReaderTransitions.start(
                hasPages = true,
                selectedExists = true,
                serviceAvailable = true,
                mandocAvailable = true,
            ),
        )
    }

    @Test
    fun `complete returns Ready for exit zero with non-blank HTML`() {
        assertEquals(
            ManPageReaderState.Ready("<h1>git</h1>"),
            ManPageReaderTransitions.complete(exitStatus = 0, html = "<h1>git</h1>", timedOut = false),
        )
    }

    @Test
    fun `complete classifies blank output as EMPTY_OUTPUT`() {
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.EMPTY_OUTPUT),
            ManPageReaderTransitions.complete(exitStatus = 0, html = null, timedOut = false),
        )
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.EMPTY_OUTPUT),
            ManPageReaderTransitions.complete(exitStatus = 0, html = "  \n\t ", timedOut = false),
        )
    }

    @Test
    fun `complete classifies non-zero and null exit status as RENDER_FAILED`() {
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.RENDER_FAILED),
            ManPageReaderTransitions.complete(exitStatus = 1, html = "<h1>ignored</h1>", timedOut = false),
        )
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.RENDER_FAILED),
            ManPageReaderTransitions.complete(exitStatus = null, html = "<h1>ignored</h1>", timedOut = false),
        )
    }

    @Test
    fun `complete classifies timeout before other outcomes`() {
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.TIMED_OUT),
            ManPageReaderTransitions.complete(exitStatus = 0, html = "<h1>late</h1>", timedOut = true),
        )
        assertEquals(
            ManPageReaderState.Failed(ManPageFailure.TIMED_OUT),
            ManPageReaderTransitions.complete(exitStatus = null, html = null, timedOut = true),
        )
    }

    @Test
    fun `retry restarts terminal states and leaves active states alone`() {
        val failures = listOf(
            ManPageReaderState.MissingTool,
            ManPageReaderState.EmptyIndex,
            ManPageReaderState.Failed(ManPageFailure.RENDER_FAILED),
            ManPageReaderState.Failed(ManPageFailure.TIMED_OUT),
            ManPageReaderState.Failed(ManPageFailure.EMPTY_OUTPUT),
            ManPageReaderState.Failed(ManPageFailure.SERVICE_UNAVAILABLE),
        )
        for (state in failures) {
            assertEquals(ManPageReaderState.Loading, ManPageReaderTransitions.retry(state))
        }
        assertEquals(ManPageReaderState.Idle, ManPageReaderTransitions.retry(ManPageReaderState.Idle))
        assertEquals(
            ManPageReaderState.Connecting,
            ManPageReaderTransitions.retry(ManPageReaderState.Connecting),
        )
        assertEquals(ManPageReaderState.Loading, ManPageReaderTransitions.retry(ManPageReaderState.Loading))
        assertEquals(
            ManPageReaderState.Ready("<p>ok</p>"),
            ManPageReaderTransitions.retry(ManPageReaderState.Ready("<p>ok</p>")),
        )
    }
}
