package com.gpmanager;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** H2's one-line CURRENT header, the Start slot and the simple Reset sheets. */
public class GrindSlotUiTest {
    static final long MINUTE = 60_000L;
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void startRowIsOnlyShownWithoutACustomGrindAndOpensStart() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            assertNull("no page bar", panel.plans.pageBar());
            AbstractButton start = DirectHeaderControlsTest.find(panel.plans.runLists, "Start");
            assertNotNull("no custom Grind, so Start", start);
            assertNull("no Stop without a custom Grind", DirectHeaderControlsTest.find(panel.plans.runLists, "Stop"));
            assertNull("no hero End without a custom Grind", DirectHeaderControlsTest.find(panel.plans.runLists, "End"));
            start.doClick();
            assertEquals("Start Grind", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            engine.startCustom("Vorkath", MINUTE);
            SidebarPanelProbe.refresh(panel);
            assertNull("a custom Grind replaces Start", DirectHeaderControlsTest.find(panel.plans.runLists, "Start"));
            assertFalse("no false Start row", labels(panel.plans.runLists).contains("No Grind running"));
            assertNull("and shows no header Stop", DirectHeaderControlsTest.find(panel.plans.runLists, "Stop"));
            assertNotNull("and shows End on the current card", DirectHeaderControlsTest.find(panel.plans.runLists, "End"));
            return null;
        });
    }

    @Test public void headerShowsTheRunClockAndNetAndEndFinishesToPrevious() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
            engine.startGrind("Vorkath", plan.id(), null, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SafeMath.clock = () -> 2L * MINUTE;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            String id = engine.session().id();
            JComponent section = SidebarPanelProbe.grindsSection(panel, plan.id());
            List<String> labels = labels(section);
            assertTrue("state pill: " + labels, labels.contains("Live"));
            assertTrue("clock takes the rate slot: " + labels, labels.contains("1:00"));
            assertTrue("Net stays visible: " + labels, labels.contains("+500"));
            assertFalse("the old Grind status row is gone: " + labels,
                labels.stream().anyMatch(text -> text.contains("1:00 \u00b7 +500")));
            assertTrue("the hero row names the running state: " + labels, labels.contains("Running"));
            assertNull("no header Stop anywhere", DirectHeaderControlsTest.find(panel.plans.runLists, "Stop"));
            AbstractButton end = DirectHeaderControlsTest.find(section, "End");
            assertNotNull("the current card carries End", end);
            for (int width : new int[]{213, 225, 300}) {
                DirectHeaderControlsTest.size(panel.plans.runLists, width);
                assertTrue("End stays inside " + width,
                    DirectHeaderControlsTest.bounds(end, panel.plans.runLists).getMaxX() <= width);
            }
            assertEquals("225 keeps the header line plus the hero row", 48, section.getPreferredSize().height);
            end.doClick();
            assertFalse("End ends the custom Grind", engine.customActive());
            SidebarPanelProbe.refresh(panel);
            assertNotNull("the finished run is in PREVIOUS", SidebarPanelProbe.previousRow(panel, id));
            assertNotNull("Start returns after End", DirectHeaderControlsTest.find(panel.plans.runLists, "Start"));
            return null;
        });
    }

    @Test public void sessionSheetHasResetTargetAndCancel() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            TargetFreshStartTest.coins(engine, 5L, 1_000L);
            SafeMath.clock = () -> MINUTE;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).newSession();
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertEquals(List.of("Reset", "Target\u2026", "Discard", "Cancel"), buttonTexts(panel));
            assertTrue("the simple help", labels(panel.shell.sheet).stream()
                .anyMatch(text -> text.contains("Reset zeros Net, Recent and the clock")));
            assertFalse("no rate-only restart", buttonTexts(panel).contains("Restart GP/h"));
            assertFalse("no restore", buttonTexts(panel).contains("Restore time"));
            assertFalse("no new session", buttonTexts(panel).contains("New session"));
            ShellProbe.pressSheet(panel.shell, "Target\u2026");
            assertEquals("the existing targets sheet opens", "Set a Target", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            new GrindsController(panel).newSession();
            ShellProbe.pressSheet(panel.shell, "Reset");
            assertEquals("the Reset starts the window", Long.valueOf(MINUTE), engine.session().sessionStartAt);
            assertTrue("no reset saves a copy", engine.saved.isEmpty());
            assertEquals("the live total stays", 1_000L, engine.metrics(MINUTE).net);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            assertNotNull("the End row appears", DirectHeaderControlsTest.find(
                SidebarPanelProbe.grindsSection(panel, "free"), "End"));
            return null;
        });
    }

    @Test public void grindSheetHasOneResetAndNoConfirmation() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.startCustom("Vorkath", MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            SafeMath.clock = () -> 2L * MINUTE;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).newSession();
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            assertEquals(List.of("Reset", "Discard", "Cancel"), buttonTexts(panel));
            assertTrue("the phase help", labels(panel.shell.sheet).stream()
                .anyMatch(text -> text.contains("Reset zeros Net, GP/h and the clock")));
            assertFalse("no Target on the Grind sheet", buttonTexts(panel).contains("Target\u2026"));
            assertFalse("no rate-only restart", buttonTexts(panel).contains("Restart GP/h"));
            assertFalse("no restore", buttonTexts(panel).contains("Restore time"));
            ShellProbe.pressSheet(panel.shell, "Reset");
            assertEquals("Reset acts immediately", Long.valueOf(2L * MINUTE), engine.session().sessionStartAt);
            assertEquals("the phase is zero", 0L, TargetFreshStartTest.live(engine, 2L * MINUTE).net);
            assertEquals("the whole Grind stays", 500L, engine.metrics(2L * MINUTE).net);
            assertTrue("no reset saves a copy", engine.saved.isEmpty());
            assertTrue(engine.history().isEmpty());
            return null;
        });
    }

    @Test public void phaseHeaderShowsTheWindowAndWholeTooltip() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
            engine.startGrind("Vorkath", plan.id(), 5_000_000L, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            engine.resetGrind(2L * MINUTE);
            TargetFreshStartTest.coins(engine, 2L * MINUTE + 5L, 300L);
            SafeMath.clock = () -> 3L * MINUTE;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            JComponent section = SidebarPanelProbe.grindsSection(panel, plan.id());
            List<String> labels = labels(section);
            assertTrue("a live phase reads Live: " + labels, labels.contains("Live"));
            assertTrue("phase Net: " + labels, labels.contains("+300"));
            assertTrue("phase clock: " + labels, labels.contains("1:00"));
            assertFalse("the header does not show the whole total", labels.contains("+800"));
            assertTrue("the tooltip keeps the whole Net",
                DirectHeaderControlsTest.anyLabelTooltip(section, "+800 gp"));
            assertTrue("the tooltip keeps the whole Active Time",
                DirectHeaderControlsTest.anyLabelTooltip(section, "2m 00s active"));
            for (int width : new int[]{225, 300}) {
                panel.plans.runLists.setSize(width, 300); panel.plans.applySections();
                assertEquals(width + " keeps the header line plus the hero row", 48,
                    SidebarPanelProbe.grindsSection(panel, plan.id()).getPreferredSize().height);
            }
            panel.plans.runLists.setSize(213, 300); panel.plans.applySections();
            assertEquals("213 wraps the actions above the hero row", 66,
                SidebarPanelProbe.grindsSection(panel, plan.id()).getPreferredSize().height);
            return null;
        });
    }

    @Test public void archivedLiveCustomKeepsHeaderAndEndWithoutStart() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
            engine.startGrind("Vorkath", plan.id(), null, null, MINUTE);
            TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
            plan.setArchived(true);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            assertNotNull("archived current header stays", SidebarPanelProbe.grindsSection(panel, plan.id()));
            assertNotNull("archived current End stays", DirectHeaderControlsTest.find(panel.plans.runLists, "End"));
            assertNull("archived current header has no Stop", DirectHeaderControlsTest.find(panel.plans.runLists, "Stop"));
            assertNull("no false Start", DirectHeaderControlsTest.find(panel.plans.runLists, "Start"));
            return null;
        });
    }

    @Test public void aCustomWithItsOwnWindowStillSwitches() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.startCustom("Vorkath", MINUTE);
            engine.session().sessionStartAt = 2L * MINUTE;
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).startGrind("Zulrah", null, null, null);
            assertEquals("Switch Grind", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Switch");
            assertTrue(engine.customActive());
            assertEquals("Zulrah", engine.session().name());
            return null;
        });
    }

    @Test public void aGeneralWindowBlocksBeforeEndingACustom() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.newLive(MINUTE);
            engine.startCustom("Vorkath", 2L * MINUTE);
            assertTrue(engine.customActive());
            assertNotNull(engine.freePlay().sessionStartAt);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).startGrind("Zulrah", null, null, null);
            String notice = ShellProbe.noticeText(panel.shell);
            assertTrue("asks to Stop first: " + notice, notice.contains("Stop the Free play session first."));
            assertFalse("does not claim a start: " + notice, notice.contains("started"));
            assertTrue("custom stays current", engine.customActive());
            assertEquals("Vorkath", engine.session().name());
            return null;
        });
    }

    @Test public void startGrindIsRefusedWhileAFreeWindowIsOpen() {
        Engine engine = TargetFreshStartTest.engine();
        engine.newLive(MINUTE);
        TargetFreshStartTest.coins(engine, MINUTE + 5L, 500L);
        assertFalse("the window blocks a new Grind",
            engine.startGrind("Vorkath", null, null, null, 2L * MINUTE));
        assertFalse("no custom Grind started", engine.customActive());
        assertFalse("Free play was not paused", engine.freePlay().paused);
        assertEquals("the window remains", Long.valueOf(MINUTE), engine.session().sessionStartAt);
        assertTrue("no plan was created", engine.plans(true).isEmpty());
    }

    @Test public void blockedStartAsksToEndTheSessionFirst() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.newLive(MINUTE);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            new GrindsController(panel).startGrind("Vorkath", null, null, null);
            assertTrue("the funnel explains the block: " + ShellProbe.noticeText(panel.shell),
                ShellProbe.noticeText(panel.shell).contains("Stop the Free play session first."));
            assertFalse(engine.customActive());
            return null;
        });
    }

    @Test public void newSessionUnderACustomGrindStaysRefused() {
        Engine engine = TargetFreshStartTest.engine();
        engine.startCustom("Vorkath", MINUTE);
        engine.newLive(2L * MINUTE);
        assertNull("Engine.newLive refuses a custom Grind", engine.session().sessionStartAt);
    }

    static List<String> buttonTexts(SidebarPanel panel) {
        return ShellProbe.sheetButtons(panel.shell).stream().map(AbstractButton::getText)
            .collect(java.util.stream.Collectors.toList());
    }

    static List<String> labels(Component root) {
        List<String> out = new ArrayList<>();
        if (root instanceof JLabel) out.add(((JLabel) root).getText());
        if (root instanceof java.awt.Container)
            for (Component child : ((java.awt.Container) root).getComponents()) out.addAll(labels(child));
        return out;
    }
}
