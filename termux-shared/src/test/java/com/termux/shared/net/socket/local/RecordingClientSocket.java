package com.termux.shared.net.socket.local;

import androidx.annotation.NonNull;

import com.termux.shared.errors.Error;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link LocalClientSocket} whose outgoing payloads are recorded instead of being written to the
 * native socket, so JVM tests can assert on the frames a server sends to its client.
 */
public class RecordingClientSocket extends LocalClientSocket {

    /** Every payload passed to {@link #sendDataToOutputStream} in order. */
    @NonNull
    public final List<String> sent = new ArrayList<>();

    public RecordingClientSocket(@NonNull LocalSocketManager localSocketManager, int fd) {
        this(localSocketManager, fd, new PeerCred());
    }

    public RecordingClientSocket(@NonNull LocalSocketManager localSocketManager, int fd,
                          @NonNull PeerCred peerCred) {
        super(localSocketManager, fd, peerCred);
    }

    @Override
    public Error sendDataToOutputStream(@NonNull String data, boolean closeStreamOnFinish) {
        sent.add(data);
        return null;
    }

}
