package com.termux.app.domain.sessions

import java.util.IdentityHashMap

/**
 * Assigns stable ids to session objects by identity.
 *
 * Ids start at 1 and are never reused, even after a key is no longer requested.
 */
class SessionIdAllocator {
    private val ids = IdentityHashMap<Any, Int>()
    private var nextId = 0

    fun idFor(key: Any): Int = ids.getOrPut(key) { ++nextId }

    /** Drops a closed session so its emulator buffers are not retained by the allocator. */
    fun forget(key: Any): Int? = ids.remove(key)

    fun clear() {
        ids.clear()
    }
}
