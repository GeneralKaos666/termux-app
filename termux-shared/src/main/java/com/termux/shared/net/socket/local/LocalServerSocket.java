package com.termux.shared.net.socket.local;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.shared.errors.Error;
import com.termux.shared.file.FileUtils;
import com.termux.shared.jni.models.JniResult;
import com.termux.shared.logger.Logger;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** The server socket for {@link LocalSocketManager}. */
public class LocalServerSocket implements Closeable {

    public static final String LOG_TAG = "LocalServerSocket";

    /** The {@link LocalSocketManager} instance for the local socket. */
    @NonNull protected final LocalSocketManager mLocalSocketManager;

    /** The {@link LocalSocketRunConfig} containing run config for the {@link LocalServerSocket}. */
    @NonNull protected final LocalSocketRunConfig mLocalSocketRunConfig;

    /** The {@link ILocalSocketManager} client for the {@link LocalSocketManager}. */
    @NonNull protected final ILocalSocketManager mLocalSocketManagerClient;

    /**
     * The {@link ClientSocketListener} {@link Thread} for the {@link LocalServerSocket}, or
     * {@code null} if no listener is running. A {@link Thread} is single-use, so {@link #stop()}
     * drops it once it has been signalled and the next {@link #start()} creates a fresh one.
     */
    @Nullable protected Thread mClientSocketListener;

    /** The native socket calls this class makes; a test replaces them. */
    interface SocketOps {
        @Nullable JniResult createServerSocket(String logTitle, byte[] path, int backlog);
        @Nullable JniResult accept(String logTitle, int fd);
        @Nullable JniResult getPeerCred(String logTitle, int clientFD, PeerCred peerCred);
        @Nullable JniResult closeSocket(String logTitle, int fd);
        @Nullable JniResult shutdown(String logTitle, int fd);
    }

    /** The production {@link SocketOps} that delegates to {@link LocalSocketManager}. */
    static final SocketOps DEFAULT_SOCKET_OPS = new SocketOps() {
        @Nullable
        @Override
        public JniResult createServerSocket(String logTitle, byte[] path, int backlog) {
            return LocalSocketManager.createServerSocket(logTitle, path, backlog);
        }

        @Nullable
        @Override
        public JniResult accept(String logTitle, int fd) {
            return LocalSocketManager.accept(logTitle, fd);
        }

        @Nullable
        @Override
        public JniResult getPeerCred(String logTitle, int clientFD, PeerCred peerCred) {
            return LocalSocketManager.getPeerCred(logTitle, clientFD, peerCred);
        }

        @Nullable
        @Override
        public JniResult closeSocket(String logTitle, int fd) {
            return LocalSocketManager.closeSocket(logTitle, fd);
        }

        @Nullable
        @Override
        public JniResult shutdown(String logTitle, int fd) {
            return LocalSocketManager.shutdown(logTitle, fd);
        }
    };

    /** The {@link SocketOps} used by {@link #accept()}. */
    @NonNull SocketOps mSocketOps = DEFAULT_SOCKET_OPS;

    /**
     * The backoff base, in milliseconds, applied after the first failed {@link #accept()}. A test
     * sets it to 0 so that the retry loop does not slow the suite down.
     */
    long mBackoffBaseMillis = ACCEPT_BACKOFF_BASE_MILLIS;

    /**
     * The required permissions for server socket file parent directory.
     * Creation of a new socket will fail if the server starter app process does not have
     * write and search (execute) permission on the directory in which the socket is created.
     */
    public static final String SERVER_SOCKET_PARENT_DIRECTORY_PERMISSIONS = "rwx"; // Default: "rwx"

    /** The number of consecutive {@link #accept()} failures after which the accept loop gives up. */
    static final int MAX_CONSECUTIVE_ACCEPT_FAILURES = 10;

    /** The backoff, in milliseconds, applied after the first failed {@link #accept()}. */
    static final int ACCEPT_BACKOFF_BASE_MILLIS = 50;

    /** How long {@link #stop()} waits for the accept loop to finish its finally block. */
    static final long LISTENER_STOP_JOIN_TIMEOUT_MS = 1000L;

    /** The maximum backoff, in milliseconds, applied after a failed {@link #accept()}. */
    static final int ACCEPT_BACKOFF_MAX_MILLIS = 500;

    // errno values for accept failures that will never succeed on a retry. The values are from bionic.
    static final int ERRNO_EBADF = 9;
    static final int ERRNO_EFAULT = 14;
    static final int ERRNO_ENOTSOCK = 88;

