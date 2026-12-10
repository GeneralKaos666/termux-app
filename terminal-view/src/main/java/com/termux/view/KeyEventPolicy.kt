package com.termux.view

/**
 * Turns a code point and its modifier state into the code point the terminal session receives.
 *
 * The order matters: the control transformation runs first, so Ctrl+Shift+6 still produces the
 * control byte instead of a normalised glyph. Normalisation then only applies to a physical
 * keyboard, because an IME already sends the character the user picked and the AOSP dead-key
 * mappings would corrupt it.
 */
object KeyEventPolicy {

    /**
     * Whether [eventSource] is a physical keyboard. A soft keyboard reports `0` and the virtual
     * keyboard `-1`; a real device reports its id, which is greater than `0`.
     */
    fun isExternalKeyboard(eventSource: Int): Boolean =
        eventSource > TerminalView.KEY_EVENT_SOURCE_SOFT_KEYBOARD

    /**
     * The code point to write for [codePoint], after the control transformation when [controlHeld]
     * and the external-keyboard normalisation when [eventSource] is a physical keyboard.
     *
     * A negative [codePoint] is returned unchanged: it is the "nothing to send" marker.
     */
    fun resolve(codePoint: Int, controlHeld: Boolean, eventSource: Int): Int {
        var resolved = if (controlHeld) KeyCodePoints.applyControl(codePoint) else codePoint
        if (resolved > -1 && isExternalKeyboard(eventSource)) {
            resolved = KeyCodePoints.normalizeExternalKeyboard(resolved)
        }
        return resolved
    }
}
