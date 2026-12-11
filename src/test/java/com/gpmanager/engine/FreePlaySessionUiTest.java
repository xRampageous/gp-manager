package com.gpmanager;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** Free play's session row, header state and End's saved copy (owner design A). */
public class FreePlaySessionUiTest {
    static final long MINUTE = 60_000L;
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void sessionRowIsOnlyShownWithAnOpenWindow() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SidebarPanel panel = RateRestartTest.panel(engine);
            show(panel);
            assertNull("no window, no session row", end(panel));
            engine.newLive(MINUTE); show(panel);
            assertNotNull("New opens the session row", end(panel));
            assertTrue("the row names Session", labels(free(panel)).contains("Session"));
            end(panel).doClick(); show(panel);
            assertNull("End closes the session row", end(panel));
            assertNull(engine.session().sessionStartAt);
            assertTrue("an empty window saves nothing", engine.saved.isEmpty());
            return null;
        });
    }

    @Test public void sessionRowShowsTheWindowClockAndNet() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.newLive(MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SafeMath.clock = () -> MINUTE + 62_000L;
            SidebarPanel panel = RateRestartTest.panel(engine);
            show(panel);
            assertTrue("the row uses the session clock and Net: " + labels(free(panel)),
                labels(free(panel)).stream().anyMatch(label -> label.contains("1:02 · +500")));
            assertEquals("the header keeps the whole run", GrindsPage.valueText(1_500L), headerNet(panel));
            return null;
        });
    }

    @Test public void headerStaysCurrentThroughPauseResumeAndGrindCycles() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.newLive(MINUTE);
            SafeMath.clock = () -> 2L * MINUTE;
            SidebarPanel panel = RateRestartTest.panel(engine);
            show(panel);
            assertTrue(header(panel, "Current"));
            engine.togglePause(2L * MINUTE); show(panel);
            assertTrue("a real pause reads Paused", header(panel, "Paused"));
            assertNotNull("a paused window keeps its row", end(panel));
            engine.togglePause(2L * MINUTE); show(panel);
            assertTrue("resuming in the same minute returns to Current", header(panel, "Current"));
            engine.startCustom("Vorkath", 2L * MINUTE); show(panel);
            assertTrue("the set-aside Free play reads Paused", header(panel, "Paused"));
            SafeMath.clock = () -> 3L * MINUTE;
            engine.finishCustom(3L * MINUTE); show(panel);
            assertTrue("stopping the Grind returns Free play to Current", header(panel, "Current"));
            assertNotNull("the row returns with the window", end(panel));
            return null;
        });
    }

    @Test public void endingFromTheRowSavesOneCopyAndFoldsTheWholeRun() throws Exception {
        onEdt(() -> {
            Engine engine = SavedSessionTest.window();
            SidebarPanel panel = SavedSessionTest.panel(engine);
            show(panel);
            end(panel).doClick(); show(panel);
            assertEquals("End saves the window", 1, engine.saved.size());
            String id = engine.saved.get(0).id;
            Session copy = engine.saved.get(0).session;
            assertEquals(500L, copy.metrics(2L * MINUTE).net);
            assertEquals(MINUTE, copy.startedAt);
            assertNull("End folds the boundary", engine.session().sessionStartAt);
            assertEquals("the live run is whole", 1_500L, TargetFreshStartTest.live(engine, 2L * MINUTE).net);
            assertEquals("All Time counts once", 1_500L, GrindsData.allTime(engine, 2L * MINUTE).net);
            assertTrue(engine.history().isEmpty());
            assertNull("the row is gone after End", end(panel));
            FixtureReads.LedgerView ledger = FixtureReads.ledger(engine, 2L * MINUTE,
                new LedgerData.Entry(LedgerData.Scope.HISTORY, id, copy.name()));
            assertTrue(ledger.readonly);
            assertEquals(500L, ledger.net);
            assertTrue(ledger.balanced);
            Table.Row row = SidebarPanelProbe.previousRow(panel, id);
            assertNotNull("the copy is in PREVIOUS", row);
            assertEquals("Saved", row.qty);
            return null;
        });
    }

    @Test public void repeatedEndUnderATargetSavesOneCopy() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).endFreePlay();
            assertEquals("first End saves the window", 1, engine.saved.size());
            assertNull("End closes the target window", engine.session().sessionStartAt);
            // Owner 2026-12-11 supersedes the 2026-12-02 design: End also ends the goal.
            assertNull("End ends the Net goal", engine.session().targetGp());
            assertNull("End ends the Active goal", engine.session().timeTargetMillis());
            assertNull("no goal card after End", TargetFreshStartTest.live(engine, 2L * MINUTE).goal);
            new GrindsController(panel).endFreePlay();
            assertEquals("a repeated End must not save the window again", 1, engine.saved.size());
            assertNull(engine.session().sessionStartAt);
            assertNull("a repeated End leaves the goal ended", engine.session().targetGp());
            return null;
        });
    }

    @Test public void endingATargetWindowAllowsAStartGrind() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).endFreePlay();
            assertNull(engine.session().sessionStartAt);
            assertNull("End ends the goal", TargetFreshStartTest.live(engine, 2L * MINUTE).goal);
            assertNull(engine.session().targetGp());
            assertTrue("after End, a Grind can start", engine.startGrind("Vorkath", null, null, null, 2L * MINUTE));
            assertTrue(engine.customActive());
            return null;
        });
    }

    /**
     * Owner 2026-12-11 (superseding the 2026-12-02 expectation that the aim survived): a Free play
     * Net and Active target window, End, then a Start through the UI's switch guard. End ends the
     * goal; the Start still goes through with no block.
     */
    @Test public void endingATargetWindowStartsAGrindThroughTheUiWithItsGoalEnded() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, 2L * 3_600_000L, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            GrindsController grinds = new GrindsController(panel);
            grinds.endFreePlay();
            assertNull("End closes the window", engine.session().sessionStartAt);
            assertNull("End ends the goal", TargetFreshStartTest.live(engine, 2L * MINUTE).goal);
            assertNull("the Free play Net goal is ended", engine.session().targetGp());
            assertNull("the Free play Active goal is ended", engine.session().timeTargetMillis());
            grinds.startGrind("Vorkath", null, null, null);
            String notice = ShellProbe.noticeText(panel.shell);
            assertTrue("the Start went through: " + notice, notice.contains("Vorkath started"));
            assertFalse("no block notice: " + notice, notice.contains("Free play session first"));
            assertTrue(engine.customActive());
            assertEquals("Vorkath", engine.session().name());
            assertNull("starting a Grind does not resurrect the ended goal", engine.freePlay().targetGp());
            assertNull(engine.freePlay().timeTargetMillis());
            return null;
        });
    }

    /** Owner live 2026-12-11: ending a session under both targets ends the goal too. */
    @Test public void endingASessionWithBothTargetsEndsTheGoalAndShowsSetGoal() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, 2L * 3_600_000L, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SafeMath.clock = () -> 2L * MINUTE;
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).endFreePlay();
            assertNull("End closes the window", engine.session().sessionStartAt);
            assertNull("the Net goal ends", engine.session().targetGp());
            assertNull("the Active goal ends", engine.session().timeTargetMillis());
            assertNull("no goal card", TargetFreshStartTest.live(engine, 2L * MINUTE).goal);
            assertEquals("the whole run is unchanged by End", 1_500L,
                TargetFreshStartTest.live(engine, 2L * MINUTE).net);
            assertEquals("the window copy is saved", 1, engine.saved.size());
            Session copy = engine.saved.get(0).session;
            assertEquals(500L, copy.metrics(2L * MINUTE).net);
            assertNull("the copy records no Net aim", copy.targetGp());
            assertNull("the copy records no Active aim", copy.timeTargetMillis());
            SidebarPanelProbe.refresh(panel);
            LivePage page = SidebarPanelProbe.livePage(panel);
            AbstractButton setGoal = DirectHeaderControlsTest.find(page.body(), "Set goal");
            assertNotNull("Set goal is offered again", setGoal);
            assertTrue("Set goal is visible with no goal", setGoal.isVisible());
            return null;
        });
    }

    @Test public void aTargetSetAfterEndStartsAgainAtZero() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).endFreePlay();
            engine.setTargets(5_000_000L, null, 2L * MINUTE);
            LiveSnapshot fresh = TargetFreshStartTest.live(engine, 2L * MINUTE);
            assertNotNull("the new goal shows", fresh.goal);
            assertEquals("progress starts at zero", 0L, fresh.goal.current);
            assertEquals("the whole run is still there", 1_500L, fresh.run);
            TargetFreshStartTest.coins(engine, 2L * MINUTE + 5L, 250L);
            assertEquals(250L, TargetFreshStartTest.live(engine, 3L * MINUTE).goal.current);
            return null;
        });
    }

    /** The hero End is a different path: it must not end the finished Grind's recorded targets. */
    @Test public void heroEndKeepsTheFinishedGrindsTargetsAndLeavesFreePlayClean() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            assertTrue(engine.startGrind("Vorkath", null, 5_000_000L, 2L * 3_600_000L, MINUTE));
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SafeMath.clock = () -> 2L * MINUTE;
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).endGrind();
            assertFalse("hero End closes the custom", engine.customActive());
            assertNull("clean Free play shows no goal", TargetFreshStartTest.live(engine, 2L * MINUTE).goal);
            assertEquals(1_000L, TargetFreshStartTest.live(engine, 2L * MINUTE).net);
            Session finished = engine.history().get(0);
            assertEquals("the finished run keeps its Net target", Long.valueOf(5_000_000L), finished.targetGp());
            assertEquals("the finished run keeps its Active target", Long.valueOf(2L * 3_600_000L),
                finished.timeTargetMillis());
            var plan = engine.grindNamed("Vorkath");
            assertNotNull("the saved Grind definition survives", plan);
            assertEquals(Long.valueOf(5_000_000L), plan.targetGp());
            assertEquals(Long.valueOf(2L * 3_600_000L), plan.timeTargetMillis());
            return null;
        });
    }

    @Test public void theLiveTotalIsNoLongerASaveClick() throws Exception {
        onEdt(() -> {
            Engine engine = SavedSessionTest.window();
            SidebarPanel panel = SavedSessionTest.panel(engine);
            DirectHeaderControlsTest.click(panel.live.total);
            assertNotEquals("Save session?", ShellProbe.sheetTitle(panel.shell));
            assertTrue(engine.saved.isEmpty());
            assertEquals(Long.valueOf(MINUTE), engine.session().sessionStartAt);
            assertFalse(panel.live.total.getToolTipText().toLowerCase().contains("click"));
            return null;
        });
    }

    @Test public void endingAnEmptyWindowSavesNothing() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            engine.newLive(MINUTE);
            SidebarPanel panel = SavedSessionTest.panel(engine);
            new GrindsController(panel).endFreePlay();
            assertTrue("an empty window has no copy", engine.saved.isEmpty());
            assertNull(engine.session().sessionStartAt);
            assertEquals(1_000L, TargetFreshStartTest.live(engine, 2L * MINUTE).net);
            assertTrue(engine.history().isEmpty());
            return null;
        });
    }

    @Test public void aGrindNeverOffersTheFreePlayEnd() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.startCustom("Vorkath", 0L);
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).newSession();
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertFalse(buttons.contains("New session"));
            assertFalse(buttons.contains("End session"));
            assertTrue(engine.saved.isEmpty());
            show(panel);
            assertNull("no Free play session row under a Grind run", end(panel));
            return null;
        });
    }

    @Test public void liveHeroReadsLiveNormallyAndCurrentDuringASession() {
        Engine engine = TargetFreshStartTest.engine();
        LiveSnapshot whole = TargetFreshStartTest.live(engine, 20L);
        assertEquals("", LivePage.wordOf(whole));
        engine.newLive(20L);
        LiveSnapshot current = TargetFreshStartTest.live(engine, 30L);
        assertEquals("CURRENT", LivePage.wordOf(current));
        current.paused = true;
        assertEquals("PAUSED", LivePage.wordOf(current));
        current.paused = false; current.idle = true;
        assertEquals("AWAY", LivePage.wordOf(current));
        current.idle = false; current.offline = true;
        assertEquals("LOGGED OUT", LivePage.wordOf(current));
    }

    static JComponent free(SidebarPanel panel) {
        return SidebarPanelProbe.grindsSection(panel, "free");
    }

    static AbstractButton end(SidebarPanel panel) {
        return DirectHeaderControlsTest.find(free(panel), "End");
    }

    static void show(SidebarPanel panel) {
        panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
    }

    static boolean header(SidebarPanel panel, String state) {
        return DirectHeaderControlsTest.anyLabel(free(panel), state);
    }

    static String headerNet(SidebarPanel panel) {
        for (Component child : free(panel).getComponents())
            for (Component label : ((java.awt.Container) child).getComponents())
                if (label instanceof JLabel && ((JLabel) label).getText().startsWith("+")) return ((JLabel) label).getText();
        return "";
    }

    static List<String> labels(Component root) {
        List<String> out = new ArrayList<>();
        if (root instanceof JLabel) out.add(((JLabel) root).getText());
        if (root instanceof java.awt.Container)
            for (Component child : ((java.awt.Container) root).getComponents()) out.addAll(labels(child));
        return out;
    }
}
