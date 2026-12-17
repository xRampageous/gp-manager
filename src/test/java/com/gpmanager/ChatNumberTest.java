package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Malformed chat counts are ignored, never allowed to escape the event bus. */
public class ChatNumberTest
{
    @Test
    public void malformedCountsAreIgnoredNotThrown()
    {
        assertEquals(-1, Charges.chatDigits(",,,"));
        assertEquals(-1, Charges.chatDigits("999999999999999999999"));
        assertEquals(1234, Charges.chatDigits("1,234"));
        assertEquals(0, Charges.chatDigits("0"));
    }
}
