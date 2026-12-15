package com.termux.shared.models;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The text length limit is a clamp, not a one-way latch. */
public class TextIOInfoTest {

    @Test
    public void aLimitCanBeRaisedBackToTheMaximum() {
        TextIOInfo info = new TextIOInfo("action", "sender");
        info.setTextLengthLimit(10);
        assertEquals(10, info.getTextLengthLimit());

        info.setTextLengthLimit(Integer.MAX_VALUE);

        assertEquals(TextIOInfo.TEXT_SIZE_LIMIT_IN_BYTES, info.getTextLengthLimit());
    }

    @Test
    public void anInvalidLimitIsIgnored() {
        TextIOInfo info = new TextIOInfo("action", "sender");
        info.setTextLengthLimit(10);
        info.setTextLengthLimit(0);
        assertEquals(10, info.getTextLengthLimit());
    }
}
