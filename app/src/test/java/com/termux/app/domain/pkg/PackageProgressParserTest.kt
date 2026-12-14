package com.termux.app.domain.pkg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PackageProgressParserTest {

    private fun PackageProgressParser.feed(text: String) {
        val bytes = text.toByteArray()
        feed(bytes, bytes.size)
    }

    /** The frame apt always writes before it starts acquiring: it opens a run. */
    private fun PackageProgressParser.openRun() = feed("\rReading package lists... 0%\r")

    @Test
    fun `download frame publishes phase package and percent after arming`() {
        val parser = PackageProgressParser()
        parser.openRun()
        parser.feed("\rReading package lists... Done\r\n")
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")

        assertEquals(PackageProgress(PackagePhase.DOWNLOAD, "ncdu", 30, 1, null), parser.snapshot())
    }

    @Test
    fun `nothing is published from a single apt frame`() {
        val parser = PackageProgressParser()
        parser.openRun()

        assertNull(parser.snapshot())
    }

    @Test
    fun `foreign percentages never arm the parser`() {
        val parser = PackageProgressParser()
        parser.feed("\rDownloading ... [#####] 12% of 47.1 MB\rDownloading ... [######] 13% of 47.1 MB\r")
        parser.feed("\r10%\r20%\r")

        assertNull(parser.snapshot())
    }

    @Test
    fun `git unpack progress is not a package run`() {
        val parser = PackageProgressParser()
        parser.feed("\rUnpacking objects:  47% (17/37)\r")
        parser.feed("\rUnpacking objects:  60% (22/37)\r")
        parser.feed("\rUnpacking objects:  74% (27/37)\r")

        assertNull(parser.snapshot())
    }

    @Test
    fun `dpkg frames need a run opener before they publish`() {
        val parser = PackageProgressParser()
        parser.feed("\rSetting up orphan one (1.0) ...##]\r")
        parser.feed("\rSetting up orphan two (1.0) ...##]\r")

        assertNull(parser.snapshot())
    }

    @Test
    fun `dpkg frames move the phase and count configured packages`() {
        val parser = PackageProgressParser()
        parser.feed("1 upgraded, 5 newly installed, 0 to remove.\r\n")
        parser.feed("\rSetting up base one (1.0) ...##########...]\r")
        parser.feed("\rSetting up base two (2.0) ...#####......]\r")

        val progress = parser.snapshot()!!
        assertEquals(PackagePhase.CONFIGURE, progress.phase)
        assertEquals("base two", progress.packageName)
        assertEquals(2, progress.done)
    }

    @Test
    fun `totals come from the summary line`() {
        val parser = PackageProgressParser()
        parser.feed("16 upgraded, 2 newly installed, 1 to remove and 0 not upgraded.\r\n")
        parser.feed("\rSetting up a (1.0) ...##]\r")
        parser.feed("\rSetting up b (1.0) ...##]\r")

        assertEquals(18, parser.snapshot()?.total)
    }

    @Test
    fun `unpack and trigger frames carry their phase`() {
        val parser = PackageProgressParser()
        parser.openRun()
        parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) ....]\r")
        parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) .....]\r")

        assertEquals(PackagePhase.UNPACK, parser.snapshot()?.phase)
        assertEquals("nodejs", parser.snapshot()?.packageName)

        parser.feed("\rProcessing triggers for mandoc (1.14.6-8) ...##]\r")
        assertEquals(PackagePhase.TRIGGERS, parser.snapshot()?.phase)
    }

    @Test
    fun `a frame split at every byte boundary is still matched`() {
        for (frame in listOf(
            "\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r",
            "\u001b[33m\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\u001b[0m\r",
        )) {
            for (split in 1 until frame.length) {
                val parser = PackageProgressParser()
                parser.openRun()
                val bytes = frame.toByteArray()
                parser.feed(bytes, split)
                parser.feed(bytes.copyOfRange(split, bytes.size), bytes.size - split)

                assertEquals("split at $split", "ncdu", parser.snapshot()?.packageName)
            }
        }
    }

    @Test
    fun `an OSC closed with ST does not swallow later frames`() {
        val parser = PackageProgressParser()
        parser.feed("\u001b]133;A\u001b\\")
        parser.openRun()
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")

        assertEquals("ncdu", parser.snapshot()?.packageName)
    }

    @Test
    fun `the strip hides after the idle timeout`() {
        var now = 1_000L
        val parser = PackageProgressParser { now }
        parser.openRun()
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
        assertNotNull(parser.snapshot())

        now += PackageProgressParser.DOWNLOAD_IDLE_TIMEOUT_MS + 1
        assertNull(parser.snapshot())
    }

    @Test
    fun `a slow download with silent seconds stays visible`() {
        var now = 1_000L
        val parser = PackageProgressParser { now }
        parser.openRun()
        parser.feed("\r18% [1 python 3.6 MB/20 MB 18%]\r")
        assertNotNull(parser.snapshot())

        // apt stops redrawing while the connection is quiet; the bytes are still arriving.
        now += 4_000
        assertEquals("python", parser.snapshot()?.packageName)
        now += 12_000
        assertNull(parser.snapshot())
    }

    @Test
    fun `a configure phase expires on the short timeout`() {
        var now = 1_000L
        val parser = PackageProgressParser { now }
        parser.openRun()
        parser.feed("\rSetting up one (1.0) ...##]\r")
        parser.feed("\rSetting up two (1.0) ...##]\r")
        assertNotNull(parser.snapshot())

        now += PackageProgressParser.DOWNLOAD_IDLE_TIMEOUT_MS + 1
        assertNull(parser.snapshot())
    }

    @Test
    fun `a download-complete line ends a download-only run`() {
        val parser = PackageProgressParser()
        parser.openRun()
        parser.feed("\rGet:1 https://example.test ncdu [37.6 kB]\r")
        assertNotNull(parser.snapshot())

        parser.feed("\rDownload complete and in download only mode\r\n")
        assertNull(parser.snapshot())
    }

    @Test
    fun `a second run in the same session starts from a clean state`() {
        val parser = PackageProgressParser()
        parser.openRun()
        parser.feed("\rGet:1 https://example.test ncdu [37.6 kB]\r")
        parser.feed("\rDownload complete\r\n")
        assertNull(parser.snapshot())

        parser.feed("1 upgraded, 2 newly installed, 0 to remove.\r\n")
        parser.feed("\rSetting up fresh one (1.0) ...##]\r")
        parser.feed("\rSetting up fresh two (1.0) ...##]\r")

        val progress = parser.snapshot()!!
        assertEquals("fresh two", progress.packageName)
        assertEquals(2, progress.done)
        assertEquals(3, progress.total)
    }

    @Test
    fun `configured count never inherits the download item index`() {
        val parser = PackageProgressParser()
        parser.openRun()
        parser.feed("\rGet:1 https://example.test a [1 kB]\r")
        parser.feed("\r18% [18 python (3.0) 8.2 MB/45 MB 18%]\r")
        parser.feed("18 upgraded, 0 newly installed, 0 to remove.\r\n")
        parser.feed("\rSetting up nodejs (26.15.0-1) ...##]\r")
        parser.feed("\rSetting up taplo (0.10.0-3) ...##]\r")

        val progress = parser.snapshot()!!
        assertEquals(2, progress.done)
        assertEquals(18, progress.total)
    }
}
