package com.termux.shared.shell.am;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ContextWrapper;

import com.termux.shared.errors.Error;
import com.termux.shared.net.socket.local.LocalSocketManager;
import com.termux.shared.net.socket.local.LocalSocketManagerClientBase;
import com.termux.shared.net.socket.local.LocalSocketRunConfig;
import com.termux.shared.net.socket.local.RecordingClientSocket;

import org.junit.Before;
import org.junit.Test;

/**
 * JVM tests for {@link AmSocketServer#sendOneResult}, which must send exactly one result frame so a
 * failed am command does not also emit a success frame.
 *
 * The wire frame is `exit_code\0stdout\0stderr`, as built by
 * {@link AmSocketServer#sendResultToClient}, so a failure frame starts with `1\0` and a success
 * frame starts with `0\0`.
 */
public class AmSocketServerResultTest {

    private static final int CLIENT_FD = 73;

    private LocalSocketManager localSocketManager;
    private RecordingClientSocket clientSocket;

    @Before
    public void setUp() {
        LocalSocketRunConfig runConfig = new LocalSocketRunConfig("AmSocketServerResultTest",
            "\0am-socket-server-result-test",
            new LocalSocketManagerClientBase() {
                @Override
                protected String getLogTag() {
                    return "AmSocketServerResultTest";
                }
            });

        localSocketManager = new LocalSocketManager(new ContextWrapper(null), runConfig);
        clientSocket = new RecordingClientSocket(localSocketManager, CLIENT_FD);
    }

    @Test
    public void failureSendsExactlyOneFrame() {
        AmSocketServer.sendOneResult(localSocketManager, clientSocket, new Error("boom"), "out", "err");

        assertEquals(1, clientSocket.sent.size());
        assertTrue(clientSocket.sent.get(0).startsWith("1\0"));
        assertFalse(clientSocket.sent.get(0).startsWith("0\0"));
    }

    @Test
    public void successSendsOneFrame() {
        AmSocketServer.sendOneResult(localSocketManager, clientSocket, null, "out", "err");

        assertEquals(1, clientSocket.sent.size());
        assertTrue(clientSocket.sent.get(0).startsWith("0\0"));
    }

}
