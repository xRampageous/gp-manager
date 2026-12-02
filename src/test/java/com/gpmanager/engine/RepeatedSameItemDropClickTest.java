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
import static org.junit.Assert.assertNotNull;

/**
 * Owner session 2026-12-01, defect B: one item dropped 28 times in successive ticks. The settle
 * of drop N happened after drop N+1's click was recorded, so it consumed the newest same-item
 * DROP_CLICK. The 28th drop settled as an unlabelled CONSUMPTION with no Dropped memory, and its
 * pickup booked as a counted GAIN (replay +-1,385 pair; Net 0 but cost and income both counted).
 *
 * <p>Explicit-time fixture: {@code stabilizationTicks() == 0}, DROP_CLICK TTL refreshed by each
 * inventory callback, fixed tick spacing, and a one-tick settle lag so the click of drop N+1 is
 * already armed when drop N settles.
 *
 * <p>Expected fix: noteDrop keeps the outstanding same-item click instead of replacing it, so
 * each drop's own click survives to its own settle. A live stale click must still not turn a
 * genuine bank deposit into a Dropped row; the bank's own counts keep that boundary.
 */
public class RepeatedSameItemDropClickTest
{
    private static final int LOGS = 1511;
    private static final long UNIT = 10;
    private static final int DROPS = 28;
    private static final int CORRELATION_TICKS = 6;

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

    private Engine engine(boolean audit, long logs)
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
            @Override public boolean keepTransferAuditRows() { return audit; }
        };
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, "Logs", quantity, UNIT,
                quantity * UNIT, PriceSource.GRAND_EXCHANGE)));
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(now);
        engine.setBaseline(held(logs));
        return engine;
    }

    private static Snapshot held(long logs)
    {
        Map<Integer, Long> items = new HashMap<>();
        if (logs > 0) items.put(LOGS, logs);
        return new Snapshot(items);
    }

    private void tick(Engine engine, Snapshot inventory)
    {
        engine.processIfDirty(inventory, now += 600, null);
    }

    private Engine dropTwentyEightTimes(boolean audit)
    {
        Engine engine = engine(audit, DROPS);
        engine.markDirty();
        tick(engine, held(DROPS));

        for (int i = 1; i <= DROPS; i++)
        {
            engine.noteDrop(LOGS, CORRELATION_TICKS);
            engine.markDirty();
            tick(engine, held(DROPS - (i - 1)));
            tick(engine, held(DROPS - i));
        }
        engine.markDirty();
        tick(engine, held(0));
        return engine;
    }

    private void pickUpAll(Engine engine)
    {
        engine.markDirty();
        tick(engine, held(DROPS));
        tick(engine, held(DROPS));
    }

    private static String state(Engine engine)
    {
        StringBuilder text = new StringBuilder();
        for (Transaction row : engine.session().transactions())
            text.append('[').append(row.type()).append(' ').append(row.note()).append(' ')
                .append(row.counts()).append(' ').append(row.net())
                .append(" out=").append(row.quantity(LOGS, false))
                .append(" in=").append(row.quantity(LOGS, true)).append(']');
        return text.toString();
    }

    private static long count(Engine engine, String note)
    {
        return engine.session().transactions().stream().filter(t -> note.equals(t.note())).count();
    }

    private static long droppedFlows(Engine engine)
    {
        return engine.session().transactions().stream().filter(t -> "Dropped".equals(t.note()))
            .mapToLong(t -> t.flows().size()).sum();
    }

    private static long unlabelledConsumption(Engine engine)
    {
        return engine.session().transactions().stream()
            .filter(t -> t.type() == TransactionType.CONSUMPTION
                && !"Dropped".equals(t.note()) && !"Destroyed".equals(t.note()))
            .count();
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

    private void bankContents(Engine engine, long logs)
    {
        Map<Integer, Long> counts = new HashMap<>();
        if (logs > 0) counts.put(LOGS, logs);
        engine.bankContents(counts, now, ignored -> {});
    }

    @Test public void everyOneOfTwentyEightSameItemDropsKeepsItsOwnClick()
    {
        Engine engine = dropTwentyEightTimes(false);

        assertEquals("each drop keeps a Dropped row: " + state(engine), DROPS, count(engine, "Dropped"));
        assertEquals("no unlabelled CONSUMPTION", 0, unlabelledConsumption(engine));
        assertMoney(engine, -DROPS * UNIT, 0, DROPS * UNIT);

        pickUpAll(engine);
        assertEquals("every Dropped row is recovered", 0, droppedFlows(engine));
        assertMoney(engine, 0, 0, 0);
        assertEquals("the pickup is not counted as new coverage", 0,
            EngineProbe.availableQty(engine, LOGS));
    }

    @Test public void everyDropKeepsItsAuditPickupRow()
    {
        Engine engine = dropTwentyEightTimes(true);

        assertEquals("each drop keeps a Dropped row: " + state(engine), DROPS, count(engine, "Dropped"));
        assertEquals("no unlabelled CONSUMPTION", 0, unlabelledConsumption(engine));
        assertMoney(engine, -DROPS * UNIT, 0, DROPS * UNIT);

        pickUpAll(engine);
        assertEquals("one neutral pickup audit row", 1, count(engine, "Picked back up"));
        Transaction pickup = only(engine, "Picked back up");
        assertNotNull(pickup);
        assertFalse(pickup.counts());
        assertEquals(DROPS, pickup.quantity(LOGS, true));
        assertEquals(DROPS * UNIT, pickup.net());
        assertMoney(engine, 0, 0, 0);
    }

    @Test public void theTwentyEighthPickupBooksNoCostAndGainPair()
    {
        Engine engine = dropTwentyEightTimes(false);

        pickUpAll(engine);
        assertEquals("no counted gain from the owner's own item", 0, engine.metrics(now).income);
        assertEquals("no unlabelled cost remains", 0, engine.metrics(now).cost);
        assertEquals("no pair", 0, engine.metrics(now).net);
    }

    @Test public void anOutstandingDropClickCannotProveALaterDeposit()
    {
        Engine engine = engine(true, DROPS);
        engine.noteDrop(LOGS, CORRELATION_TICKS); // the drop is cancelled; the click stays live

        engine.bankOpened(CORRELATION_TICKS);
        bankContents(engine, 0);
        bankContents(engine, DROPS);
        engine.markDirty();
        tick(engine, held(0));
        tick(engine, held(0));

        assertEquals("a bank movement is not Dropped", 0, count(engine, "Dropped"));
        assertEquals(0, unlabelledConsumption(engine));
        assertMoney(engine, 0, 0, 0);
        assertEquals("the deposit is one neutral transfer", 1, transfers(engine).size());
        Transaction deposit = transfers(engine).get(0);
        assertEquals("Bank transfer", deposit.note());
        assertFalse(deposit.counts());
        assertEquals(-DROPS * UNIT, deposit.net());
        assertEquals(DROPS, deposit.quantity(LOGS, false));
    }
}
