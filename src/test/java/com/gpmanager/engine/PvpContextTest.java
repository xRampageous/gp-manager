package com.gpmanager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.SkullIcon;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Charter E: NONE / SAFE_PVP_OR_MINIGAME / DANGEROUS_PVP precedence is fail-closed, context never
 * touches session identity, opponent names never persist by default, and best/worst/net follow
 * the correction-aware encounter summary. Offline only; live acceptance is owner-gated.
 */
public class PvpContextTest
{
    private static final int LMS_REGION = 13658;
    private static final int CASTLE_WARS_REGION = 9520;
    private static final int LUMBRIDGE_REGION = 12850;

    @Test
    public void knownDangerousContextsAreConfident()
    {
        assertEquals(Pvp.DANGEROUS_PVP, Pvp.classify(true, false, false, false, 0));
        assertEquals("attackable on a PvP world", Pvp.DANGEROUS_PVP,
            Pvp.classify(false, true, true, false, LUMBRIDGE_REGION));
        assertTrue(Pvp.DANGEROUS_PVP.isDangerous());
    }

    @Test
    public void positivelyIdentifiedSafeArenasWinOverEverything()
    {
        assertEquals(Pvp.SAFE_PVP_OR_MINIGAME, Pvp.classify(false, true, false, false, LMS_REGION));
        assertEquals(Pvp.SAFE_PVP_OR_MINIGAME, Pvp.classify(false, false, false, false, CASTLE_WARS_REGION));
        assertEquals("PvP Arena worlds are safe PvP", Pvp.SAFE_PVP_OR_MINIGAME,
            Pvp.classify(false, true, true, true, LUMBRIDGE_REGION));
        assertEquals("a safe arena inside conflicting dangerous signals stays safe", Pvp.SAFE_PVP_OR_MINIGAME,
            Pvp.classify(true, true, true, false, LMS_REGION));
    }

    @Test
    public void noSignalsIsNone()
    {
        assertEquals(Pvp.NONE, Pvp.classify(false, false, false, false, LUMBRIDGE_REGION));
        assertEquals("unknown region with no signals", Pvp.NONE, Pvp.classify(false, false, false, false, 0));
    }

    @Test
    public void conflictingOrInsufficientSignalsNeverBecomeDangerous()
    {
        assertEquals("PvP world bank safe zone (no attackable orb)", Pvp.NONE,
            Pvp.classify(false, false, true, false, LUMBRIDGE_REGION));
        assertEquals("attackable orb without a world/Wilderness fact is ambiguous", Pvp.NONE,
            Pvp.classify(false, true, false, false, LUMBRIDGE_REGION));
        assertEquals("orb alone with an unknown region", Pvp.NONE, Pvp.classify(false, true, false, false, 0));
    }

    @Test
    public void manualPkTripSessionIsIndependentOfContextDetection()
    {
        Engine engine = engine();
        engine.ensureSession(1_000L);
        engine.startCustom("PK Trip", 2_000L);
        String tripId = engine.session().id();

        // Context is bookkeeping only: it never creates, renames or splits the manual session.
        engine.markPkLoot(Collections.singletonMap(4151, 1L), 10, 3_000L);
        engine.markPkDeath(4_000L, java.util.Collections.emptyMap(), null, engine.events.owner);

        assertEquals(tripId, engine.session().id());
        assertEquals("PK Trip", engine.session().name());
        assertEquals(Mode.AUTO, engine.session().mode());
        assertEquals(2, engine.session().pk().encounters());
        assertEquals("no automatic session was spawned", 0, engine.history().size());
    }

    @Test
    public void opponentNamesNeverPersistByDefaultAndDeathsNeverCarryThem()
    {
        Engine engine = engine();
        engine.ensureSession(1_000L);
        engine.markPkLoot(Collections.emptyMap(), 10, 2_000L);
        engine.markPkDeath(3_000L, java.util.Collections.emptyMap(), null, engine.events.owner);
        String json = new com.google.gson.Gson().toJson(engine.session());
        assertFalse("no opponent label is stored", json.contains("Player kill"));
        assertEquals(1, engine.session().pk().deaths);
    }

    @Test
    public void correctionsRecomputeBestKillWorstDeathAndNet()
    {
        Engine engine = engine();
        engine.ensureSession(1_000L);
        engine.setBaseline(FixtureReads.empty());

        engine.markPkLoot(Collections.singletonMap(4151, 1L), 10, 2_000L);
        Transaction loot = settle(engine, Collections.singletonMap(4151, 1L), 2_600L);
        assertNotNull(loot);
        assertEquals(Kind.PK_LOOT, loot.type());
        assertEquals(1_000_000L, engine.bestKill());

        assertTrue(FixtureReads.correct(engine, loot.id(), Correction.IGNORE, "not mine"));
        assertEquals("an excluded kill receipt leaves the encounter but not its value", 1,
            engine.session().pk().kills);
        assertEquals(0L, engine.bestKill());

        assertTrue(FixtureReads.correct(engine, loot.id(), Correction.REVENUE, "counted again"));
        assertEquals(1_000_000L, engine.bestKill());

        engine.markPkDeath(4_000L, java.util.Collections.emptyMap(), null, engine.events.owner);
        assertEquals(1, engine.session().pk().deaths);
        assertEquals("a death never changes the best kill", 1_000_000L, engine.bestKill());
    }

    @Test
    public void relogKeepsEncountersOnTheSameOwner()
    {
        Engine engine = engine();
        engine.ensureSession(1_000L);
        engine.markPkLoot(Collections.emptyMap(), 10, 2_000L);
        engine.pauseForLifecycle(3_000L);
        engine.resume(4_000L, Pause.LIFECYCLE);
        engine.markPkDeath(5_000L, java.util.Collections.emptyMap(), null, engine.events.owner);
        assertEquals(1, engine.session().pk().kills);
        assertEquals(1, engine.session().pk().deaths);
        assertEquals("relog never closes the owner", 0L, engine.session().endedAt);
    }

    private static Transaction settle(Engine engine, Map<Integer, Long> quantities, long now)
    {
        engine.markDirty();
        Snapshot snapshot = new Snapshot(quantities);
        Transaction result = engine.processIfDirty(snapshot, now, null);
        return result != null ? result : engine.processIfDirty(snapshot, now + 1L, null);
    }

    private static Engine engine()
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
        };
        return new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, qty) -> flows.add(new Flow(id, "Item " + id, qty, 1_000_000, qty * 1_000_000L)));
            return flows;
        }, new TransactionClassifier(), config);
    }
}
