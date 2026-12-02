package com.gpmanager;

import java.util.List;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The flat Grinds Activity list, every visible Runs table and every row command. */
public class RunManagementUiTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long MINUTE = 60_000L;

    @Test
    public void activitiesReplaceTheOldTablesAndKeepTheFourTabShell() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Vorkath", 5_000_000L, null, true);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            List<String> before = List.of(ShellProbe.tabLabels(panel.shell));
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            assertEquals("no top-level tab is added", before, List.of(ShellProbe.tabLabels(panel.shell)));
            List<String> labels = labels(panel);
            assertFalse("MY ACTIVITIES is retired: " + labels, anyContains(labels, "MY ACTIVITIES"));
            assertFalse("My Grinds is the retired heading", anyContains(labels, "MY GRINDS"));
            assertFalse("the global Recent list is retired", anyContains(labels, "RECENT GRINDS"));
            assertNull("a saved Grind with no current run has no current header",
                SidebarPanelProbe.grindsSection(panel, plan.id()));
            assertFalse("no previous run, no Previous band", panel.plans.previous.isVisible());
            new GrindsController(panel).newGrind();
            javax.swing.JButton start = ShellProbe.sheetButtons(panel.shell).stream()
                .filter(button -> button.getText().contains("Vorkath")).findFirst().orElseThrow();
            assertNotNull("the Start sheet still offers each saved Grind", start);
            assertEquals(java.util.List.of("Edit…", "Unfavourite", "Delete…"),
                java.util.Arrays.stream(start.getComponentPopupMenu().getComponents())
                    .map(component -> ((javax.swing.JMenuItem) component).getText()).collect(java.util.stream.Collectors.toList()));
            assertEquals("Start", panel.plans.activityMenu(SidebarPanelProbe.activity(panel.plans.data, plan.id())).get(0).label);
            return null;
        });
    }

    @Test
    public void currentHeadersAndOnePreviousListReplacePerActivitySections() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        String freeId = engine.freePlay().id();
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 1_000L);
        SavedState.SavedGrind alpha = engine.saveGrind("Alpha", null, null, false);
        SavedState.SavedGrind beta = engine.saveGrind("Beta", null, null, true);
        engine.startCustom("Nomad", NOW - 10L * MINUTE);
        TargetFreshStartTest.coins(engine, NOW - 9L * MINUTE, 250L);
        String nomad = engine.session().id();
        engine.finishCustom(NOW - 8L * MINUTE);
        SavedState.SavedGrind zeta = engine.saveGrind("Zeta", null, null, false);
        engine.startGrind("Zeta", zeta.id(), null, null, NOW + 2L * MINUTE);
        String zetaRun = engine.session().id();
        TargetFreshStartTest.coins(engine, NOW + 2L * MINUTE + 1_000L, 500L);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            GrindsData data = panel.plans.data;
            List<String> expected = data.activities.stream()
                .filter(activity -> !activity.archived && SidebarPanelProbe.currentRun(activity) != null)
                .map(activity -> activity.id).collect(java.util.stream.Collectors.toList());
            List<String> actual = SidebarPanelProbe.grindsSections(panel).stream()
                .map(component -> component.getName()).collect(java.util.stream.Collectors.toList());
            assertEquals("current headers only, in data order", expected, actual);
            assertTrue("the live custom and paused Free play are the current Activities",
                actual.contains(zeta.id()) && actual.contains("free"));
            assertFalse("a finished Grind has no current header", actual.contains(alpha.id()));
            javax.swing.JComponent free = SidebarPanelProbe.grindsSection(panel, "free");
            javax.swing.JComponent custom = SidebarPanelProbe.grindsSection(panel, zeta.id());
            assertNotNull(free); assertNotNull(custom);
            assertTrue("set-aside Free play reads Paused", anyText(header(free), "Paused"));
            assertTrue("the live custom header reads Live", anyText(header(custom), "Live"));
            assertTrue("the CURRENT band carries its count",
                anyText(panel.plans.runLists, GameData.msg("currentBand") + " · " + expected.size()));
            assertEquals("the current rows use the table card style",
                Kit.CARD, ((javax.swing.JComponent) header(custom)).getBackground());
            assertNotNull("Grind stays on the live custom header", DirectHeaderControlsTest.find(header(custom), "Grind"));
            assertNull("Free play has no Grind", DirectHeaderControlsTest.find(header(free), "Grind"));
            assertNotNull("the custom has its Activity menu", DirectHeaderControlsTest.find(header(custom), "···"));
            assertNull("Free play has no Activity menu", DirectHeaderControlsTest.find(header(free), "···"));
            assertNull("no per-Activity band remains", TableRows.table(free, "PREVIOUS"));
            assertTrue("the one Previous list is visible", panel.plans.previous.isVisible());
            assertTrue(TableRows.title(panel.plans.previous).startsWith("PREVIOUS"));
            assertTrue("the finished Nomad run is in Previous",
                TableRows.keys(panel.plans.previous, "").contains(nomad));
            assertFalse("the paused Free play current run is never repeated",
                TableRows.keys(panel.plans.previous, "").contains(freeId));
            assertFalse("the live custom current run is never repeated",
                TableRows.keys(panel.plans.previous, "").contains(engine.session().id()));
            assertTrue("custom finished", engine.finishCustom(NOW + 4L * MINUTE));
            panel.pageForced = true;
            SidebarPanelProbe.refresh(panel);
            Table.Row resumed = run(panel, zetaRun);
            assertNotNull("the finished custom moves to Previous", resumed);
            List<String> keys = TableRows.keys(panel.plans.previous, "");
            assertTrue("Previous is newest first", keys.indexOf(zetaRun) < keys.indexOf(nomad));
            assertNull("the ended custom header is gone", SidebarPanelProbe.grindsSection(panel, zeta.id()));
            assertTrue("Free play remains the current header", anyText(
                header(SidebarPanelProbe.grindsSection(panel, "free")), "Live"));
            return null;
        });
    }

    @Test
    public void previousSameNameRunsGroupAndExpandWithTheirMenus() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        Session first = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE);
        Session second = finished(engine, "Vorkath", NOW + 3L * MINUTE, 700L, 2L * MINUTE);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table previous = panel.plans.previous;
            Table.Row group = TableRows.row(previous, "", "group:Vorkath");
            assertNotNull("same-name runs form one group", group);
            assertEquals("Vorkath · 2", group.name);
            assertEquals("latest state", "Finished", group.qty);
            assertEquals("latest Net", Fmt.signed(700L), group.value);
            assertEquals(List.of("Open in Ledger", "Rename…", "Start again", "Delete…"), menu(group));
            assertFalse("individual runs are collapsed by default",
                TableRows.keys(previous, "").contains(first.id())
                    || TableRows.keys(previous, "").contains(second.id()));
            group.open.run();
            SidebarPanelProbe.refresh(panel);
            Table.Row firstRow = run(panel, first.id()), secondRow = run(panel, second.id());
            assertTrue("expanded rows keep their menus",
                menu(firstRow).contains("Start again") && menu(secondRow).contains("Start again"));
            Table.Row again = TableRows.row(panel.plans.previous, "", "group:Vorkath");
            assertNotNull(again);
            again.open.run();
            SidebarPanelProbe.refresh(panel);
            assertFalse("clicking the group again collapses it",
                TableRows.keys(panel.plans.previous, "").contains(first.id()));
            return null;
        });
    }

    static java.awt.Component header(javax.swing.JComponent section) {
        return section;
    }

    @Test
    public void groupMenuActsOnTheLatestRun() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        Session first = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE);
        Session second = finished(engine, "Vorkath", NOW + 3L * MINUTE, 700L, 2L * MINUTE);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row group = TableRows.row(panel.plans.previous, "", "group:Vorkath");
            assertNotNull(group);
            action(group, "Delete…").run();
            ShellProbe.pressSheet(panel.shell, "Delete");
            SidebarPanelProbe.refresh(panel);
            assertFalse("the latest run is deleted", TableRows.keys(panel.plans.previous, "").contains(second.id()));
            assertTrue("the older run remains", TableRows.keys(panel.plans.previous, "").contains(first.id()));
            return null;
        });
    }

    @Test
    public void aSavedFreePlayCopyOffersNoResumeOrRestore() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 1_000L);
        engine.newLive(NOW + 2L * MINUTE);
        TargetFreshStartTest.coins(engine, NOW + 2L * MINUTE + 5L, 500L);
        String id = EngineProbe.saveLiveSession(engine, engine.session(), engine.session().sessionStartAt, NOW + 3L * MINUTE);
        engine.showWholeRun();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row saved = run(panel, id);
            assertEquals(List.of("Open in Ledger", "Rename…", "Delete…"), menu(saved));
            assertFalse(menu(saved).contains("Start again"));
            assertFalse(menu(saved).contains("Restore…"));
            return null;
        });
    }

    @Test
    public void aLinkedSavedTestCopyStaysUnderTestAndOffersStartAgain() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        long now = System.currentTimeMillis() - 2L * MINUTE;
        SavedState.SavedGrind plan = engine.saveGrind("Test", null, null, false);
        engine.startGrind("Test", plan.id(), null, null, now);
        TargetFreshStartTest.coins(engine, now + 1_000L, 1_790_000L);
        String id = EngineProbe.saveLiveSession(engine, engine.session(), null, now + MINUTE);
        engine.savedSession(id).session.grind = false;
        engine.finishCustom(now + 2L * MINUTE);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row saved = run(panel, id);
            assertEquals("Test · Today", saved.name);
            assertTrue("a linked saved copy keeps Start again", menu(saved).contains("Start again"));
            assertFalse("it never becomes a Free play session", menu(saved).contains("Restore…"));
            assertTrue("it sits in the Previous list",
                TableRows.keys(panel.plans.previous, "").contains(id));
            assertFalse("it is not in Free play",
                TableRows.keys(panel.plans.previous, "").stream()
                    .noneMatch(key -> key.equals(id)));
            return null;
        });
    }

    @Test
    public void runRowsNameTheGrindAndKeepTheExactDayInTheTip() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 2L * MINUTE;
        SavedState.SavedGrind plan = engine.saveGrind("TEST", null, null, false);
        engine.startGrind("TEST", plan.id(), null, null, now);
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(now + 1_000L, 500L), 2_000, false);
        String id = engine.session().id();
        engine.finishCustom(now + 2L * MINUTE);
        String exact = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault())
            .toLocalDate().toString();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row row = run(panel, id);
            assertEquals("TEST · Today", row.name);
            assertTrue("the tip keeps the full name: " + row.tip, row.tip.contains("TEST"));
            assertTrue("the tip keeps the exact day and year: " + row.tip, row.tip.contains(exact));
            return null;
        });
    }

    @Test
    public void everyRunStateCarriesItsBadgeAndOnlyItsValidMenu() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        String plan = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE).grindId();
        engine.startGrind("Vorkath", plan, null, null, NOW + 3L * MINUTE);
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(NOW + 3L * MINUTE + 1_000L, 300L), 2_000, false);
        String liveId = engine.session().id();
        String doneId = engine.history().get(0).id();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            assertNull("the current run is not repeated in Previous",
                TableRows.row(panel.plans.previous, "", liveId));
            assertNotNull("the live custom header remains", SidebarPanelProbe.grindsSection(panel, plan));
            Table.Row done = run(panel, doneId);
            assertEquals("Finished", done.qty);
            assertEquals(List.of("Open in Ledger", "Rename…", "Start again", "Delete…"), menu(done));
            done.open.run();
            SidebarPanelProbe.refresh(panel);
            assertEquals(doneId, panel.ledger.data.entry.session);
            assertFalse("a canonical finished run is correctable (C4)", panel.ledger.data.readonly);
            return null;
        });
    }

    @Test
    public void renameStartAgainAndDeleteActOnTheRunNotOnItsActivity() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        Session first = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE);
        String plan = first.grindId();
        String firstId = first.id();
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            action(run(panel, firstId), "Rename…").run();
            ShellProbe.typeSheet(panel.shell, "Vorkath prif");
            ShellProbe.pressSheet(panel.shell, "OK");
            panel.refreshNow();
            assertEquals("Vorkath prif", engine.saved(firstId).name());
            action(run(panel, firstId), "Start again").run();
            panel.refreshNow();
            assertTrue("Continue starts a new Run", engine.customActive());
            assertEquals("the setup is repeated, never the money", plan, engine.session().grindId());
            assertEquals(0L, engine.metrics(NOW + 4L * MINUTE).net);
            String secondId = engine.session().id();
            assertFalse(secondId.equals(firstId));
            engine.finishCustom(NOW + 5L * MINUTE);
            panel.refreshNow();
            action(run(panel, firstId), "Delete…").run();
            ShellProbe.pressSheet(panel.shell, "Delete");
            panel.refreshNow();
            assertNull(engine.saved(firstId));
            assertNotNull(engine.saved(secondId));
            assertEquals("the Activity keeps its other run", 1,
                SidebarPanelProbe.activity(GrindsData.capture(engine, NOW + 6L * MINUTE), plan).runs.size());
            return null;
        });
    }

    @Test
    public void archivedActivitiesAreExcludedAndHaveNoArchiveAction() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        String plan = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE).grindId();
        engine.plan(plan).setArchived(true);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            assertNull("the Activity is absent from the front",
                SidebarPanelProbe.grindsSection(panel, plan));
            GrindsData.Activity archived = SidebarPanelProbe.activity(panel.plans.data, plan);
            assertTrue("its durable flag stays", archived.archived);
            assertTrue("and no menu can archive or unarchive it",
                panel.plans.activityMenu(archived).stream()
                    .noneMatch(item -> item.label.contains("Archive")));
            assertFalse("the header has no archived control", anyContains(labels(panel), "Archived"));
            assertFalse("its previous run is hidden too",
                TableRows.keys(panel.plans.previous, "").contains(plan));
            return null;
        });
    }

    @Test
    public void freePlayPastRunsRestoreWhileSavedCopiesOnlyContinue() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        String old = engine.freePlay().id();
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(NOW + 1_000L, 400L), 2_000, false);
        assertTrue(engine.startFreePlayOver(NOW + 2L * MINUTE));
        String plan = finished(engine, "Vorkath", NOW + 3L * MINUTE, 500L, 2L * MINUTE).grindId();
        engine.startGrind("Vorkath", plan, null, null, NOW + 6L * MINUTE);
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(NOW + 6L * MINUTE + 1_000L, 300L), 2_000, false);
        String savedId = EngineProbe.saveLiveSession(engine, engine.session(), null, NOW + 7L * MINUTE);
        engine.finishCustom(NOW + 8L * MINUTE);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row past = run(panel, old);
            assertTrue("a past Free play can be restored: " + menu(past), menu(past).contains("Restore…"));
            assertFalse(menu(past).contains("Start again"));
            action(past, "Restore…").run();
            ShellProbe.pressSheet(panel.shell, "Restore");
            panel.refreshNow();
            assertEquals("the past run becomes Free play again", old, engine.freePlay().id());
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row saved = run(panel, savedId);
            assertTrue("a Saved row carries its badge", "Saved".equals(saved.qty));
            assertEquals(List.of("Open in Ledger", "Rename…", "Start again", "Delete…"), menu(saved));
            assertFalse("a Saved copy is never resumed", menu(saved).contains("Restore…"));
            saved.open.run();
            SidebarPanelProbe.refresh(panel);
            assertEquals(savedId, panel.ledger.data.entry.session);
            assertTrue(panel.ledger.data.readonly);
            return null;
        });
    }

    @Test
    public void aStaleSavedRowSaysThatSessionIsGone() throws Exception {
        Engine engine = PresentationLifecycleTest.engine();
        String plan = finished(engine, "Vorkath", NOW, 500L, 2L * MINUTE).grindId();
        engine.startGrind("Vorkath", plan, null, null, NOW + 3L * MINUTE);
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(NOW + 3L * MINUTE + 1_000L, 300L), 2_000, false);
        String id = EngineProbe.saveLiveSession(engine, engine.session(), null, NOW + 4L * MINUTE);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null));
        onEdt(() -> {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            Table.Row stale = run(panel, id);
            assertTrue(engine.deleteHistory(id));
            stale.open.run();
            panel.refreshNow();
            assertTrue("a vanished Saved row never opens an empty scope: " + ShellProbe.noticeText(panel.shell),
                ShellProbe.noticeText(panel.shell).contains("That session is gone."));
            return null;
        });
    }

    // ---- helpers ---------------------------------------------------------------------------

    static Session finished(Engine engine, String name, long start, long net, long active) {
        engine.startGrind(name, null, null, null, start);
        engine.session().addTransaction(ActivityRunsGroupingTest.booked(start + 1_000L, net), 2_000, false);
        Session run = engine.session();
        engine.finishCustom(start + active);
        return run;
    }

    static List<String> menu(Table.Row row) {
        return row.menu.stream().map(item -> item.label).collect(java.util.stream.Collectors.toList());
    }

    static Runnable action(Table.Row row, String label) {
        return row.menu.stream().filter(item -> item.label.equals(label)).findFirst().orElseThrow().action;
    }

    static Table.Row run(SidebarPanel panel, String key) {
        Table.Row row = SidebarPanelProbe.previousRow(panel, key);
        assertNotNull("run row " + key, row); return row;
    }

    private static boolean anyText(java.awt.Component root, String text) {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getText().contains(text)) return true;
        if (root instanceof java.awt.Container) for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            if (anyText(child, text)) return true;
        return false;
    }

    private static List<String> labels(java.awt.Component root) {
        List<String> out = new java.util.ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(java.awt.Component component, List<String> out) {
        if (component instanceof javax.swing.JLabel) {
            String text = ((javax.swing.JLabel) component).getText();
            if (text != null && !text.isEmpty()) out.add(text);
        }
        if (component instanceof java.awt.Container)
            for (java.awt.Component child : ((java.awt.Container) component).getComponents()) collect(child, out);
    }

    private static boolean anyContains(List<String> labels, String needle) {
        return labels.stream().anyMatch(label -> label.contains(needle));
    }
}
