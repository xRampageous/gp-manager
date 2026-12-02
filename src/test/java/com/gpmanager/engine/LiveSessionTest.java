package com.gpmanager;

import static com.gpmanager.TargetFreshStartTest.HOUR;
import static com.gpmanager.TargetFreshStartTest.coins;
import static com.gpmanager.TargetFreshStartTest.live;
import static com.gpmanager.TargetFreshStartTest.recentTotal;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Owner 1.5.2: one reset flow. The ACTIVE clock starts a new Live session (Net, Recent, GP/h and
 * the clock at zero); a target starts one too; the run keeps every row and its whole total.
 */
public class LiveSessionTest
{
    @Test
    public void aNewSessionStartsLiveAtZeroAndTheRunKeepsEverything()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        engine.newLive(HOUR);
        LiveSnapshot fresh = live(engine, HOUR);
        assertEquals(0L, fresh.net);
        assertEquals(0L, fresh.income);
        assertEquals(0L, fresh.elapsed);
        assertEquals(0L, fresh.rate);
        assertTrue("Recent starts empty", fresh.recent.isEmpty());
        assertTrue("the run total line shows", fresh.fresh);
        assertEquals("the run keeps its whole total", 1_000L, fresh.run);

        coins(engine, HOUR + 5L, 500L);
        LiveSnapshot later = live(engine, 2 * HOUR);
        assertEquals(500L, later.net);
        assertEquals(500L, recentTotal(later));
        assertEquals(HOUR, later.elapsed);
        assertEquals(500L, later.rate);
        assertEquals(2, engine.session().transactions().size());
        assertEquals(1_500L, engine.metrics(2 * HOUR).net);
    }

    @Test
    public void aNewSessionDuringATargetStartsTheTargetAgain()
    {
        Engine engine = TargetFreshStartTest.engine();
        engine.setTargets(5_000_000L, null, 0L);
        coins(engine, 5L, 1_000L);
        engine.newLive(HOUR);
        assertEquals(0L, live(engine, HOUR).goal.current);
        coins(engine, HOUR + 5L, 300L);
        assertEquals(300L, live(engine, 2 * HOUR).goal.current);
    }

    /** The run total under the Net brings the whole run back to Live; a running target stays. */
    @Test
    public void theRunTotalShowsTheWholeRunAgain()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        engine.newLive(HOUR);
        coins(engine, HOUR + 5L, 500L);
        engine.showWholeRun();
        LiveSnapshot whole = live(engine, 2 * HOUR);
        assertFalse(whole.fresh);
        assertEquals(1_500L, whole.net);
        assertEquals(1_500L, recentTotal(whole));
        assertEquals(2 * HOUR, whole.elapsed);

        engine.setTargets(5_000_000L, null, 2 * HOUR);
        engine.showWholeRun();
        LiveSnapshot closed = live(engine, 2 * HOUR);
        assertFalse("End closes a target window", closed.fresh);
        assertEquals(1_500L, closed.net);
        assertEquals(0L, closed.goal.current);
        engine.setTargets(null, null, 2 * HOUR);
        engine.showWholeRun();
        assertEquals("after Done it can", 1_500L, live(engine, 2 * HOUR).net);
    }

    @Test
    public void theWholeRunHasNoTotalLine()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        assertFalse(live(engine, HOUR).fresh);
    }

    @Test
    public void theLiveClockEndsOnlyACustomGrindAndKeepsItsHistory() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - HOUR;
        engine.startCustom("TEST", now);
        coins(engine, now + 5L, 500L);
        SidebarPanel panel = MilestoneTest.onEdt(() ->
            new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        MilestoneTest.onEdt(() ->
        {
            new GrindsController(panel).newSession();
            var buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            assertTrue("Grind controls offer the phase Reset", buttons.contains("Reset"));
            assertFalse("Grind controls have no Target", buttons.contains("Target\u2026"));
            assertFalse("Grind controls have no New session", buttons.contains("New session"));
            assertFalse(buttons.contains("Restart GP/h"));
            assertFalse(buttons.contains("Restore time"));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            DirectHeaderControlsTest.find(panel.plans.runLists, "Stop").doClick();
            return null;
        });
        assertFalse("End ends at once", engine.customActive());
        assertTrue("history keeps the ended Grind", engine.history().stream()
            .anyMatch(run -> "TEST".equals(run.name()) && run.metrics(now + HOUR).net == 500L));

        Engine free = PresentationLifecycleTest.engine();
        free.ensureSession(now);
        SidebarPanel freePanel = MilestoneTest.onEdt(() ->
            new SidebarPanel(free, PresentationLifecycleTest.config(), null, null, null));
        assertFalse("Free play keeps Reset and has no End Grind", MilestoneTest.onEdt(() ->
        {
            new GrindsController(freePanel).newSession();
            var buttons = ShellProbe.sheetButtonTexts(freePanel.shell);
            assertTrue(buttons.contains("Reset"));
            assertTrue(buttons.contains("Target…"));
            assertFalse(buttons.contains("New session"));
            assertFalse(buttons.contains("Restart GP/h"));
            assertFalse(buttons.contains("Restore time"));
            assertFalse("End needs an open session", buttons.contains("End session"));
            ShellProbe.pressSheet(freePanel.shell, "Reset");
            freePanel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(freePanel);
            assertNotNull("the Free play session row offers End", DirectHeaderControlsTest.find(
                SidebarPanelProbe.grindsSection(freePanel, "free"), "End"));
            return buttons.stream().anyMatch(text -> text.startsWith("End ") && !text.equals("End session"));
        }));
    }

    @Test
    public void theClockKeepsTheSimpleReset() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(System.currentTimeMillis() - HOUR);
        SidebarPanel panel = MilestoneTest.onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        Shell shell = panel.shell;
        GrindsController grinds = new GrindsController(panel);
        assertEquals("Session", MilestoneTest.onEdt(() ->
        {
            grinds.newSession();
            String title = ShellProbe.sheetTitle(shell);
            ShellProbe.pressSheet(shell, "Reset");
            return title;
        }));
        assertTrue(engine.session().sessionStartAt != null);
    }
}
