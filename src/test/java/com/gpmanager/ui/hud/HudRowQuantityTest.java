package com.gpmanager;

import java.awt.image.BufferedImage;
import org.junit.Test;

import static com.gpmanager.HudBuilderTest.NOW;
import static com.gpmanager.HudBuilderTest.grind;
import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.assertEquals;

/** Owner 2026-11-27: a loot row prints its quantity once, never beside both name and value. */
public class HudRowQuantityTest
{
    static HudFrame.Row row(boolean hideNames, int id, String name, long quantity, int unit)
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public boolean showItemIcons() { return true; }
            @Override public boolean hudCompactItems() { return hideNames; }
            @Override public boolean hudHideWhenIdle() { return false; }
            @Override public boolean reducedMotion() { return true; }
        };
        BufferedImage sprite = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        HudBuilder builder = new HudBuilder(config, (item, stack) -> sprite);
        builder.tray.booked(receipt(NOW, TransactionType.LOOT, flow(id, name, quantity, unit)), NOW, NOW);
        return builder.update(grind(quantity * unit, null), item -> true, NOW + 10L).rows.get(0);
    }

    @Test public void aNamedRowKeepsItsQuantityOnlyBesideTheName()
    {
        HudFrame.Row one = row(false, 1201, "Steel platebody", 1L, 960);
        assertEquals("Steel platebody ×1", one.name);
        assertEquals("960", one.value);
        HudFrame.Row three = row(false, 389, "Blighted manta ray", 3L, 78);
        assertEquals("Blighted manta ray ×3", three.name);
        assertEquals("234", three.value);
    }

    @Test public void aNamelessRowKeepsItsQuantityBesideTheValue()
    {
        HudFrame.Row one = row(true, 1201, "Steel platebody", 1L, 960);
        assertEquals("", one.name);
        assertEquals("960 ×1", one.value);
        HudFrame.Row three = row(true, 389, "Blighted manta ray", 3L, 78);
        assertEquals("", three.name);
        assertEquals("234 ×3", three.value);
    }

    @Test public void aCoinRowKeepsTheOnlyQuantityItShowsBesideTheValue()
    {
        HudFrame.Row coins = row(false, 995, "Coins", 30L, 1);
        assertEquals("Coins", coins.name);
        assertEquals("30 ×30", coins.value);
    }
}
