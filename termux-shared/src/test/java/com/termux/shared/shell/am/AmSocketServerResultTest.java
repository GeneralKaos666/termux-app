package com.termux.shared.shell.am;

import static org.junit.Assert.assertEquals;

import android.content.ContextWrapper;

import com.termux.shared.errors.Error;
import com.termux.shared.net.socket.local.LocalSocketManager;
import com.termux.shared.net.socket.local.LocalSocketManagerClientBase;
import com.termux.shared.net.socket.local.RecordingClientSocket;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * JVM tests for the am result dispatch path, which must send exactly one result frame so a failed am
 * command does not also emit a success frame.
 *
 * The wire frame is `exit_code\0stdout\0stderr`, as built by
 * {@link AmSocketServer#sendResultToClient}, so a failure frame starts with `1\0` and a success
 * frame starts with `0\0`.
 */
public class AmSocketServerResultTest {

    private static final int CLIENT_FD = 73;
    private static final String[] AM_COMMAND = { "start", "-n", "com.termux/.HomeActivity" };
    private static final String AM_COMMAND_STRING = "start -n com.termux/.HomeActivity";

    private ContextWrapper context;
    private LocalSocketManager localSocketManager;
    private RecordingClientSocket clientSocket;
    /** The {@link Error} that the stubbed {@link AmSocketServer.AmCommandRunner} returns. */
    private Error commandError;

    @Before
    public void setUp() {
        AmSocketServerRunConfig runConfig = new AmSocketServerRunConfig("AmSocketServerResultTest",
            "\0am-socket-server-result-test",
            new LocalSocketManagerClientBase() {
                @Override
                protected String getLogTag() {
                    return "AmSocketServerResultTest";
                }
            });

        context = new ContextWrapper(null);
        localSocketManager = new LocalSocketManager(context, runConfig);
        clientSocket = new RecordingClientSocket(localSocketManager, CLIENT_FD);
        clientSocket.input = AM_COMMAND_STRING;

        commandError = null;
        AmSocketServer.sAmCommandRunner = (context, amCommandArray, stdout, stderr,
                                           checkDisplayOverAppsPermission) -> {
            stdout.append("out");
            stderr.append("err");
            return commandError;
        };
    }

    @After
    public void tearDown() {
        AmSocketServer.sAmCommandRunner = AmSocketServer::runAmCommand;
    }

    @Test
    public void failureSendsExactlyOneFrame() {
        Error error = new Error("boom");
        commandError = error;

        AmSocketServer.dispatchAmCommand(context, localSocketManager, clientSocket, AM_COMMAND);

        assertEquals(1, clientSocket.sent.size());
        assertEquals("1\0out\0err\n\n" + error, clientSocket.sent.get(0));
    }

    @Test
    public void successSendsOneFrame() {
        AmSocketServer.dispatchAmCommand(context, localSocketManager, clientSocket, AM_COMMAND);

        assertEquals(1, clientSocket.sent.size());
        assertEquals("0\0out\0err", clientSocket.sent.get(0));
    }

    @Test
    public void processAmClientSendsExactlyOneFrame() {
        Error error = new Error("boom");
        commandError = error;

        AmSocketServer.processAmClient(localSocketManager, clientSocket);

        assertEquals(1, clientSocket.sent.size());
        assertEquals("1\0out\0err\n\n" + error, clientSocket.sent.get(0));
    }

}
