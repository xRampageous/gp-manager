package com.gpmanager;

import javax.swing.JComponent;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** D1-lite: only the paused wording, grouped Ledger history and favourite start filtering. */
public class D1LiteTest {
    static final long NOW = 10_000_000L;

    @Test public void currentHeadersSayLiveOnlyWhileTrackingAndPausedOtherwise() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            assertTrue("Free play live", DirectHeaderControlsTest.anyLabel(
                SidebarPanelProbe.grindsSection(panel, "free"), "Live"));

            SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
            engine.startGrind("Vorkath", plan.id(), null, null, NOW);
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            JComponent custom = SidebarPanelProbe.grindsSection(panel, plan.id());
            JComponent free = SidebarPanelProbe.grindsSection(panel, "free");
            assertTrue("custom live", DirectHeaderControlsTest.anyLabel(custom, "Live"));
            assertTrue("set-aside Free play paused", DirectHeaderControlsTest.anyLabel(free, "Paused"));

            engine.togglePause(NOW + 1L);
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            assertTrue("manually paused custom", DirectHeaderControlsTest.anyLabel(
                SidebarPanelProbe.grindsSection(panel, plan.id()), "Paused"));

            engine.finishCustom(NOW + 2L);
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            assertTrue("Free play live after the custom ends", DirectHeaderControlsTest.anyLabel(
                SidebarPanelProbe.grindsSection(panel, "free"), "Live"));

