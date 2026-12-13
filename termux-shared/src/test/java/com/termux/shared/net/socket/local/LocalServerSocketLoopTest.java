package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import androidx.annotation.Nullable;

import com.termux.shared.errors.Error;
import com.termux.shared.jni.models.JniResult;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * JVM tests for the accept loop of {@link LocalServerSocket}. The native calls are replaced with a
 * {@link LocalServerSocket.SocketOps} fake, so the retry policy, the failure cap and the reset on a
 * successful accept can be driven without the Android runtime or a real socket.
 */
public class LocalServerSocketLoopTest {

    /** The server fd set on the run config. */
    private static final int SERVER_FD = 41;
    /** The client fd returned by a successful fake accept. */
    private static final int CLIENT_FD = 42;
    /** The uid of the server app, which a peer must not have to be rejected. */
    private static final int APP_UID = 20001;
    /** A valid peer uid that is not the server app's uid, so the client is disallowed. */
    private static final int PEER_UID = 20002;

    /** EMFILE: too many open files, a transient accept failure. */
    private static final int ERRNO_EMFILE = 24;
    /** EBADF: bad file descriptor, a fatal accept failure. */
    private static final int ERRNO_EBADF = 9;

    @Test
    public void fatalAcceptErrorStopsTheServer() {
        Harness harness = new Harness();
        harness.ops.acceptResults.add(failure(ERRNO_EBADF));

        assertNull(harness.server.accept());

        assertEquals(1, harness.ops.acceptCalls);
        awaitCount(harness.client.errors, 1);
        // The loop must report the failure exactly once, not once per pass.
        sleep(50);
        assertEquals(1, harness.client.errors.get());
    }

    @Test
    public void transientErrorsAreRetriedUpToTheCap() {
        Harness harness = new Harness();
        for (int i = 0; i < LocalServerSocket.MAX_CONSECUTIVE_ACCEPT_FAILURES; i++) {
            harness.ops.acceptResults.add(failure(ERRNO_EMFILE));
        }

        assertNull(harness.server.accept());

        assertEquals(LocalServerSocket.MAX_CONSECUTIVE_ACCEPT_FAILURES, harness.ops.acceptCalls);
        awaitCount(harness.client.errors, 1);
        assertEquals(1, harness.client.errors.get());
    }

    @Test
    public void successfulAcceptResetsTheFailureCount() {
        Harness harness = new Harness();
        // Nine transient failures, then a successful accept whose peer is disallowed. The success
        // must reset the counter, so the next transient failure is failure 1 and not failure 10.
        for (int i = 0; i < 9; i++) {
            harness.ops.acceptResults.add(failure(ERRNO_EMFILE));
        }
        harness.ops.acceptResults.add(new JniResult(0, 0, null, CLIENT_FD));
        harness.ops.acceptResults.add(failure(ERRNO_EMFILE));
        harness.ops.acceptResults.add(failure(ERRNO_EBADF));

        assertNull(harness.server.accept());

        // Without the reset the loop would stop after the tenth failure, which is only the eleventh
        // accept call here. The fatal result is the twelfth call, so the loop kept going.
        assertEquals(12, harness.ops.acceptCalls);
        assertEquals(1, harness.ops.getPeerCredCalls);
        assertEquals(Arrays.asList(
            "accept:" + SERVER_FD, "accept:" + SERVER_FD, "accept:" + SERVER_FD,
            "accept:" + SERVER_FD, "accept:" + SERVER_FD, "accept:" + SERVER_FD,
            "accept:" + SERVER_FD, "accept:" + SERVER_FD, "accept:" + SERVER_FD,
            "accept:" + SERVER_FD, "getPeerCred:" + CLIENT_FD,
            "accept:" + SERVER_FD, "accept:" + SERVER_FD),
            harness.ops.calls);
        // Only the final fatal failure is reported, not the transient ones.
        awaitCount(harness.client.errors, 1);
        assertEquals(1, harness.client.errors.get());
    }

    @Test
    public void closedServerIsSilent() {
        Harness harness = new Harness();
        harness.runConfig.setFD(-1);
        harness.ops.acceptResults.add(failure(ERRNO_EBADF));

        assertNull(harness.server.accept());

        assertEquals(0, harness.ops.acceptCalls);
        sleep(50);
        assertEquals(0, harness.client.errors.get());
    }

