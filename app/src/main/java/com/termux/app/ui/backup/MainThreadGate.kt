package com.termux.app.ui.backup

import android.os.Handler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Runs [block] on [handler]'s thread and waits up to [timeoutMs] for it.
 *
 * A result produced after the wait gave up is handed to [discard], so a caller that reports failure
 * cannot leak a resource the runnable created on the way out.
 */
internal object MainThreadGate {

    fun <T> run(
        handler: Handler,
        timeoutMs: Long,
        block: () -> T?,
        discard: (T) -> Unit,
    ): T? {
        val latch = CountDownLatch(1)
        val created = AtomicReference<T?>()
        val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)

        val posted = handler.post {
            if (timedOut.get()) {
                latch.countDown()
                return@post
            }
            try {
                created.set(block())
            } finally {
                latch.countDown()
            }
        }
        // A looper that is quitting rejects the runnable; without this the caller would sit out the
        // whole timeout for a turn that can never run.
        if (!posted) return null

        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            timedOut.set(true)
            // The main looper runs runnables in order, so this cleanup still sees a value the
            // creating runnable produced after the timeout.
            handler.post { created.get()?.let(discard) }
            return null
        }
        return created.get()
    }
}
