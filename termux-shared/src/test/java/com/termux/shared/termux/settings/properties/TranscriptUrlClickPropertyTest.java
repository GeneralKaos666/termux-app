package com.termux.shared.termux.settings.properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Tapping a plain URL in the terminal opens it unless the user explicitly disables it. */
public class TranscriptUrlClickPropertyTest {

    private static final String KEY = TermuxPropertyConstants.KEY_TERMINAL_ONCLICK_URL_OPEN;

    @Test
    public void theKeyIsLoadedAndDefaultsToTrue() {
        assertTrue(TermuxPropertyConstants.TERMUX_APP_PROPERTIES_LIST.contains(KEY));
        assertTrue(TermuxPropertyConstants.TERMUX_DEFAULT_TRUE_BOOLEAN_BEHAVIOUR_PROPERTIES_LIST.contains(KEY));
        assertFalse(TermuxPropertyConstants.TERMUX_DEFAULT_FALSE_BOOLEAN_BEHAVIOUR_PROPERTIES_LIST.contains(KEY));
    }

    @Test
    public void missingValueDefaultsToTrueAndExplicitFalseDisablesIt() {
        assertEquals(Boolean.TRUE, TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, KEY, null));
        assertEquals(Boolean.FALSE, TermuxSharedProperties.getInternalTermuxPropertyValueFromValue(null, KEY, "false"));
    }
}
