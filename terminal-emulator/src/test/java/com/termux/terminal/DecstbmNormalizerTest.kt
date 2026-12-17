package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class DecstbmNormalizerTest {

    private fun normalize(text: String, rows: Int = 40): String =
        normalizeInChunks(text, listOf(text), rows)

    private fun normalizeInChunks(text: String, chunks: List<String>, rows: Int = 40): String {
        val normalizer = DecstbmNormalizer()
        val output = ByteArrayOutputStream()
        for (chunk in chunks) {
            val input = chunk.toByteArray(StandardCharsets.UTF_8)
            val result = normalizer.process(input, input.size, rows)
            output.write(result, 0, normalizer.outputLength)
        }
        return String(output.toByteArray(), StandardCharsets.UTF_8)
    }

    @Test
    fun rewritesZeroMarginsToVtDefaults() {
        assertEquals("\u001B[1;39r", normalize("\u001B[0;39r"))
        assertEquals("\u001B[1;40r", normalize("\u001B[1;0r"))
        assertEquals("\u001B[1;40r", normalize("\u001B[0;0r"))
        assertEquals("\u001B[1r", normalize("\u001B[0r"))
        assertEquals("\u001B[1;39r", normalize("\u001B[;39r"))
        assertEquals("\u001B[1;40r", normalize("\u001B[0;r"))
        assertEquals("\u001B[1;40r", normalize("\u001B[00;0r"))
    }

    @Test
    fun leavesNonDecstbmAndAlreadyValidSequencesUnchanged() {
        val text = "\u001B[0;39H\u001B[0;39m\u001B[?0;39r\u001B[r\u001B[1;39r\u001B[0;39;1r\u001B[01;039r"
        assertEquals(text, normalize(text))
    }

    @Test
    fun controlStringPayloadsAreNotRewritten() {
        val text = "\u001B]0;build \u001B[0;5r\u0007after \u001B[0;5r" +
            "\u001BP payload \u001B[0;5r\u001B\\tail"
        val expected = "\u001B]0;build \u001B[0;5r\u0007after \u001B[1;5r" +
            "\u001BP payload \u001B[0;5r\u001B\\tail"
        assertEquals(expected, normalize(text))
    }

    @Test
    fun sequenceRewritesAcrossEveryByteBoundary() {
        val text = "a\u001B[0;5r\u001B[1;0rb"
        val expected = "a\u001B[1;5r\u001B[1;40rb"
        for (split in 1 until text.length) {
            assertEquals(
                "split at $split",
                expected,
                normalizeInChunks(text, listOf(text.substring(0, split), text.substring(split))),
            )
        }
    }

    @Test
    fun resetDropsAnIncompleteSequence() {
        val normalizer = DecstbmNormalizer()
        val before = "x\u001B[0;5".toByteArray(StandardCharsets.UTF_8)
        val first = normalizer.process(before, before.size, 40)
        assertEquals("x", String(first, 0, normalizer.outputLength, StandardCharsets.UTF_8))

        normalizer.reset()
        val after = "r".toByteArray(StandardCharsets.UTF_8)
        val second = normalizer.process(after, after.size, 40)
        assertEquals("r", String(second, 0, normalizer.outputLength, StandardCharsets.UTF_8))
    }

    @Test
    fun utf8ContinuationByteIsNotMistakenForCsi() {
        val text = "\u019B0;5r"
        assertEquals(text, normalize(text))
    }

    @Test
    fun overlongUnfinishedCsiIsPassedThroughUnchanged() {
        val text = "\u001B[" + "1;".repeat(40) + "r"
        assertEquals(text, normalize(text))
    }
}
