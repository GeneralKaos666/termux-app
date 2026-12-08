package com.termux.shared.net.socket.local;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.StringReader;

public class LocalClientSocketReadTest {

    @Test
    public void readDoesNotStopAtNul() throws Exception {
        StringBuilder data = new StringBuilder();
        int read = LocalClientSocket.readUntilEofOrCap(new StringReader("a\u0000b"), data, 1024);
        assertEquals(3, read);
        assertEquals("a\u0000b", data.toString());
    }

    @Test
    public void readIsCapped() throws Exception {
        StringBuilder data = new StringBuilder();
        int read = LocalClientSocket.readUntilEofOrCap(new StringReader("x".repeat(100)), data, 10);
        assertEquals(11, read); // 10 accepted chars plus the overflow probe
        assertEquals(10, data.length());
    }

    @Test
    public void exactCapIsNotOverflow() throws Exception {
        StringBuilder data = new StringBuilder();
        int read = LocalClientSocket.readUntilEofOrCap(new StringReader("x".repeat(10)), data, 10);
        assertEquals(10, read);
        assertEquals(10, data.length());
    }
}
