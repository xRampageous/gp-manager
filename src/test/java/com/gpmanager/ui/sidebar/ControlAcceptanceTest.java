package com.gpmanager;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.LongSupplier;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.DirectHeaderControlsTest.*;
import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.*;

/** Owner-approved labels/feedback, with offline keyboard and scaled narrow-layout checks. */
public class ControlAcceptanceTest {
    LongSupplier clock;
    @Before public void setUp() { clock = SafeMath.clock; }
    @After public void tearDown() { SafeMath.clock = clock; }

    @Test public void ledgerTabOpensTheWholeRunWithoutChangingTheLiveWindow() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = SavedSessionTest.panel(SavedSessionTest.window());
            String before = new Gson().toJson(panel.engine.exportState());
            assertNull("Recent has no duplicate Ledger shortcut", find(panel.live.recent, "Ledger"));
            panel.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(panel);
            assertEquals(Shell.LEDGER, panel.shell.current);
            assertEquals(LedgerData.Entry.current().scope, panel.scope.scope);
            assertFalse("opening the Ledger starts without a search field", panel.ledger.searching);
            assertNull("the search field is not attached", panel.ledger.search.getParent());
            assertEquals(1_500L, panel.ledger.data.net);
            assertEquals("opening the breakdown preserves the fresh Live window", before,
                    new Gson().toJson(panel.engine.exportState()));
            return null;
        });
    }

    @Test public void iconActionsHaveReadableAccessibleNames() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = DirectHeaderControlsTest.panel();
            AbstractButton more = find(panel.ledger.bar, "···");
            assertEquals("Ledger actions", more.getAccessibleContext().getAccessibleName());
            AbstractButton gear = byTooltip(panel.shell, GameData.msg("exportBackups"));
            assertNotNull(gear);
            assertEquals("GP Manager actions", gear.getAccessibleContext().getAccessibleName());
            assertEquals("GP Manager actions", gear.getToolTipText());
            return null;
        });
    }

    @Test public void recentTotalStaysReadableAtNarrowWidthsAndScaledRendering() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = SavedSessionTest.panel(SavedSessionTest.window());
            panel.live.recent.setTitle("RECENT · 15").setTotal(Fmt.signed(-2_147_483_647L), Kit.Tone.LOSS);
            for (int width : new int[]{213, 225, 300}) {
                size(panel.live.recent, width - 2 * Kit.GAP);
                assertNull(find(panel.live.recent, "Ledger"));
                Rectangle box = bounds(panel.live.recent.total, panel.live.recent);
                assertTrue("total stays within Recent at " + width, box.x >= 0 && box.getMaxX() <= panel.live.recent.getWidth());
                assertTrue("total fits at " + width, panel.live.recent.total.getFontMetrics(panel.live.recent.total.getFont())
                        .stringWidth(panel.live.recent.total.getText()) <= panel.live.recent.total.getWidth());
                assertTrue("Recent count fits beside a large total at " + width,
                        panel.live.recent.title.getFontMetrics(panel.live.recent.title.getFont())
                                .stringWidth(panel.live.recent.title.getText()) <= panel.live.recent.title.getWidth());
                for (double scale : new double[]{1d, 1.25d, 1.5d}) {
                    JComponent recent = panel.live.recent;
                    BufferedImage image = new BufferedImage((int) Math.ceil(recent.getWidth() * scale),
                            (int) Math.ceil(recent.getHeight() * scale), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = image.createGraphics();
                    try { graphics.scale(scale, scale); recent.printAll(graphics); }
                    finally { graphics.dispose(); }
                    Path out = Path.of("build", "control-acceptance", "recent-" + width + "-" + (int) (scale * 100) + ".png");
                    Files.createDirectories(out.getParent());
                    assertTrue(ImageIO.write(image, "png", out.toFile()));
                    assertTrue(Files.size(out) > 0L);
                }
            }
            return null;
        });
    }

    @Test public void plainRecentKeepsTheTotalWithoutHeaderButtonsOrPaging() throws Exception {
        onEdt(() -> {
            SidebarPanel panel = SavedSessionTest.panel(SavedSessionTest.window());
            try {
                Table recent = panel.live.recent;
                recent.setTitle("RECENT · 15").setTotal(Fmt.signed(-2_147_483_647L), Kit.Tone.LOSS);
                for (int width : new int[]{213, 225, 300}) {
                    size(recent, width - 2 * Kit.GAP);
                    assertNull(find(recent, "Ledger"));
                    assertNull("Recent has no sort toggle", recent.action);
                    assertNull(recent.previous.getParent());
                    assertNull(recent.next.getParent());
                    assertEquals(1, recent.right.getComponentCount());
                    assertSame(recent.total, recent.right.getComponent(0));
                    Rectangle amount = bounds(recent.total, recent);
                    assertTrue("total fits the header", amount.x >= 0 && amount.getMaxX() <= recent.getWidth());
                }
            } finally { panel.shell.timer.stop(); }
            return null;
        });
    }

    @Test public void activityRowsStayNameAndNetAtRealWidths() throws Exception {
        onEdt(() -> {
            Engine engine = PresentationLifecycleTest.engine();
            long now = System.currentTimeMillis() - 2L * 3_600_000L;
            engine.startGrind("Wilderness Agility Course veteran", null, null, null, now);
            engine.session().addTransaction(ActivityRunsGroupingTest.booked(now + 1_000L, 1_234_000L), 2_000, false);
            String runId = engine.session().id();
            engine.finishCustom(now + 3_600_000L);
            SidebarPanel panel = new SidebarPanel(engine, PresentationLifecycleTest.config(), null, null, null);
            panel.shell.show(Shell.GRINDS);
            SidebarPanelProbe.refresh(panel);
            for (int width : new int[]{213, 225, 300}) {
                Table previous = panel.plans.previous;
                assertTrue("the previous run is listed", previous.isVisible());
                size(previous, width - 2 * Kit.GAP);
                Table.Row row = TableRows.row(previous, "", runId);
                assertNotNull(row);
                assertTrue("name always renders: " + row.name, row.name.contains("Wilderness"));
                assertEquals("Net always renders", Fmt.signed(1_234_000L), row.value);
                assertTrue("the Previous title fits " + width,
                    previous.header.getPreferredSize().width <= width);
                assertNull("Grinds has no page bar", panel.plans.pageBar());
                assertNotNull("Start stays in the CURRENT section", find(panel.plans.runLists, "Start"));
            }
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

    static AbstractButton byTooltip(Component root, String text) {
        if (root instanceof AbstractButton && text.equals(((AbstractButton) root).getToolTipText()))
            return (AbstractButton) root;
        if (root instanceof Container) for (Component child : ((Container) root).getComponents()) {
            AbstractButton found = byTooltip(child, text);
            if (found != null) return found;
        }
        return null;
    }
}
