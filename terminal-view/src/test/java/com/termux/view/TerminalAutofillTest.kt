package com.termux.view

import android.view.View
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * JVM tests for the autofill state machine. The Android view only forwards to it, so the
 * request/cancel/reset states are pinned here without a `TerminalView` or a real
 * `AutofillManager`.
 */
class TerminalAutofillTest {

    private var enabled = true
    private var requests = 0
    private var cancels = 0
    private val written = ArrayList<String>()

    private fun autofill() = TerminalAutofill(
        isEnabled = { enabled },
        requestOnView = { requests++ },
        cancelOnView = { cancels++ },
        writeText = { written.add(it) },
    )

    @Test
    fun defaultsHideTheAutofillUi() {
        val autoFill = autofill()

        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertArrayEquals(emptyArray<String>(), autoFill.hints)
        assertEquals(0, requests)
        assertEquals(0, cancels)
    }

    @Test
    fun requestWithoutHintsIsIgnored() {
        val autoFill = autofill()

        autoFill.request(null)
        autoFill.request(emptyArray())

        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertEquals(0, requests)
    }

    @Test
    fun requestWhileAutofillIsDisabledIsIgnored() {
        enabled = false
        val autoFill = autofill()

        autoFill.request(arrayOf(View.AUTOFILL_HINT_USERNAME))

        // Nothing is shown, so the state stays hidden and the view is never asked to show the UI.
        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertArrayEquals(emptyArray<String>(), autoFill.hints)
        assertEquals(0, requests)
    }

    @Test
    fun requestWhileEnabledMarksTheViewAndForwardsOnce() {
        val autoFill = autofill()
        val hints = arrayOf(View.AUTOFILL_HINT_PASSWORD)

        autoFill.request(hints)

        assertEquals(View.AUTOFILL_TYPE_TEXT, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_YES, autoFill.importance)
        assertArrayEquals(hints, autoFill.hints)
        assertEquals(1, requests)
        assertEquals(0, cancels)
    }

    @Test
    fun cancelWithoutARequestDoesNothing() {
        val autoFill = autofill()

        autoFill.cancel()

        // A pending request is the only thing a cancel may take back.
        assertEquals(0, cancels)
    }

    @Test
    fun cancelAfterARequestResetsAndForwards() {
        val autoFill = autofill()
        autoFill.request(arrayOf(View.AUTOFILL_HINT_USERNAME))

        autoFill.cancel()

        assertEquals(1, cancels)
        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertArrayEquals(emptyArray<String>(), autoFill.hints)
    }

    @Test
    fun cancelWhileAutofillIsDisabledKeepsTheRequest() {
        val autoFill = autofill()
        autoFill.request(arrayOf(View.AUTOFILL_HINT_USERNAME))
        enabled = false

        autoFill.cancel()

        // There is no manager to cancel against, so the request is left untouched.
        assertEquals(0, cancels)
        assertEquals(View.AUTOFILL_TYPE_TEXT, autoFill.type)
    }

    @Test
    fun autofillWritesTheTextAndHidesTheUi() {
        val autoFill = autofill()
        autoFill.request(arrayOf(View.AUTOFILL_HINT_USERNAME))

        autoFill.autofill("termux-user")

        assertEquals(listOf("termux-user"), written)
        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertArrayEquals(emptyArray<String>(), autoFill.hints)
    }

    @Test
    fun autofillWithoutTextOnlyHidesTheUi() {
        val autoFill = autofill()
        autoFill.request(arrayOf(View.AUTOFILL_HINT_USERNAME))

        autoFill.autofill(null)

        assertEquals(emptyList<String>(), written)
        assertEquals(View.AUTOFILL_TYPE_NONE, autoFill.type)
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO, autoFill.importance)
        assertArrayEquals(emptyArray<String>(), autoFill.hints)
    }
}
