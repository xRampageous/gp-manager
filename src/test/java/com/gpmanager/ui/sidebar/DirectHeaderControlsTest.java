package com.gpmanager;

import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import javax.swing.*;
import org.junit.Test;
import org.junit.Before;
import org.junit.After;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** Direct controls preserve the existing commands while bounding the narrow sidebar. */
public class DirectHeaderControlsTest {
    private static final long NOW = 10_000L;
    private LongSupplier clock;
    @Before public void fixedClock() { clock = SafeMath.clock; SafeMath.clock = () -> NOW; }
    @After public void restoreClock() { SafeMath.clock = clock; }

    @Test public void liveHasNoCustomEnd() throws Exception {
        onEdt(() -> {
            Engine engine = TargetFreshStartTest.engine();
            LivePage page = MilestoneTest.page();
            for (int state = 0; state < 4; state++) {
                if (state == 1) engine.startCustom("Zulrah", NOW);
                if (state == 2) engine.togglePause(NOW + 1L);
                LiveSnapshot snapshot = TargetFreshStartTest.live(engine, NOW + 2L);
                snapshot.offline = state == 3;
                page.apply(snapshot);
                assertNull("Live needs no permanent action toolbar", page.pageBar());
                assertNull("Live never shows Grind", find(page.body(), "Grind"));
                assertNull("Live never shows End", find(page.recent.header, "End"));
                assertSame("no empty badge row before the hero", page.hero, firstVisible(page.body()));
            }
            return null;
        });
    }

    @Test public void liveBadgesStillNavigateAndCollapseWhenCleared() throws Exception {
        onEdt(() -> {
            AtomicReference<LedgerData.Entry> opened = new AtomicReference<>();
            LivePage.Actions actions = (LivePage.Actions) java.lang.reflect.Proxy.newProxyInstance(
                    LivePage.Actions.class.getClassLoader(), new Class<?>[]{LivePage.Actions.class}, (p,m,a) -> {
                        if (m.getName().equals("openLedger")) opened.set((LedgerData.Entry) a[0]);
                        return m.getReturnType() == boolean.class ? false : null;
                    });
            LivePage page = new LivePage(actions, id -> null);
            LiveSnapshot snapshot = TargetFreshStartTest.live(TargetFreshStartTest.engine(), NOW);
            snapshot.reviews = 2;
            snapshot.keys = 1;
            page.apply(snapshot);
            assertTrue("Review belongs to Live's conditional content", SwingUtilities.isDescendingFrom(page.hero.icons, page.body()));
            assertTrue(SwingUtilities.isDescendingFrom(page.counts, page.body()));
            click(page.hero.icons.getComponent(0), MouseEvent.BUTTON3);
            assertNull("right-click does not navigate", opened.get());
            click(page.hero.icons.getComponent(0));
            assertNotNull("Review still opens its Ledger scope", opened.get());
            opened.set(null);
            ((JButton) page.counts.getComponent(0)).doClick();
            assertNotNull("Pending still opens Ledger", opened.get());
            snapshot.reviews = 0;
            snapshot.keys = 0;
            page.apply(snapshot);
            assertSame(page.hero, firstVisible(page.body()));
            return null;
        });
    }

