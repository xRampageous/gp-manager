package com.gpmanager;

import static com.gpmanager.TargetFreshStartTest.HOUR;
import static com.gpmanager.TargetFreshStartTest.coins;
import static com.gpmanager.TargetFreshStartTest.live;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Owner 1.5.2: Free play's Net milestone counts all of Free play; the HUD says when it is reached. */
public class MilestoneTest
{
    static LivePage page()
    {
        LivePage.Actions actions = (LivePage.Actions) java.lang.reflect.Proxy.newProxyInstance(
            LivePage.Actions.class.getClassLoader(), new Class<?>[] {LivePage.Actions.class},
            (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
        return new LivePage(actions, id -> null);
    }

    @Test
    public void itCountsAllOfFreePlayWhileATargetCountsFresh()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 400_000_000L);
        assertTrue(engine.setMilestone(1_000_000_000L));
        engine.setTargets(5_000_000L, null, HOUR);
        LiveSnapshot live = live(engine, HOUR);
        assertEquals("the target counts fresh", 0L, live.net);
        assertEquals("the milestone counts all of Free play", 400_000_000L, live.run);
        assertFalse(live.milestoneReached());

        coins(engine, HOUR + 5L, 600_000_000L);
        assertTrue(live(engine, HOUR + 10L).milestoneReached());
    }

    @Test
    public void aGrindLeavesItAloneAndCannotSetIt()
    {
        Engine engine = TargetFreshStartTest.engine();
        engine.setMilestone(1_000_000_000L);
        engine.startCustom("Vorkath", HOUR);
        assertNull(live(engine, HOUR).milestone);
        assertFalse(engine.setMilestone(5_000_000_000L));
        assertEquals(Long.valueOf(1_000_000_000L), engine.freePlay().milestoneGp);
    }

    /** The HUD+ per-run line measures the whole run, so a target start never moves it. */
    @Test
    public void aTargetStartLeavesTheHudNetBaseWhole()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        HudBuilder builder = new HudBuilder(HudBuilderTest.config(false), null);
        builder.update(live(engine, 10L), f -> true, 10L);
        engine.setTargets(5_000_000L, null, 20L);
        builder.tray.kill("Vorkath");
        builder.tray.kill("Vorkath");
        assertEquals("the whole run over two kills", "Looted · +500/kill",
            builder.update(live(engine, 30L), f -> true, 30L).trayLabel);
    }

    @Test
    public void theTargetsSheetOffersItInFreePlayOnly() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(System.currentTimeMillis());
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        Shell shell = panel.shell;
        GrindsController grinds = new GrindsController(panel);
        assertTrue("a milestone pick", onEdt(() ->
        {
            grinds.openTargets();
            assertEquals("Set a Target", ShellProbe.sheetTitle(shell));
            boolean picked = ShellProbe.pressSheetText(shell, "5b");
            ShellProbe.pressSheet(shell, "Save");
            return picked;
        }));
        assertEquals(Long.valueOf(5_000_000_000L), engine.freePlay().milestoneGp);
        assertNull("a milestone alone sets no target", engine.session().targetGp());
        assertNull(engine.session().sessionStartAt);

        engine.startCustom("Vorkath", System.currentTimeMillis());
        assertFalse("no milestone in a Grind", onEdt(() ->
        {
            grinds.openTargets();
            return ShellProbe.pressSheetText(shell, "5b");
        }));
    }

    static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        java.util.concurrent.atomic.AtomicReference<T> result = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Exception> failure = new java.util.concurrent.atomic.AtomicReference<>();
        javax.swing.SwingUtilities.invokeAndWait(() ->
        {
            try
            {
                result.set(callable.call());
            }
            catch (Exception ex)
            {
                failure.set(ex);
            }
        });
        if (failure.get() != null)
        {
            throw failure.get();
        }
        return result.get();
    }

    /** While Live counts fresh, the line under the Net says what the run holds. */
    @Test
    public void underTheNetLiveSaysWhatTheRunHolds() throws Exception
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 420_000_000L);
        LivePage page = page();
        assertFalse("the whole run needs no total line", onEdt(() ->
        {
            page.apply(live(engine, HOUR));
            return page.total.isVisible();
        }));
        engine.setTargets(5_000_000L, null, HOUR);
        LiveSnapshot live = live(engine, HOUR);
        assertEquals("Free play " + Fmt.signed(420_000_000L), onEdt(() ->
        {
            page.apply(live);
            return page.total.isVisible() ? page.total.getText() : "";
        }));
        assertEquals("Live itself counts fresh", 0L, live.net);
    }

    /** Owner 2026-12-11: a milestone alone derives a whole-run Net goal; a Time top still wins. */
    @Test
    public void aMilestoneAloneDerivesAWholeRunGoalEvenBehindAWindow()
    {
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 1_000L);
        engine.newLive(HOUR);
        coins(engine, HOUR + 5L, 500L);
        assertTrue(engine.setMilestone(5_000L));
        LiveSnapshot live = live(engine, HOUR + 10L);
        assertNotNull("a milestone alone is the Live goal", live.goal);
        assertEquals(5_000L, live.goal.target);
        assertEquals("it counts the whole run, not the open window", 1_500L, live.goal.current);
        assertEquals(1_500L, live.run);
        assertFalse(live.goal.time);

        engine.setTargets(null, HOUR, HOUR + 20L);
        LiveSnapshot timed = live(engine, HOUR + 30L);
        assertTrue("a Time top wins over the milestone", timed.goal.time);
        assertEquals(HOUR, timed.goal.target);
    }

    /** Owner 2026-12-11: the derived milestone goal is presentation only, so a reload re-derives it. */
    @Test
    public void aMilestoneOnlyGoalSurvivesSaveAndReloadByDerivation()
    {
        JsonCodec.bind(new com.google.gson.Gson());
        Engine engine = TargetFreshStartTest.engine();
        coins(engine, 5L, 400_000_000L);
        engine.setMilestone(1_000_000_000L);
        assertEquals(1_000_000_000L, live(engine, HOUR).goal.target);
        String json = new com.google.gson.Gson().toJson(engine.savedState());
        SavedState state = new com.google.gson.Gson().fromJson(json, SavedState.class);
        state.savedAtEpochMillis = HOUR;
        Engine restored = TargetFreshStartTest.engine();
        restored.restoreProfile("milestone-roundtrip", state, HOUR);
        assertEquals(Long.valueOf(1_000_000_000L), restored.freePlay().milestoneGp);
        assertNull("still no top target after reload", restored.session().targetGp());
        assertNull(restored.session().sessionStartAt);
        LiveSnapshot live = live(restored, HOUR);
        assertNotNull("the goal re-derives after reload", live.goal);
        assertEquals(1_000_000_000L, live.goal.target);
        assertEquals(400_000_000L, live.goal.current);
    }

    @Test
    public void aFactoryResetClearsIt()
    {
        Engine engine = TargetFreshStartTest.engine();
        engine.setMilestone(1_000_000_000L);
        engine.resetData(HOUR);
        engine.ensureSession(HOUR);
        assertNull(engine.freePlay().milestoneGp);
    }
}
