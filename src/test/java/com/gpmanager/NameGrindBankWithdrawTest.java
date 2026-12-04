package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * A named Grind's bank withdrawal is neutral ownership movement, never income. The plugin fixture
 * in {@link BankWithdrawLifecycleTest} pins the hidden-panel lifecycle; this engine-only case
 * closes the gap for a canonical Grind session, where the bank's own counts are the evidence.
 *
 * <p>Explicit time and {@code stabilizationTicks() == 2}; the opening's soft transfer window ages
 * out before the withdrawal so only the withdrawal's own bank evidence can classify it.
 */
public class NameGrindBankWithdrawTest
{
    private static final int DIVINE = 28307;
    private static final int ANGLER = 13441;
    private static final long DIVINE_UNIT = 19_800L;
    private static final long ANGLER_UNIT = 1_400L;
    private static final long WITHDRAWAL = DIVINE_UNIT + ANGLER_UNIT;

    private long now = 1_000_000L;
    private java.util.function.LongSupplier previousClock;

    @Before
    public void fixedClock()
    {
        previousClock = SafeMath.clock;
        SafeMath.clock = () -> now;
    }

    @After
    public void restoreClock()
    {
        SafeMath.clock = previousClock;
    }

    @Test
    public void namedGrindWithdrawalIsANeutralTransfer()
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 2; }
            @Override public boolean keepTransferAuditRows() { return true; }
        };
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) ->
            {
                long unit = id == DIVINE ? DIVINE_UNIT : id == ANGLER ? ANGLER_UNIT : 10L;
                String name = id == DIVINE ? "Divine bastion potion(4)"
                    : id == ANGLER ? "Anglerfish" : "Item " + id;
                flows.add(new Flow(id, name, quantity, unit, quantity * unit,
                    PriceSource.GRAND_EXCHANGE));
            });
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(now);
        assertTrue("the named Grind starts", engine.startGrind("Zulrah", null, null, null, now));
        engine.setBaseline(empty());

        engine.bankOpened(6);
        engine.bankContents(bankCounts(1, 1), now, row -> {});
        for (int i = 0; i < 8; i++)
            engine.processIfDirty(empty(), now += 600, null);
        assertFalse("fixture: the opening's window aged out", engine.hasHardTransfer());

        engine.markDirty();
        engine.processIfDirty(held(1, 1), now += 600, null);
        engine.bankContents(bankCounts(0, 0), now, row -> {});
        engine.processIfDirty(held(1, 1), now += 600, null);
        engine.processIfDirty(held(1, 1), now += 600, null);

        assertEquals("the withdrawal settles in the named Grind", 1,
            engine.session().transactions().size());
        Transaction row = engine.session().transactions().get(0);
        assertNotNull("the withdrawal settles", row);
        assertEquals("a withdrawal is ownership movement", TransactionType.TRANSFER, row.type());
        assertEquals("Bank transfer", row.note());
        assertFalse("a withdrawal is never counted", row.counts());
        assertEquals("income", 0L, engine.metrics(now).income);
        assertEquals("cost", 0L, engine.metrics(now).cost);
        assertEquals("net", 0L, engine.metrics(now).net);
        assertEquals("quantity is retained", 1L, row.quantity(DIVINE, true));
        assertEquals("quantity is retained", 1L, row.quantity(ANGLER, true));
        assertNotNull("the row belongs to the named Grind", engine.session().grindId());
    }

    private static Snapshot empty()
    {
        return new Snapshot(Map.of());
    }

    private static Snapshot held(long divine, long angler)
    {
        return new Snapshot(Map.of(DIVINE, divine, ANGLER, angler));
    }

    private static Map<Integer, Long> bankCounts(long divine, long angler)
    {
        if (divine <= 0 && angler <= 0) return Map.of();
        if (divine <= 0) return Map.of(ANGLER, angler);
        if (angler <= 0) return Map.of(DIVINE, divine);
        return Map.of(DIVINE, divine, ANGLER, angler);
    }
}