    @Test
    public void stopAllowsARestart() {
        Harness harness = new Harness();
        harness.runConfig.setFD(-1);
        // The fake accept() blocks like the native one, so only stop() ends the first listener.
        harness.ops.blockAccept = true;

        assertNull(harness.server.start());
        assertNull(harness.server.stop());
        // shutdown(SHUT_RDWR) must run before the fd is closed, or a blocked accept() can outlive it.
        assertEquals("stop() must shut the socket down once", 1, harness.ops.shutdownCalls);
        // Without clearing the listener in stop(), this returns "Thread has already been started".
        assertNull(harness.server.start());
        assertNull(harness.server.stop());

        assertEquals(2, harness.ops.createServerSocketCalls);
        sleep(50);
        assertEquals(0, harness.client.errors.get());
    }

    @Test
    public void secondStartIsRejected() {
        Harness harness = new Harness();
        harness.runConfig.setFD(-1);
        // The fake accept() blocks like the native one, so the first listener stays alive.
        harness.ops.blockAccept = true;

        assertNull(harness.server.start());

        // A Thread is single-use, so a second start without a stop() must report an error instead
        // of returning the null success that a silently ignored listener start used to produce.
        Error error = harness.server.start();

        assertNotNull(error);
        assertTrue(error.getErrorLogString(),
            error.getErrorLogString().contains("already been started"));
        assertEquals(1, harness.ops.createServerSocketCalls);
        // The failed start must not create or leak a server socket. Snapshot under the list's
        // own lock: the accept loop may still be appending to it on another thread, and a bare
        // stream() over a synchronized list throws ConcurrentModificationException.
        long createCalls;
        synchronized (harness.ops.calls) {
            createCalls = harness.ops.calls.stream()
                .filter(call -> call.startsWith("createServerSocket:")).count();
        }
        assertEquals(1L, createCalls);
        sleep(50);
        assertEquals(0, harness.client.errors.get());

        assertNull(harness.server.stop());
    }

    @Test
    public void stopDoesNotReportAnAcceptFailure() {
        Harness harness = new Harness();
        // A listener blocked in accept() when stop() closes the fd gets EBADF from the native call.
        harness.ops.acceptResults.add(failure(ERRNO_EBADF));

        harness.server.closeServerSocket(false);

        // The fd must already be cleared when the native close runs, or accept() cannot tell a
        // normal shutdown from a real failure.
        assertEquals(-1L, (long) harness.ops.fdAtCloseSocket);
        assertEquals(-1L, (long) harness.runConfig.getFD());

        assertNull(harness.server.accept());

        assertEquals(0, harness.ops.acceptCalls);
        sleep(50);
        assertEquals(0, harness.client.errors.get());
    }

    @Test
    public void failedCloseKeepsTheFd() {
        Harness harness = new Harness();
        harness.ops.closeResult = failure(ERRNO_EBADF);

        assertNotNull(harness.server.closeServerSocket(false));

        // A close that failed must stay visible, so the fd is put back.
        assertEquals((long) SERVER_FD, (long) harness.runConfig.getFD());
    }

    /** The run config, manager, server and fake used by a test. */
    private static final class Harness {
        final StubClient client = new StubClient();
        final LocalSocketRunConfig runConfig;
        final LocalSocketManager manager;
        final LocalServerSocket server;
        final FakeSocketOps ops = new FakeSocketOps();

        Harness() {
            runConfig = new LocalSocketRunConfig("LocalServerSocketLoopTest",
                "\0local-server-socket-loop-test", client);
            runConfig.setFD(SERVER_FD);
            manager = new LocalSocketManager(new TestContext(), runConfig);
            server = manager.getServerSocket();
            ops.runConfig = runConfig;
            server.setSocketOps(ops);
            // The backoff must not slow the suite down; the policy itself is tested elsewhere.
            server.mBackoffBaseMillis = 0;
        }
    }

