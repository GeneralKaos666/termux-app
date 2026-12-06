package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bounds and cache rules for decoded images, kept Android-free so JVM tests can drive them. */
class ImageBitmapCacheTest {

    @Test
    fun evictsTheLeastRecentlyUsedEntry() {
        val cache = ImageBitmapCache<String>(maxEntries = 2, maxBytes = 100)
        cache.put(1, 1L, 10, "a")
        cache.put(2, 2L, 10, "b")
        assertEquals("a", cache.get(1L))
        cache.put(3, 3L, 10, "c")

        assertEquals("a", cache.get(1L))
        assertEquals(null, cache.get(2L))
    }

    @Test
    fun aNewVersionReplacesTheOldOne() {
        val cache = ImageBitmapCache<String>(maxEntries = 8, maxBytes = 100)
        cache.put(7, 7L, 10, "old")
        cache.put(7, 8L, 10, "new")

        assertEquals("new", cache.get(8L))
        assertEquals(null, cache.get(7L))
        assertEquals(1, cache.size)
    }

    @Test
    fun byteBudgetEvictsEvenBelowTheEntryCap() {
        val cache = ImageBitmapCache<String>(maxEntries = 8, maxBytes = 25)
        cache.put(1, 1L, 10, "a")
        cache.put(2, 2L, 10, "b")
        cache.put(3, 3L, 10, "c")

        assertEquals("b", cache.get(2L))
        assertEquals("c", cache.get(3L))
        assertEquals(null, cache.get(1L))
    }

    @Test
    fun hostileImageExtentsAreRejected() {
        assertFalse(canDecodeImage(Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE.toLong() * 4))
        assertFalse(canDecodeImage(-1, 10, 100))
        assertFalse(canDecodeImage(10, 10, 100))
        assertTrue(canDecodeImage(10, 10, 400))
        assertFalse("above the decoded-pixel budget", canDecodeImage(9000, 9000, 9000L * 9000 * 4))
    }
}
