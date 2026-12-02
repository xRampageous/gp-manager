package com.gpmanager;

import java.awt.BorderLayout;
import java.awt.image.BufferedImage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;

/** Test-side access to SidebarPanel state; moved out of production to keep the plugin small. */
public final class SidebarPanelProbe
{
    private SidebarPanelProbe()
    {
    }

    public static void bindSprites(SidebarPanel p, @Nullable java.util.function.Function<Integer, BufferedImage> source)
    {
        p.spriteOverride = source;
    }

    public static JLabel buildBadge(SidebarPanel p)
    {
        return ShellProbe.badge(p.shell) instanceof JLabel ? (JLabel) ShellProbe.badge(p.shell) : null;
    }

    public static void refresh(SidebarPanel p)
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            p.active = true;
            p.refreshNow();
        }
        else
        {
            p.refresh();
        }
    }

    private static final java.util.Map<SidebarPanel, javax.swing.JFrame> FRAMES = new java.util.WeakHashMap<>();

    public static void frame(SidebarPanel p, javax.swing.JFrame frame)
    {
        FRAMES.put(p, frame);
    }

    public static void disposeFrame(SidebarPanel p)
    {
        javax.swing.JFrame frame = FRAMES.remove(p);
        if (frame != null)
        {
            frame.dispose();
        }
    }

    public static LiveSnapshot live(SidebarPanel p)
    {
        return p.snapshot;
    }

    public static LivePage livePage(SidebarPanel p)
    {
        return p.live;
    }

    public static JPopupMenu dataMenu(SidebarPanel p)
    {
        return new GrindsController(p).dataMenu();
    }

    public static LedgerPage ledgerPage(SidebarPanel p)
    {
        return p.ledger;
    }

    public static void openLedger(SidebarPanel p, LedgerData.Entry entry)
    {
        p.openEntry(entry);
    }

    public static GrindsData.Recent currentRun(GrindsData.Activity activity)
    {
        for (GrindsData.Recent run : activity.runs) if (run.live || run.paused) return run;
        return null;
    }

    public static GrindsData.Activity activity(GrindsData data, String id)
    {
        for (GrindsData.Activity activity : data.activities)
            if (activity.id.equals(id)) return activity;
        return null;
    }

    /** The Grinds Activity section for an id; each section carries its Activity id as its name. */
    public static Table.Row previousRow(SidebarPanel p, String key)
    {
        Table.Row row = TableRows.row(p.plans.previous, "", key);
        if (row != null) return row;
        for (GrindsData.Activity activity : p.plans.data.activities)
            for (GrindsData.Recent run : activity.runs)
                if (run.session.equals(key))
                {
                    Table.Row group = TableRows.row(p.plans.previous, "", "group:" + run.name);
                    if (group != null && group.open != null)
                    {
                        group.open.run();
                        return TableRows.row(p.plans.previous, "", key);
                    }
                }
        return null;
    }

    public static JComponent grindsSection(SidebarPanel p, String id)
    {
        for (JComponent header : grindsSections(p)) if (id.equals(header.getName())) return header;
        return null;
    }

    public static java.util.List<JComponent> grindsSections(SidebarPanel p)
    {
        java.util.List<JComponent> out = new java.util.ArrayList<>();
        for (java.awt.Component component : p.plans.runLists.getComponents()) {
            if (component instanceof JComponent && component.getName() != null) out.add((JComponent) component);
            else if (component instanceof Table) for (java.awt.Component child : ((Table) component).body.getComponents())
                if (child instanceof JComponent && child.getName() != null) out.add((JComponent) child);
        }
        return out;
    }
}
