package com.termux.app.data.appearance

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class BackgroundImageStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store(maxBytes: Long = BackgroundImageStore.MAX_BYTES) =
        BackgroundImageStore(temp.root, maxBytes = maxBytes)

    @Test
    fun `copies the picture into the background file`() {
        val path = store().copyFrom(ByteArrayInputStream("image".toByteArray()))

        assertArrayEquals("image".toByteArray(), File(path!!).readBytes())
        val leftovers = temp.root.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
        assertTrue("temp files must not survive: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun `a second copy replaces the first`() {
        val first = store().copyFrom(ByteArrayInputStream("one".toByteArray()))!!
        val second = store().copyFrom(ByteArrayInputStream("two".toByteArray()))!!

        assertTrue(first == second)
        assertArrayEquals("two".toByteArray(), File(second).readBytes())
    }

    @Test
    fun `a failed read keeps the previous picture`() {
        val store = store()
        store.copyFrom(ByteArrayInputStream("old".toByteArray()))
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("boom")
        }

        assertNull(store.copyFrom(failing))
        assertArrayEquals("old".toByteArray(), File(temp.root, "terminal_background.jpg").readBytes())
    }

    @Test
    fun `an oversized picture is refused and keeps the previous one`() {
        val store = store(maxBytes = 4)
        store.copyFrom(ByteArrayInputStream("old".toByteArray()))

        assertNull(store.copyFrom(ByteArrayInputStream("too large".toByteArray())))
        assertArrayEquals("old".toByteArray(), File(temp.root, "terminal_background.jpg").readBytes())
    }

    @Test
    fun `an undecodable picture is refused and keeps the previous one`() {
        val store = store()
        store.copyFrom(ByteArrayInputStream("old".toByteArray()))

        assertNull(store.copyFrom(ByteArrayInputStream("not an image".toByteArray())) { false })
        assertArrayEquals("old".toByteArray(), File(temp.root, "terminal_background.jpg").readBytes())
    }

    @Test
    fun `removing the picture deletes the file`() {
        val path = store().copyFrom(ByteArrayInputStream("image".toByteArray()))!!

        assertTrue(store().remove(path))
        assertFalse(File(path).exists())
    }
}
