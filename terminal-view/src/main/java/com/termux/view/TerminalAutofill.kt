package com.termux.view

import android.view.View

/**
 * The autofill state machine behind [TerminalView]'s `View` overrides.
 *
 * Android only shows the autofill UI for a view whose type, importance and hints allow it, so a
 * request marks all three and then asks the view to show it. Autofilling text (or cancelling)
 * restores the hidden defaults. The state lives here instead of the view so it can be tested
 * without an `AutofillManager`.
 *
 * @param isEnabled Whether the platform autofill service is enabled.
 * @param requestOnView Shows the autofill UI for the view.
 * @param cancelOnView Hides the autofill UI for the view.
 * @param writeText Writes the autofilled text to the terminal session.
 */
class TerminalAutofill(
    private val isEnabled: () -> Boolean,
    private val requestOnView: () -> Unit,
    private val cancelOnView: () -> Unit,
    private val writeText: (String) -> Unit,
) {

    /** The value returned for [View.getAutofillType]. Callers must reset it after the UI is shown. */
    var type: Int = View.AUTOFILL_TYPE_NONE
        private set

    /** The value returned for [View.getImportantForAutofill]. */
    var importance: Int = View.IMPORTANT_FOR_AUTOFILL_NO
        private set

    /** The value returned for [View.getAutofillHints]. */
    var hints: Array<String> = emptyArray()
        private set

    /**
     * Mark the view for the given [hints] and show the autofill UI.
     *
     * Nothing happens when [hints] is null or empty, or when the autofill service is disabled:
     * marking the view anyway would leave it stuck as important for autofill.
     */
    fun request(hints: Array<String>?) {
        if (hints == null || hints.isEmpty()) return
        if (!isEnabled()) return

        type = View.AUTOFILL_TYPE_TEXT
        importance = View.IMPORTANT_FOR_AUTOFILL_YES
        this.hints = hints
        requestOnView()
    }

    /**
     * Take back a request. A view that was never requested is left alone, and so is one whose
     * autofill service was turned off in between, since there is no UI to cancel against.
     */
    fun cancel() {
        if (type == View.AUTOFILL_TYPE_NONE) return
        if (!isEnabled()) return

        reset()
        cancelOnView()
    }

    /**
     * Apply an autofilled value and hide the UI again.
     *
     * @param text The text to write, or null when the value is not text.
     */
    fun autofill(text: String?) {
        if (text != null) writeText(text)
        reset()
    }

    /** Restore the hidden defaults so the autofill UI is not shown again on its own. */
    fun reset() {
        type = View.AUTOFILL_TYPE_NONE
        importance = View.IMPORTANT_FOR_AUTOFILL_NO
        hints = emptyArray()
    }
}
