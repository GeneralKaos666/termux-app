package com.termux.app.domain.pkg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PackageProgressParserTest {

    private fun PackageProgressParser.feed(text: String) = feed(text.toByteArray(), text.toByteArray().size)

    @Test
    fun `download frame publishes phase package and percent after arming`() {
        val parser = PackageProgressParser()
        parser.feed("\rReading package lists... 0%\r\rReading package lists... Done\r\n")
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")

        assertEquals(PackageProgress(PackagePhase.DOWNLOAD, "ncdu", 30, 1, null), parser.snapshot())
    }

    @Test
    fun `nothing is published before two apt frames`() {
        val parser = PackageProgressParser()
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
        assertNull(parser.snapshot())

        parser.feed("\r53% [1 ncdu 12.0 kB/37.6 kB 32%]\r")
        assertEquals(32, parser.snapshot()?.percent)
    }

    @Test
    fun `foreign percentages never arm the parser`() {
        val parser = PackageProgressParser()
        parser.feed("\rDownloading ... [#####] 12% of 47.1 MB\rDownloading ... [######] 13% of 47.1 MB\r")
        parser.feed("\r10%\r20%\r")

        assertNull(parser.snapshot())
    }

    @Test
    fun `dpkg frames move the phase and count configured packages`() {
        val parser = PackageProgressParser()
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
        parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) ....]\r")
        parser.feed("\rUnpacking nodejs (26.15.0-1) over (26.15.0) .....]\r")

        assertEquals(PackagePhase.UNPACK, parser.snapshot()?.phase)
        assertEquals("nodejs", parser.snapshot()?.packageName)

        parser.feed("\rProcessing triggers for mandoc (1.14.6-8) ...##]\r")
        assertEquals(PackagePhase.TRIGGERS, parser.snapshot()?.phase)
    }

    @Test
    fun `a frame split at every byte boundary is still matched`() {
        val frame = "\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r"
        for (split in 1 until frame.length) {
            val parser = PackageProgressParser()
            parser.feed("\rReading package lists... 0%\r")
            parser.feed(frame.substring(0, split).toByteArray(), split)
            parser.feed(frame.substring(split).toByteArray(), frame.length - split)

            assertEquals("split at $split", "ncdu", parser.snapshot()?.packageName)
        }
    }

    @Test
    fun `the strip hides after the idle timeout`() {
        var now = 1_000L
        val parser = PackageProgressParser { now }
        parser.feed("\rReading package lists... 0%\r")
        parser.feed("\r52% [1 ncdu 11.3 kB/37.6 kB 30%]\r")
        assertNotNull(parser.snapshot())

        now += PackageProgressParser.IDLE_TIMEOUT_MS + 1
        assertNull(parser.snapshot())
    }

    @Test
    fun `a download-complete line ends a download-only run`() {
        val parser = PackageProgressParser()
        parser.feed("\rReading package lists... 0%\r")
        parser.feed("\rGet:1 https://example.test ncdu [37.6 kB]\r")
        assertNotNull(parser.snapshot())

        parser.feed("\rDownload complete and in download only mode\r\n")
        assertNull(parser.snapshot())
    }
}
