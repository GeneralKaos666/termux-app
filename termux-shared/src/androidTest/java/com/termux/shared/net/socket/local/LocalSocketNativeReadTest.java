package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.os.ParcelFileDescriptor;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.termux.shared.jni.models.JniResult;

import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Instrumented tests for {@link LocalSocketManager#readNative}, which must never write past the
 * end of the Java byte array when a peer sends a message in multiple chunks.
 */
@RunWith(AndroidJUnit4.class)
public class LocalSocketNativeReadTest {

    private static final String LOG_TAG = "LocalSocketNativeReadTest";

    @BeforeClass
    public static void loadNativeLibrary() {
        System.loadLibrary("local-socket");
    }

    @Test
    public void partialChunkReadNeverWritesPastArray() throws Exception {
        final byte[] firstChunk = "12345".getBytes(StandardCharsets.UTF_8);
        final byte[] secondChunk = "6789abcd".getBytes(StandardCharsets.UTF_8);
        final byte[] expected = "123456789".getBytes(StandardCharsets.UTF_8);

        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
        ParcelFileDescriptor readEnd = pipe[0];
        ParcelFileDescriptor writeEnd = pipe[1];

        Thread writer = new Thread(() -> {
            try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeEnd)) {
                out.write(firstChunk);
                out.flush();
                Thread.sleep(300);
                out.write(secondChunk);
                out.flush();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "LocalSocketNativeReadTest-writer");

        try {
            writer.start();

            byte[] data = new byte[9];
            JniResult result = LocalSocketManager.read(LOG_TAG, readEnd.getFd(), data, 0);

            assertNotNull(result);
            assertEquals("Unexpected read error: " + result.errmsg, 0, result.retval);
            assertEquals(9, result.intData);
            assertArrayEquals(expected, data);

            writer.join(5000);
        } finally {
            readEnd.close();
        }
    }
}
