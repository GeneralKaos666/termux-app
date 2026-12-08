package com.termux.shared.android;

import android.app.PendingIntent;

import androidx.annotation.NonNull;

/** Helpers for creating intents that satisfy the platform's mutability requirement. */
public class PendingIntentUtils {

    /**
     * Adds {@link PendingIntent#FLAG_IMMUTABLE} to {@code baseFlags}, preserving every caller flag.
     * Apps targeting {@code S} and above must declare mutability on every {@link PendingIntent}.
     */
    public static int immutableFlags(int baseFlags) {
        return baseFlags | PendingIntent.FLAG_IMMUTABLE;
    }

}
