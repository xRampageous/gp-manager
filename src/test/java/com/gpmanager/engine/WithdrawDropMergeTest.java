package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Owner session 2026-12-01, defect A: a bank withdrawal of several noted stacks, dropped
 * immediately before the hard-transfer pending change got a second stable sample, merged the
 * withdrawal and the drops into one neutral transfer. The pickups then booked the owner's own
 * items as a counted GAIN (replay +27,244; correct Net 0).
 *
 * <p>Explicit-time fixture: {@code stabilizationTicks() == 0}. The withdrawal snapshot is taken
 * once, the drops land before the next stable sample, and every tick is explicit. Prices are flat
 * 10 GP; the stacks sit in the bank at the start, so the account begins at Net 0 with no known
 * basis. The BANK then INV callbacks mirror the plugin; the withdraw click arms the hard transfer.
 *
 * <p>Expected fix: settle the hard-transfer pending before a drop click arms DROP_CLICK (the
 * Engine.noteDrop seam, or the plugin call that reaches it). The withdrawal keeps its own neutral
 * transfer, the drops book as Dropped, and the pickup restores the same items at no cost.
 */
public class WithdrawDropMergeTest
{
    private static final int LOGS = 1511, BOLTS = 9140, AIR = 556;
    private static final long UNIT = 10;
    private static final int CORRELATION_TICKS = 6;
    private static final long WITHDRAWAL = 22 * UNIT;
    private static final long PARTIAL_DROP = 13 * UNIT;
    private static final long FULL_DROP = 22 * UNIT;

    private long now = 1_000;
    private java.util.function.LongSupplier previousClock;

    @Before public void fixedClock()
    {
        previousClock = SafeMath.clock;
        SafeMath.clock = () -> now;
    }

    @After public void restoreClock()
    {
        SafeMath.clock = previousClock;
    }

    private static String name(int id)
    {
        switch (id)
        {
            case LOGS: return "Logs";
            case BOLTS: return "Iron bolts";
            case AIR: return "Air rune";
            default: return "Item " + id;
        }
    }

