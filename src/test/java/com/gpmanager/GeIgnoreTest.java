package com.gpmanager;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Ignoring a GE item auto-ignores future Market settlement receipts and hides their row. */
public class GeIgnoreTest
{
    private static final long T0 = 1_700_000_000_000L;

    @Test
    public void aFutureGeSettlementForAnIgnoredItemIsAuditedAndUncounted()
    {
        Settings config = new Settings()
        {
            @Override
            public String ignoredItems()
            {
                return "Dragon bones";
            }
        };
        Engine engine = new Engine(deltas -> List.of(), new TransactionClassifier(), config);
        engine.startCustom("Vorkath", T0);
        Transaction settlement = Tx.of(T0 + 1_000L, Kind.TRADE, Context.MARKET, "Grand Exchange", true,
            List.of(new Flow(536, "Dragon bones", 1L, 100L, 100L, Quote.GRAND_EXCHANGE),
                new Flow(995, "Coins", -100L, 1L, -100L, Quote.FACE_VALUE)));

        engine.add(settlement, false);

        assertEquals(Correction.IGNORE, settlement.fix());
        assertEquals("Ignored item", engine.session().latestCorrection().reason());
        assertEquals(0L, engine.metrics(T0 + 5_000L).net);
        assertTrue(engine.session().transactions().contains(settlement));
    }
}
