package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertEquals;

import android.content.ContextWrapper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * JVM tests for the fd that {@link LocalClientSocket#available(LocalClientSocket.MutableInt, boolean)}
 * queries. The JNI call itself needs the Android runtime, so it fails in a JVM test, but the fd
 * recorder only enabled while this test runs captures the fd before the native call is made.
 */
public class LocalClientSocketFdTest {

    /** The server fd set on the run config, which must not be reported as the client fd. */
    private static final int SERVER_FD = 41;
    /** The fd of the client socket created by the manager. */
    private static final int CLIENT_FD = 73;

    @Before
    public void setUp() {
        LocalClientSocket.sLastAvailableFd = Integer.MIN_VALUE;
        LocalClientSocket.sRecordAvailableFd = true;
    }

    @After
    public void tearDown() {
        LocalClientSocket.sRecordAvailableFd = false;
    }

    @Test
    public void availableChecksTheClientSocketFd() {
        LocalClientSocket clientSocket = newClientSocket();

        assertEquals(CLIENT_FD, clientSocket.getFD());
        assertEquals(SERVER_FD, (int) clientSocket.mLocalSocketRunConfig.getFD());

        LocalClientSocket.MutableInt available = new LocalClientSocket.MutableInt(-1);
        clientSocket.available(available, false);

        // The native call cannot succeed without the Android runtime, but it must have been made
        // with the client fd and not with the server fd of the run config.
        assertEquals(CLIENT_FD, LocalClientSocket.sLastAvailableFd);
    }

    private static LocalClientSocket newClientSocket() {
        LocalSocketRunConfig runConfig = new LocalSocketRunConfig("LocalClientSocketFdTest",
            "\0local-client-socket-fd-test",
            new LocalSocketManagerClientBase() {
                @Override
                protected String getLogTag() {
                    return "LocalClientSocketFdTest";
                }
            });
        runConfig.setFD(SERVER_FD);

        LocalSocketManager localSocketManager = new LocalSocketManager(new ContextWrapper(null), runConfig);
        return new LocalClientSocket(localSocketManager, CLIENT_FD, new PeerCred());
    }

}