    private Engine engine(boolean audit)
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
            @Override public boolean keepTransferAuditRows() { return audit; }
        };
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, name(id), quantity, UNIT,
                quantity * UNIT, PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(now);
        engine.setBaseline(held(0, 0, 0));
        return engine;
    }

    private static Snapshot held(long logs, long bolts, long air)
    {
        Map<Integer, Long> items = new HashMap<>();
        if (logs > 0) items.put(LOGS, logs);
        if (bolts > 0) items.put(BOLTS, bolts);
        if (air > 0) items.put(AIR, air);
        return new Snapshot(items);
    }

    private void tick(Engine engine, Snapshot inventory)
    {
        engine.processIfDirty(inventory, now += 600, null);
    }

    /** The plugin's BANK callback: the bank's own counts. */
    private void bank(Engine engine, long logs, long bolts, long air)
    {
        Map<Integer, Long> counts = new HashMap<>();
        if (logs > 0) counts.put(LOGS, logs);
        if (bolts > 0) counts.put(BOLTS, bolts);
        if (air > 0) counts.put(AIR, air);
        engine.bankContents(counts, now, ignored -> {});
    }

    private Engine withdrawThenDrop(boolean audit, long dropLogs, long dropBolts, long dropAir)
    {
        Engine engine = engine(audit);
        engine.bankOpened(CORRELATION_TICKS);
        bank(engine, 10, 7, 5);
        engine.markContext(Context.TRANSFER, CORRELATION_TICKS, "Bank transfer");
        bank(engine, 0, 0, 0);
        engine.markDirty();
        tick(engine, held(10, 7, 5));
        assertEquals("the withdrawal is still pending its second sample", 0,
            engine.session().transactions().size());
        assertTrue("the withdrawal carries hard bank evidence", engine.hasHardTransfer());

        engine.bankClosed();
        engine.noteDrop(LOGS, CORRELATION_TICKS);
        engine.noteDrop(BOLTS, CORRELATION_TICKS);
        if (dropAir > 0) engine.noteDrop(AIR, CORRELATION_TICKS);
        engine.markDirty();
        tick(engine, held(10 - dropLogs, 7 - dropBolts, 5 - dropAir));
        tick(engine, held(10 - dropLogs, 7 - dropBolts, 5 - dropAir));
        return engine;
    }

    private void pickUpAll(Engine engine)
    {
        engine.markDirty();
        tick(engine, held(10, 7, 5));
        tick(engine, held(10, 7, 5));
    }

    private static long count(Engine engine, String note)
    {
        return engine.session().transactions().stream().filter(t -> note.equals(t.note())).count();
    }

    private static Transaction only(Engine engine, String note)
    {
        return engine.session().transactions().stream().filter(t -> note.equals(t.note()))
            .findFirst().orElse(null);
    }

    private static List<Transaction> transfers(Engine engine)
    {
        List<Transaction> rows = new ArrayList<>();
        for (Transaction row : engine.session().transactions())
            if (row.type() == TransactionType.TRANSFER) rows.add(row);
        return rows;
    }

    private void assertMoney(Engine engine, long net, long income, long cost)
    {
        assertEquals("net", net, engine.metrics(now).net);
        assertEquals("income", income, engine.metrics(now).income);
        assertEquals("cost", cost, engine.metrics(now).cost);
    }

    private void assertKnown(Engine engine, int item, long quantity, long basis)
    {
        assertEquals("known quantity", quantity, EngineProbe.availableQty(engine, item));
        assertEquals("known basis", basis, EngineProbe.availableBasisGp(engine, item));
    }

    @Test public void aPartiallyDroppedWithdrawalKeepsItsOwnDropAndPickup()
    {
        Engine engine = withdrawThenDrop(false, 6, 7, 0);

        assertEquals("the drop is its own Dropped row", 1, count(engine, "Dropped"));
        assertEquals(-PARTIAL_DROP, only(engine, "Dropped").net());
        assertMoney(engine, -PARTIAL_DROP, 0, PARTIAL_DROP);
        assertEquals("the neutral withdrawal leaves no audit row", 0, transfers(engine).size());

        pickUpAll(engine);
        assertEquals("the pickup does not book a counted gain", 0, engine.metrics(now).income);
        assertEquals("the pickup does not leave a counted cost", 0, engine.metrics(now).cost);
        assertMoney(engine, 0, 0, 0);
        assertEquals("the whole Dropped row is recovered", 0, only(engine, "Dropped").flows().size());
        assertKnown(engine, LOGS, 0, 0);
        assertKnown(engine, BOLTS, 0, 0);
        assertKnown(engine, AIR, 0, 0);
    }

    @Test public void aPartiallyDroppedWithdrawalKeepsItsTransferAudit()
    {
        Engine engine = withdrawThenDrop(true, 6, 7, 0);

        assertEquals("the withdrawal is one neutral transfer", 1, transfers(engine).size());
        Transaction withdrawal = transfers(engine).get(0);
        assertEquals("Bank transfer", withdrawal.note());
        assertFalse(withdrawal.counts());
        assertEquals(WITHDRAWAL, withdrawal.net());
        assertEquals(10, withdrawal.quantity(LOGS, true));
        assertEquals(7, withdrawal.quantity(BOLTS, true));
        assertEquals(5, withdrawal.quantity(AIR, true));
        assertEquals("the drop is its own Dropped row", 1, count(engine, "Dropped"));
        assertEquals(-PARTIAL_DROP, only(engine, "Dropped").net());
        assertMoney(engine, -PARTIAL_DROP, 0, PARTIAL_DROP);

        pickUpAll(engine);
        assertEquals("the pickup is its own neutral audit row", 2, transfers(engine).size());
        Transaction pickup = transfers(engine).get(1);
        assertEquals("Picked back up", pickup.note());
        assertFalse(pickup.counts());
        assertEquals(PARTIAL_DROP, pickup.net());
        assertEquals(6, pickup.quantity(LOGS, true));
        assertEquals(7, pickup.quantity(BOLTS, true));
        assertMoney(engine, 0, 0, 0);
    }

    @Test public void thePickupOfAMergedWithdrawalIsNotCountedIncome()
    {
        Engine engine = withdrawThenDrop(false, 6, 7, 0);

        pickUpAll(engine);
        assertMoney(engine, 0, 0, 0);
        assertEquals("the pickup is not counted income", 0, engine.metrics(now).income);
        assertKnown(engine, LOGS, 0, 0);
        assertKnown(engine, BOLTS, 0, 0);
    }

    @Test public void theFullPickupOfAMergedWithdrawalIsNotCountedIncome()
    {
        Engine engine = withdrawThenDrop(false, 10, 7, 5);

        pickUpAll(engine);
        assertMoney(engine, 0, 0, 0);
        assertEquals("the full pickup is not counted income", 0, engine.metrics(now).income);
        assertKnown(engine, LOGS, 0, 0);
        assertKnown(engine, BOLTS, 0, 0);
        assertKnown(engine, AIR, 0, 0);
    }

    @Test public void aFullyDroppedWithdrawalNeverBecomesCountedIncome()
    {
        Engine engine = withdrawThenDrop(false, 10, 7, 5);

        assertEquals("the drop is its own Dropped row", 1, count(engine, "Dropped"));
        assertEquals(-FULL_DROP, only(engine, "Dropped").net());
        assertMoney(engine, -FULL_DROP, 0, FULL_DROP);

        pickUpAll(engine);
        assertMoney(engine, 0, 0, 0);
        assertEquals("the whole Dropped row is recovered", 0, only(engine, "Dropped").flows().size());
        assertKnown(engine, LOGS, 0, 0);
        assertKnown(engine, BOLTS, 0, 0);
        assertKnown(engine, AIR, 0, 0);
    }

    @Test public void aFullyDroppedWithdrawalKeepsItsTransferAudit()
    {
        Engine engine = withdrawThenDrop(true, 10, 7, 5);

        assertEquals("the withdrawal is one neutral transfer even at Net 0", 1, transfers(engine).size());
        Transaction withdrawal = transfers(engine).get(0);
        assertEquals(WITHDRAWAL, withdrawal.net());
        assertFalse(withdrawal.counts());
        assertEquals("the drop is its own Dropped row", 1, count(engine, "Dropped"));
        assertEquals(-FULL_DROP, only(engine, "Dropped").net());
        assertMoney(engine, -FULL_DROP, 0, FULL_DROP);

        pickUpAll(engine);
        assertEquals(2, transfers(engine).size());
        assertEquals("Picked back up", transfers(engine).get(1).note());
        assertMoney(engine, 0, 0, 0);
    }
}
