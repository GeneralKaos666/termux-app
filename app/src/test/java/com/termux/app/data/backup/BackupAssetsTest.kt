package com.termux.app.data.backup

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupAssetsTest {

    private val assets = RuntimeEnvironment.getApplication().assets

    private fun readText(path: String): String =
        assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }

    private fun sha256(path: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        assets.open(path).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `bundled termux-sync source matches the pinned upstream file`() {
        assertEquals(
            "17d6efa1fb0915429f1ebb69edf1cb30ee2bbd9048074edde6339a3a6ae7d214",
            sha256("termux-sync/termux-sync.py"),
        )
        assertEquals(
            "b252c387d4e0f0cbec5cd254e0de13877be8340938d772ab7bec2cd2480356b3",
            sha256("termux-sync/LICENSE"),
        )
    }

    @Test
    fun `bundled VERSION and dispatcher come from the packaged tree`() {
        assertEquals("1.4.0\n", readText("termux-sync/VERSION"))
        val dispatcher = readText("termux-sync/termux-sync")
        assertTrue(dispatcher.contains("termux-sync.py"))
        assertTrue(dispatcher.contains("python3"))
    }
}
