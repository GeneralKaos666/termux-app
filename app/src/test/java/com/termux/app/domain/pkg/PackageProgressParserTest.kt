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
}
