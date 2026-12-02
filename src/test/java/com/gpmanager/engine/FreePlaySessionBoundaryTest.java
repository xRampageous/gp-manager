package com.gpmanager;

import java.util.function.LongSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.TargetFreshStartTest.HOUR;
import static com.gpmanager.TargetFreshStartTest.coins;
import static com.gpmanager.TargetFreshStartTest.live;
import static com.gpmanager.TargetFreshStartTest.recentTotal;
import static org.junit.Assert.*;

/** Free play New shows a window at zero; End folds it into the live run without history. */
public class FreePlaySessionBoundaryTest {
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void newSessionShowsAWindowAtZeroWhileTheRunKeepsEverything() {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        engine.newLive(HOUR);
        LiveSnapshot fresh = live(engine, HOUR);
        assertEquals("New starts the window at zero", 0L, fresh.net);
        assertEquals(0L, fresh.elapsed);
        assertTrue("Recent starts empty", fresh.recent.isEmpty());
        assertTrue("the whole-run total line shows", fresh.fresh);
        assertEquals("the run keeps its whole total", 1_000L, fresh.run);

        coins(engine, HOUR + 5L, 500L);
        LiveSnapshot later = live(engine, 2L * HOUR);
        assertEquals("the window counts only the session", 500L, later.net);
        assertEquals(500L, recentTotal(later));
        assertEquals(HOUR, later.elapsed);
        assertEquals("the run still keeps everything", 1_500L, engine.metrics(2L * HOUR).net);
    }

    @Test public void endSessionFoldsTheWindowIntoTheWholeRunWithoutHistory() throws Exception {
        MilestoneTest.onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            coins(engine, 5L, 1_000L);
            String id = engine.session().id();
            int history = engine.history().size();
            engine.newLive(HOUR);
            coins(engine, HOUR + 5L, 500L);
            SafeMath.clock = () -> 2L * HOUR;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).endFreePlay();

            assertEquals("End does not start a new run", id, engine.session().id());
            assertEquals("End adds no history row", history, engine.history().size());
            assertNull("the session boundary folds away", engine.session().sessionStartAt);
            LiveSnapshot whole = live(engine, 2L * HOUR);
            assertEquals("End saves the window first", 1, engine.saved.size());
            assertEquals("the whole base and session are live", 1_500L, whole.net);
            assertEquals("Recent folds the session receipts", 1_500L, recentTotal(whole));
            assertFalse("Live is the whole run", whole.fresh);
            assertEquals("All Time counts once", 1_500L, engine.metrics(2L * HOUR).net);
            return null;
        });
    }

    @Test public void aGrindStaysSeparateAndNeverAddsToFreePlay() {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        engine.startCustom("Vorkath", HOUR);
        coins(engine, HOUR + 5L, 500L);
        assertTrue(engine.finishCustom(2L * HOUR));
        LiveSnapshot free = live(engine, 2L * HOUR);
        assertEquals("Free play keeps only its own money", 1_000L, free.net);
        assertEquals(1_000L, engine.metrics(2L * HOUR).net);
        assertEquals("the ended Grind is history", 500L, engine.history().get(0).metrics(2L * HOUR).net);
    }
}
