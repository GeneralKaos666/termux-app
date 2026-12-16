package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bounds and cache rules for decoded images, kept Android-free so JVM tests can drive them. */
class ImageBitmapCacheTest {

    @Test
    fun evictsTheLeastRecentlyUsedEntry() {
        val cache = ImageBitmapCache<Long, String>(maxEntries = 2, maxBytes = 100)
        cache.put(imageId = 1, version = 1, key = 1L, bytes = 10, value = "a")
        cache.put(imageId = 2, version = 1, key = 2L, bytes = 10, value = "b")
        assertEquals("a", cache.get(1L))
        cache.put(imageId = 3, version = 1, key = 3L, bytes = 10, value = "c")

        assertEquals("a", cache.get(1L))
        assertEquals(null, cache.get(2L))
    }

    @Test
    fun aNewVersionReplacesTheOldOne() {
        val cache = ImageBitmapCache<Long, String>(maxEntries = 8, maxBytes = 100)
        cache.put(imageId = 7, version = 1, key = 7L, bytes = 10, value = "old")
        cache.put(imageId = 7, version = 2, key = 8L, bytes = 10, value = "new")

        assertEquals("new", cache.get(8L))
        assertEquals(null, cache.get(7L))
        assertEquals(1, cache.size)
    }

    @Test
    fun byteBudgetEvictsEvenBelowTheEntryCap() {
        val cache = ImageBitmapCache<Long, String>(maxEntries = 8, maxBytes = 25)
        cache.put(imageId = 1, version = 1, key = 1L, bytes = 10, value = "a")
        cache.put(imageId = 2, version = 1, key = 2L, bytes = 10, value = "b")
        cache.put(imageId = 3, version = 1, key = 3L, bytes = 10, value = "c")

        assertEquals("b", cache.get(2L))
        assertEquals("c", cache.get(3L))
        assertEquals(null, cache.get(1L))
    }

    @Test
    fun framesOfTheSameVersionCoexist() {
        val cache = ImageBitmapCache<Long, String>(maxEntries = 8, maxBytes = 100)
        cache.put(imageId = 7, version = 1, key = 70L, bytes = 10, value = "frame0")
        cache.put(imageId = 7, version = 1, key = 71L, bytes = 10, value = "frame1")

        assertEquals("frame0", cache.get(70L))
        assertEquals("frame1", cache.get(71L))
        assertEquals(2, cache.size)
    }

    @Test
    fun hostileImageExtentsAreRejected() {
        assertFalse(canDecodeImage(Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE.toLong() * 4))
        assertFalse(canDecodeImage(-1, 10, 100))
        assertFalse(canDecodeImage(10, 10, 100))
        assertTrue(canDecodeImage(10, 10, 400))
        assertFalse("above the decoded-pixel budget", canDecodeImage(9000, 9000, 9000L * 9000 * 4))
    }

    @Test
    fun eightKFrameFitsThe150MiBAllowance() {
        val limit = 150L * 1024 * 1024
        // 7680 x 4320 ARGB_8888 = 132,710,400 bytes.
        assertTrue(canDecodeImage(7680, 4320, 132710400L, limit))
        // 9000 x 9000 ARGB_8888 = 324,000,000 bytes.
        assertFalse(canDecodeImage(9000, 9000, 324000000L, limit))
    }

    @Test
    fun frameIsAcceptedUpToTheExactAllowanceAndRejectedOnePixelAbove() {
        val limit = 100L * 1024 * 1024
        // 5120 x 5120 = 26,214,400 pixels = exactly 104,857,600 bytes.
        assertTrue(canDecodeImage(5120, 5120, 104857600L, limit))
        // 5121 x 5120 = 104,878,080 bytes.
        assertFalse(canDecodeImage(5121, 5120, 104878080L, limit))
    }

    @Test
    fun defaultCacheBudgetKeepsOneAllowanceSizedFrame() {
        val maxBytes = TerminalImageLimits.maxBytes
        val cache = ImageBitmapCache<Long, String>(maxEntries = 32)
        cache.put(imageId = 1, version = 1, key = 1L, bytes = maxBytes, value = "large")
        assertEquals("large", cache.get(1L))
        assertEquals(1, cache.size)
    }
}