    /**
     * Create an new instance of {@link LocalServerSocket}.
     *
     * @param localSocketManager The {@link #mLocalSocketManager} value.
     */
    protected LocalServerSocket(@NonNull LocalSocketManager localSocketManager) {
        mLocalSocketManager = localSocketManager;
        mLocalSocketRunConfig = localSocketManager.getLocalSocketRunConfig();
        mLocalSocketManagerClient = mLocalSocketRunConfig.getLocalSocketManagerClient();
    }

    /** Replace the native socket calls used by {@link #accept()}. Package-private for tests. */
    void setSocketOps(@NonNull SocketOps socketOps) {
        mSocketOps = socketOps;
    }

    /**
     * Whether {@code errno} is a fatal {@link #accept()} failure that must stop the accept loop
     * instead of being retried. A bad, non-socket or unmapped file descriptor will not recover.
     *
     * @param errno The errno of the failed accept call, or 0 if it was not set.
     * @return Returns {@code true} if the accept loop must stop.
     */
    static boolean isFatalAcceptErrno(int errno) {
        return errno == ERRNO_EBADF || errno == ERRNO_EFAULT || errno == ERRNO_ENOTSOCK;
    }

    /**
     * The backoff, in milliseconds, to wait before retrying a failed {@link #accept()}. The wait
     * grows linearly with the consecutive failure count and is capped at
     * {@link #ACCEPT_BACKOFF_MAX_MILLIS} so that a persistent transient failure does not spin.
     *
     * @param consecutiveFailures The number of consecutive failures, at least 1.
     * @return Returns the backoff in milliseconds.
     */
    static int backoffMillis(int consecutiveFailures) {
        return backoffMillis(ACCEPT_BACKOFF_BASE_MILLIS, consecutiveFailures);
    }

    /**
     * The backoff for a given base. The base is an instance field so a test can set it to 0 while
     * the production default stays {@link #ACCEPT_BACKOFF_BASE_MILLIS}.
     */
    static int backoffMillis(long baseMillis, int consecutiveFailures) {
        int failures = Math.max(consecutiveFailures, 1);
        long millis = baseMillis * failures;
        return (int) Math.min(millis, ACCEPT_BACKOFF_MAX_MILLIS);
    }

