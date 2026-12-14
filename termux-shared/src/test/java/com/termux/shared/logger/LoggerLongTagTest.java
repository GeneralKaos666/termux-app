package com.termux.shared.logger;

import org.junit.Test;

/** A tag that leaves no room for a message must not spin the log splitter. */
public class LoggerLongTagTest {

    @Test(timeout = 5000)
    public void aTagLongerThanAnEntryDoesNotHang() {
        StringBuilder tag = new StringBuilder();
        for (int i = 0; i < 5000; i++) tag.append('a');

        // The old loop cut at index <= 0 and appended empty strings forever.
        Logger.logDebugExtended(tag.toString(), "message");
    }
}
