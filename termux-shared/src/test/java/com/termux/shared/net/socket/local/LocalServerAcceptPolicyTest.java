package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * JVM tests for the accept retry policy of {@link LocalServerSocket}. The retry policy decides
 * whether a failed accept is retried and how long the loop waits, so it is tested without the
 * Android runtime or a real socket.
 */
public class LocalServerAcceptPolicyTest {

    @Test
    public void fatalErrnosStopTheLoop() {
        // EBADF, EFAULT and ENOTSOCK will never recover on a retry.
        assertTrue(LocalServerSocket.isFatalAcceptErrno(9));
        assertTrue(LocalServerSocket.isFatalAcceptErrno(14));
        assertTrue(LocalServerSocket.isFatalAcceptErrno(88));

        // EMFILE and EINTR are transient.
        assertFalse(LocalServerSocket.isFatalAcceptErrno(24));
        assertFalse(LocalServerSocket.isFatalAcceptErrno(4));
    }

    @Test
    public void backoffGrowsAndIsBounded() {
        int previous = 0;
        for (int failures = 1; failures <= LocalServerSocket.MAX_CONSECUTIVE_ACCEPT_FAILURES; failures++) {
            int millis = LocalServerSocket.backoffMillis(failures);
            assertTrue("backoff must be positive for failure " + failures, millis > 0);
            assertTrue("backoff must be bounded for failure " + failures, millis <= 500);
            assertTrue("backoff must not shrink for failure " + failures, millis >= previous);
            previous = millis;
        }
    }

    @Test
    public void consecutiveFailureLimitIsTen() {
        assertEquals(10, LocalServerSocket.MAX_CONSECUTIVE_ACCEPT_FAILURES);
        // The last allowed attempt must already be at the capped backoff, so the loop stops
        // instead of sleeping for longer than the cap.
        assertEquals(500, LocalServerSocket.backoffMillis(LocalServerSocket.MAX_CONSECUTIVE_ACCEPT_FAILURES));
    }

}
