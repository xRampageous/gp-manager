package com.gpmanager;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.function.LongSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static com.gpmanager.TargetFreshStartTest.*;
import static org.junit.Assert.*;

/** Returning to whole-run bookings restores its clock; an optional previous clock stays frozen. */
public class RateClockRestoreTest {
    private LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; JsonCodec.bind(new Gson()); }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void restoreOriginalTimeKeepsAFreshReceiptWindowAndItsNet() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            coins(engine, 5L, 566_329L);
            engine.newLive(16L * HOUR);
            coins(engine, 16L * HOUR + 5L, 34_000L);
            LiveSnapshot before = live(engine, 17L * HOUR);
            assertEquals(34_000L, before.net);
            assertClock(engine, 17L * HOUR, HOUR, 34_000L);
            choose(engine, 17L * HOUR, "Restore time");
            LiveSnapshot after = live(engine, 17L * HOUR);
            assertTrue(after.fresh);
            assertEquals(before.net, after.net);
            assertEquals(before.run, after.run);
            assertEquals(recentTotal(before), recentTotal(after));
            assertClock(engine, 17L * HOUR, 17L * HOUR, 2_000L);
            assertEquals(600_329L, engine.metrics(17L * HOUR).net);
            assertEquals(17L * HOUR, engine.metrics(17L * HOUR).elapsed);
            return null;
        });
    }

    @Test public void anotherRestartOrNewSessionStartsAtZeroAfterRestoring() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            coins(engine, 5L, 34_000L);
            choose(engine, 16L * HOUR, "Restart GP/h");
            choose(engine, 17L * HOUR, "Restore time");
            assertClock(engine, 17L * HOUR, 16L * HOUR, 2_125L);
            choose(engine, 17L * HOUR, "Restart GP/h");
            assertClock(engine, 17L * HOUR, 0L, 0L);
            assertClock(engine, 17L * HOUR + MINUTE, MINUTE, 2_040_000L);
            choose(engine, 18L * HOUR, "Restore time");
            choose(engine, 18L * HOUR, "New session");
            assertClock(engine, 18L * HOUR, 0L, 0L);
            assertEquals(0L, live(engine, 18L * HOUR).net);
            return null;
        });
    }

    @Test public void restoringWhilePausedKeepsTargetsAndExcludesPausedTime() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.setTargets(100_000L, 20L * HOUR, 0L);
            engine.setMilestone(400_000L);
            coins(engine, 5L, 34_000L);
            engine.togglePause(16L * HOUR);
            LiveSnapshot before = live(engine, 17L * HOUR);
            choose(engine, 17L * HOUR, "Restart GP/h");
            assertClock(engine, 17L * HOUR, 0L, 0L);
            choose(engine, 17L * HOUR, "Restore time");
            LiveSnapshot restored = live(engine, 18L * HOUR);
            assertTrue(engine.session().paused);
            assertClock(engine, 18L * HOUR, 16L * HOUR, 2_125L);
            assertEquals(before.goal.current, restored.goal.current);
            assertEquals(before.goal.remaining, restored.goal.remaining);
            assertEquals(before.milestone, restored.milestone);
            engine.togglePause(18L * HOUR);
            assertClock(engine, 19L * HOUR, 17L * HOUR, 2_000L);
            assertEquals(34_000L, engine.metrics(19L * HOUR).net);
            return null;
        });
    }

    @Test public void resetAndRestoredClocksSurviveRelogAndStayWithTheirProfile() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            coins(engine, 5L, 34_000L);
            engine.newLive(16L * HOUR);
            coins(engine, 16L * HOUR + 5L, 34_000L);
            engine.showWholeRun();
            engine.togglePause(17L * HOUR);
            SafeMath.clock = () -> 17L * HOUR;
            Gson gson = new Gson();
            Engine loaded = RateRestartTest.load(gson.toJsonTree(engine.exportState()).getAsJsonObject(), 20L * HOUR);
            assertClock(loaded, 20L * HOUR, 17L * HOUR, 4_000L);
            choose(loaded, 20L * HOUR, "Restore time");
            assertClock(loaded, 20L * HOUR, 17L * HOUR, 4_000L);
            loaded.togglePause(20L * HOUR);
            Engine again = RateRestartTest.load(gson.toJsonTree(loaded.exportState()).getAsJsonObject(), 24L * HOUR);
            assertClock(again, 24L * HOUR, 17L * HOUR, 4_000L);
            again.restoreProfile("another-owner", new SavedState(), 24L * HOUR);
            again.ensureSession(24L * HOUR);
            assertEquals(0L, live(again, 24L * HOUR).net);
            assertClock(again, 24L * HOUR, 0L, 0L);
            return null;
        });
    }

    @Test public void onlyTheExactOriginalStartPairMayReachBeforeTheReceiptWindow() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            engine.newLive(16L * HOUR);
            coins(engine, 16L * HOUR + 5L, 34_000L);
            JsonObject json = new Gson().toJsonTree(engine.exportState()).getAsJsonObject();
            JsonObject run = json.getAsJsonObject("generalSession");
            long[][] invalid = {{-1L, 0L}, {1L, 0L}, {0L, -1L}, {0L, HOUR}, {18L * HOUR, 0L}};
            for (long[] marks : invalid) {
                run.addProperty("rateStartAt", marks[0]);
                run.addProperty("rateSetMillis", marks[1]);
                Engine loaded = RateRestartTest.load(json, 17L * HOUR);
                assertClock(loaded, 17L * HOUR, HOUR, 34_000L);
            }
            run.addProperty("rateStartAt", 0L);
            run.addProperty("rateSetMillis", 0L);
            Engine restored = RateRestartTest.load(json, 17L * HOUR);
            assertClock(restored, 17L * HOUR, 17L * HOUR, 2_000L);
            return null;
        });
    }

    /**
     * Owner 2026-12-02: the defective ada23b61 load shape (a target and a session window, but the
     * legacy original-start rate pair with rateSetMillis 0) must fall back to the window instead of
     * reading the whole run. The no-target legacy pair above keeps its whole-run clock.
     */
    @Test public void theDefectiveTargetedStartPairFallsBackToItsSessionWindow() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            coins(engine, 5L, 1_000L);
            engine.setTargets(5_000_000L, HOUR, 10L * HOUR);
            coins(engine, 10L * HOUR + 5L, 500L);
            JsonObject json = new Gson().toJsonTree(engine.exportState()).getAsJsonObject();
            JsonObject run = json.getAsJsonObject("generalSession");
            run.addProperty("rateStartAt", run.get("startedAtEpochMillis").getAsLong());
            run.addProperty("rateSetMillis", 0);
            Engine loaded = RateRestartTest.load(json, 11L * HOUR);
            assertClock(loaded, 11L * HOUR, HOUR, 500L);
            LiveSnapshot after = live(loaded, 11L * HOUR);
            assertEquals("the target keeps its progress", 500L, after.goal.current);
            assertEquals(500L, after.net);
            return null;
        });
    }

    @Test public void cancelLeavesStateAndAnIdleRestoreDoesNothing() throws Exception {
        onEdt(() -> {
            Engine engine = engine();
            coins(engine, 5L, 34_000L);
            choose(engine, 16L * HOUR, "Restart GP/h");
            SafeMath.clock = () -> 17L * HOUR;
            SidebarPanel panel = RateRestartTest.panel(engine);
            new GrindsController(panel).newSession();
            assertTrue(ShellProbe.sheetButtonTexts(panel.shell).contains("Reset"));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            assertClock(engine, 17L * HOUR, HOUR, 34_000L);
            Engine idle = PresentationLifecycleTest.engine();
            choose(idle, 17L * HOUR, "Restore time");
            assertNull(idle.session());
            assertTrue(idle.history().isEmpty());
            return null;
        });
    }

    @Test public void sessionHelpFitsTheNarrowSheet() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = RateRestartTest.panel(engine());
            new GrindsController(panel).newSession();
            for (int width : new int[]{213, 225, 300}) {
                DirectHeaderControlsTest.size(panel.shell.sheet, width);
                boolean found = false;
                java.util.ArrayDeque<java.awt.Component> pending = new java.util.ArrayDeque<>();
                pending.add(panel.shell.sheet);
                while (!pending.isEmpty()) {
                    java.awt.Component component = pending.removeFirst();
                    if (component instanceof java.awt.Container)
                        java.util.Collections.addAll(pending, ((java.awt.Container) component).getComponents());
                    if (component instanceof javax.swing.JLabel
                            && ((javax.swing.JLabel) component).getText().contains(
                                    "Reset zeros Net, Recent and the clock")) {
                        found = true;
                        assertTrue("help fits the inner sheet at " + width + ": preferred "
                                        + component.getPreferredSize().width + ", width " + component.getWidth(),
                                component.getPreferredSize().width <= component.getWidth());
                    }
                }
                assertTrue("Session has readable help", found);
            }
            return null;
        });
    }

    @Test public void compactControlsKeepOneResetTargetAndCancel() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = RateRestartTest.panel(engine());
            new GrindsController(panel).newSession();
            java.util.List<javax.swing.JButton> buttons = ShellProbe.sheetButtons(panel.shell);
            javax.swing.JButton reset = buttons.stream().filter(b -> b.getText().equals("Reset")).findFirst().get();
            javax.swing.JButton target = buttons.stream().filter(b -> b.getText().equals("Target…")).findFirst().get();
            javax.swing.JButton cancel = buttons.stream().filter(b -> b.getText().equals("Cancel")).findFirst().get();
            javax.swing.JButton discard = buttons.stream().filter(b -> b.getText().equals("Discard")).findFirst().get();
            assertEquals(4, buttons.size());
            assertSame("all four choices share the footer", reset.getParent(), cancel.getParent());
            assertSame(target.getParent(), cancel.getParent());
            assertSame(discard.getParent(), cancel.getParent());
            for (int width : new int[]{173, 185, 260}) {
                DirectHeaderControlsTest.size(panel.shell.sheet, width);
                assertTrue("compact sheet at " + width, panel.shell.sheet.getHeight() <= 220);
                for (javax.swing.JButton button : buttons) {
                    java.awt.Rectangle box = DirectHeaderControlsTest.bounds(button, panel.shell.sheet);
                    assertTrue(button.getText() + " stays inside at " + width,
                            box.x >= 0 && box.getMaxX() <= width && box.y >= 0
                                    && box.getMaxY() <= panel.shell.sheet.getHeight());
                    assertTrue(button.getText() + " stays readable at " + width,
                            button.getFontMetrics(button.getFont()).stringWidth(button.getText())
                                    + button.getInsets().left + button.getInsets().right <= button.getWidth());
                }
            }
            return null;
        });
    }

    static void choose(Engine engine, long at, String choice) {
        SafeMath.clock = () -> at;
        if ("Restart GP/h".equals(choice)) EngineProbe.restartRate(engine, at, true);
        else if ("Restore time".equals(choice)) EngineProbe.restoreRate(engine, at);
        else if ("New session".equals(choice)) engine.newLive(at);
    }

    private static void assertClock(Engine engine, long at, long elapsed, long rate) {
        LiveSnapshot live = live(engine, at);
        assertEquals("Live Active Time", elapsed, live.elapsed);
        if (elapsed >= MINUTE || elapsed == 0L) assertEquals(rate, live.rate);
        assertEquals(elapsed >= MINUTE, live.ready);
        HudBuilder builder = new HudBuilder(HudBuilderTest.config(false), null);
        HudFrame hud = builder.update(live, f -> true, at);
        assertEquals(builder.timer(elapsed), hud.timer);
        assertEquals(LivePage.rateText(live.ready, rate), hud.rate);
    }
}
