package com.termux.shared.shell.command.runner.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.system.OsConstants;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

public class AppShellKillTest {

    private IntBinaryOperator mOriginalSignal;
    private final List<int[]> mSignals = new ArrayList<>();

    @Before
    public void installRecordingSignal() {
        mOriginalSignal = AppShell.sSignal;
        AppShell.sSignal = (pid, sig) -> {
            mSignals.add(new int[]{pid, sig});
            return 0;
        };
    }

    @After
    public void restoreSignal() {
        AppShell.sSignal = mOriginalSignal;
    }

    /** A {@link Process} whose class has no "pid" field, so {@code ShellUtils.getPid} fails. */
    private static Process processWithoutPidField() {
        return new Process() {
            @Override
            public OutputStream getOutputStream() {
                return OutputStream.nullOutputStream();
            }

            @Override
            public InputStream getInputStream() {
                return InputStream.nullInputStream();
            }

            @Override
            public InputStream getErrorStream() {
                return InputStream.nullInputStream();
            }

            @Override
            public int waitFor() {
                return 0;
            }

            @Override
            public int exitValue() {
                return 0;
            }

            @Override
            public void destroy() {
            }
        };
    }

    @Test
    public void safePidReturnsMinusOneForNullProcess() {
        assertEquals(-1, AppShell.safePid(null));
    }

    @Test
    public void safePidReturnsMinusOneWhenPidLookupFails() {
        assertEquals(-1, AppShell.safePid(processWithoutPidField()));
    }

    @Test
    public void killPidDoesNotSignalNonPositivePid() {
        assertFalse(AppShell.killPid(-1, "test"));
        assertFalse(AppShell.killPid(0, "test"));
        assertFalse(AppShell.killPid(Integer.MIN_VALUE, "test"));

        assertTrue(mSignals.isEmpty());
    }

    @Test
    public void killPidSignalsPositivePid() {
        assertTrue(AppShell.killPid(4242, "test"));

        assertEquals(1, mSignals.size());
        assertEquals(4242, mSignals.get(0)[0]);
        assertEquals(OsConstants.SIGKILL, mSignals.get(0)[1]);
    }

    @Test
    public void killPidAcceptsNullLabel() {
        assertFalse(AppShell.killPid(-1, null));
        assertTrue(mSignals.isEmpty());
    }
}
