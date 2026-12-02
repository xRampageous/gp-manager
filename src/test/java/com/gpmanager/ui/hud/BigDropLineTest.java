package com.gpmanager;

import org.junit.Test;

import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** HUD+ 1.2: a fixed big-drop line lights the row gold; the display no longer reads a loot filter plugin. */
public class BigDropLineTest
{
    @Test
    public void theTrayLightsGoldFromTheLineItWasGiven()
    {
        assertEquals("the fixed line is 10M", 10_000_000L, HudTray.BIG_DROP);
        HudTray tray = new HudTray();
        tray.big = 1_000_000L;
        tray.booked(receipt(1_000L, TransactionType.LOOT, flow(4151, "Abyssal whip", 1L, 1_500_000)), 1_000L, 1_000L);
        assertTrue(tray.entries().get(0).gold);
        tray.big = HudTray.BIG_DROP;
        tray.booked(receipt(2_000L, TransactionType.LOOT, flow(11840, "Dragon boots", 1L, 1_500_000)), 2_000L, 2_000L);
        assertFalse(tray.entries().get(0).gold);
    }
}
