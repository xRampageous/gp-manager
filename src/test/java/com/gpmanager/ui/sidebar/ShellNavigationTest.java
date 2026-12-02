package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static com.gpmanager.SwingTestSupport.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The shell restores exactly the four selected top-level pages, Live by default. */
public class ShellNavigationTest
{
    @Test
    public void navigationHasExactlyTheThreeFinalLabelsWithoutDecorativeGlyphs() throws Exception
    {
        SidebarPanel panel = onEdt(() -> new SidebarPanel(PresentationLifecycleTest.engine(),
            PresentationLifecycleTest.config(), null, null, null));
        Shell shell = panel.shell;
        assertEquals(3, ShellProbe.tabLabels(shell).length);
        assertEquals("live", shell.current);
        assertEquals(List.of("Live", "Ledger", "Grinds"), List.of(ShellProbe.tabLabels(shell)));
        for (String label : ShellProbe.tabLabels(shell))
        {
            assertEquals("text-first tab label", label, label.trim());
            assertTrue("no decorative pictogram in the final navigation: " + label,
                label.matches("[A-Za-z ]+"));
        }
    }

    @Test
    public void ledgerPlaceholderIsReplacedByTheRealAuditSurface() throws Exception
    {
        SidebarPanel panel = onEdt(() -> new SidebarPanel(PresentationLifecycleTest.engine(),
            PresentationLifecycleTest.config(), null, null, null));
        panel.shell.show(Shell.LEDGER);
        java.util.List<String> labels = new java.util.ArrayList<>();
        collectLabels(panel, labels);
        assertFalse("no placeholder copy remains on Ledger", labels.contains("Ledger recovery pending R2"));
    }

    @Test
    public void notificationShowsOneMessageAndDismissesOnDemand() throws Exception
    {
        SidebarPanel panel = onEdt(() -> new SidebarPanel(PresentationLifecycleTest.engine(),
            PresentationLifecycleTest.config(), null, null, null));
        Shell shell = panel.shell;
        onEdt(() ->
        {
            shell.notify("Exported Vorkath", "vorkath.csv", false, null, null);
            shell.notify("Backup failed", "disk full", true, null, null);
            return null;
        });
        assertEquals("only the latest message shows", "Backup failed \u00b7 disk full", ShellProbe.noticeText(shell));
        onEdt(() ->
        {
            shell.dismiss();
            return null;
        });
        assertEquals("", ShellProbe.noticeText(shell));
    }

    @Test
    public void flatRunsStayInsideGrindsAndAddNoTab() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SavedState.SavedGrind plan = engine.saveGrind("Vorkath", null, null, false);
        SidebarPanel panel = onEdt(() -> new SidebarPanel(engine,
            PresentationLifecycleTest.config(), null, null, null));
        onEdt(() ->
        {
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            assertEquals("Runs stay inside Grinds", 3, ShellProbe.tabLabels(panel.shell).length);
            assertEquals(List.of("Live", "Ledger", "Grinds"), List.of(ShellProbe.tabLabels(panel.shell)));
            assertEquals("the CURRENT section holds the Start slot",
                1, panel.plans.runLists.getComponentCount());
            assertNull("the saved Activity has no current header",
                SidebarPanelProbe.grindsSection(panel, plan.id()));
            assertFalse("no previous run, no Previous band", panel.plans.previous.isVisible());
            assertEquals(List.of("Start", "Edit…", "★ Favourite", "Delete…"),
                panel.plans.activityMenu(SidebarPanelProbe.activity(panel.plans.data, plan.id())).stream()
                    .map(menu -> menu.label).collect(java.util.stream.Collectors.toList()));
            return null;
        });
    }

    private static void collectLabels(java.awt.Container root, List<String> out)
    {
        if (root instanceof javax.swing.JLabel)
        {
            String text = ((javax.swing.JLabel) root).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        for (java.awt.Component child : root.getComponents())
        {
            if (child instanceof java.awt.Container)
            {
                collectLabels((java.awt.Container) child, out);
            }
            else if (child instanceof javax.swing.JLabel)
            {
                String text = ((javax.swing.JLabel) child).getText();
                if (text != null && !text.isEmpty())
                {
                    out.add(text);
                }
            }
        }
    }

    @Test
    public void everyPageIsSelectableAndTheShellReturnsToLive() throws Exception
    {
        SidebarPanel panel = onEdt(() -> new SidebarPanel(PresentationLifecycleTest.engine(),
            PresentationLifecycleTest.config(), null, null, null));
        Shell shell = panel.shell;

        shell.show(Shell.LEDGER);
        assertEquals("ledger", shell.current);
        shell.show(Shell.GRINDS);
        assertEquals("grinds", shell.current);
        shell.show(Shell.LIVE);
        assertEquals("live", shell.current);
        assertEquals("live", ShellProbe.selectedTab(shell));
    }
}
