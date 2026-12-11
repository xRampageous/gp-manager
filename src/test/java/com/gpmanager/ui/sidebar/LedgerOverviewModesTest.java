package com.gpmanager;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.GrandExchangeOfferState;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Ledger overview/detail modes, five-row pages, Review/Corrected and the bar Net. */
public class LedgerOverviewModesTest
{
    private static final long T0 = 1_700_000_000_000L;
    private static final int COINS = 995;
    private static final int[] MARKET_ITEMS = {561, 563, 565, 566};

    static
    {
        JsonCodec.bind(new com.google.gson.Gson());
    }

    @Test
    public void openingDetailReplacesTheOverviewAndBackRestoresIt() throws Exception
    {
        Engine engine = session();
        for (int i = 0; i < 5; i++)
        {
            engine.session().addTransaction(gain(T0 + 1_000L + i * 1_000L, "Item " + i,
                2_000 + i, 1L, 100, 100L), 2_000, false);
        }
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));

        List<String> overview = onEdt(() -> labels(page.body()));
        assertTrue(overview.stream().anyMatch(label -> label.startsWith("GAINS \u00b7")));
        assertTrue(overview.stream().anyMatch(label -> label.startsWith("LOSSES \u00b7")));
        assertTrue(overview.stream().anyMatch(label -> label.startsWith("TRADE \u00b7")));
        assertFalse(onEdt(() -> detailOpen(page)));

        String groupId = harness.data().income.groups.get(0).id;
        String groupName = harness.data().income.groups.get(0).name;
        onEdt(() ->
        {
            harness.auz(groupId);
            return null;
        });
        assertTrue(onEdt(() -> detailOpen(page)));
        List<String> detail = onEdt(() -> labels(page.body()));
        assertFalse("overview tables are gone while a detail is open", detail.stream()
            .anyMatch(label -> label.startsWith("GAINS \u00b7") || label.startsWith("LOSSES \u00b7")
                || label.startsWith("TRADE \u00b7")));
        assertTrue("the detail summary is rendered",
            detail.stream().anyMatch(label -> label.contains(groupName)));

        assertTrue("the detail offers a clear Back affordance",
            onEdt(() -> clickButton(page.body(), "\u2039 Ledger")));
        assertFalse("Back returns to the overview", onEdt(() -> detailOpen(page)));
        List<String> restored = onEdt(() -> labels(page.body()));
        assertTrue(restored.stream().anyMatch(label -> label.startsWith("GAINS \u00b7")));
        assertTrue(restored.stream().anyMatch(label -> label.startsWith("LOSSES \u00b7")));
    }

    @Test
    public void overviewOpensOnlyTheFocusedTableAndKeepsManualFolds() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(gain(T0 + 1_000L, "Item", 2_000, 1L, 100, 100L), 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        assertFalse("unfocused overview opens GAINS", onEdt(() -> page.income.isFolded()));
        assertTrue("unfocused overview folds LOSSES", onEdt(() -> page.cost.isFolded()));
        assertTrue("unfocused overview folds TRADE", onEdt(() -> page.market.isFolded()));

        onEdt(() ->
        {
            harness.entry = entry().live(Semantics.Table.COSTS_LOSS);
            page.apply(harness.data());
            return null;
        });
        assertTrue("a focus change folds GAINS", onEdt(() -> page.income.isFolded()));
        assertFalse("the focused LOSSES table opens", onEdt(() -> page.cost.isFolded()));

        onEdt(() ->
        {
            LedgerPageProbe.toggleTable(page, LedgerPageProbe.FinancialTable.COSTS);
            page.apply(harness.data());
            return null;
        });
        assertTrue("a manual fold survives a same-focus refresh", onEdt(() -> page.cost.isFolded()));
    }

    @Test
    public void aRefreshKeepsTheOpenSearchFieldAttached() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(gain(T0 + 1_000L, "Item", 2_000, 1L, 100, 100L), 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        onEdt(() ->
        {
            page.toggleSearch();
            return null;
        });

        List<Component> detached = new ArrayList<>();
        onEdt(() ->
        {
            page.body().addContainerListener(new java.awt.event.ContainerAdapter()
            {
                @Override
                public void componentRemoved(java.awt.event.ContainerEvent event)
                {
                    detached.add(event.getChild());
                }
            });
            harness.searchChanged("i");
            return null;
        });
        assertFalse("a typed character must not detach the search field (focus would drop)",
            detached.contains(page.search));

        onEdt(() ->
        {
            page.toggleSearch();
            return null;
        });
        assertFalse("closing the search takes the field with it",
            Arrays.asList(page.body().getComponents()).contains(page.search));
    }

    @Test
    public void backRestoresThePriorPageAndCostsFilter() throws Exception
    {
        Engine engine = session();
        for (int i = 0; i < 15; i++)
        {
            engine.session().addTransaction(food(T0 + 1_000L + i * 1_000L, "Food " + i,
                3_000 + i, 50L), 2_000, false);
        }
        engine.session().addTransaction(gain(T0 + 90_000L, "Bones", 536, 1L, 3_200, 3_200L), 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 100_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));

        // LOSSES starts folded in the unfocused overview; open it to page it.
        onEdt(() ->
        {
            LedgerPageProbe.toggleTable(page, LedgerPageProbe.FinancialTable.COSTS);
            return null;
        });
        assertTrue(onEdt(() -> clickButton(TableRows.tables(page.body(), "LOSSES").get(0), "\u203a")));
        assertEquals("2/3", onEdt(() -> LedgerPageProbe.overviewPageLabel(page, LedgerPageProbe.FinancialTable.COSTS)));
        List<String> paged = onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.COSTS));
        assertEquals("the page holds five rows", 5, paged.size());
        String firstRowOfPage = harness.data().cost.groups.get(5).name;
        assertEquals("the page starts where the pager says", firstRowOfPage, paged.get(0));

        String groupId = harness.data().income.groups.get(0).id;
        onEdt(() ->
        {
            harness.auz(groupId);
            return null;
        });
        assertTrue(onEdt(() -> detailOpen(page)));
        assertTrue(onEdt(() -> clickButton(page.body(), "\u2039 Ledger")));
        assertEquals("Back restores the exact prior table page", "2/3",
            onEdt(() -> LedgerPageProbe.overviewPageLabel(page, LedgerPageProbe.FinancialTable.COSTS)));
        assertEquals("Back restores the exact prior page rows", firstRowOfPage,
            onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.COSTS)).get(0));

        onEdt(() ->
        {
            harness.costViewChanged(LedgerData.CostView.LOSS);
            return null;
        });
        assertEquals(LedgerData.CostView.LOSS, onEdt(() -> LedgerPageProbe.data(page).entry.view));
        onEdt(() ->
        {
            harness.auz(groupId);
            return null;
        });
        assertTrue(onEdt(() -> clickButton(page.body(), "\u2039 Ledger")));
        assertEquals("Back restores the exact prior subfilter", LedgerData.CostView.LOSS,
            onEdt(() -> LedgerPageProbe.data(page).entry.view));
    }

    @Test
    public void overviewAndDrillTablesPageFiveRows() throws Exception
    {
        Engine engine = session();
        for (int i = 0; i < 6; i++)
        {
            engine.session().addTransaction(gain(T0 + 1_000L + i * 1_000L, "Item " + i,
                2_000 + i, 1L, 100, 100L), 2_000, false);
            engine.session().addTransaction(food(T0 + 10_000L + i * 1_000L, "Food " + i,
                3_000 + i, 50L), 2_000, false);
        }
        for (int i = 0; i < 12; i++)
        {
            engine.session().addTransaction(iceBurst(T0 + 30_000L + i * 1_000L), 2_000, false);
        }
        LedgerHarness harness = new LedgerHarness(engine, T0 + 90_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));

        assertEquals("overview Gains pages at five rows", 5,
            onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.GAINS)).size());
        assertEquals("1/2", onEdt(() -> LedgerPageProbe.overviewPageLabel(page, LedgerPageProbe.FinancialTable.GAINS)));
        assertEquals("overview Costs pages at five rows", 5,
            onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.COSTS)).size());

        String groupId = null;
        for (Semantics.Group group : harness.data().cost.groups)
        {
            if ("Ice Burst".equals(group.name))
            {
                groupId = group.id;
            }
        }
        assertNotNull(groupId);
        String open = groupId;
        onEdt(() ->
        {
            harness.auz(open);
            return null;
        });
        assertEquals("every receipt stays reachable", 12,
            onEdt(() -> LedgerPageProbe.receiptCardTransactionIds(page)).size());
        assertEquals("the receipt list pages at five rows", 5,
            (int) onEdt(() -> TableRows.names(TableRows.tables(page.body(), "ENTRIES").get(0)).size()));
    }

    @Test
    public void uncollectedSalesWaitInPendingNotMarket() throws Exception
    {
        MarketFixture market = new MarketFixture();
        for (int i = 0; i < MARKET_ITEMS.length; i++)
        {
            market.sell(i, MARKET_ITEMS[i], 10);
        }
        assertEquals("four market groups exist", 4, market.engine.marketRows().size());
        LedgerHarness harness = new LedgerHarness(market.engine, market.now + 1_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        assertTrue("nothing is settled until the coins are collected",
            onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.MARKET)).isEmpty());
        assertEquals("every open sale waits in Pending", 4,
            (int) onEdt(() -> TableRows.of(page.body(), "PENDING").size()));
    }

    @Test
    public void anOpenOfferNeverMarksTrade() throws Exception
    {
        MarketFixture market = new MarketFixture();
        market.sell(0, MARKET_ITEMS[0], 10);
        LedgerHarness harness = new LedgerHarness(market.engine, market.now + 1_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        String title = onEdt(() -> TableRows.tables(page.body(), "TRADE").get(0).title.getText());
        assertEquals("an uncollected sale never marks Trade: " + title, "TRADE · 0", title);
    }

    @Test
    public void anOfferCanceledBeforeAnyFillLeavesPending() throws Exception
    {
        MarketFixture market = new MarketFixture();
        market.sell(0, MARKET_ITEMS[0], 10);
        market.listAndCancel(1, MARKET_ITEMS[1], 10);
        LedgerHarness harness = new LedgerHarness(market.engine, market.now + 1_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        List<String> pending = onEdt(() -> TableRows.of(page.body(), "PENDING"));
        assertEquals("only the uncollected sale waits; the canceled offer moved no money: " + pending,
            1, pending.size());
    }

    @Test
    public void emptyMarketKeepsItsHeader() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(gain(T0 + 1_000L, "Bones", 536, 1L, 3_200, 3_200L), 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));

        List<String> labels = onEdt(() -> labels(page.body()));
        assertTrue("an empty table keeps its header",
            labels.stream().anyMatch(label -> label.startsWith("TRADE \u00b7 0")));
        assertTrue(onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.MARKET)).isEmpty());
    }

    @Test
    public void aShopExchangeSettlesIntoMarketNotPending() throws Exception
    {
        Engine engine = session();
        Transaction trade = new Transaction(T0 + 1_000L, TransactionType.TRADE, Context.MARKET,
            "buy 5 death rune", "Market", true, Arrays.asList(
                new Flow(6529, "Tokkul", -1_942L, 10, -19_420L),
                new Flow(560, "Death rune", 5L, 201, 1_005L)),
            Confidence.CONFIRMED, "Trade inventory movement observed.", null);
        engine.session().addTransaction(trade, 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));

        assertEquals("the shop spend is a settled MARKET row", 1,
            (int) onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.MARKET)).size());
        assertTrue("a shop exchange never waits in Pending",
            onEdt(() -> TableRows.of(page.body(), "PENDING").isEmpty()));
    }

    @Test
    public void theRecentTokkulRowOpensBothShopEntries() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(
            shopTrade(T0 + 1_000L, "buy 5 death rune", 560, 5L, 1_942L), 2_000, false);
        engine.session().addTransaction(
            shopTrade(T0 + 2_000L, "buy 50 chaos rune", 562, 50L, 1_350L), 2_000, false);

        LiveSnapshot snapshot = LiveSnapshot.capture(engine, T0 + 50_000L, LiveContext.NONE);
        LiveSnapshot.Recent row = snapshot.recent.stream()
            .filter(candidate -> "Tokkul".equals(candidate.name))
            .findFirst().orElseThrow(AssertionError::new);
        assertEquals("both shop spends coalesce into one Recent row", 2, row.entries);

        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, LivePage.entryFor(row));
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        LedgerData data = harness.data();
        assertNotNull("the Recent row opens its group", data.detail);
        assertEquals("the click lands on the tokkul side, not one rune",
            "Tokkul", data.detail.group.name);
        assertEquals("the drill shows both entries", 2, data.detail.entries.size());
        List<String> entries =
            onEdt(() -> TableRows.names(TableRows.tables(page.body(), "ENTRIES").get(0)));
        assertTrue("entry rows name the bought runes: " + entries,
            entries.contains("Death rune ×5") && entries.contains("Chaos rune ×50"));
    }

    private static Transaction shopTrade(long at, String note, int runeId, long runeQty, long tokkulQty)
    {
        return new Transaction(at, TransactionType.TRADE, Context.MARKET, note, "Market", true,
            Arrays.asList(
                new Flow(6529, "Tokkul", -tokkulQty, 10, -tokkulQty * 10L),
                new Flow(runeId, runeId == 560 ? "Death rune" : "Chaos rune", runeQty, 201, runeQty * 201L)),
            Confidence.CONFIRMED, "Trade inventory movement observed.", null);
    }

    @Test
    public void reviewAndCorrectedFollowCounts() throws Exception
    {
        Engine quiet = session();
        quiet.session().addTransaction(gain(T0 + 1_000L, "Bones", 536, 1L, 3_200, 3_200L), 2_000, false);
        LedgerHarness quietHarness = new LedgerHarness(quiet, T0 + 50_000L, entry());
        LedgerPage quietPage = onEdt(() ->
            quietHarness.attach(new LedgerPage(quietHarness, id -> null)));

        List<String> quietLabels = onEdt(() -> labels(quietPage.body()));
        assertFalse("zero Review hides its table", quietLabels.stream().anyMatch(label -> label.contains("REVIEW")));
        assertFalse("Corrected is closed by default",
            quietLabels.stream().anyMatch(label -> label.startsWith("CORRECTED")));
        onEdt(() ->
        {
            LedgerPageProbe.toggleCorrected(quietPage);
            return null;
        });
        assertTrue("Corrected history stays reachable through the menu",
            onEdt(() -> labels(quietPage.body())).contains("Nothing corrected in this scope"));

        Engine engine = session();
        Transaction uncertain = new Transaction(T0 + 1_000L, TransactionType.UNCERTAIN,
            Context.GENERIC, "", "Vorkath", true,
            java.util.Collections.singletonList(new Flow(777, "Unknown rune", -1L, 0, 0L)),
            Confidence.UNCERTAIN, "Awaiting a decision", null);
        engine.session().addTransaction(uncertain, 2_000, false);
        Transaction corrected = gain(T0 + 2_000L, "Willow logs", 1519, 1L, 100, 120L);
        corrected.applyCorrection(Correction.IGNORE, "excluded");
        engine.session().addTransaction(corrected, 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        assertTrue("a nonzero Review count shows its table",
            onEdt(() -> labels(page.body())).stream().anyMatch(label -> label.startsWith("(!) REVIEW \u00b7 1")));
        onEdt(() ->
        {
            LedgerPageProbe.toggleCorrected(page);
            return null;
        });
        assertTrue("a nonzero Corrected count is shown",
            onEdt(() -> labels(page.body())).stream().anyMatch(label -> label.startsWith("CORRECTED \u00b7 1")));
    }

    @Test
    public void scopeNetStaysCanonicalNotAVisiblePageSum() throws Exception
    {
        Engine engine = session();
        for (int i = 0; i < 7; i++)
        {
            engine.session().addTransaction(gain(T0 + 1_000L + i * 1_000L, "Item " + i,
                2_000 + i, 1L, 100, 100L), 2_000, false);
        }
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        LedgerData data = harness.data();
        assertEquals(5, onEdt(() -> LedgerPageProbe.overviewRows(page, LedgerPageProbe.FinancialTable.GAINS)).size());
        // The canonical scope Net survives the removed bar line: the tables page, the Net does not.
        assertEquals("the scope Net is canonical, not the visible page sum", 700L, data.net);
    }

    @Test
    public void profileFenceClearsOverviewAndDetailState() throws Exception
    {
        Engine engine = session();
        engine.session().addTransaction(gain(T0 + 1_000L, "Bones", 536, 1L, 3_200, 3_200L), 2_000, false);
        LedgerHarness harness = new LedgerHarness(engine, T0 + 50_000L, entry());
        LedgerPage page = onEdt(() -> harness.attach(new LedgerPage(harness, id -> null)));
        onEdt(() ->
        {
            LedgerPageProbe.toggleCorrected(page);
            harness.auz(harness.data().income.groups.get(0).id);
            return null;
        });
        assertTrue(onEdt(() -> detailOpen(page)));
        assertEquals("a one-entry group opens on its entry", "EXACT", onEdt(() -> LedgerPageProbe.drill(page)));

        onEdt(() ->
        {
            page.resetOwner();
            return null;
        });
        assertEquals("the fence clears the open detail", "OVERVIEW", onEdt(() -> LedgerPageProbe.drill(page)));
        onEdt(() ->
        {
            harness.select(null, null, null);
            return null;
        });
        assertFalse("the next owner starts on the overview", onEdt(() -> detailOpen(page)));
        List<String> labels = onEdt(() -> labels(page.body()));
        assertTrue(labels.stream().anyMatch(label -> label.startsWith("GAINS \u00b7")));
        assertFalse("the fence closes Corrected", labels.stream().anyMatch(label -> label.startsWith("CORRECTED")));
    }

    private static boolean detailOpen(LedgerPage page)
    {
        return LedgerPageProbe.data(page) != null && LedgerPageProbe.data(page).detail != null;
    }

    private static Engine session()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Vorkath", T0);
        return engine;
    }

    private static LedgerData.Entry entry()
    {
        return new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null,
            LedgerData.CostView.SUPPLIES, "", null, null, null, null);
    }

    private static Transaction gain(long at, String name, int itemId, long quantity,
        int unitPrice, long value)
    {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath",
            true, java.util.Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value,
                PriceSource.GRAND_EXCHANGE)), Confidence.LIKELY, "Test gain", null);
    }

    private static Transaction food(long at, String name, int itemId, long value)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true,
            java.util.Collections.singletonList(new Flow(itemId, name, -1L, (int) value, -value,
                PriceSource.GRAND_EXCHANGE)), Confidence.CONFIRMED, "Test food", null);
        transaction.setAction(ActionKind.EAT);
        return transaction;
    }

    private static Transaction iceBurst(long at)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true, Arrays.asList(
                new Flow(562, "Chaos rune", -4L, 106, -424L, PriceSource.GRAND_EXCHANGE),
                new Flow(560, "Death rune", -2L, 188, -376L, PriceSource.GRAND_EXCHANGE),
                new Flow(555, "Water rune", -4L, 5, -20L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Exact fixture", null);
        transaction.setAction(ActionKind.CAST);
        transaction.setActionLabel(ActionLabel.of("Ice Burst"));
        return transaction;
    }

    /** Engine-level GE custody fixture that produces one realized market settlement per item. */
    private static final class MarketFixture
    {
        final Engine engine;
        final OfferSlots ledger = new OfferSlots();
        final Map<Integer, Long> inventory = new HashMap<>();
        long now = T0;

        MarketFixture()
        {
            GpManagerConfig config = new GpManagerConfig()
            {
                @Override public int stabilizationTicks() { return 0; }
                @Override public boolean keepTransferAuditRows() { return true; }
            };
            engine = new Engine(deltas ->
            {
                List<Flow> flows = new ArrayList<>();
                for (Map.Entry<Integer, Long> delta : deltas.entrySet())
                {
                    int id = delta.getKey();
                    int unit = id == COINS ? 1 : 7;
                    PriceSource source = id == COINS ? PriceSource.FACE_VALUE
                        : PriceSource.GRAND_EXCHANGE;
                    flows.add(new Flow(id, marketName(id), delta.getValue(), unit,
                        delta.getValue() * unit, source));
                }
                return flows;
            }, new TransactionClassifier(), PresentationLifecycleTest.config());
            engine.startCustom("Trading", now);
            inventory.put(COINS, 100_000L);
            for (int item : MARKET_ITEMS)
            {
                inventory.put(item, 10L);
            }
            engine.setBaseline(new Snapshot(inventory));
        }

        void sell(int slot, int item, int price)
        {
            now += 600L;
            observe(slot, GrandExchangeOfferState.SELLING, item, 10, 0, price, 0);
            now += 600L;
            inventory.remove(item);
            engine.markDirty();
            Snapshot snapshot = new Snapshot(inventory);
            for (int i = 0; i < 3; i++)
            {
                engine.processIfDirty(snapshot, now, null);
                now += 600L;
            }
            observe(slot, GrandExchangeOfferState.SOLD, item, 10, 10, price, 10 * price);
        }

        /** Lists the stack, cancels before anything sells, and collects the items back. */
        void listAndCancel(int slot, int item, int price)
        {
            now += 600L;
            observe(slot, GrandExchangeOfferState.SELLING, item, 10, 0, price, 0);
            now += 600L;
            inventory.remove(item);
            settle();
            observe(slot, GrandExchangeOfferState.CANCELLED_SELL, item, 10, 0, price, 0);
            now += 600L;
            inventory.put(item, 10L);
            settle();
        }

        private void settle()
        {
            engine.markDirty();
            Snapshot snapshot = new Snapshot(inventory);
            for (int i = 0; i < 3; i++)
            {
                engine.processIfDirty(snapshot, now, null);
                now += 600L;
            }
        }

        private void observe(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent)
        {
            OfferSlots.Transition transition = ledger.observe(
                new OfferSlots.Slot(slot, state, item, total, traded, price, spent)).orElse(null);
            if (transition != null)
            {
                engine.noteGeOffer(transition, marketName(transition.current.item),
                    now);
            }
        }

        private static String marketName(int id)
        {
            return id == COINS ? "Coins" : "Rune " + id;
        }
    }

    /** Host-faithful actions: selection/pages/filters re-capture and re-apply the page. */
    private static final class LedgerHarness implements LedgerPage.Actions
    {
        private final Engine engine;
        private final long now;
        private LedgerData.Entry entry;
        private LedgerPage page;

        LedgerHarness(Engine engine, long now, LedgerData.Entry entry)
        {
            this.engine = engine;
            this.now = now;
            this.entry = entry;
        }

        LedgerPage attach(LedgerPage created)
        {
            page = created;
            created.apply(data());
            return created;
        }

        LedgerData data()
        {
            return LedgerData.capture(engine, now, entry);
        }

        void auz(String groupId)
        {
            select(null, null, groupId);
        }

        @Override
        public void select(String transactionId, String contribId, String groupId)
        {
            entry = entry.withSelection(transactionId, contribId, groupId);
            page.apply(data());
        }

        @Override
        public void costViewChanged(LedgerData.CostView view)
        {
            entry = entry.withCostView(view);
            page.apply(data());
        }

        @Override
        public void searchChanged(String text)
        {
            entry = entry.withSearch(text);
            page.apply(data());
        }


        @Override public void openScopeMenu(JComponent anchor) { }

        @Override
        public LedgerData.CorrectionPreview preview(String id, Correction correction)
        {
            return null;
        }

        @Override
        public LedgerPage.CorrectionOutcome correct(String id, Correction correction,
            long previewRevision)
        {
            return LedgerPage.CorrectionOutcome.REFUSED;
        }

        @Override public void split(String id, java.util.function.BiConsumer<long[], LedgerData.CorrectionPreview> previewed) { }

        @Override public void undoEdit() { }


        @Override public void refresh() { }
    }

    // ── helpers ────────────────────────────────────────────────────────────────────────────────

    private static boolean clickButton(Component root, String textPrefix)
    {
        if (root instanceof AbstractButton)
        {
            String text = ((AbstractButton) root).getText();
            if (text != null && text.startsWith(textPrefix))
            {
                ((AbstractButton) root).doClick();
                return true;
            }
        }
        if (root instanceof Container)
        {
            for (Component child : ((Container) root).getComponents())
            {
                if (clickButton(child, textPrefix))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> labels(Component component)
    {
        List<String> out = new ArrayList<>();
        walk(component, out);
        return out;
    }

    private static void walk(Component component, List<String> out)
    {
        if (component instanceof JLabel)
        {
            String text = ((JLabel) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component instanceof AbstractButton)
        {
            String text = ((AbstractButton) component).getText();
            if (text != null && !text.isEmpty())
            {
                out.add(text);
            }
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                walk(child, out);
            }
        }
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> callable) throws Exception
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            return callable.call();
        }
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() ->
        {
            try { value.set(callable.call()); }
            catch (Throwable ex) { failure.set(ex); }
        });
        if (failure.get() != null)
        {
            throw new AssertionError(failure.get());
        }
        return value.get();
    }
}
