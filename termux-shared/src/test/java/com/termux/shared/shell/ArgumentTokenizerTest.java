package com.termux.shared.shell;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

/** The argument tokenizer is a published helper: malformed input must not throw. */
public class ArgumentTokenizerTest {

    @Test
    public void aTrailingBackslashInsideDoubleQuotesIsKept() {
        // Reading one character past the end threw StringIndexOutOfBoundsException.
        List<String> tokens = ArgumentTokenizer.tokenize("\"abc\\");

        assertEquals(1, tokens.size());
        assertEquals("abc\\", tokens.get(0));
    }

    @Test
    public void escapesInsideDoubleQuotesStillWork() {
        List<String> tokens = ArgumentTokenizer.tokenize("\"a\\\"b\"");

        assertEquals(1, tokens.size());
        assertEquals("a\"b", tokens.get(0));
    }
}