    @Test public void aLongHistoryScopeCannotCrowdSearchOrActions() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            String name = "Wilderness Agility Course expedition with a very long saved history name";
            panel.scope = new LedgerData.Entry(LedgerData.Scope.HISTORY, "history", name);
            panel.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(panel);
            LedgerPage page = panel.ledger;
            for (int width : new int[]{213, 225, 300, 213}) {
                size(page.bar, width);
                resize(page.scope);
                AbstractButton search = find(page.bar, "Search");
                AbstractButton more = find(page.bar, "···");
                assertNotNull(search);
                assertNotNull(more);
                Rectangle scope = bounds(page.scope, page.bar), searchBox = bounds(search, page.bar), menu = bounds(more, page.bar);
                assertTrue("scope cannot cover Search at " + width, scope.getMaxX() <= searchBox.x);
                assertTrue("actions stay inside " + width, menu.getMaxX() <= width);
                assertTrue(page.scope.getToolTipText().contains(name));
                assertTrue("dropdown cue remains", page.scope.getText().endsWith("⌄"));
                Insets in = page.scope.getInsets();
                assertTrue("scope text fits", page.scope.getFontMetrics(page.scope.getFont()).stringWidth(page.scope.getText())
                        <= page.scope.getWidth() - in.left - in.right);
            }
            return null;
        });
    }

    @Test public void ledgerSearchAndCorrectionMenuSurviveResize() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            panel.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(panel);
            LedgerPage page = panel.ledger;
            find(page.bar, "Search").doClick();
            SidebarPanelProbe.refresh(panel);
            page.search.setText("blood rune");
            SidebarPanelProbe.refresh(panel);
            size(page.bar, 213);
            resize(page.scope);
            assertEquals("blood rune", page.search.getText());
            JPopupMenu menu = page.moreMenu();
            for (String label : new String[]{"Undo last change", "Restore last undo"}) assertNotNull(find(menu, label));
            assertNotNull(find(menu, GameData.msg("undoTip")));
            assertTrue(((JMenuItem) menu.getComponent(0)).getText().startsWith("Show corrected"));
            return null;
        });
    }

    @Test public void longRunningNamesKeepNetAndEndReadable() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            String name = "Wilderness Agility Course & a long northern expedition";
            panel.engine.startCustom(name, NOW);
            TargetFreshStartTest.coins(panel.engine, NOW + 1L, 500L);
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            GrindsPage page = panel.plans;
            for (int width : new int[]{213, 225, 300, 213}) {
                assertNull("Grinds has no page bar", page.pageBar());
                java.awt.Component section = SidebarPanelProbe.grindsSection(panel, "other");
                assertNotNull("the live custom section is present", section);
                size((JComponent) section, width);
                AbstractButton grind = find(section, "Grind");
                assertNotNull("the live custom header keeps Grind", grind);
                assertTrue("Grind stays visible", bounds(grind, (JComponent) section).getMaxX() <= width);
                assertNotNull("End stays in the CURRENT section", find(section, "End"));
                assertNull("the header carries no Stop", find(page.runLists, "Stop"));
                assertTrue("Net is on the header", anyLabel(section, Fmt.signed(500L)));
                assertTrue("the full name stays in the tooltip",
                    anyLabelTooltip(section, name));
                assertTrue("readable minimum", grind.getFont().getSize2D() >= 10f);
            }
            return null;
        });
    }

    @Test public void aCurrentHeaderKeepsItsActionsAtEveryWidth() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            SavedState.SavedGrind saved = panel.engine.saveGrind("TEST", null, null, false);
            panel.engine.startGrind("TEST", saved.id(), null, null, NOW);
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            for (int width : new int[]{213, 225, 300}) {
                java.awt.Component section = SidebarPanelProbe.grindsSection(panel, saved.id());
                assertNotNull(section);
                size((JComponent) section, width);
                JComponent header = (JComponent) section;
                JLabel name = labelContaining(header, "TEST");
                AbstractButton grind = find(header, "Grind"), menu = find(header, "\u00b7\u00b7\u00b7");
                assertNotNull("the short name is on the header", name);
                assertNotNull("Grind stays on the header", grind);
                assertNotNull("End moves to the hero row", find(header, "End"));
                assertNull("the header carries no Stop", find(header, "Stop"));
                assertNull("the custom header no longer says Session", find(header, "Session"));
                assertNotNull("the Activity menu stays on the header", menu);
                for (java.awt.Component control : new java.awt.Component[]{grind, menu}) {
                    Rectangle box = bounds(control, header);
                    assertTrue("control stays inside " + width + ": " + box,
                        box.x >= 0 && box.getMaxX() <= header.getWidth());
                }
                assertTrue("the header plus hero row stays compact at " + width + ": " + header.getHeight(),
                    header.getHeight() <= 66);
                assertFalse("current-only TEST hides Previous", panel.plans.previous.isVisible());
            }
            return null;
        });
    }

    @Test public void currentHeadersOpenTheSessionSheetForCustomAndFreePlay() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            panel.engine.ensureSession(NOW - 60_000L);
            TargetFreshStartTest.coins(panel.engine, NOW - 30_000L, 200L);
            panel.engine.startCustom("TEST", NOW);
            TargetFreshStartTest.coins(panel.engine, NOW + 1L, 500L);
            panel.shell.show(Shell.GRINDS); SidebarPanelProbe.refresh(panel);
            java.awt.Component header = SidebarPanelProbe.grindsSection(panel, "other");
            AbstractButton grind = find(header, "Grind");
            assertNotNull("the current custom header offers Grind", grind);
            assertNull("the paused Free play does not duplicate Grind",
                find(SidebarPanelProbe.grindsSection(panel, "free"), "Grind"));
            grind.doClick();
            var buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertEquals("Grind", ShellProbe.sheetTitle(panel.shell));
            assertTrue(buttons.contains("Reset"));
            assertFalse("Grind controls have no Target", buttons.contains("Target\u2026"));
            assertFalse("Grind controls have no rate-only restart", buttons.contains("Restart GP/h"));
            assertFalse("Grind controls have no Restore", buttons.contains("Restore time"));
            assertFalse("Grind controls have no New session", buttons.contains("New session"));
            assertFalse("Grind controls have no End", buttons.stream().anyMatch(text -> text.startsWith("End")));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            panel.engine.finishCustom(NOW + 2L);
            panel.pageForced = true; SidebarPanelProbe.refresh(panel);
            header = SidebarPanelProbe.grindsSection(panel, "free");
            AbstractButton session = find(header, "Session");
            assertNotNull("the live Free play current header offers Session", session);
            session.doClick();
            buttons = ShellProbe.sheetButtonTexts(panel.shell);
            assertEquals("Session", ShellProbe.sheetTitle(panel.shell));
            assertTrue(buttons.contains("Reset"));
            assertTrue(buttons.contains("Target\u2026"));
            assertFalse("no rate-only restart", buttons.contains("Restart GP/h"));
            assertFalse("no restore", buttons.contains("Restore time"));
            assertFalse("no separate New session", buttons.contains("New session"));
            assertFalse("End waits for a session window", buttons.contains("End session"));
            ShellProbe.pressSheet(panel.shell, "Target\u2026");
            assertEquals("the Session target opens the existing editor", "Set a Target", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.pressSheet(panel.shell, "Cancel");
            return null;
        });
    }

    @Test public void grindsRetainStartOpenLiveAndEndWhilePaused() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = panel();
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            find(panel.plans.runLists, "Start").doClick();
            assertEquals("Start Grind", ShellProbe.sheetTitle(panel.shell));
            ShellProbe.typeSheet(panel.shell, "Zulrah");
            ShellProbe.pressSheet(panel.shell, "Start");
            assertTrue(panel.engine.customActive());
            TargetFreshStartTest.coins(panel.engine, NOW + 1L, 500L);
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            String plan = panel.engine.session().grindId();
            java.awt.Component section = SidebarPanelProbe.grindsSection(panel, plan);
            assertNotNull("the live Grind has its own section", section);
            click(labelWithTooltip(section, "Zulrah"));
            assertEquals("the section name opens Live", Shell.LIVE, panel.shell.current);
            panel.engine.togglePause(NOW + 2L);
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            section = SidebarPanelProbe.grindsSection(panel, plan);
            assertNotNull(section);
            find(section, "End").doClick();
            assertFalse(panel.engine.customActive());
            assertTrue("the ended Grind keeps its receipts", panel.engine.history().stream().anyMatch(s -> s.metrics(NOW + 3L).net == 500L));
            return null;
        });
    }

    static javax.swing.JLabel labelContaining(Component root, String text) {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getText().contains(text))
            return (javax.swing.JLabel) root;
        if (root instanceof Container) for (Component child : ((Container) root).getComponents()) {
            javax.swing.JLabel found = labelContaining(child, text);
            if (found != null) return found;
        }
        return null;
    }

    static javax.swing.JLabel labelWithTooltip(Component root, String text) {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getToolTipText() != null
            && ((javax.swing.JLabel) root).getToolTipText().contains(text))
            return (javax.swing.JLabel) root;
        if (root instanceof Container) for (Component child : ((Container) root).getComponents()) {
            javax.swing.JLabel found = labelWithTooltip(child, text);
            if (found != null) return found;
        }
        return null;
    }

    static boolean anyLabel(Component root, String text) {
        return labelContaining(root, text) != null;
    }

    static boolean anyLabelTooltip(Component root, String text) {
        if (root instanceof JComponent && ((JComponent) root).getToolTipText() != null
            && ((JComponent) root).getToolTipText().contains(text)) return true;
        if (root instanceof Container) for (Component child : ((Container) root).getComponents())
            if (anyLabelTooltip(child, text)) return true;
        return false;
    }

    static SidebarPanel panel() {
        return new SidebarPanel(TargetFreshStartTest.engine(), PresentationLifecycleTest.config(), null, null, null);
    }

    static Component firstVisible(JComponent root) { for (Component c : root.getComponents()) if (c.isVisible()) return c; return null; }
    static Rectangle bounds(Component child, JComponent root) { return SwingUtilities.convertRectangle(child.getParent(), child.getBounds(), root); }
    static void size(JComponent component, int width) { component.setSize(width, component.getPreferredSize().height); ActivityHeaderLayoutTest.layout(component); }
    static void resize(Component component) { component.dispatchEvent(new ComponentEvent(component, ComponentEvent.COMPONENT_RESIZED)); }
    static void click(Component component) { click(component, MouseEvent.BUTTON1); }
    static void click(Component component, int button) { for (MouseListener listener : component.getMouseListeners()) listener.mouseClicked(new MouseEvent(component, MouseEvent.MOUSE_CLICKED, NOW, 0, 1, 1, 1, false, button)); }
    static AbstractButton find(Component root, String text) {
        if (root instanceof AbstractButton && text.equals(((AbstractButton) root).getText())) return (AbstractButton) root;
        if (root instanceof Container) for (Component c : ((Container) root).getComponents()) { AbstractButton found = find(c, text); if (found != null) return found; }
        return null;
    }
}
