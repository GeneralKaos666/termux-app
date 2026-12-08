package com.termux.shared.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.PendingIntent;

import org.junit.Test;

public class PendingIntentUtilsTest {

    @Test
    public void immutableFlagIsAdded() {
        int flags = PendingIntentUtils.immutableFlags(PendingIntent.FLAG_UPDATE_CURRENT);
        assertTrue((flags & PendingIntent.FLAG_IMMUTABLE) != 0);
        assertEquals(PendingIntent.FLAG_UPDATE_CURRENT, flags & ~PendingIntent.FLAG_IMMUTABLE);
    }

    @Test
    public void callerFlagsArePreserved() {
        int base = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_CANCEL_CURRENT;
        assertEquals(base, PendingIntentUtils.immutableFlags(base) & ~PendingIntent.FLAG_IMMUTABLE);
    }
}
