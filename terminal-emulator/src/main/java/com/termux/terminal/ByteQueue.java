package com.termux.terminal;

import java.util.ArrayDeque;

/** A circular byte buffer allowing one producer and one consumer thread. */
final class ByteQueue {

    private final byte[] mBuffer;
    /** Upper bound for bytes held by {@link #writeNonBlocking}, including its spill chunks. */
    private final long mMaxStoredBytes;
    private final ArrayDeque<byte[]> mPendingChunks = new ArrayDeque<>();
    private int mHead;
    private int mStoredBytes;
    private long mPendingBytes;
    private int mPendingHeadOffset;
    private boolean mOpen = true;

    public ByteQueue(int size) {
        this(size, Long.MAX_VALUE);
    }

    ByteQueue(int size, long maxStoredBytes) {
        mBuffer = new byte[size];
        mMaxStoredBytes = maxStoredBytes;
    }

    public synchronized void close() {
        mOpen = false;
        mPendingChunks.clear();
        mPendingBytes = 0;
        mPendingHeadOffset = 0;
        notify();
    }

    public synchronized int read(byte[] buffer, boolean block) {
        while (mStoredBytes == 0 && mPendingBytes == 0 && mOpen) {
            if (block) {
                try {
                    wait();
                } catch (InterruptedException e) {
                    // Ignore.
                }
            } else {
                return 0;
            }
        }
        if (!mOpen) return -1;

        int totalRead = 0;
        int bufferLength = mBuffer.length;
        boolean wasFull = bufferLength == mStoredBytes;
        int length = buffer.length;
        int offset = 0;
        while (length > 0 && mStoredBytes > 0) {
            int oneRun = Math.min(bufferLength - mHead, mStoredBytes);
            int bytesToCopy = Math.min(length, oneRun);
            System.arraycopy(mBuffer, mHead, buffer, offset, bytesToCopy);
            mHead += bytesToCopy;
            if (mHead >= bufferLength) mHead = 0;
            mStoredBytes -= bytesToCopy;
            length -= bytesToCopy;
            offset += bytesToCopy;
            totalRead += bytesToCopy;
        }
        while (length > 0 && !mPendingChunks.isEmpty()) {
            byte[] chunk = mPendingChunks.peekFirst();
            int bytesToCopy = Math.min(length, chunk.length - mPendingHeadOffset);
            System.arraycopy(chunk, mPendingHeadOffset, buffer, offset, bytesToCopy);
            mPendingHeadOffset += bytesToCopy;
            mPendingBytes -= bytesToCopy;
            if (mPendingHeadOffset == chunk.length) {
                mPendingChunks.removeFirst();
                mPendingHeadOffset = 0;
            }
            length -= bytesToCopy;
            offset += bytesToCopy;
            totalRead += bytesToCopy;
        }
        if (wasFull) notify();
        return totalRead;
    }

    private void writeToBuffer(byte[] buffer, int offset, int lengthToWrite) {
        final int bufferLength = mBuffer.length;
        while (lengthToWrite > 0) {
            int tail = mHead + mStoredBytes;
            int oneRun;
            if (tail >= bufferLength) {
                // Buffer: [.............]
                // ________________H_______T
                // =>
                // Buffer: [.............]
                // ___________T____H
                // onRun= _____----_
                tail = tail - bufferLength;
                oneRun = mHead - tail;
            } else {
                oneRun = bufferLength - tail;
            }
            int bytesToCopy = Math.min(oneRun, lengthToWrite);
            System.arraycopy(buffer, offset, mBuffer, tail, bytesToCopy);
            offset += bytesToCopy;
            lengthToWrite -= bytesToCopy;
            mStoredBytes += bytesToCopy;
        }
    }

    /**
     * Attempt to write the specified portion of the provided buffer to the queue.
     * <p/>
     * Returns whether the output was totally written, false if it was closed before.
     */
    public boolean write(byte[] buffer, int offset, int lengthToWrite) {
        if (lengthToWrite + offset > buffer.length) {
            throw new IllegalArgumentException("length + offset > buffer.length");
        } else if (lengthToWrite <= 0) {
            throw new IllegalArgumentException("length <= 0");
        }

        final int bufferLength = mBuffer.length;

        synchronized (this) {
            while (lengthToWrite > 0) {
                while (bufferLength == mStoredBytes && mOpen) {
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        // Ignore.
                    }
                }
                if (!mOpen) return false;
                final boolean wasEmpty = mStoredBytes == 0;
                int bytesToWriteBeforeWaiting = Math.min(lengthToWrite, bufferLength - mStoredBytes);
                lengthToWrite -= bytesToWriteBeforeWaiting;

                writeToBuffer(buffer, offset, bytesToWriteBeforeWaiting);
                offset += bytesToWriteBeforeWaiting;
                if (wasEmpty) notify();
            }
        }
        return true;
    }

    /**
     * Enqueue a write without ever waiting for the consumer. The whole write is accepted or, when
     * it would exceed the bounded backlog, rejected without changing already queued bytes. Returns
     * false when the queue is closed or the write was rejected.
     */
    public synchronized boolean writeNonBlocking(byte[] buffer, int offset, int lengthToWrite) {
        if (lengthToWrite + offset > buffer.length) {
            throw new IllegalArgumentException("length + offset > buffer.length");
        } else if (lengthToWrite <= 0) {
            throw new IllegalArgumentException("length <= 0");
        }
        if (!mOpen) return false;
        long storedBytes = (long) mStoredBytes + mPendingBytes;
        if (storedBytes + lengthToWrite > mMaxStoredBytes) return false;

        final int bufferLength = mBuffer.length;
        if (mPendingChunks.isEmpty() && lengthToWrite <= bufferLength - mStoredBytes) {
            writeToBuffer(buffer, offset, lengthToWrite);
            if (storedBytes == 0) notify();
            return true;
        }

        byte[] copy = new byte[lengthToWrite];
        System.arraycopy(buffer, offset, copy, 0, lengthToWrite);
        mPendingChunks.addLast(copy);
        mPendingBytes += lengthToWrite;
        if (storedBytes == 0) notify();
        return true;
    }
}
