package com.gpmanager;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static com.gpmanager.HudBuilderTest.NOW;
import static com.gpmanager.HudBuilderTest.config;
import static com.gpmanager.HudBuilderTest.grind;
import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.*;

/**
 * The 1.8.0 per-run tray (owner-approved B+): every drop of the run rides, per-NPC kill counts
 * never reset, the heading averages the whole run, and no merge machinery exists to resurrect.
 */
public class HudRunLootContractTest {
    private static Transaction npcLoot(long at, String npc, Flow item) {
        return Tx.of(at, null, Kind.LOOT, Context.LOOT, "Loot from " + npc, npc, true,
                List.of(item));
    }

    @Test public void targetSwitchesKeepEveryRunRow() {
        Panel tray = new Panel();
        tray.kill("Guard");
        tray.booked(receipt(NOW + 600L, Kind.LOOT, flow(995, "Coins", 30L, 1)), NOW + 600L, NOW + 600L);
        tray.kill("Hill Giant");
        tray.booked(receipt(NOW + 20_600L, Kind.LOOT, flow(532, "Big bones", 1L, 300)), NOW + 20_600L, NOW + 20_600L);
        assertEquals("both targets' loot stays on the run tray", 2, tray.entries().size());
        assertEquals(1, tray.killsOf("Guard"));
        assertEquals(1, tray.killsOf("Hill Giant"));
        assertEquals(2, tray.kills());
        assertEquals("Looted", tray.label());
    }

    @Test public void rotationCountsPerNpcWithoutMerging() {
        Panel tray = new Panel();
        tray.kill("Guard");
        tray.kill("Man");
        tray.kill("Guard");
        tray.kill("Cow");
        assertEquals("a revisit adds to its own count", 2, tray.killsOf("Guard"));
        assertEquals(1, tray.killsOf("Man"));
        assertEquals(4, tray.kills());
    }

    @Test public void theHeadingAveragesTheWholeRunPerKill() {
        Builder builder = new Builder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 1L);
        builder.interaction("Vorkath", true);
        for (int i = 0; i < 3; i++) builder.tray.kill("Vorkath");
        Frame s = builder.update(grind(100_000L, null), f -> true, NOW);
        assertEquals("KC: 3", s.title);
        assertEquals("the run's whole Net over every kill, one numerator with the Net line",
                "Looted · +33.3k/kill", s.trayLabel);
    }

    @Test public void aNewRunNeverResurrectsTheOldRunsRows() {
        Panel tray = new Panel();
        tray.kill("Guard");
        tray.booked(receipt(NOW + 600L, Kind.LOOT, flow(995, "Coins", 30L, 1)), NOW + 600L, NOW + 600L);
        tray.clear();
        tray.kill("Guard");
        tray.booked(receipt(NOW + 5_600L, Kind.LOOT, flow(995, "Coins", 5L, 1)), NOW + 5_600L, NOW + 5_600L);
        assertEquals("the old run's coins never return", 1, tray.entries().size());
        assertEquals(5L, tray.entries().get(0).quantity);
        assertEquals(1, tray.kills());
    }

    @Test public void skillChangesKeepRowsButRenameTheVerb() {
        Panel tray = new Panel();
        tray.booked(receipt(NOW, Kind.LOOT, flow(536, "Dragon bones", 1L, 2_000)), NOW, NOW);
        Transaction ore = Tx.of(NOW + 1_000L, null, Kind.GAIN, Context.GENERIC,
                "", "Mining", true, Arrays.asList(flow(436, "Copper ore", 1L, 50)));
        tray.booked(ore, NOW + 1_000L, NOW + 1_000L);
        assertEquals("the loot stays beside the ore", 2, tray.entries().size());
        assertEquals("Mined", tray.label());
    }

    @Test public void lateLeftoversOfAnotherNpcRideTheRunTray() {
        Panel tray = new Panel();
        tray.kill("Skeleton");
        tray.booked(npcLoot(NOW + 600L, "Guard", flow(995, "Coins", 30L, 1)), NOW + 600L, NOW + 600L);
        assertEquals("run money rides the run tray, whoever dropped it", 1, tray.entries().size());
        assertEquals(30L, tray.entries().get(0).quantity);
    }

    @Test public void deathSpawnsNeverTouchTheRunsCounts() {
        assertTrue("the plugin never passes a spawn on", Panel.minion("Death spawn"));
        assertTrue(Panel.minion(" death SPAWN "));
        assertFalse(Panel.minion("Greater Nechryael"));
        assertFalse(Panel.minion(null));
        Panel tray = new Panel();
        tray.kill("Greater Nechryael");
        tray.kill("Greater Nechryael");
        assertEquals("spawns aside, the count keeps (owner 2026-09-28)", 2, tray.killsOf("Greater Nechryael"));
        assertEquals(2, tray.kills());
    }

    @Test public void aDeathNeverResetsTheRunsLootOrCounts() {
        Panel tray = new Panel();
        tray.kill("Vorkath");
        tray.booked(receipt(NOW, Kind.LOOT, flow(536, "Dragon bones", 1L, 2_000)), NOW, NOW);
        tray.booked(receipt(NOW + 600L, Kind.PK_DEATH_LOSS, flow(4151, "Abyssal whip", -1L, 1_500_000)), NOW + 600L, NOW + 600L);
        tray.kill("Vorkath");
        assertEquals("the death row rides beside the loot", 2, tray.entries().size());
        assertEquals(Panel.State.LOST, tray.entries().get(0).state);
        assertEquals("a death never resets counts", 2, tray.killsOf("Vorkath"));
        assertEquals("Looted", tray.label());
    }
}
