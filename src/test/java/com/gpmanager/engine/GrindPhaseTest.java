package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.*;

/** Owner 2026-12-01: Reset starts a phase; the canonical Grind total never moves. */
public class GrindPhaseTest {
    static final long MINUTE = 60_000L;

    @Test public void resetZerosThePhaseAndKeepsTheWholeGrindTotal() {
        Engine engine = TargetFreshStartTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
        engine.startGrind("Vorkath", plan.id(), 5_000_000L, null, MINUTE);
        TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
        assertTrue(engine.resetGrind(2L * MINUTE));

        LiveSnapshot phase = TargetFreshStartTest.live(engine, 2L * MINUTE);
        assertEquals(0L, phase.net);
        assertEquals(0L, phase.income);
        assertEquals(0L, phase.rate);
        assertEquals(0L, phase.elapsed);
        assertFalse(phase.ready);
        assertEquals(0L, TargetFreshStartTest.recentTotal(phase));
        assertEquals(5_000_000L, phase.goal.target);
        assertEquals(0L, phase.goal.current);
        assertEquals("the whole Grind stays", 500L, engine.metrics(2L * MINUTE).net);

        TargetFreshStartTest.coins(engine, 2L * MINUTE + 5L, 300L);
        LiveSnapshot later = TargetFreshStartTest.live(engine, 3L * MINUTE);
        assertEquals(300L, later.net);
        assertEquals(300L, later.goal.current);
        assertEquals("the phase clock", MINUTE, later.elapsed);
        assertEquals(800L, engine.metrics(3L * MINUTE).net);
        assertTrue("no reset saves a copy", engine.saved.isEmpty());

        engine.finishCustom(3L * MINUTE);
        assertEquals("Stop keeps the whole total", 800L, engine.history().get(0).metrics(3L * MINUTE).net);
        assertEquals(800L, GrindsData.allTime(engine, 3L * MINUTE).net);
        assertFalse("Reset needs a current custom", engine.resetGrind(4L * MINUTE));
    }

    @Test public void freePlayResetStartsAWindowWithoutSavingACopy() {
        Engine engine = TargetFreshStartTest.engine();
        TargetFreshStartTest.coins(engine, 5L, 1_000L);
        engine.newLive(MINUTE);
        assertEquals(Long.valueOf(MINUTE), engine.session().sessionStartAt);
        assertEquals(0L, TargetFreshStartTest.live(engine, MINUTE).net);
        assertEquals("the live total stays", 1_000L, engine.metrics(MINUTE).net);
        assertTrue("Reset never saves", engine.saved.isEmpty());
        assertTrue(engine.history().isEmpty());
    }

    @Test public void newLiveStillRefusesACustomGrind() {
        Engine engine = TargetFreshStartTest.engine();
        engine.startCustom("Vorkath", MINUTE);
        engine.newLive(2L * MINUTE);
        assertNull(engine.session().sessionStartAt);
    }
}
