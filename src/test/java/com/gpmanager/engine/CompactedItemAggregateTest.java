package com.gpmanager;

import com.google.gson.Gson;
import java.util.Collections;
import java.util.List;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 1.8.0 minimal compacted-item aggregates: receipt compaction keeps an item name, quantity and
 * value in the Ledger tables, merged into the live row when one exists. No schema bump and no new
 * UI: the field is optional under 110 and only the existing table rows change.
 */
public class CompactedItemAggregateTest
{
    private static final long DAY = 86_400_000L;
    private static final long T0 = 1_700_000_000_000L;
    private static final int BONES = 536;
    private static final int SHARK = 385;
    private static final int COINS = 995;

    @BeforeClass
    public static void bindCodec()
    {
        JsonCodec.bind(new Gson());
    }

    @Test
    public void gainCompactionKeepsTheItemRowAndTheTablesReconcile()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);

        assertEquals("the old receipt is compacted", 1, FixtureReads.compactOlderThan(engine, 1, T0));

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0, LedgerData.Entry.current());
        Semantics.Group row = groupNamed(data.income.groups, "Dragon bones");
        assertNotNull("the item does not disappear", row);
        assertEquals("quantity survives compaction", 3L, row.quantity);
        assertEquals("value survives compaction", 3_000L, row.value);
        assertEquals("no receipt is invented", 0, row.entries.size());
        assertEquals("the Gains table reconciles", 3_000L, data.income.total);
        assertEquals("Net is unchanged", 3_000L, data.net);
    }

    @Test
    public void supplyCompactionKeepsTheCostRow()
    {
        Engine engine = session();
        engine.session().addTransaction(food(T0 - 2L * DAY, "Shark", SHARK, 950L), 2_000, false);

        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0, LedgerData.Entry.current());
        Semantics.Group row = groupNamed(data.cost.groups, "Shark");
        assertNotNull(row);
        assertEquals(1L, row.quantity);
        assertEquals(-950L, row.value);
        assertEquals(-950L, data.cost.total);
        assertEquals(-950L, data.net);
    }

    @Test
    public void aLiveRowAndItsCompactedPartMergeIntoOneRow()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);
        engine.session().addTransaction(
            gain(T0 - 1_000L, "Dragon bones", BONES, 1L, 1_000, 1_000L), 2_000, false);

        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0, LedgerData.Entry.current());
        List<Semantics.Group> rows = matchingGroups(data.income.groups, "Dragon bones");
        assertEquals("one merged row, never a second compacted row", 1, rows.size());
        assertEquals(4L, rows.get(0).quantity);
        assertEquals(4_000L, rows.get(0).value);
        assertEquals("receipts stay the live ones", 1, rows.get(0).entries.size());
        assertEquals(4_000L, data.income.total);
        assertEquals(4_000L, data.net);
    }

    @Test
    public void saveAndRestoreDoNotDoubleCountTheAggregate()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);
        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));

        SavedState saved = JsonCodec.gson().fromJson(JsonCodec.gson().toJson(engine.savedState()),
            SavedState.class);
        Engine restored = PresentationLifecycleTest.engine();
        restored.restoreProfile(null, saved, T0);

        FixtureReads.LedgerView data = FixtureReads.ledger(restored, T0, LedgerData.Entry.current());
        Semantics.Group row = groupNamed(data.income.groups, "Dragon bones");
        assertNotNull(row);
        assertEquals(3_000L, row.value);
        assertEquals(3_000L, data.income.total);
    }

    @Test
    public void reviewRowsAreNeverAggregated()
    {
        Engine engine = session();
        Transaction review = gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L,
            Confidence.UNCERTAIN);
        engine.session().addTransaction(review, 2_000, false);

        FixtureReads.compactOlderThan(engine, 1, T0);

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0, LedgerData.Entry.current());
        assertEquals("the Review row keeps its own detail", 1, engine.session().transactions().size());
        assertEquals("it stays in the Review audit", 1, data.review.total);
        assertNull("nothing is aggregated for it", engine.session().compactedItems);
    }

    @Test
    public void marketSettlementsNeverBecomeItemAggregates()
    {
        Engine engine = session();
        engine.session().addTransaction(gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L),
            2_000, false);
        Transaction trade = new Transaction(T0 - 2L * DAY, TransactionType.TRADE, Context.GENERIC, "",
            "Grand Exchange", true, Collections.singletonList(
                new Flow(COINS, "Coins", 3_000L, 1, 3_000L, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "Sell", null);

        engine.session().compactTransaction(trade);

        assertNull("a market settlement keeps its durable offer fold", engine.session().compactedItems);
        assertEquals("the money stays in the retained fold", 3_000L, engine.session().retainedRevenue);
    }

    @Test
    public void aSavedLiveWindowDropsTheSessionsAggregate()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);
        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));
        Session live = engine.session();
        live.sessionStartAt = T0 - DAY;

        SavedState.SavedSession saved = engine.captureLiveSession(live, live.sessionStartAt, T0);

        assertNotNull(saved);
        assertNull("the window has no retained money to explain", saved.session.compactedItems);
    }

    @Test
    public void theSummaryRowStaysFindableBySearch()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);
        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null, LedgerData.CostView.ALL,
                "Dragon", null, null, null, null));

        assertEquals(1, data.income.groups.size());
        assertEquals("Dragon bones", data.income.groups.get(0).name);
    }

    @Test
    public void aCorruptAggregateKeyDegradesInsteadOfBreakingTheLedger()
    {
        Engine engine = session();
        engine.session().addTransaction(
            gain(T0 - 2L * DAY, "Dragon bones", BONES, 3L, 1_000, 3_000L), 2_000, false);
        assertEquals(1, FixtureReads.compactOlderThan(engine, 1, T0));
        engine.session().compactedItems.put("GAINS:not-a-number:Dragon bones", new long[] {1L, 100L});

        FixtureReads.LedgerView data = FixtureReads.ledger(engine, T0, LedgerData.Entry.current());

        assertEquals("the valid aggregate still renders", 1, data.income.groups.size());
        assertEquals("Net is unchanged", 3_000L, data.net);
    }

    private static Engine session()
    {
        Engine engine = PresentationLifecycleTest.engine();
        engine.startCustom("Compacted items", T0 - 10L * DAY);
        return engine;
    }

    private static List<Semantics.Group> matchingGroups(List<Semantics.Group> groups, String name)
    {
        java.util.ArrayList<Semantics.Group> rows = new java.util.ArrayList<>();
        for (Semantics.Group group : groups)
        {
            if (name.equals(group.name))
            {
                rows.add(group);
            }
        }
        return rows;
    }

    private static Semantics.Group groupNamed(List<Semantics.Group> groups, String name)
    {
        for (Semantics.Group group : groups)
        {
            if (name.equals(group.name))
            {
                return group;
            }
        }
        return null;
    }

    private static Transaction gain(long at, String name, int itemId, long quantity,
        int unitPrice, long value)
    {
        return gain(at, name, itemId, quantity, unitPrice, value, Confidence.LIKELY);
    }

    private static Transaction gain(long at, String name, int itemId, long quantity,
        int unitPrice, long value, Confidence confidence)
    {
        return new Transaction(at, TransactionType.GAIN, Context.GENERIC, "", "Vorkath",
            true, Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value,
                PriceSource.GRAND_EXCHANGE)), confidence, "Test gain", null);
    }

    private static Transaction food(long at, String name, int itemId, long value)
    {
        Transaction transaction = new Transaction(at, TransactionType.CONSUMPTION,
            Context.GENERIC, "", "Vorkath", true,
            Collections.singletonList(new Flow(itemId, name, -1L, (int) value, -value,
                PriceSource.GRAND_EXCHANGE)), Confidence.CONFIRMED, "Test food", null);
        transaction.setAction(ActionKind.EAT);
        return transaction;
    }
}
