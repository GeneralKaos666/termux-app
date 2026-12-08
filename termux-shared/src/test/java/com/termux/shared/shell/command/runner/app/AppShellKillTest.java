package com.termux.shared.shell.command.runner.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;

public class AppShellKillTest {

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
        assertFalse(AppShell.killPid(-1));
        assertFalse(AppShell.killPid(0));
        assertFalse(AppShell.killPid(Integer.MIN_VALUE));
    }

    @Test
    public void killPidSignalsPositivePid() {
        assertTrue(AppShell.killPid(1));
    }
}
