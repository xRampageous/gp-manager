package com.gpmanager;
import java.util.Collections;
import org.junit.Test;
import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/**
 * The 1.8.0 Grinds trim: the per-session detail card retires; its still-alive contracts
 * move to the row menus, the running strip and the Ledger (owner 1.8.0).
 */
public class GrindsTrimContractTest {
    private static Transaction booked(long at, String name, int itemId, long quantity, int unitPrice, long value) {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath", true,
                Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)), Confidence.LIKELY, "test", null);
    }

    static SidebarPanel panel(Engine engine) throws Exception {
        var panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        return panel;
    }

    @Test public void finishedRowsOpenTheLedgerScopeDirectly() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(booked(now - 15L * 60_000L, "Dragon bones", 536, 1, 200_000, 200_000L), 2_000, false);
        String runId = engine.session().id();
        engine.finishCustom(now);
        SidebarPanel panel = panel(engine);
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            panel.refreshNow();
            var row = TableRows.row(panel.plans.previous, "", runId);
            row.open.run();
            panel.refreshNow();
            assertEquals("Vorkath", panel.ledger.data.scopeName);
            assertEquals(runId, panel.ledger.data.entry.session);
            assertFalse("a canonical finished run is correctable (C4)", panel.ledger.data.readonly);
            return null;
        });
    }

    @Test public void theLiveSectionTooltipCarriesThePaceQuestion() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(booked(now - 15L * 60_000L, "Dragon bones", 536, 1, 200_000, 200_000L), 2_000, false);
        engine.session().setNetTarget(5_000_000L, 0, 0);
        SidebarPanel panel = panel(engine);
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            panel.refreshNow();
            String tip = header(panel).getToolTipText();
            assertNotNull(tip);
            assertTrue("the net target's ETA rides the live header: " + tip, tip.contains("remaining"));
            return null;
        });
        Engine combined = PresentationLifecycleTest.engine();
        long at = System.currentTimeMillis();
        combined.startCustom("Vorkath", at - 20L * 60_000L);
        combined.session().addTransaction(booked(at - 15L * 60_000L, "Dragon bones", 536, 1, 200_000, 200_000L), 2_000, false);
        combined.session().setNetTarget(5_000_000L, 0, 0);
        combined.session().setTimeTarget(3L * 3_600_000L, at);
        SidebarPanel second = panel(combined);
        onEdt(() -> {
            second.shell.show(Shell.GRINDS);
            second.refreshNow();
            String tip = header(second).getToolTipText();
            assertTrue("the countdown rides the header: " + tip, tip.contains("left"));
            assertTrue("a combined target keeps its required average: " + tip, tip.contains("Required average"));
            return null;
        });
    }

    static javax.swing.JComponent header(SidebarPanel panel) {
        GrindsData.Activity activity = panel.plans.data.activities.stream()
            .filter(a -> SidebarPanelProbe.currentRun(a) != null && SidebarPanelProbe.currentRun(a).live
                && !"free".equals(a.id))
            .findFirst().orElseThrow();
        java.awt.Component section = SidebarPanelProbe.grindsSection(panel, activity.id);
        return (javax.swing.JComponent) section;
    }

    @Test public void myGrindsActivityTipNamesItsNet() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 10L * 3_600_000L;
        engine.startGrind("Vorkath", null, null, null, now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 536, 1, 1_000_000, 1_000_000L), 2_000, false);
        String runId = engine.session().id();
        engine.finishCustom(now + 3_600_000L);
        SidebarPanel panel = panel(engine);
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            panel.refreshNow();
            Table.Row row = TableRows.row(panel.plans.previous, "", runId);
            assertNotNull("the finished run is in Previous", row);
            assertTrue("the row exact names its Net", row.exact.contains(Fmt.gp(1_000_000L)));
            return null;
        });
    }

    @Test public void finishedRowsKeepTheRenameContract() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis();
        engine.startCustom("Vorkath", now - 20L * 60_000L);
        engine.session().addTransaction(booked(now - 15L * 60_000L, "Dragon bones", 536, 1, 200_000, 200_000L), 2_000, false);
        String runId = engine.session().id();
        engine.finishCustom(now);
        Engine free = PresentationLifecycleTest.engine();
        long at = System.currentTimeMillis();
        free.ensureSession(at - 3_600_000L);
        var old = free.freePlay();
        TargetFreshStartTest.coins(free, at - 60_000L, 1_000L);
        assertTrue(free.startFreePlayOver(at - 30_000L));
        String oldId = old.id();
        SidebarPanel first = panel(engine), second = panel(free);
        onEdt(() -> {
            first.shell.show(Shell.GRINDS);
            first.refreshNow();
            assertTrue("a finished Grind row keeps Rename",
                    TableRows.row(first.plans.previous, "", runId)
                            .menu.stream().anyMatch(menu -> menu.label.equals("Rename…")));
            second.shell.show(Shell.GRINDS);
            second.refreshNow();
            var past = TableRows.row(second.plans.previous, "", oldId);
            assertTrue("a past Free play row keeps Rename", past.menu.stream().anyMatch(menu -> menu.label.equals("Rename…")));
            assertTrue("and still offers Restore, never Start again",
                    past.menu.stream().anyMatch(menu -> menu.label.equals("Restore…")));
            assertTrue(past.menu.stream().noneMatch(menu -> menu.label.equals("Start again")));
            return null;
        });
    }

    @Test public void myGrindsRowsAreMenuDrivenWithNoSelectionCard() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 10L * 3_600_000L;
        engine.startGrind("Vorkath", null, null, null, now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 536, 1, 1_000_000, 1_000_000L), 2_000, false);
        String runId = engine.session().id();
        engine.finishCustom(now + 3_600_000L);
        SidebarPanel panel = panel(engine);
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            panel.refreshNow();
            GrindsData.Activity activity = SidebarPanelProbe.activity(panel.plans.data, engine.plans(false).get(0).id());
            assertEquals("the section menu carries every definition action",
                    java.util.List.of("Start", "Edit…", "★ Favourite", "Delete…"),
                    panel.plans.activityMenu(activity).stream().map(menu -> menu.label)
                        .collect(java.util.stream.Collectors.toList()));
            return null;
        });
    }

    static javax.swing.JLabel labelContaining(java.awt.Component root, String text) {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getText().contains(text))
            return (javax.swing.JLabel) root;
        if (root instanceof java.awt.Container) for (java.awt.Component child : ((java.awt.Container) root).getComponents()) {
            javax.swing.JLabel found = labelContaining(child, text);
            if (found != null) return found;
        }
        return null;
    }

    static boolean tooltipContaining(java.awt.Component root, String text) {
        if (root instanceof javax.swing.JComponent && ((javax.swing.JComponent) root).getToolTipText() != null
                && ((javax.swing.JComponent) root).getToolTipText().contains(text)) return true;
        if (root instanceof java.awt.Container) for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            if (tooltipContaining(child, text)) return true;
        return false;
    }
}
