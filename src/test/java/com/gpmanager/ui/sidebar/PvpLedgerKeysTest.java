package com.gpmanager;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JFrame;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static com.gpmanager.EngineTestFixtures.mapOf;
import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Owner 1.8.0: the PvP view is the Ledger's KILL/DEATH focus. A key stores its victim's loot until
 * the Loot Chest (OSRS Wiki: Loot key) and keys are always lost on death, so the focus shows the
 * pending keys, the Live key icon deep-links there, and RISK counts the keys' observed worth.
 */
public class PvpLedgerKeysTest
{
    private static final long T0 = 1_700_000_000_000L;
    private static final long NOW = T0 + 10_000L;
    private static final int KEY = ItemID.WILDY_LOOT_KEY0;
    private static final int KEY1 = ItemID.WILDY_LOOT_KEY1;
    private static final int FANG = 26219;
    private static final int RING = 6737;
    private static final long FANG_PRICE = 400_000L;
    private static final long RING_PRICE = 15_000L;

    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override
        public int stabilizationTicks()
        {
            return 0;
        }

        @Override
        public boolean keepTransferAuditRows()
        {
            return true;
        }

        @Override
        public boolean discordInviteSeen()
        {
            return true;
        }
    };

    @Test
    public void killFocusShowsThePendingKeyWithItsExactWorth() throws Exception
    {
        Engine engine = keyed();
        long value = engine.pendingKeysValue(NOW);
        assertEquals(FANG_PRICE + RING_PRICE, value);
        LedgerPage page = page(engine, focus(Semantics.Table.KILL));

        List<String> rows = onEdt(() -> TableRows.of(page.body(), "PENDING"));
        assertEquals("the pending key row renders under KILL: " + rows, 1, rows.size());
        String[] columns = rows.get(0).split("\\|", -1);
        assertEquals("×1", columns[1]);
        assertEquals(Fmt.signed(value), columns[2]);
        assertEquals(Fmt.gp(value), columns[3]);

        Table pending = pendingTable(page);
        assertEquals("PENDING · 1", TableRows.title(pending));
        assertEquals("the keys' worth sits in the table's total slot", Fmt.signed(value), pending.total.getText());
    }

    @Test
    public void aMultiItemKillRowUsesTheLootKeyIcon() throws Exception
    {
        Engine engine = new Engine(PvpLedgerKeysTest::flows, new TransactionClassifier(), CONFIG);
        engine.startCustom("Wilderness", T0);
        engine.setBaseline(new Snapshot(new HashMap<>()));
        Transaction kill = new Transaction(T0 + 1_000L, TransactionType.PK_LOOT, Context.PK_LOOT,
            "PK loot", "PKing", true, List.of(
                new Flow(536, "Dragon bones", 1L, 3_930, 3_930L),
                new Flow(1127, "Rune platebody", 1L, 38_400, 38_400L)),
            Confidence.CONFIRMED, "Preview sample.", PkTally.KILL + "preview");
        engine.session().addTransaction(kill, 2_000, false);

        LedgerData data = LedgerData.capture(engine, T0 + 2_000L, focus(Semantics.Table.KILL));
        assertEquals("the multi-item kill is one row", 1, data.income.groups.size());
        assertEquals("the kill row's item is the Loot key, not its first loot item",
            KEY, data.income.groups.get(0).item);

        List<Integer> requested = new ArrayList<>();
        onEdt(() ->
        {
            LedgerPage page = new LedgerPage(ledgerActions(), id -> {
                requested.add(id);
                return null;
            });
            page.apply(data);
            assertEquals("the KILLS row renders", 1, TableRows.of(page.body(), "KILLS").size());
            return null;
        });
        assertTrue("the KILLS row requests the Loot key sprite: " + requested, requested.contains(KEY));
        assertFalse("the first loot item's sprite is not the row icon", requested.contains(1127));
    }

    @Test
    public void anUnobservedChestAddsNoFabricatedNumber() throws Exception
    {
        Engine engine = engine();
        key(engine, KEY, T0);
        LedgerPage page = page(engine, focus(Semantics.Table.KILL));

        String[] columns = onEdt(() -> TableRows.of(page.body(), "PENDING")).get(0).split("\\|", -1);
        assertEquals("×1", columns[1]);
        assertEquals("no value before a chest is seen", "", columns[2]);
        assertEquals("and no exact worth either", "", columns[3]);
        assertEquals("", pendingTable(page).total.getText());
    }

    @Test
    public void todayAndHistoryKillFocusKeepThePendingGate() throws Exception
    {
        Engine engine = keyed();
        assertFalse("the fixture holds a pending claim", engine.pendingClaims().isEmpty());

        LedgerPage today = page(engine, scoped(LedgerData.Scope.TODAY, null, Semantics.Table.KILL));
        assertTrue("TODAY is read-only for pending keys",
                onEdt(() -> TableRows.of(today.body(), "PENDING").isEmpty()));

        String id = EngineProbe.saveLiveSession(engine, engine.session(), engine.session().sessionStartAt, NOW);
        LedgerPage history = page(engine, scoped(LedgerData.Scope.HISTORY, id, Semantics.Table.KILL));
        assertTrue("HISTORY is read-only for pending keys",
                onEdt(() -> TableRows.of(history.body(), "PENDING").isEmpty()));
    }

    @Test
    public void theSummaryCountsClaimsAndPricesEachObservedChestOnce() throws Exception
    {
        Engine engine = engine();
        key(engine, KEY, T0);
        key(engine, KEY1, T0 + 1_000L);
        engine.claims.setLootChestVisible(true);
        engine.claims.observeKeyContents(KEY, mapOf(FANG, 1L));
        engine.claims.observeKeyContents(KEY1, mapOf(RING, 3L));

        long value = engine.pendingKeysValue(NOW);
        assertEquals(FANG_PRICE + 3L * RING_PRICE, value);
        LedgerPage page = page(engine, focus(Semantics.Table.KILL));
        Table pending = pendingTable(page);
        assertEquals("PENDING · " + engine.pendingClaims().size(), TableRows.title(pending));
        assertEquals(Fmt.signed(value), pending.total.getText());
    }

    @Test
    public void nullFocusKeepsThePlainPendingShapeAndMarketFocusOmitsIt() throws Exception
    {
        Engine engine = keyed();
        LedgerPage all = page(engine, LedgerData.Entry.current());
        Table pending = pendingTable(all);
        assertEquals("PENDING · 1", TableRows.title(pending));
        assertEquals("the ordinary Pending table still carries no total", "", pending.total.getText());
        assertEquals(1, onEdt(() -> TableRows.of(all.body(), "PENDING")).size());

        LedgerPage market = page(engine, focus(Semantics.Table.MARKET));
        assertTrue("MARKET focus never shows the pending block",
                onEdt(() -> TableRows.of(market.body(), "PENDING").isEmpty()));
        assertEquals("TRADE · 0", TableRows.title(TableRows.tables(market.body(), "TRADE").get(0)));
    }

    @Test
    public void theLiveKeyIconOpensTheKillFocusedLedger() throws Exception
    {
        Engine engine = keyed();
        List<LedgerData.Entry> opened = new ArrayList<>();
        LivePage.Actions actions = (LivePage.Actions) Proxy.newProxyInstance(
                LivePage.Actions.class.getClassLoader(), new Class<?>[] {LivePage.Actions.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("openLedger"))
                    {
                        opened.add((LedgerData.Entry) args[0]);
                    }
                    return method.getReturnType() == boolean.class ? false : null;
                });

        onEdt(() ->
        {
            LivePage page = new LivePage(actions, id -> null);
            page.apply(LiveSnapshot.capture(engine, NOW, LiveContext.NONE));
            JButton key = null;
            for (var component : page.counts.getComponents())
            {
                if (component instanceof JButton && "key".equals(component.getName()))
                {
                    key = (JButton) component;
                }
            }
            assertNotNull("the key count icon is showing", key);
            key.doClick();
            return null;
        });

        assertEquals("one Ledger query opens", 1, opened.size());
        assertEquals(Semantics.Table.KILL, opened.get(0).table);
        assertEquals(LedgerData.Scope.CURRENT_GRIND, opened.get(0).scope);
    }

    @Test
    public void riskAddsTheKeysAndNamesBothParts() throws Exception
    {
        Engine engine = keyed();
        long value = engine.pendingKeysValue(NOW);
        long held = 12_400_000L;
        LivePage page = onEdt(() -> new LivePage(liveActions(), id -> null));

        LiveSnapshot snapshot = LiveSnapshot.capture(engine, NOW, pvp(held));
        onEdt(() ->
        {
            page.apply(snapshot);
            return null;
        });
        assertEquals("RISK " + Fmt.compact(held + value), page.risk.getText());
        String tip = page.risk.getToolTipText();
        assertTrue("the tooltip names the held part: " + tip, tip.contains(Fmt.compact(held)));
        assertTrue("the tooltip names the keys: " + tip, tip.contains(Fmt.compact(value)) && tip.contains("keys"));

        LiveSnapshot keysOnly = LiveSnapshot.capture(engine, NOW, pvp(0));
        onEdt(() ->
        {
            page.apply(keysOnly);
            return null;
        });
        assertEquals("only the keys are at stake", "RISK " + Fmt.compact(value), page.risk.getText());
        assertTrue("the keys alone still show", page.risk.isVisible());

        LiveSnapshot none = LiveSnapshot.capture(engine(), NOW, pvp(held));
        onEdt(() ->
        {
            page.apply(none);
            return null;
        });
        assertEquals("no observed key leaves RISK as it was", "RISK " + Fmt.compact(held), page.risk.getText());
        assertEquals(GameData.msg("whatDeath"), page.risk.getToolTipText());
    }

    private static Engine keyed()
    {
        Engine engine = engine();
        key(engine, KEY, T0);
        engine.claims.setLootChestVisible(true);
        engine.claims.observeKeyContents(KEY, mapOf(FANG, 1L, RING, 1L));
        return engine;
    }

    /**
     * README PvP ledger: the current Wilderness run at the Ledger's KILL focus, with a PK kill and
     * one still-pending loot key whose observed chest prices the PENDING total.
     */
    static void readme(File out) throws IOException
    {
        java.util.function.LongSupplier previous = SafeMath.clock;
        try
        {
            long now = T0 + 600_000L;
            SafeMath.clock = () -> now;
            Engine engine = new Engine(PvpLedgerKeysTest::readmeFlows, new TransactionClassifier(), CONFIG);
            engine.startCustom("Wilderness", now - 15 * 60_000L);
            engine.setBaseline(new Snapshot(new HashMap<>()));
            // README sample: the PK kill's row uses the Loot key item as its row/legend icon
            // (owner 2026-12-04); the +42.3k value is illustrative, matching the previous sample.
            Transaction firstKill = new Transaction(now - 120_000L, TransactionType.PK_LOOT,
                Context.PK_LOOT, "PK loot", "PKing", true,
                List.of(new Flow(KEY, "Loot key", 1L, 42_330, 42_330L, PriceSource.GRAND_EXCHANGE)),
                Confidence.CONFIRMED, "Preview sample.", PkTally.KILL + "preview");
            engine.session().addTransaction(firstKill, 2_000, false);
            kill(engine, Collections.singletonMap(KEY, 1L), now - 60_000L);
            engine.claims.setLootChestVisible(true);
            engine.claims.observeKeyContents(KEY, mapOf(FANG, 1L, RING, 1L));

            SidebarPanel panel = new SidebarPanel(engine, CONFIG, null, null, null);
            SidebarPanelProbe.bindSprites(panel, SidebarPreview::previewSprite);
            JFrame frame = new JFrame("GP Manager offline PvP ledger preview");
            frame.setUndecorated(true); frame.setFocusableWindowState(false); frame.setLocation(-10000, -10000);
            try
            {
                frame.add(panel); frame.pack(); frame.setSize(242, 760); frame.setVisible(true);
                SidebarPanelProbe.openLedger(panel, LedgerData.Entry.current().live(Semantics.Table.KILL));
                for (int pass = 0; pass < 2; pass++)
                {
                    SidebarPanelProbe.refresh(panel); frame.validate();
                }
                BufferedImage image = new BufferedImage(242, 250, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                try
                {
                    panel.printAll(graphics);
                }
                finally
                {
                    graphics.dispose();
                }
                ImageIO.write(image, "png", new File(out, "pvp-ledger.png"));
            }
            finally
            {
                frame.dispose();
            }
        }
        finally
        {
            SafeMath.clock = previous;
        }
    }

    /** One measured PK pickup through the real claim path. */
    private static void kill(Engine engine, Map<Integer, Long> loot, long at)
    {
        engine.markPkLoot(loot, 50, at);
        Snapshot snapshot = new Snapshot(loot);
        if (engine.processIfDirty(snapshot, at + 600L, null) == null)
        {
            engine.processIfDirty(snapshot, at + 601L, null);
        }
    }

    /** The README sample's prices: the same illustrative figures the Ledger key shot already uses. */
    private static List<Flow> readmeFlows(Map<Integer, Long> deltas)
    {
        List<Flow> flows = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : deltas.entrySet())
        {
            int item = entry.getKey(); long quantity = entry.getValue();
            String name = item == FANG ? "Osmumten's fang" : item == RING ? "Berserker ring"
                    : item == KEY ? "Loot key" : "Item " + item;
            long price = item == FANG ? 16_472_410L : item == RING ? 3_667_795L : 0L;
            flows.add(new Flow(item, name, quantity, (int) price, quantity * price));
        }
        return flows;
    }

    private static void key(Engine engine, int id, long at)
    {
        kill(engine, Collections.singletonMap(id, 1L), at);
    }

    private static Engine engine()
    {
        Engine engine = new Engine(PvpLedgerKeysTest::flows, new TransactionClassifier(), CONFIG);
        engine.ensureSession(T0);
        engine.setBaseline(new Snapshot(new HashMap<>()));
        return engine;
    }

    private static List<Flow> flows(Map<Integer, Long> deltas)
    {
        List<Flow> flows = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : deltas.entrySet())
        {
            long price = entry.getKey() == FANG ? FANG_PRICE : entry.getKey() == RING ? RING_PRICE : 0L;
            flows.add(new Flow(entry.getKey(), "Item " + entry.getKey(), entry.getValue(), (int) price,
                    entry.getValue() * price));
        }
        return flows;
    }

    private static LiveContext pvp(long risk)
    {
        return new LiveContext(false, null, 0L, new PvpState(true, false, false, risk), "", false, "", false);
    }

    private static LedgerData.Entry focus(Semantics.Table table)
    {
        return LedgerData.Entry.current().live(table);
    }

    private static LedgerData.Entry scoped(LedgerData.Scope scope, String id, Semantics.Table table)
    {
        return new LedgerData.Entry(scope, id, scope == LedgerData.Scope.HISTORY ? "Frozen run" : null).live(table);
    }

    private static LedgerPage page(Engine engine, LedgerData.Entry entry) throws Exception
    {
        return onEdt(() ->
        {
            LedgerPage page = new LedgerPage(ledgerActions(), id -> null);
            page.apply(LedgerData.capture(engine, NOW, entry));
            return page;
        });
    }

    private static Table pendingTable(LedgerPage page)
    {
        List<Table> tables = TableRows.tables(page.body(), "PENDING");
        assertFalse("the pending table renders", tables.isEmpty());
        return tables.get(0);
    }

    private static LedgerPage.Actions ledgerActions()
    {
        return (LedgerPage.Actions) Proxy.newProxyInstance(
                LedgerPage.Actions.class.getClassLoader(), new Class<?>[] {LedgerPage.Actions.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
    }

    private static LivePage.Actions liveActions()
    {
        return (LivePage.Actions) Proxy.newProxyInstance(
                LivePage.Actions.class.getClassLoader(), new Class<?>[] {LivePage.Actions.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
    }
}
