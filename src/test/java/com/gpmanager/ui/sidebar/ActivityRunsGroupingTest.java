package com.gpmanager;

import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Grinds management groups canonical runs under their Activity: a saved Grind by stable id, the
 * built-in Free play, and one legacy Other runs bucket. Saved snapshots are read-only copies and
 * never add money to an Activity or All Time.
 */
public class ActivityRunsGroupingTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long MINUTE = 60_000L;

    @Test
    public void aGrindActivityOwnsItsLiveAndFinishedRuns() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startGrind("Vorkath", null, null, null, NOW);
        String plan = engine.session().grindId();
        engine.session().addTransaction(booked(NOW + 1_000L, 200L), 2_000, false);
        engine.finishCustom(NOW + 2L * MINUTE);
        engine.startGrind("Vorkath", null, null, null, NOW + 3L * MINUTE);
        engine.session().addTransaction(booked(NOW + 3L * MINUTE + 1_000L, 300L), 2_000, false);

        GrindsData data = GrindsData.capture(engine, NOW + 5L * MINUTE);
        GrindsData.Activity activity = SidebarPanelProbe.activity(data, plan);
        assertEquals("Vorkath", activity.name);
        assertEquals("all runs of one Grind share the Activity", 2, activity.runs.size());
        assertEquals("only canonical runs count", 500L, activity.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        assertTrue("the current run is Live", activity.runs.get(0).live);
        assertFalse(activity.runs.get(0).saved);
        assertTrue("the closed run is Finished", activity.runs.get(1).saved == false);
        assertFalse(activity.runs.get(1).live);
        assertNull("there is no separate Other runs bucket", SidebarPanelProbe.activity(data, "other"));
    }

    @Test
    public void freePlayOwnsTheLiveGeneralRunAndPastFreshStarts() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        engine.session().addTransaction(booked(NOW + 1_000L, 100L), 2_000, false);
        assertTrue(engine.startFreePlayOver(NOW + 2L * MINUTE));
        engine.session().addTransaction(booked(NOW + 2L * MINUTE + 1_000L, 250L), 2_000, false);

        GrindsData data = GrindsData.capture(engine, NOW + 4L * MINUTE);
        GrindsData.Activity free = SidebarPanelProbe.activity(data, "free");
        assertEquals("Free play", free.name);
        assertEquals(2, free.runs.size());
        assertEquals(350L, free.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        assertTrue(free.runs.get(0).live);
        assertTrue(free.runs.get(0).general);
        assertTrue(free.runs.get(1).general);
        assertFalse("a general run never becomes a Grind", free.runs.get(1).live);
        assertTrue(engine.plans(true).isEmpty());
    }

    @Test
    public void anUnlinkedNamedRunIsOtherRunsAndNeverGuessedIntoAGrind() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        engine.startCustom("One-off", NOW + MINUTE);
        engine.session().addTransaction(booked(NOW + MINUTE + 1_000L, 700L), 2_000, false);
        engine.finishCustom(NOW + 3L * MINUTE);

        GrindsData data = GrindsData.capture(engine, NOW + 4L * MINUTE);
        GrindsData.Activity other = SidebarPanelProbe.activity(data, "other");
        assertEquals("Other runs", other.name);
        assertEquals(1, other.runs.size());
        assertEquals(700L, other.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        assertNull("an unlinked run never invents a Grind", SidebarPanelProbe.activity(data, "name:One-off"));
        assertTrue("no Grind definition was created", engine.plans(true).isEmpty());

        Engine clean = PresentationLifecycleTest.engine();
        clean.ensureSession(NOW);
        assertNull("Other runs only exists when it has rows",
            SidebarPanelProbe.activity(GrindsData.capture(clean, NOW + MINUTE), "other"));
    }

    @Test
    public void aDeletedGrindDefinitionMovesItsRunsToOtherRuns() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startGrind("Vorkath", null, null, null, NOW);
        String plan = engine.session().grindId();
        engine.finishCustom(NOW + MINUTE);
        assertTrue(engine.deleteSavedGrind(plan));

        GrindsData data = GrindsData.capture(engine, NOW + 2L * MINUTE);
        assertNull(SidebarPanelProbe.activity(data, plan));
        assertEquals(1, SidebarPanelProbe.activity(data, "other").runs.size());
        assertEquals("the stable lineage link survives the delete", plan,
            engine.history().get(0).grindId());
    }

    @Test
    public void aSavedSnapshotJoinsItsActivityButNeverAddsMoney() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startGrind("Vorkath", null, null, null, NOW);
        String plan = engine.session().grindId();
        engine.session().addTransaction(booked(NOW + 1_000L, 500L), 2_000, false);
        String id = EngineProbe.saveLiveSession(engine, engine.session(), null, NOW + MINUTE);

        GrindsData data = GrindsData.capture(engine, NOW + 2L * MINUTE);
        GrindsData.Activity activity = SidebarPanelProbe.activity(data, plan);
        assertEquals("the live run and its Saved copy", 2, activity.runs.size());
        assertEquals("the Saved copy is not counted twice", 500L, activity.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        assertEquals(500L, data.overall.net);
        GrindsData.Recent saved = activity.runs.stream().filter(run -> run.session.equals(id)).findFirst().orElseThrow();
        assertTrue(saved.saved);
        assertFalse(saved.live);
        assertTrue("the snapshot keeps its own read-only receipts", FixtureReads.ledger(engine, NOW + 2L * MINUTE,
            new LedgerData.Entry(LedgerData.Scope.HISTORY, id, "Saved")).readonly);
    }

    @Test
    public void aSavedFreePlayCopyJoinsFreePlayWithoutChangingItsLiveState() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        engine.session().addTransaction(booked(NOW + 1_000L, 400L), 2_000, false);
        String id = EngineProbe.saveLiveSession(engine, engine.session(), null, NOW + MINUTE);

        GrindsData.Activity free = SidebarPanelProbe.activity(GrindsData.capture(engine, NOW + 2L * MINUTE), "free");
        assertEquals(2, free.runs.size());
        assertEquals(400L, free.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        GrindsData.Recent saved = free.runs.stream().filter(run -> run.session.equals(id)).findFirst().orElseThrow();
        assertTrue(saved.saved);
        assertTrue(saved.general);
        assertNull("Free play stays canonical", SidebarPanelProbe.activity(GrindsData.capture(engine, NOW + 2L * MINUTE), "other"));
    }

    @Test
    public void anArchivedGrindStaysDurableButTheListHasNoArchivedControls() {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Old", null, null, false);
        plan.setArchived(true);

        GrindsData data = GrindsData.capture(engine, NOW);
        GrindsData.Activity activity = SidebarPanelProbe.activity(data, plan.id());
        assertTrue("the owning SavedGrind keeps its durable flag", activity.archived);
        assertTrue("the data layer still carries it for All Time", data.activities.contains(activity));
        assertEquals("no run is invented", 0, activity.runs.size());
    }

    @Test
    public void thePausedFreePlayRunStaysCountedAndReturnsLive() {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        engine.session().addTransaction(booked(NOW + 1_000L, 100L), 2_000, false);
        assertTrue(engine.startFreePlayOver(NOW + 2L * MINUTE));
        engine.session().addTransaction(booked(NOW + 2L * MINUTE + 1_000L, 250L), 2_000, false);
        engine.startCustom("Vorkath", NOW + 3L * MINUTE);
        engine.session().addTransaction(booked(NOW + 3L * MINUTE + 1_000L, 500L), 2_000, false);

        GrindsData data = GrindsData.capture(engine, NOW + 4L * MINUTE);
        GrindsData.Activity free = SidebarPanelProbe.activity(data, "free");
        assertEquals("the past run and the open general run", 2, free.runs.size());
        GrindsData.Recent paused = free.runs.get(0);
        assertTrue("the open general run is Paused", paused.paused);
        assertFalse(paused.live);
        assertEquals("its Net counts in Free play", 350L, free.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
        assertEquals("and in All Time", 850L, data.overall.net);
        assertFalse("no finished run exists for the live custom", data.hasActiveLast);
        engine.finishCustom(NOW + 5L * MINUTE);
        GrindsData.Activity resumed = SidebarPanelProbe.activity(GrindsData.capture(engine, NOW + 6L * MINUTE), "free");
        assertEquals(2, resumed.runs.size());
        assertTrue(resumed.runs.get(0).live);
        assertFalse(resumed.runs.get(0).paused);
        assertEquals(350L, resumed.runs.stream().filter(run -> !run.saved).mapToLong(run -> run.net).sum());
    }

    @Test
    public void oneActiveRunPerActivityComesFromTheEngineGuard() {
        Engine engine = PresentationLifecycleTest.engine();
        assertTrue(engine.startGrind("Vorkath", null, null, null, NOW));
        String plan = engine.session().grindId();
        assertFalse("a second run cannot silently replace the live one",
            engine.startGrind("Vorkath", null, null, null, NOW + MINUTE));
        assertEquals(1, EngineProbe.linkedSessions(engine, plan).size());
        assertEquals(1, SidebarPanelProbe.activity(GrindsData.capture(engine, NOW + MINUTE), plan).runs.size());
    }

    static Transaction booked(long at, long value) {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(995, "Coins", value, 1, value)), Confidence.LIKELY, "Test.", null);
    }
}
