package com.termux.shared.shell.command;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.termux.shared.shell.command.ExecutionCommand.ExecutionState;

import org.junit.Test;

/** JVM tests for the {@link ExecutionCommand} state machine transitions. */
public class ExecutionCommandStateTest {

    private static ExecutionCommand newCommand() {
        return new ExecutionCommand();
    }

    @Test
    public void preExecutionThenExecutingIsAllowed() {
        ExecutionCommand command = newCommand();

        assertTrue(command.setState(ExecutionState.PRE_EXECUTION));
        assertTrue(command.setState(ExecutionState.EXECUTING));
        assertTrue(command.isExecuting());
    }

    @Test
    public void executedCannotReturnToExecuting() {
        ExecutionCommand command = newCommand();
        command.setState(ExecutionState.EXECUTING);
        command.setState(ExecutionState.EXECUTED);
        assertTrue(command.hasExecuted());

        // EXECUTED -> EXECUTING is a backwards transition and must be rejected.
        assertFalse(command.setState(ExecutionState.EXECUTING));
        assertFalse(command.isExecuting());
        assertTrue(command.hasExecuted());
    }

    @Test
    public void successIsFinal() {
        ExecutionCommand command = newCommand();
        command.setState(ExecutionState.EXECUTING);
        command.setState(ExecutionState.EXECUTED);
        command.setState(ExecutionState.SUCCESS);
        assertTrue(command.isSuccessful());

        // Once SUCCESS is reached no further transition is allowed, including FAILED.
        assertFalse(command.setState(ExecutionState.FAILED));
        assertTrue(command.isSuccessful());
    }

    @Test
    public void bareFailedIsNotStateFailed() {
        ExecutionCommand command = newCommand();
        assertTrue(command.setState(ExecutionState.FAILED));

        // setState(FAILED) only flips the state enum. isStateFailed() additionally requires the
        // attached ResultData to have recorded an error, so a bare state change is not a failure.
        assertFalse(command.isStateFailed());
    }

}
