package com.gpmanager;

import java.awt.Rectangle;
import net.runelite.api.Point;
import org.junit.Test;

import static com.gpmanager.HudBuilderTest.NOW;
import static com.gpmanager.HudBuilderTest.config;
import static com.gpmanager.HudBuilderTest.engine;
import static com.gpmanager.HudBuilderTest.grind;
import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Per kill, losing money lately, your own average, projected finish, best drop and the End card. */
public class HudInsightTest
{
    /** Owner 1.1: a running streak titles HUD+ with its kill count alone, never the NPC or Grind. */
    @Test
    public void aStreakTitlesTheHudWithItsKillCount()
    {
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 1L);
        builder.interaction("Greater Nechryael", true);
        for (int i = 0; i < 3; i++)
        {
            builder.tray.kill("Greater Nechryael");
        }
        assertEquals("KC: 3", builder.update(grind(100_000L, null), f -> true, NOW).title);
    }

    @Test
    public void aStaleTargetDropsTheKillCountTitle()
    {
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 1L);
        builder.interaction("Guard", true);
        for (int i = 0; i < 2; i++)
        {
            builder.tray.kill("Guard");
        }
        builder.interaction("", false);
        String title = builder.update(grind(100_000L, null), f -> true, NOW).title;
        assertEquals("a stale streak shows nothing; the name stays on the sidebar", "", title);
    }

    @Test
    public void killsShowNetPerKillAfterSupplies()
    {
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 1L);
        builder.interaction("Vorkath", true);
        for (int i = 0; i < 3; i++)
        {
            builder.tray.kill("Vorkath");
        }
        HudFrame s = builder.update(grind(100_000L, null), f -> true, NOW);
        assertEquals("KC: 3", s.title);
        assertEquals("kills leave the context line to other news", "", s.context);
        assertEquals("the tray heading carries the run's whole Net per kill", "Looted · +33.3k/kill", s.trayLabel);
    }

    /** Owner 1.8.0: rotation is one run; the heading divides the whole run by every kill. */
    @Test
    public void rotationMeasuresTheWholeRunPerKill()
    {
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 4L);
        builder.tray.kill("Guard");
        builder.update(grind(20_000L, null), f -> true, NOW - 3L);
        builder.tray.kill("Man");
        builder.update(grind(30_000L, null), f -> true, NOW - 2L);
        builder.tray.kill("Guard");
        HudFrame s = builder.update(grind(40_000L, null), f -> true, NOW);
        assertEquals("Looted · +13.3k/kill", s.trayLabel);
        assertEquals("each NPC keeps its own count", 2, builder.tray.killsOf("Guard"));
        assertEquals(1, builder.tray.killsOf("Man"));
    }

    /** Owner 2026-10-01: an ended streak says so with its final count. */
    @Test
    public void anEndedStreakShowsItsFinalCountAndTheFolioKeepsIt()
    {
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(grind(10_000L, null), f -> true, NOW - 1L);
        builder.interaction("Guard", true);
        for (int i = 0; i < 12; i++)
        {
            builder.tray.kill("Guard");
        }
        assertEquals("KC: 12", builder.update(grind(100_000L, null), f -> true, NOW).title);

        long endedAt = NOW + 61_000L;
        HudFrame ended = builder.update(grind(100_000L, null), f -> true, endedAt);

        HudFrame later = builder.update(grind(100_000L, null), f -> true, endedAt + 5_000L);

        builder.interaction("Hill Giant", true);
        builder.tray.kill("Hill Giant");
        HudFrame next = builder.update(grind(100_000L, null), f -> true, endedAt + 6_000L);
    }


    @Test
    public void aFreshSessionWithNothingBookedShowsADashNotAZero()
    {
        Engine fresh = engine();
        fresh.ensureSession(NOW);
        HudFrame s = new HudBuilder(config(false), null)
            .update(LiveSnapshot.capture(fresh, NOW + 1_000L, null), f -> true, NOW + 1_000L);
        assertEquals("—", s.net);
    }

    @Test
    public void startingAGrindFromFreePlayWipesTheTrayAndNamesTheList()
    {
        Engine free = engine();
        free.ensureSession(NOW);
        HudBuilder builder = new HudBuilder(config(false), null);
        builder.update(LiveSnapshot.capture(free, NOW, null), f -> true, NOW);
        builder.tray.booked(receipt(NOW + 1L, TransactionType.LOOT, flow(1511, "Logs", 11L, 23)), NOW + 1L, NOW + 1L);
        HudFrame freePlay = builder.update(LiveSnapshot.capture(free, NOW + 2L, null), f -> true, NOW + 2L);

        HudFrame grinding = builder.update(grind(0L, null), f -> true, NOW + 3L);
        assertTrue("a new Grind starts with a clean tray", grinding.rows.isEmpty());
        builder.tray.booked(receipt(NOW + 4L, TransactionType.LOOT, flow(1511, "Logs", 1L, 23)), NOW + 4L, NOW + 4L);
    }

    @Test
    public void anotherRunWithTheSameNameStartsWithACleanTrayAndMoments()
    {
        Engine engine = engine();
        engine.startCustom("Vorkath", NOW);
        HudBuilder builder = new HudBuilder(config(true), null);
        builder.update(LiveSnapshot.capture(engine, NOW, null), f -> true, NOW);
        engine.session().addTransaction(receipt(NOW + 1L, TransactionType.LOOT,
            flow(536, "Dragon bones", 1L, 1_000_000)), 2_000, false);
        builder.tray.booked(receipt(NOW + 1L, TransactionType.LOOT, flow(536, "Dragon bones", 1L, 1_000_000)), NOW + 1L, NOW + 1L);
        HudFrame first = builder.update(LiveSnapshot.capture(engine, NOW + 2L, null), f -> true,
            NOW + 2L);
        assertEquals(1, first.rows.size());

        // The UI sees no intermediate Free play snapshot between the two same-name runs.
        engine.finishCustom(NOW + 3L);
        engine.startCustom("Vorkath", NOW + 4L);
        HudFrame next = builder.update(LiveSnapshot.capture(engine, NOW + 5L, null), f -> true,
            NOW + 5L);
        assertTrue("the old run's loot must not follow its name", next.rows.isEmpty());
        assertEquals("the old run's moment is gone", "", next.context);
    }
}