    /**
     * Sleep for the accept backoff. An interrupt means the server is stopping, so the caller must
     * return instead of retrying.
     *
     * @param consecutiveFailures The number of consecutive failures, at least 1.
     * @return Returns {@code true} if the caller should retry, or {@code false} if it was
     *         interrupted, in which case the interrupt flag has been restored.
     */
    private boolean sleepBeforeAcceptRetry(int consecutiveFailures) {
        try {
            Thread.sleep(backoffMillis(mBackoffBaseMillis, consecutiveFailures));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Whether a {@link Throwable} is a normal way for the client socket listener to end. Only an
     * interrupt is normal, since {@link #stop()} interrupts the listener.
     */
    static boolean isNormalListenerExit(@NonNull Throwable t) {
        return t instanceof InterruptedException;
    }

    /** Start server by creating server socket. */
    public synchronized Error start() {
        Logger.logDebug(LOG_TAG, "start");

        // A Thread is single-use, so a second start cannot be honoured. Report a real error instead
        // of the null success that the swallowed listener start exception used to produce.
        if (mClientSocketListener != null) {
            return logAndReturnListenerError(
                LocalSocketErrno.ERRNO_CLIENT_SOCKET_LISTENER_FAILED_WITH_EXCEPTION.getError(
                    mLocalSocketRunConfig.getTitle(),
                    "The client socket listener Thread has already been started for the server."));
        }

        String path = mLocalSocketRunConfig.getPath();
        if (path == null || path.isEmpty()) {
            return LocalSocketErrno.ERRNO_SERVER_SOCKET_PATH_NULL_OR_EMPTY.getError(mLocalSocketRunConfig.getTitle());
        }
        if (!mLocalSocketRunConfig.isAbstractNamespaceSocket()) {
            path = FileUtils.getCanonicalPath(path, null);
        }

        // On Linux, sun_path is 108 bytes (UNIX_PATH_MAX) in size, so do an early check here to
        // prevent useless parent directory creation since createServerSocket() call will fail since
        // there is a native check as well.
        if (path.getBytes(StandardCharsets.UTF_8).length > 108) {
            return LocalSocketErrno.ERRNO_SERVER_SOCKET_PATH_TOO_LONG.getError(mLocalSocketRunConfig.getTitle(), path);
        }

        int backlog = mLocalSocketRunConfig.getBacklog();
        if (backlog <= 0) {
            return LocalSocketErrno.ERRNO_SERVER_SOCKET_BACKLOG_INVALID.getError(mLocalSocketRunConfig.getTitle(), backlog);
        }

        Error error;

        // If server socket is not in abstract namespace
        if (!mLocalSocketRunConfig.isAbstractNamespaceSocket()) {
            if (!path.startsWith("/"))
                return LocalSocketErrno.ERRNO_SERVER_SOCKET_PATH_NOT_ABSOLUTE.getError(mLocalSocketRunConfig.getTitle(), path);

            // Create the server socket file parent directory and set SERVER_SOCKET_PARENT_DIRECTORY_PERMISSIONS if missing
            String socketParentPath = new File(path).getParent();
            error = FileUtils.validateDirectoryFileExistenceAndPermissions(mLocalSocketRunConfig.getTitle() + " server socket file parent",
                socketParentPath,
                null, true,
                SERVER_SOCKET_PARENT_DIRECTORY_PERMISSIONS, true, true,
                false, false);
            if (error != null)
                return error;


            // Delete the server socket file to stop any existing servers and for bind() to succeed
            error = deleteServerSocketFile();
            if (error != null)
                return error;
        }

        // Create the server socket
        JniResult result = mSocketOps.createServerSocket(mLocalSocketRunConfig.getLogTitle() + " (server)",
            path.getBytes(StandardCharsets.UTF_8), backlog);
        if (result == null || result.retval != 0) {
            return LocalSocketErrno.ERRNO_CREATE_SERVER_SOCKET_FAILED.getError(mLocalSocketRunConfig.getTitle(), JniResult.getErrorString(result));
        }

        int fd = result.intData;
        if (fd < 0) {
            return LocalSocketErrno.ERRNO_SERVER_SOCKET_FD_INVALID.getError(fd, mLocalSocketRunConfig.getTitle());
        }

        // Update fd to signify that server socket has been created successfully
        mLocalSocketRunConfig.setFD(fd);

        mClientSocketListener = new Thread(new ClientSocketListener());
        mClientSocketListener.setUncaughtExceptionHandler(mLocalSocketManager.getLocalSocketManagerClientThreadUEH());

        try {
            // Start listening to server clients
            mClientSocketListener.start();
        } catch (Throwable t) {
            // A listener that never started must not leave the created server socket behind, and
            // the failure must be reported as an Error instead of being swallowed.
            mClientSocketListener = null;
            closeServerSocket(false);
            return logAndReturnListenerError(
                LocalSocketErrno.ERRNO_CLIENT_SOCKET_LISTENER_FAILED_WITH_EXCEPTION.getError(t, mLocalSocketRunConfig.getTitle(), t.getMessage()));
        }

        return null;
    }

    /** Stop server. */
    public Error stop() {
        Logger.logDebug(LOG_TAG, "stop");

        Thread clientSocketListener;
        Error error;
        synchronized (this) {
            clientSocketListener = mClientSocketListener;
            if (clientSocketListener != null) {
                try {
                    // Shut the fd down before interrupting: interrupt() cannot break a native accept(),
                    // and close() does not reliably wake it either, but shutdown(SHUT_RDWR) does.
                    int fd = mLocalSocketRunConfig.getFD();
                    if (fd >= 0)
                        mSocketOps.shutdown(mLocalSocketRunConfig.getLogTitle() + " (server)", fd);
                    clientSocketListener.interrupt();
                } catch (Throwable t) {
                    if (!isNormalListenerExit(t))
                        logListenerError(t, "mClientSocketListener interrupt failed");
                }
            }

            error = closeServerSocket(false);
            if (error == null) error = deleteServerSocketFile();

            // The listener Thread is single-use, so drop the reference once it has been signalled. A
            // later start() then creates a fresh listener instead of failing with "already started".
            mClientSocketListener = null;
        }

        // Join outside the monitor: the listener's finally block calls synchronized close(), which
        // would otherwise deadlock against this thread for the full timeout.
        if (clientSocketListener != null) {
            try {
                clientSocketListener.join(LISTENER_STOP_JOIN_TIMEOUT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        if (error != null)
            return error;

        return null;
    }

    /** Close server socket. */
    public synchronized Error closeServerSocket(boolean logErrorMessage) {
        Logger.logDebug(LOG_TAG, "closeServerSocket");

        try {
            close();
        } catch (IOException e) {
            Error error = LocalSocketErrno.ERRNO_CLOSE_SERVER_SOCKET_FAILED_WITH_EXCEPTION.getError(e, mLocalSocketRunConfig.getTitle(), e.getMessage());
            if (logErrorMessage)
                Logger.logErrorExtended(LOG_TAG, error.getErrorLogString());
            return error;
        }

        return null;
    }

    /** Implementation for {@link Closeable#close()} to close server socket. */
    @Override
    public synchronized void close() throws IOException {
        Logger.logDebug(LOG_TAG, "close");

        int fd = mLocalSocketRunConfig.getFD();

        if (fd >= 0) {
            // Clear the fd before the native close. A listener blocked in accept() then sees the
            // server as stopped even if the close makes accept() surface EBADF, so that normal
            // shutdown does not log or report a bogus accept failure.
            mLocalSocketRunConfig.setFD(-1);
            JniResult result = mSocketOps.closeSocket(mLocalSocketRunConfig.getLogTitle() + " (server)", fd);
            if (result == null || result.retval != 0) {
                // Restore the fd so that the caller can see which socket failed to close.
                mLocalSocketRunConfig.setFD(fd);
                throw new IOException(JniResult.getErrorString(result));
            }
        }
    }

    /**
     * Delete server socket file if not an abstract namespace socket. This will cause any existing
     * running server to stop.
     */
    private Error deleteServerSocketFile() {
        if (!mLocalSocketRunConfig.isAbstractNamespaceSocket())
            return FileUtils.deleteSocketFile(mLocalSocketRunConfig.getTitle() + " server socket file", mLocalSocketRunConfig.getPath(), true);
        else
            return null;
    }

    /** Log a listener failure through the logger and report it to the client once. */
    private void logListenerError(@NonNull Throwable t, @NonNull String message) {
        Error error = LocalSocketErrno.ERRNO_CLIENT_SOCKET_LISTENER_FAILED_WITH_EXCEPTION.getError(t,
            mLocalSocketRunConfig.getTitle(), t.getMessage());
        Logger.logStackTraceWithMessage(LOG_TAG, message, t);
        Logger.logErrorExtended(LOG_TAG, error.getErrorLogString());
        mLocalSocketManager.onError(error);
    }

    /** Log {@code error} and return it so that {@link #start()} can fail without swallowing it. */
    @NonNull
    private Error logAndReturnListenerError(@NonNull Error error) {
        Logger.logErrorExtended(LOG_TAG, error.getErrorLogString());
        return error;
    }

    /**
     * Record a failed {@link #accept()} attempt.
     *
     * @param error The error to report if the loop must stop.
     * @param errno The errno of the failed call, or 0 if it was not set.
     * @param consecutiveFailures The number of consecutive failures including this one.
     * @return Returns {@code true} if the caller should back off and retry, or {@code false} if it
     *         must return {@code null}, in which case {@code error} has been reported once.
     */
    private boolean shouldRetryAccept(@NonNull Error error, int errno, int consecutiveFailures) {
        if (isFatalAcceptErrno(errno) || consecutiveFailures >= MAX_CONSECUTIVE_ACCEPT_FAILURES) {
            // Report once instead of once per pass, since each report starts a new client thread.
            Logger.logErrorExtended(LOG_TAG, error.getErrorLogString());
            mLocalSocketManager.onError(error);
            return false;
        }

        Logger.logWarn(LOG_TAG, "Retrying " + mLocalSocketRunConfig.getTitle() + " server accept, attempt " +
            consecutiveFailures + " of " + MAX_CONSECUTIVE_ACCEPT_FAILURES + ".\n" + error.getErrorLogString());
        return true;
    }

    /** Listen and accept new {@link LocalClientSocket}. */
    public LocalClientSocket accept() {
        Logger.logVerbose(LOG_TAG, "accept");

        int consecutiveFailures = 0;
        while (true) {
            // If server socket closed
            int fd = mLocalSocketRunConfig.getFD();
            if (fd < 0) {
                return null;
            }

            JniResult result = mSocketOps.accept(mLocalSocketRunConfig.getLogTitle() + " (client)", fd);
            if (result == null || result.retval != 0) {
                // stop() closed the fd under a blocked accept(); that is a normal shutdown, not a failure.
                if (mLocalSocketRunConfig.getFD() < 0) return null;
                Error error = LocalSocketErrno.ERRNO_ACCEPT_CLIENT_SOCKET_FAILED.getError(
                    mLocalSocketRunConfig.getTitle(), JniResult.getErrorString(result));
                if (!shouldRetryAccept(error, result == null ? 0 : result.errno, ++consecutiveFailures)) return null;
                if (!sleepBeforeAcceptRetry(consecutiveFailures)) return null;
                continue;
            }

            int clientFD = result.intData;
            if (clientFD < 0) {
                Error error = LocalSocketErrno.ERRNO_CLIENT_SOCKET_FD_INVALID.getError(clientFD, mLocalSocketRunConfig.getTitle());
                if (!shouldRetryAccept(error, 0, ++consecutiveFailures)) return null;
                if (!sleepBeforeAcceptRetry(consecutiveFailures)) return null;
                continue;
            }

            // The server fd is healthy, so earlier transient failures no longer count. The reset
            // happens before the peer checks so that a rejected peer does not consume the budget.
            consecutiveFailures = 0;

            PeerCred peerCred = new PeerCred();
            result = mSocketOps.getPeerCred(mLocalSocketRunConfig.getLogTitle() + " (client)", clientFD, peerCred);
            if (result == null || result.retval != 0) {
                mSocketOps.closeSocket(mLocalSocketRunConfig.getLogTitle() + " (client)", clientFD);
                Error error = LocalSocketErrno.ERRNO_GET_CLIENT_SOCKET_PEER_UID_FAILED.getError(mLocalSocketRunConfig.getTitle(), JniResult.getErrorString(result));
                if (!shouldRetryAccept(error, result == null ? 0 : result.errno, ++consecutiveFailures)) return null;
                if (!sleepBeforeAcceptRetry(consecutiveFailures)) return null;
                continue;
            }

            int peerUid = peerCred.uid;
            if (peerUid < 0) {
                mSocketOps.closeSocket(mLocalSocketRunConfig.getLogTitle() + " (client)", clientFD);
                Error error = LocalSocketErrno.ERRNO_CLIENT_SOCKET_PEER_UID_INVALID.getError(peerUid, mLocalSocketRunConfig.getTitle());
                if (!shouldRetryAccept(error, 0, ++consecutiveFailures)) return null;
                if (!sleepBeforeAcceptRetry(consecutiveFailures)) return null;
                continue;
            }

            LocalClientSocket clientSocket = new LocalClientSocket(mLocalSocketManager, clientFD, peerCred);
            Logger.logVerbose(LOG_TAG, "Client socket accept for \"" + mLocalSocketRunConfig.getTitle() + "\" server\n" + clientSocket.getLogString());

            // Only allow connection if the peer has the same uid as server app's user id or root user id
            if (peerUid != mLocalSocketManager.getContext().getApplicationInfo().uid && peerUid != 0) {
                mLocalSocketManager.onDisallowedClientConnected(clientSocket,
                    LocalSocketErrno.ERRNO_CLIENT_SOCKET_PEER_UID_DISALLOWED.getError(clientSocket.getPeerCred().getMinimalString(),
                        mLocalSocketManager.getLocalSocketRunConfig().getTitle()));
                clientSocket.closeClientSocket(true);
                continue;
            }

            return clientSocket;
        }
    }




    /** The {@link LocalClientSocket} listener {@link java.lang.Runnable} for {@link LocalServerSocket}. */
    protected class ClientSocketListener implements Runnable {

        @Override
        public void run() {
            try {
                Logger.logVerbose(LOG_TAG, "ClientSocketListener start");

                while (!Thread.currentThread().isInterrupted()) {
                    LocalClientSocket clientSocket = null;
                    try {
                        // Listen for new client socket connections
                        clientSocket = null;
                        clientSocket = accept();
                        // If server socket is closed, then stop listener thread.
                        if (clientSocket == null)
                            break;

                        Error error;

                        error = clientSocket.setReadTimeout();
                        if (error != null) {
                            mLocalSocketManager.onError(clientSocket, error);
                            clientSocket.closeClientSocket(true);
                            continue;
                        }

                        error = clientSocket.setWriteTimeout();
                        if (error != null) {
                            mLocalSocketManager.onError(clientSocket, error);
                            clientSocket.closeClientSocket(true);
                            continue;
                        }

                        // Start new thread for client logic and pass control to ILocalSocketManager implementation
                        mLocalSocketManager.onClientAccepted(clientSocket);
                    } catch (Throwable t) {
                        mLocalSocketManager.onError(clientSocket,
                            LocalSocketErrno.ERRNO_CLIENT_SOCKET_LISTENER_FAILED_WITH_EXCEPTION.getError(t, mLocalSocketRunConfig.getTitle(), t.getMessage()));
                        if (clientSocket != null)
                            clientSocket.closeClientSocket(true);
                    }
                }
            } catch (Throwable t) {
                if (!isNormalListenerExit(t)) {
                    logListenerError(t, "ClientSocketListener failed");
                }
            } finally {
                try {
                    close();
                } catch (Throwable t) {
                    if (!isNormalListenerExit(t)) {
                        logListenerError(t, "ClientSocketListener close failed");
                    }
                }
            }

            Logger.logVerbose(LOG_TAG, "ClientSocketListener end");
        }

    }

}
