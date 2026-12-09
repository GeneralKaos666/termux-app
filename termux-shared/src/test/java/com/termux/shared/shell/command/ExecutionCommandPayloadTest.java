package com.termux.shared.shell.command;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** JVM tests for the payload fields of {@link ExecutionCommand}. */
public class ExecutionCommandPayloadTest {

    @Test
    public void argumentsAreCopiedAtConstruction() {
        String[] callerArguments = {"am", "start", "-n", "com.termux/.HomeActivity"};

        ExecutionCommand command = new ExecutionCommand(1, "am", callerArguments,
            null, null, ExecutionCommand.Runner.APP_SHELL.getName(), false);

        // Mutating the caller's array must not change what the command will run.
        callerArguments[0] = "tampered";
        callerArguments[1] = "tampered";

        assertArrayEquals(new String[]{"am", "start", "-n", "com.termux/.HomeActivity"},
            command.arguments);
    }

    @Test
    public void nullArgumentsStayNull() {
        ExecutionCommand command = new ExecutionCommand(1, "am", null,
            null, null, ExecutionCommand.Runner.APP_SHELL.getName(), false);

        assertNull(command.arguments);
    }

    @Test
    public void argumentsSetterCopiesTheArray() {
        ExecutionCommand command = new ExecutionCommand(0, "/bin/sh", null, null, null, "terminal-session", false);
        String[] caller = new String[]{"-c", "echo hi"};

        command.setArguments(caller);
        caller[0] = "-x";

        assertEquals("-c", command.getArguments()[0]);
    }

    @Test
    public void argumentsGetterReturnsACopy() {
        ExecutionCommand command = new ExecutionCommand(0, "/bin/sh", null, null, null, "terminal-session", false);
        command.setArguments(new String[]{"-c"});

        command.getArguments()[0] = "-x";

        assertEquals("-c", command.getArguments()[0]);
    }
}
