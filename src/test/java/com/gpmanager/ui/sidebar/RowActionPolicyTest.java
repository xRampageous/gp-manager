package com.gpmanager;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

import static com.gpmanager.MilestoneTest.onEdt;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The row menus both surfaces draw: Live's Recent rows and the Ledger's grouped rows name the
 * same row kinds with the same Settings action, and neither offers an action a row cannot keep.
 */
public class RowActionPolicyTest
{
    private static final long T0 = 120_000L;

    @Test
    public void itemSupplyAndChargeRowsAgreeOnBothSurfaces() throws Exception
    {
        Sidebar panel = onEdt(() ->
        {
            Engine engine = LiveCategoryLayoutTest.engine();
            engine.session().addTransaction(item(T0 + 1_000L, 536, "Dragon bones", 2L, 3_000), 2_000, false);
            engine.session().addTransaction(supply(T0 + 2_000L, 24592, "Blighted anglerfish"), 2_000, false);
            engine.session().addTransaction(charge(T0 + 3_000L), 2_000, false);
            Sidebar created = SavedSessionTest.panel(engine);
            created.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(created);
            return created;
        });

        assertEquals("Ignore this item completely", ledgerIgnore(panel, "Dragon bones", false));
        assertEquals("Ignore this supply completely", ledgerIgnore(panel, "Blighted anglerfish", false));
        assertEquals("Ignore this charge completely", ledgerIgnore(panel, "Zulrah's scales", true));

        assertEquals("Ignore this item completely", liveIgnore(panel, "Dragon bones"));
        assertEquals("Ignore this supply completely", liveIgnore(panel, "Blighted anglerfish"));
        assertEquals("Ignore this charge completely", liveIgnore(panel, "Zulrah's scales"));
    }

    @Test
    public void aCoinRowOffersNoIgnoreWhileAMarketRowOffersItOnBothSurfaces() throws Exception
    {
        Sidebar panel = onEdt(() ->
        {
            var markets = new java.util.ArrayList<MarketRows.Row>();
            Engine engine = new Engine(deltas -> List.of(), new TransactionClassifier(), new Settings() {})
            {
                @Override synchronized List<MarketRows.Row> marketRows() { return markets; }
            };
            engine.ensureSession(0);
            engine.session().addTransaction(fee(T0 + 1_000L), 2_000, false);
            Transaction trade = Tx.of(T0 + 2_000L, Kind.GAIN, Context.MARKET, "", true,
                List.of(new Flow(537, "Market test item", 2L, 200, 400)));
            engine.session().addTransaction(trade, 2_000, false);
            MarketRows.Row offer = LiveCategoryLayoutTest.marketRow(engine);
            offer.itemId = 537; offer.itemName = "Market test item"; offer.deal = trade.id();
            markets.add(offer);
            Sidebar created = SavedSessionTest.panel(engine);
            created.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(created);
            return created;
        });

        assertEquals("", ledgerIgnore(panel, "Coins", false));
        assertEquals("Ignore this item completely", ledgerIgnore(panel, "Market test item", false));
        assertEquals("", liveIgnore(panel, "Coins"));
        assertEquals("Ignore this item completely", liveIgnore(panel, "Market test item"));
    }

    @Test
    public void aNoReceiptMarketRowOffersIgnoreButNoBrokenRemove() throws Exception
    {
        Sidebar panel = onEdt(() ->
        {
            var markets = new java.util.ArrayList<MarketRows.Row>();
            Engine engine = new Engine(deltas -> List.of(), new TransactionClassifier(), new Settings() {})
            {
                @Override synchronized List<MarketRows.Row> marketRows() { return markets; }
            };
            engine.ensureSession(0);
            MarketRows.Row offer = LiveCategoryLayoutTest.marketRow(engine);
            offer.itemId = 537; offer.itemName = "Market test item"; offer.deal = ""; offer.earlier = "";
            markets.add(offer);
            Sidebar created = SavedSessionTest.panel(engine);
            created.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(created);
            return created;
        });
        onEdt(() ->
        {
            Meaning.Group group = panel.ledger.data.market.groups.stream()
                .filter(candidate -> "Market test item".equals(candidate.name)).findFirst().orElseThrow();
            assertTrue("a no-receipt market row has no fake transaction ids: " + group.ids, group.ids.isEmpty());
            List<String> labels = panel.ledger.groupRow(group, Kit.Tone.MARKET).menu.stream()
                .map(menu -> menu.label).collect(Collectors.toList());
            assertFalse("no broken Remove on a no-receipt market row: " + labels,
                labels.stream().anyMatch(label -> label.startsWith("Remove")));
            assertTrue("Ignore stays available: " + labels, labels.contains("Ignore this item completely"));
            Live.Recent recent = panel.snapshot.recent.stream()
                .filter(row -> "Market test item".equals(stripped(row.name))).findFirst().orElseThrow();
            List<String> live = panel.live.rowOf(recent).menu.stream()
                .map(menu -> menu.label).collect(Collectors.toList());
            assertFalse("Live also drops the broken Remove: " + live,
                live.stream().anyMatch(label -> label.startsWith("Remove")));
            assertTrue("Live keeps Ignore: " + live, live.contains("Ignore this item completely"));
            return null;
        });
    }