    /**
     * A {@link Context} with a server app uid and a null package manager. The manager needs the
     * application uid to decide whether a peer is allowed, and the peer cred filler tolerates a
     * missing package manager.
     */
    private static final class TestContext extends ContextWrapper {
        private final ApplicationInfo mApplicationInfo = new ApplicationInfo();

        TestContext() {
            super(null);
            mApplicationInfo.uid = APP_UID;
        }

        @Override
        public Context getApplicationContext() {
            return this;
        }

        @Override
        public ApplicationInfo getApplicationInfo() {
            return mApplicationInfo;
        }

        @Override
        public PackageManager getPackageManager() {
            return null;
        }
    }

    /** A client that records the callbacks instead of logging them. */
    private static final class StubClient extends LocalSocketManagerClientBase {
        final AtomicInteger errors = new AtomicInteger();
        final AtomicInteger disallowed = new AtomicInteger();

        @Override
        protected String getLogTag() {
            return "LocalServerSocketLoopTest";
        }

        @Override
        public void onError(LocalSocketManager localSocketManager, LocalClientSocket clientSocket,
                            Error error) {
            errors.incrementAndGet();
        }

        @Override
        public void onDisallowedClientConnected(LocalSocketManager localSocketManager,
                                               LocalClientSocket clientSocket, Error error) {
            disallowed.incrementAndGet();
        }
    }

    /** Replaces the native calls and records the order in which they are made. */
    private static final class FakeSocketOps implements LocalServerSocket.SocketOps {
        /** The results to return from {@link #accept}, consumed in order. */
        final List<JniResult> acceptResults = new ArrayList<>();
        /** Every call made, in order, as {@code name:fd}. */
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        /** The monitor a blocking {@link #accept} waits on; {@code notifyAll} releases it. */
        private final Object mAcceptLock = new Object();
        int acceptCalls;
        int shutdownCalls;
        int createServerSocketCalls;
        int getPeerCredCalls;
        /** The fd the run config held when {@link #closeSocket} was called. */
        int fdAtCloseSocket = Integer.MIN_VALUE;
        /** Whether {@link #accept} blocks like a real one until the listener is interrupted. */
        volatile boolean blockAccept;
        /** The result to return from {@link #closeSocket}, or {@code null} for success. */
        @Nullable JniResult closeResult;
        /** The run config whose fd is recorded, set by {@link Harness}. */
        LocalSocketRunConfig runConfig;

        @Override
        public JniResult createServerSocket(String logTitle, byte[] path, int backlog) {
            calls.add("createServerSocket:" + backlog);
            createServerSocketCalls++;
            return new JniResult(0, 0, null, SERVER_FD);
        }

        @Override
        public JniResult accept(String logTitle, int fd) {
            calls.add("accept:" + fd);
            if (blockAccept) {
                // A blocking accept() is only released by the interrupt that stop() sends.
                synchronized (mAcceptLock) {
                    try {
                        mAcceptLock.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return null;
            }
            int index = acceptCalls++;
            // A script that runs out must stop the loop instead of spinning forever.
            return index < acceptResults.size() ? acceptResults.get(index) : failure(ERRNO_EBADF);
        }

        @Override
        public JniResult getPeerCred(String logTitle, int clientFD, PeerCred peerCred) {
            calls.add("getPeerCred:" + clientFD);
            getPeerCredCalls++;
            peerCred.uid = PEER_UID;
            return new JniResult(0, 0, null);
        }

        @Override
        public JniResult shutdown(String logTitle, int fd) {
            shutdownCalls++;
            return new JniResult(0, 0, null);
        }

        @Override
        public JniResult closeSocket(String logTitle, int fd) {
            calls.add("closeSocket:" + fd);
            fdAtCloseSocket = runConfig != null ? runConfig.getFD() : Integer.MIN_VALUE;
            return closeResult != null ? closeResult : new JniResult(0, 0, null);
        }
    }

    private static JniResult failure(int errno) {
        return new JniResult(-1, errno, "errno " + errno);
    }

    /** Wait until {@code counter} reaches {@code expected}, since callbacks run on their own thread. */
    private static void awaitCount(AtomicInteger counter, int expected) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        while (counter.get() < expected && System.nanoTime() < deadline) {
            sleep(5);
        }
        assertEquals(expected, counter.get());
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
