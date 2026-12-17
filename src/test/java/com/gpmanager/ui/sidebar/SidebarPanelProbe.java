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

/** Test-side access to Sidebar state; moved out of production to keep the plugin small. */
public final class SidebarPanelProbe
{
    private SidebarPanelProbe()
    {
    }

    public static void bindSprites(Sidebar p, @Nullable java.util.function.Function<Integer, BufferedImage> source)
    {
        p.spriteOverride = source;
    }

    public static JLabel buildBadge(Sidebar p)
    {
        return ShellProbe.badge(p.shell) instanceof JLabel ? (JLabel) ShellProbe.badge(p.shell) : null;
    }

    public static void refresh(Sidebar p)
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

    private static final java.util.Map<Sidebar, javax.swing.JFrame> FRAMES = new java.util.WeakHashMap<>();

    public static void frame(Sidebar p, javax.swing.JFrame frame)
    {
        FRAMES.put(p, frame);
    }

    public static void disposeFrame(Sidebar p)
    {
        javax.swing.JFrame frame = FRAMES.remove(p);
        if (frame != null)
        {
            frame.dispose();
        }
    }

    public static Live live(Sidebar p)
    {
        return p.snapshot;
    }

    public static LivePage livePage(Sidebar p)
    {
        return p.live;
    }

    public static JPopupMenu dataMenu(Sidebar p)
    {
        return new GrindsController(p).dataMenu();
    }

    public static LedgerPage ledgerPage(Sidebar p)
    {
        return p.ledger;
    }

    public static void openLedger(Sidebar p, Ledger.Entry entry)
    {
        p.openEntry(entry);
    }

    public static Grinds.Recent currentRun(Grinds.Activity activity)
    {
        for (Grinds.Recent run : activity.runs) if (run.live || run.paused) return run;
        return null;
    }

    public static Grinds.Activity activity(Grinds data, String id)
    {
        for (Grinds.Activity activity : data.activities)
            if (activity.id.equals(id)) return activity;
        return null;
    }

    /** The Grinds Activity section for an id; each section carries its Activity id as its name. */
    public static Table.Row previousRow(Sidebar p, String key)
    {
        Table.Row row = TableRows.row(p.plans.previous, "", key);
        if (row != null) return row;
        for (Grinds.Activity activity : p.plans.data.activities)
            for (Grinds.Recent run : activity.runs)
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

    public static JComponent grindsSection(Sidebar p, String id)
    {
        for (JComponent header : grindsSections(p)) if (id.equals(header.getName())) return header;
        return null;
    }

    public static java.util.List<JComponent> grindsSections(Sidebar p)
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
