package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.ContextWrapper;

import com.termux.shared.errors.Error;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * JVM tests for the running state reported by {@link LocalSocketManager}.
 *
 * The native library cannot be loaded in a JVM test, so {@link LocalSocketManager#localSocketLibraryLoaded}
 * is preset to skip the load and reach {@link LocalServerSocket#start()}. That start is then made to
 * fail without the native library by setting an invalid backlog on the run config, which
 * {@link LocalServerSocket#start()} rejects before any JNI call.
 */
public class LocalSocketManagerStateTest {

    private static final String ABSTRACT_PATH = "\0local-socket-manager-state-test";

    private boolean mPreviousLibraryLoaded;

    @Before
    public void setUp() {
        mPreviousLibraryLoaded = LocalSocketManager.localSocketLibraryLoaded;
        LocalSocketManager.localSocketLibraryLoaded = true;
    }

    @After
    public void tearDown() {
        LocalSocketManager.localSocketLibraryLoaded = mPreviousLibraryLoaded;
    }

    @Test
    public void failedStartLeavesManagerStopped() {
        LocalSocketRunConfig runConfig = new LocalSocketRunConfig("LocalSocketManagerStateTest",
            ABSTRACT_PATH,
            new LocalSocketManagerClientBase() {
                @Override
                protected String getLogTag() {
                    return "LocalSocketManagerStateTest";
                }
            });
        // A non-positive backlog is rejected by LocalServerSocket.start() before the server socket
        // is created, so the start fails deterministically in a JVM.
        runConfig.setBacklog(0);

        LocalSocketManager manager = new LocalSocketManager(new ContextWrapper(null), runConfig);
        assertFalse(manager.isRunning());

        Error error = manager.start();

        assertNotNull(error);
        assertFalse(manager.isRunning());
    }
}
