package com.termux.shared.android;

import android.app.PendingIntent;

/**
 * Helpers for creating intents that satisfy the platform's mutability requirement.
 *
 * The flags returned by {@link #immutableFlags(int)} are meant for intents that nothing else fills
 * in. An intent that the system fills in on send, for example
 * {@code PendingIntent.send(context, RESULT_OK, fillInIntent)} as done by
 * {@code ResultSender.sendCommandResultDataWithPendingIntent}, must be created mutable, so this
 * helper must not be used for it.
 */
public class PendingIntentUtils {

    /**
     * Adds {@link PendingIntent#FLAG_IMMUTABLE} to {@code baseFlags}, preserving every caller flag.
     * Apps targeting {@code S} and above must declare mutability on every {@link PendingIntent}.
     */
    public static int immutableFlags(int baseFlags) {
        return baseFlags | PendingIntent.FLAG_IMMUTABLE;
    }

}
