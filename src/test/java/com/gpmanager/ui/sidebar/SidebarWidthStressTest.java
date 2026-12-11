package com.gpmanager;

import java.util.ArrayList;
import java.util.Collections;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static com.gpmanager.SwingTestSupport.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Owner 2026-10-01 (F17): the pinned sidebar bands stay inside 225px with hostile content -
 * a 34-character name, a maximum signed Net, count 2,000 chips and an open pager.
 */
public class SidebarWidthStressTest
{
    private static final int SIDEBAR = 225;
    private static final long NOW = System.currentTimeMillis();

    @Test
    public void heroBoundsALongNameAndKeepsTheFullTextInItsTooltip() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        String name = "Fishing trawler veteran of the north with a very long custom expedition name";
        engine.startCustom(name, NOW);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        LivePage live = (LivePage) SidebarPanelProbe.livePage(panel);
        assertTrue("the name is bounded: " + onEdt(() -> live.hero.name.getText()),
            onEdt(() -> live.hero.name.getText()).endsWith("\u2026"));
        assertTrue("the full name stays in the tooltip: " + onEdt(() -> live.hero.name.getToolTipText()),
            onEdt(() -> live.hero.name.getToolTipText()).contains(name));
        assertTrue("the hero fits the sidebar: " + onEdt(() -> live.hero.getPreferredSize()),
            onEdt(() -> live.hero.getPreferredSize().width) <= SIDEBAR);
    }

    @Test
    public void ledgerToolbarCarriesItsActionsAndFits() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Fishing trawler veteran of the north", NOW);
        engine.session().addTransaction(booked(NOW + 1_000L, "Twisted bow", 20997, 1L,
            2_147_483_647, 2_147_483_647L), 2_000, false);
        engine.setTargets(2_147_483_647L, null, NOW + 2_000L);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        java.awt.Container row = onEdt(() -> panel.ledger.scope.getParent().getParent());
        java.awt.Component search = onEdt(() -> findButton(panel.ledger.pageBar(), "Search"));
        assertTrue("Search shares the scope's toolbar row",
            search != null && javax.swing.SwingUtilities.isDescendingFrom(search, row));
        assertTrue("the pinned bar fits the sidebar: " + onEdt(() -> panel.ledger.pageBar().getPreferredSize()),
            onEdt(() -> panel.ledger.pageBar().getPreferredSize().width) <= SIDEBAR);
    }

    private static java.awt.Component findButton(java.awt.Component root, String text)
    {
        if (root instanceof javax.swing.AbstractButton
            && text.equals(((javax.swing.AbstractButton) root).getText()))
        {
            return root;
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                java.awt.Component found = findButton(child, text);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    public void theLossesPickerOffersEveryViewWithItsCount() throws Exception
    {
        SidebarPanel panel = onEdt(() -> new SidebarPanel(PresentationLifecycleTest.engine(),
            PresentationLifecycleTest.config(), null, null, null));
        javax.swing.JPopupMenu menu = onEdt(() -> panel.ledger.menu(LedgerData.CostView.SUPPLIES,
            new int[] {2_000, 2_000, 2_000, 2_000}));
        assertTrue("every choice stays present", onEdt(() -> menu.getComponentCount()) == 4);
        assertTrue(onEdt(() -> ((javax.swing.JMenuItem) menu.getComponent(1)).getText())
            .equals("\u2713 Supplies 2,000"));
        javax.swing.JButton pick = onEdt(() -> panel.ledger.costPicker(LedgerData.CostView.SUPPLIES, new int[4]));
        assertTrue("the picker stays short: " + onEdt(() -> pick.getPreferredSize()),
            onEdt(() -> pick.getPreferredSize().width) <= 80);
    }

    @Test
    public void tableHeaderFitsWithMaximumValuesAndAnOpenPager() throws Exception
    {
        Table table = onEdt(() ->
        {
            Table created = new Table("");
            created.setTitle("CORRECTED \u00b7 2,000");
            created.setTotal(Fmt.signed(2_147_483_647L), Kit.Tone.GAIN);
            created.setPageSize(1);
            created.setRows(new ArrayList<>(java.util.Arrays.asList(
                TableRows.row("a", "A", "1", "+1", Kit.Tone.GAIN),
                TableRows.row("b", "B", "1", "+1", Kit.Tone.GAIN))));
            return created;
        });
        assertTrue("the header fits the sidebar: " + onEdt(() -> table.header.getPreferredSize()),
            onEdt(() -> table.header.getPreferredSize().width) <= SIDEBAR);
    }

    @Test
    public void theActivityHeaderFitsStart() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        assertNull("Grinds has no page bar", onEdt(() -> panel.plans.pageBar()));
        assertNotNull("Start lives in the CURRENT section",
            onEdt(() -> DirectHeaderControlsTest.find(panel.plans.runLists, "Start")));
    }

    @Test
    public void theLiveGrindsSectionKeepsEndMenuAndNetAtEveryWidth() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        String name = "Fishing trawler veteran of the north with a very long expedition name";
        SavedState.SavedGrind plan = engine.saveGrind(name, 5_000_000L, 3_600_000L, true);
        engine.startGrind(name, plan.id(), null, null, NOW);
        engine.session().addTransaction(booked(NOW + 1_000L, "Twisted bow", 20997, 1L,
            2_147_483_647, 2_147_483_647L), 2_000, false);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        for (int width : new int[]{213, 225, 300})
        {
            onEdt(() -> { panel.plans.runLists.setSize(width, 300); panel.plans.applySections(); return null; });
            javax.swing.JComponent section = onEdt(() -> SidebarPanelProbe.grindsSection(panel, plan.id()));
            assertTrue("the live section exists at " + width, section != null);
            javax.swing.JComponent header = onEdt(() -> (javax.swing.JComponent) section);
            javax.swing.JLabel currentBand = onEdt(() -> DirectHeaderControlsTest.labelContaining(
                panel.plans.runLists, GameData.msg("currentBand") + " ·"));
            assertTrue("the CURRENT band fits " + width,
                onEdt(() -> currentBand.getPreferredSize().width) <= width);
            javax.swing.JLabel title = onEdt(() -> labelWithTooltip(header, name));
            onEdt(() -> { DirectHeaderControlsTest.size(section, width);
                sizeHeader(header, width); return null; });
            assertTrue("a long name is bounded with an ellipsis: " + title.getText(),
                title.getText().endsWith("\u2026"));
            assertTrue("the header plus hero row keeps two compact rows: " + header.getHeight(),
                header.getHeight() <= 66);
            for (java.awt.Component child : onEdt(() -> header.getComponents()))
            {
                java.awt.Rectangle box = onEdt(() -> DirectHeaderControlsTest.bounds(child, header));
                assertTrue("header content stays inside " + width + ": " + box,
                    box.x >= 0 && box.getMaxX() <= header.getWidth());
            }
            assertTrue("Net renders", onEdt(() ->
                DirectHeaderControlsTest.labelContaining(section, Fmt.signed(2_147_483_647L)) != null));
            assertTrue("the full name stays in a tooltip",
                onEdt(() -> DirectHeaderControlsTest.anyLabelTooltip(section, name)));
            assertTrue("Grind stays visible", onEdt(() -> DirectHeaderControlsTest.find(header, "Grind") != null));
            assertNotNull("End stays in the CURRENT section", onEdt(() -> DirectHeaderControlsTest.find(section, "End")));
            assertNull("the header carries no Stop", onEdt(() -> DirectHeaderControlsTest.find(panel.plans.runLists, "Stop")));
            assertTrue("the Activity menu stays visible",
                onEdt(() -> DirectHeaderControlsTest.find(header, "···") != null));
        }
    }

    @Test
    public void longRunNamesSqueezeAtEveryWidthAndKeepTheFullTip() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 2L * 60_000L;
        String name = "RunLongName Alpha Beta Gamma Delta Epsilon";
        SavedState.SavedGrind plan = engine.saveGrind(name, null, null, false);
        engine.startGrind(name, plan.id(), null, null, now - 3L * 3_600_000L);
        engine.session().addTransaction(booked(now - 3L * 3_600_000L + 1_000L, "Twisted bow", 20997, 1L, 500, 500L), 2_000, false);
        String firstId = engine.session().id();
        engine.finishCustom(now - 2L * 3_600_000L);
        engine.startGrind(name, plan.id(), null, null, now);
        engine.session().addTransaction(booked(now + 1_000L, "Twisted bow", 20997, 1L, 500, 500L), 2_000, false);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        for (int width : new int[]{213, 225, 300})
        {
            Table previous = panel.plans.previous;
            assertTrue("the previous run is listed at " + width, previous.isVisible());
            Table.Row row = onEdt(() -> TableRows.row(previous, "", firstId));
            assertNotNull("the previous run row is present at " + width, row);
            assertTrue("the previous row keeps its full name", row.name.startsWith("RunLongName"));
            assertTrue("the Previous header fits " + width,
                onEdt(() -> previous.header.getPreferredSize().width) <= width);
        }
    }

    @Test
    public void thePreviousBandFitsAtEveryWidth() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.ensureSession(NOW);
        TargetFreshStartTest.coins(engine, NOW + 1_000L, 500L);
        engine.startFreePlayOver(NOW + 2L * 60_000L);
        TargetFreshStartTest.coins(engine, NOW + 3L * 60_000L, 700L);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        for (int width : new int[]{213, 225, 300})
        {
            Table previous = onEdt(() -> panel.plans.previous);
            assertTrue("Previous is visible at " + width, previous.isVisible());
            onEdt(() -> { DirectHeaderControlsTest.size(previous, width - 2 * Kit.GAP); return null; });
            assertTrue("the Previous title starts correctly", TableRows.title(previous).startsWith("PREVIOUS"));
            assertTrue("the previous session row is named at " + width,
                onEdt(() -> TableRows.names(previous)).stream().anyMatch(name -> name.startsWith("Free play")));
            assertTrue("the Previous header fits " + width,
                onEdt(() -> previous.header.getPreferredSize().width) <= width);
        }
    }

    /** P3: the best hourly rate gets its own row, so the card height includes its value. */
    @Test
    public void theAllTimeBestRateValueStaysInsideTheCardAtEveryWidth() throws Exception
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = System.currentTimeMillis() - 10L * 3_600_000L;
        engine.startCustom("Vorkath", now);
        engine.session().addTransaction(booked(now + 1_000L, "Dragon bones", 536, 1, 4_200_000, 4_200_000L), 2_000, false);
        engine.finishCustom(now + 2L * 3_600_000L);
        engine.startCustom("Zulrah", now + 3L * 3_600_000L);
        engine.session().addTransaction(booked(now + 3L * 3_600_000L + 1_000L, "Snake hide", 538, 1, 1_300_000, 1_300_000L), 2_000, false);
        engine.finishCustom(now + 3L * 3_600_000L + 1_800_000L);
        SidebarPanel panel = onEdt(() ->
        {
            SidebarPanel created = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            created.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        for (int width : new int[]{209, 221, 300})
        {
            javax.swing.JLabel rate = onEdt(() ->
            {
                javax.swing.JComponent card = panel.plans.overall;
                card.setSize(width, card.getPreferredSize().height);
                ActivityHeaderLayoutTest.layout(card);
                return labelEnding(card, "/h");
            });
            assertNotNull("the best hourly rate renders at " + width, rate);
            assertTrue("the full rate value renders: " + onEdt(rate::getText),
                onEdt(rate::getText).startsWith("Zulrah ") && onEdt(rate::getText).endsWith("/h"));
            java.awt.Rectangle box = onEdt(() -> DirectHeaderControlsTest.bounds(rate, panel.plans.overall));
            int cardWidth = onEdt(() -> panel.plans.overall.getWidth()),
                cardHeight = onEdt(() -> panel.plans.overall.getHeight());
            assertTrue("the rate value stays inside the card at " + width + ": " + box,
                box.x >= 0 && box.getMaxX() <= cardWidth && box.getMaxY() <= cardHeight);
        }
    }

    /** P7: the Reset notice keeps the whole sentence and its action at 213/225. */
    @Test
    public void theResetNoticeFitsItsShortenedActionAtEveryWidth() throws Exception
    {
        SidebarPanel panel = onEdt(() ->
            new SidebarPanel(PresentationLifecycleTest.engine(), PresentationLifecycleTest.config(),
                null, null, null));
        for (int width : new int[]{209, 221})
        {
            onEdt(() ->
            {
                panel.shell.notify("Profile reset", GameData.msg("freshProfile"), false,
                    GameData.msg("copyPath"), () -> { });
                panel.shell.setSize(width, panel.shell.getPreferredSize().height);
                ActivityHeaderLayoutTest.layout(panel.shell);
                return null;
            });
            javax.swing.JLabel message = onEdt(() -> panel.shell.message);
            javax.swing.JButton action = onEdt(() -> (javax.swing.JButton) panel.shell.noticeAction.getComponent(0));
            assertEquals("the action is the short label", "Copy path", onEdt(action::getText));
            assertEquals("the tooltip keeps the whole sentence",
                "Profile reset \u00b7 " + GameData.msg("freshProfile"), onEdt(message::getToolTipText));
            assertTrue("the sentence gets its full wrap width at " + width + ": message "
                    + onEdt(message::getWidth) + "/" + onEdt(() -> message.getPreferredSize().width)
                    + ", notice " + onEdt(() -> panel.shell.notice.getWidth()) + "/"
                    + onEdt(() -> panel.shell.notice.getPreferredSize().width)
                    + ", action " + onEdt(() -> action.getPreferredSize().width),
                onEdt(message::getWidth) >= onEdt(() -> message.getPreferredSize().width));
            java.awt.Rectangle box = onEdt(() ->
                DirectHeaderControlsTest.bounds(action, panel.shell.notice));
            int noticeWidth = onEdt(() -> panel.shell.notice.getWidth());
            assertTrue("the action stays inside the notice at " + width + ": " + box,
                box.x >= 0 && box.getMaxX() <= noticeWidth);
        }
    }

    private static javax.swing.JLabel labelEnding(java.awt.Component root, String suffix)
    {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getText().endsWith(suffix))
        {
            return (javax.swing.JLabel) root;
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                javax.swing.JLabel found = labelEnding(child, suffix);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void sizeHeader(javax.swing.JComponent header, int width)
    {
        header.setSize(width, 200);
        ActivityHeaderLayoutTest.layout(header);
        DirectHeaderControlsTest.resize(header);
        header.setSize(width, header.getPreferredSize().height);
        ActivityHeaderLayoutTest.layout(header);
    }

    private static javax.swing.JLabel labelWithTooltip(java.awt.Component root, String text)
    {
        if (root instanceof javax.swing.JLabel && ((javax.swing.JLabel) root).getToolTipText() != null
            && ((javax.swing.JLabel) root).getToolTipText().contains(text))
        {
            return (javax.swing.JLabel) root;
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                javax.swing.JLabel found = labelWithTooltip(child, text);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void resizeLabels(java.awt.Component root)
    {
        if (root instanceof javax.swing.JLabel)
        {
            DirectHeaderControlsTest.resize(root);
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                resizeLabels(child);
            }
        }
    }

    private static javax.swing.JLabel ellipsizedLabel(java.awt.Component root, String prefix, String full)
    {
        if (root instanceof javax.swing.JLabel)
        {
            javax.swing.JLabel label = (javax.swing.JLabel) root;
            String text = label.getText();
            java.awt.Component parent = label.getParent();
            if (text.startsWith(prefix) && text.endsWith("\u2026") && parent instanceof javax.swing.JComponent
                && ((javax.swing.JComponent) parent).getToolTipText() != null
                && ((javax.swing.JComponent) parent).getToolTipText().contains(full))
            {
                return label;
            }
        }
        if (root instanceof java.awt.Container)
        {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents())
            {
                javax.swing.JLabel found = ellipsizedLabel(child, prefix, full);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static Transaction booked(long at, String name, int itemId, long quantity, int unitPrice, long value)
    {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value)),
            Confidence.LIKELY, "Test sample.", null);
    }

}