            engine.togglePause(NOW + 3L);
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            assertTrue("manually paused Free play", DirectHeaderControlsTest.anyLabel(
                SidebarPanelProbe.grindsSection(panel, "free"), "Paused"));
            return null;
        });
    }

    @Test public void ledgerHistoryGroupsSameNameRunsAndPagesByGroups() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine(); long at = NOW;
            for (int i = 0; i < 7; i++) {
                engine.startCustom("TEST", at); engine.finishCustom(at + 1_000L); at += 60_000L;
            }
            engine.startCustom("ZULRAH", at); engine.finishCustom(at + 1_000L);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            javax.swing.JPopupMenu menu = new LedgerController(panel).showScopeMenu(null, 0);
            javax.swing.JMenu grouped = null; javax.swing.JMenuItem single = null;
            for (java.awt.Component item : menu.getComponents()) {
                if (item instanceof javax.swing.JMenu && ((javax.swing.JMenu) item).getText().contains("TEST"))
                    grouped = (javax.swing.JMenu) item;
                if (item instanceof javax.swing.JMenuItem && ((javax.swing.JMenuItem) item).getText().contains("ZULRAH"))
                    single = (javax.swing.JMenuItem) item;
            }
            assertNotNull("same-name history is one submenu", grouped);
            assertEquals("Recent Grind \u00b7 TEST (7)", grouped.getText());
            assertEquals("all seven runs are in the submenu", 7, grouped.getItemCount());
            assertNotNull("a one-run name stays direct", single);
            assertFalse("a one-run name is not a submenu", single instanceof javax.swing.JMenu);
            return null;
        });
    }

    @Test public void ledgerHistoryPagerCountsGroupsAndSubmenuSelectsTheRun() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine(); long at = NOW;
            for (int i = 0; i < 12; i++) {
                engine.startCustom("GROUP " + i, at); engine.finishCustom(at + 1_000L); at += 60_000L;
            }
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            LedgerController controller = new LedgerController(panel);
            javax.swing.JPopupMenu first = controller.showScopeMenu(null, 0);
            assertTrue("the pager counts groups", anyMenuText(first, "History 1-10 of 12"));
            javax.swing.JPopupMenu second = controller.showScopeMenu(null, 1);
            assertTrue("the second page holds the remaining groups", anyMenuText(second, "History 11-12 of 12"));

            Engine one = TargetFreshStartTest.engine();
            one.startCustom("TEST", NOW); one.finishCustom(NOW + 1_000L);
            one.startCustom("TEST", NOW + 60_000L); String newest = one.session().id();
            one.finishCustom(NOW + 61_000L);
            SidebarPanel scoped = new SidebarPanel(one, PresentationLifecycleTest.config(), null, null, null);
            javax.swing.JPopupMenu menu = new LedgerController(scoped).showScopeMenu(null, 0);
            javax.swing.JMenu group = null;
            for (java.awt.Component item : menu.getComponents())
                if (item instanceof javax.swing.JMenu) group = (javax.swing.JMenu) item;
            assertNotNull(group);
            ((javax.swing.JMenuItem) group.getItem(0)).doClick();
            assertEquals("the submenu selects that history session", newest, scoped.scope.session);
            return null;
        });
    }


    @Test public void startSheetSortsFavouritesFirstAndKeepsTheStar() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.saveGrind("Alpha", null, null, false);
            engine.saveGrind("Bravo", null, null, true);
            engine.saveGrind("Charlie", null, null, false);
            engine.saveGrind("Delta", null, null, true);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.actions.newGrind();
            java.util.List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            int bravo = buttons.indexOf("\u2605 Bravo"), delta = buttons.indexOf("\u2605 Delta");
            int alpha = buttons.indexOf("Alpha"), charlie = buttons.indexOf("Charlie");
            assertTrue("the first favourite is first", bravo >= 0 && delta > bravo);
            assertTrue("non-favourites follow favourites", alpha > delta && charlie > delta);
            ShellProbe.pressSheet(panel.shell, "\u2605 Bravo");
            assertTrue("a favourite starts from its row", engine.customActive());
            assertEquals("Bravo", engine.session().name());
            return null;
        });
    }

    @Test public void startSheetKeepsSavedOrderWhenThereAreNoFavourites() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            engine.saveGrind("Alpha", null, null, false);
            engine.saveGrind("Bravo", null, null, false);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.actions.newGrind();
            java.util.List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue("the saved order is unchanged", buttons.indexOf("Alpha") < buttons.indexOf("Bravo"));
            assertFalse("no star is invented", buttons.stream().anyMatch(text -> text.startsWith("\u2605 ")));
            return null;
        });
    }

    @Test public void pageStopEndsTheGrindAndTheHeaderOffersGrindControlsOnly() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
            engine.startGrind("Vorkath", plan.id(), null, null, NOW);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            javax.swing.AbstractButton stop = DirectHeaderControlsTest.find(panel.plans.runLists, "Stop");
            assertNotNull("the page bar carries Stop", stop);
            assertTrue("Stop enables for a Grind", stop.isEnabled());
            JComponent custom = SidebarPanelProbe.grindsSection(panel, plan.id());
            assertNotNull("the custom row has a Grind action", DirectHeaderControlsTest.find(custom, "Grind"));
            assertNull("the duplicate header End is gone", DirectHeaderControlsTest.find(custom, "End"));
            assertNull("the custom header no longer says Session", DirectHeaderControlsTest.find(custom, "Session"));
            DirectHeaderControlsTest.find(custom, "Grind").doClick();
            java.util.List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue(buttons.contains("Reset"));
            assertFalse("Grind controls do not offer Target", buttons.contains("Target\u2026"));
            assertFalse("Grind controls do not offer a rate-only restart", buttons.contains("Restart GP/h"));
            assertFalse("Grind controls do not offer Restore", buttons.contains("Restore time"));
            assertFalse("Grind controls do not offer a new session", buttons.contains("New session"));
            assertFalse("Grind controls do not offer End", buttons.stream().anyMatch(text -> text.startsWith("End")));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            stop.doClick();
            assertFalse("Stop ends the custom Grind", engine.customActive());
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            assertTrue("Free play returns Live", DirectHeaderControlsTest.anyLabel(
                SidebarPanelProbe.grindsSection(panel, "free"), "Live"));
            assertNull("Stop leaves when idle", DirectHeaderControlsTest.find(panel.plans.runLists, "Stop"));
            assertNotNull("Start returns when idle", DirectHeaderControlsTest.find(panel.plans.runLists, "Start"));
            return null;
        });
    }

    @Test public void freePlaySessionStillOffersResetTargetAndEnd() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            JComponent free = SidebarPanelProbe.grindsSection(panel, "free");
            assertNotNull("Free play keeps its Session action", DirectHeaderControlsTest.find(free, "Session"));
            DirectHeaderControlsTest.find(free, "Session").doClick();
            java.util.List<String> buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertTrue("Free play offers Reset", buttons.contains("Reset"));
            assertTrue(buttons.contains("Target\u2026"));
            assertFalse("End waits for a session window", buttons.contains("End session"));
            assertFalse("no rate-only restart", buttons.contains("Restart GP/h"));
            assertFalse("no restore", buttons.contains("Restore time"));
            ShellProbe.pressSheet(panel.shell, "Reset");
            SidebarPanelProbe.refresh(panel);
            assertNotNull("the session row offers End", DirectHeaderControlsTest.find(
                SidebarPanelProbe.grindsSection(panel, "free"), "End"));
            assertFalse("the sheet has no End", buttons.contains("End session"));
            return null;
        });
    }

    @Test public void startRowFitsAtEveryWidth() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = new SidebarPanel(TargetFreshStartTest.engine(), PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            assertNull("no page bar", panel.plans.pageBar());
            for (int width : new int[]{213, 225, 300}) {
                DirectHeaderControlsTest.size(panel.plans.runLists, width);
                javax.swing.AbstractButton start = DirectHeaderControlsTest.find(panel.plans.runLists, "Start");
                assertNotNull("Start row", start);
                java.awt.Rectangle box = DirectHeaderControlsTest.bounds(start, panel.plans.runLists);
                assertTrue("Start stays inside " + width, box.x >= 0 && box.getMaxX() <= width);
            }
            return null;
        });
    }
    static boolean anyMenuText(java.awt.Component root, String text) {
        if (root instanceof javax.swing.JMenuItem && text.equals(((javax.swing.JMenuItem) root).getText())) return true;
        if (root instanceof java.awt.Container)
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
                if (anyMenuText(child, text)) return true;
        return false;
    }
}
