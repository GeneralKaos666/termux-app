package com.termux.shared.termux.shell.command.environment;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Tests for SELinux environment value assembly. */
public class TermuxAppShellEnvironmentTest {

    @Test
    public void seInfoOmitsNullParts() {
        assertEquals("", TermuxAppShellEnvironment.buildSeInfo(null, null));
        assertEquals("u:r", TermuxAppShellEnvironment.buildSeInfo(null, "u:r"));
        assertEquals("default", TermuxAppShellEnvironment.buildSeInfo("default", null));
        assertEquals("defaultu:r", TermuxAppShellEnvironment.buildSeInfo("default", "u:r"));
    }
}
