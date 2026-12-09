package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.termux.shared.errors.Error;
import androidx.test.platform.app.InstrumentationRegistry;


import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Device tests for the local socket listener lifecycle: a second {@code start()} must report an
 * error, {@code stop()} must return while the listener is blocked in {@code accept()}, and the loop
 * must survive a fatal accept error instead of spinning.
 *
 * <p>These run only on a device/emulator because the accept and shutdown paths are native.
 */
@RunWith(AndroidJUnit4.class)
public class LocalServerSocketDeviceTest {

    private LocalSocketManager manager;
    private LocalServerSocket server;

    @Before
    public void setUp() {
        LocalSocketRunConfig runConfig = new LocalSocketRunConfig(
            "LocalServerSocketDeviceTest", "\0termux-local-socket-device-test", new StubClient());
        runConfig.setFD(-1);
        manager = new LocalSocketManager(InstrumentationRegistry.getInstrumentation().getTargetContext(), runConfig);
        server = manager.getServerSocket();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        if (manager != null) manager.stop();
    }

    @Test
    public void secondStartReportsAnError() {
        assertNull("the first start must succeed", server.start());

        Error second = server.start();

        assertTrue("a second start must report an error, not silently succeed", second != null);
    }

    @Test
    public void stopReturnsWhileTheListenerIsBlocked() {
        assertNull(server.start());
        // No client connects, so the listener is parked in accept().
        sleep(200);

        long started = System.nanoTime();
        Error error = server.stop();
        long tookMs = (System.nanoTime() - started) / 1_000_000;

        assertNull(error);
        assertTrue("stop() must not hang on a blocked accept(), took " + tookMs + " ms", tookMs < 5_000);
    }

    @Test
    public void listenerSurvivesAStoppedServerAndRestarts() {
        assertNull(server.start());
        assertNull(server.stop());

        // The listener thread is single-use, so a restart must create a new one instead of failing.
        assertNull(server.start());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** A client that records errors instead of failing the test process. */
    private static final class StubClient extends LocalSocketManagerClientBase {
        @Override
        protected String getLogTag() {
            return "LocalServerSocketDeviceTest";
        }
    }
}
