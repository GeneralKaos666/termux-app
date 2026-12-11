package com.termux.app.data.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackgroundGalleryStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `add copies an image and lists it most recent first`() {
        val store = BackgroundGalleryStore(File(temp.root, "gallery"))
        val first = image("first.jpg")
        val second = image("second.jpg")
        assertTrue(store.add(first) != null)
        assertTrue(store.add(second) != null)
        val entries = store.list()
        assertEquals(2, entries.size)
        assertTrue(entries.first().readText().contains("second"))
    }

    @Test
    fun `gallery caps at eight entries and removes the oldest`() {
        val store = BackgroundGalleryStore(File(temp.root, "gallery"))
        repeat(10) { index ->
            assertTrue(store.add(image("image-$index.jpg")) != null)
        }
        val entries = store.list()
        assertEquals(8, entries.size)
        assertFalse(entries.any { it.readText().contains("image-0") })
        assertFalse(entries.any { it.readText().contains("image-1") })
    }

    @Test
    fun `missing files are pruned on read`() {
        val store = BackgroundGalleryStore(File(temp.root, "gallery"))
        val added = store.add(image("gone.jpg"))!!
        added.delete()
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun `remove deletes the file and its list entry`() {
        val store = BackgroundGalleryStore(File(temp.root, "gallery"))
        val added = store.add(image("remove.jpg"))!!
        assertTrue(store.remove(added))
        assertFalse(added.exists())
        assertTrue(store.list().isEmpty())
    }

    private fun image(name: String): File = temp.newFile(name).apply { writeText(name) }
}
