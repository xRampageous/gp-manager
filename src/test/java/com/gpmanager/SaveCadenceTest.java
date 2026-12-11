package com.gpmanager;

import org.junit.Test;
import static org.junit.Assert.*;

/** A save copies the whole profile: changed profiles save every 30 s, unchanged ones every 5 minutes. */
public class SaveCadenceTest
{
    @Test
    public void aChangedProfileSavesOnTheUsualInterval()
    {
        assertFalse(GpManagerPlugin.saveDue(49, 8L, 7L));
        assertTrue(GpManagerPlugin.saveDue(50, 8L, 7L));
    }

    @Test
    public void anUnchangedProfileOnlyKeepsTheSlowHeartbeat()
    {
        assertFalse("nothing booked: no save at 30 s", GpManagerPlugin.saveDue(50, 7L, 7L));
        assertFalse(GpManagerPlugin.saveDue(500 - 1, 7L, 7L));
        assertTrue("the crash-recovery heartbeat still saves", GpManagerPlugin.saveDue(500, 7L, 7L));
    }
}