    @Test
    public void liveStillHidesAnItemButNotACoin() throws Exception
    {
        Sidebar panel = onEdt(() ->
        {
            Engine engine = LiveCategoryLayoutTest.engine();
            engine.session().addTransaction(item(T0 + 1_000L, 536, "Dragon bones", 1L, 3_000), 2_000, false);
            engine.session().addTransaction(fee(T0 + 2_000L), 2_000, false);
            Sidebar created = SavedSessionTest.panel(engine);
            created.shell.show(Shell.LEDGER);
            SidebarPanelProbe.refresh(created);
            return created;
        });

        List<String> bones = liveLabels(panel, "Dragon bones");
        assertTrue("an item row hides from Recent & HUD: " + bones,
            bones.contains("Hide from Recent & HUD"));
        assertFalse("coins never hide: " + liveLabels(panel, "Coins"),
            liveLabels(panel, "Coins").contains("Hide from Recent & HUD"));
    }

    private static String ledgerIgnore(Sidebar panel, String name, boolean charge) throws Exception
    {
        return onEdt(() ->
        {
            for (Meaning.Group group : panel.ledger.data.cost.groups)
                if (group.charge == charge && group.name.equals(name))
                    return ignoreLabel(panel.ledger.groupRow(group, Kit.Tone.SUPPLY).menu);
            for (Meaning.Group group : panel.ledger.data.income.groups)
                if (group.charge == charge && group.name.equals(name))
                    return ignoreLabel(panel.ledger.groupRow(group, Kit.Tone.GAIN).menu);
            for (Meaning.Group group : panel.ledger.data.market.groups)
                if (group.name.equals(name))
                    return ignoreLabel(panel.ledger.groupRow(group, Kit.Tone.MARKET).menu);
            throw new AssertionError("no Ledger group named " + name + " in "
                + panel.ledger.data.cost.groups.stream().map(group -> group.name).collect(Collectors.toList()));
        });
    }

    private static String liveIgnore(Sidebar panel, String name) throws Exception
    {
        return onEdt(() ->
        {
            for (Table.Row row : panel.live.recent.rows)
                if (name.equals(stripped(row.name)))
                    return ignoreLabel(row.menu);
            throw new AssertionError("no Live row named " + name + " in "
                + panel.live.recent.rows.stream().map(row -> row.name).collect(Collectors.toList()));
        });
    }

    private static List<String> liveLabels(Sidebar panel, String name) throws Exception
    {
        return onEdt(() -> panel.live.recent.rows.stream().filter(row -> name.equals(stripped(row.name)))
            .findFirst().orElseThrow().menu.stream().map(menu -> menu.label).collect(Collectors.toList()));
    }

    private static String ignoreLabel(List<Table.Menu> menu)
    {
        return menu.stream().map(entry -> entry.label).filter(label -> label.startsWith("Ignore this"))
            .findFirst().orElse("");
    }

    /** A rendered row may carry a failed marker; the fixture names are exact. */
    private static String stripped(String name)
    {
        return name == null ? null : name.replace(" (failed)", "").replace(" •", "").trim();
    }

    private static Transaction item(long at, int itemId, String name, long quantity, int price)
    {
        return Tx.of(at, Kind.LOOT, Context.LOOT, "Vorkath", true,
            List.of(new Flow(itemId, name, quantity, price, quantity * price)));
    }

    private static Transaction supply(long at, int itemId, String name)
    {
        Transaction spend = Tx.of(at, Kind.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(itemId, name, -1L, 55, -55L)));
        spend.setAction(Verb.SUPPLIES);
        return spend;
    }

    /** A measured charge spend groups under its weapon, as the live capture passes it. */
    private static Transaction charge(long at)
    {
        Transaction charge = new Transaction(at, Kind.CONSUMPTION, Context.GENERIC,
            "Measured charge spend · Toxic blowpipe", "Test", true,
            List.of(new Flow(12934, "Zulrah's scales", -1, 110, -110, Quote.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Measured Check difference for Toxic blowpipe.", null);
        charge.setAction(Verb.FIRE);
        return charge;
    }

    private static Transaction fee(long at)
    {
        return Tx.of(at, Kind.CONSUMPTION, Context.GENERIC, "Instance fee (bank)", true,
            List.of(new Flow(995, "Coins", -12_500L, 1, -12_500L)));
    }
}
