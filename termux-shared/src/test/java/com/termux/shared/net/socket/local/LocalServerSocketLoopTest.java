package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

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

    /** Replaces the native calls and records the order in which the loop makes them. */
    private static final class FakeSocketOps implements LocalServerSocket.SocketOps {
        /** The results to return from {@link #accept}, consumed in order. */
        final List<JniResult> acceptResults = new ArrayList<>();
        /** Every call made by the loop, in order, as {@code name:fd}. */
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        int acceptCalls;
        int getPeerCredCalls;

        @Override
        public JniResult accept(String logTitle, int fd) {
            calls.add("accept:" + fd);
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
        public JniResult closeSocket(String logTitle, int fd) {
            calls.add("closeSocket:" + fd);
            return new JniResult(0, 0, null);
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
