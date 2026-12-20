package com.gpmanager;

import java.util.Collections;

/**
 * Settlement facts the Market read model no longer carries because no page shows them, derived
 * from the custody record with the formulas the read model used. Tests keep asserting the ledger
 * truth behind every Market row.
 */
public final class MarketFacts
{
    private MarketFacts()
    {
    }

    /** The read-model row for one record (the projection's own constructor is private). */
    public static Quotes.Line row(Order record)
    {
        return Quotes.rows(Collections.singletonList(record), null, null).get(0);
    }

    public static Order record(Model engine, Quotes.Line row)
    {
        for (Order record : engine.exchange.records())
        {
            if (record.getId().equals(row.presentationId))
            {
                return record;
            }
        }
        throw new AssertionError("no custody record for " + row.presentationId);
    }

    private static boolean sell(Order r)
    {
        return r.getSide() == Order.Side.SELL;
    }

    private static boolean basisKnown(Order r)
    {
        return r.hasFrozenBasis() && !r.unbased();
    }

    public static long basisValueGp(Order r)
    {
        return !basisKnown(r) ? -1L : !sell(r) && r.value != 0L
            ? Safe.abs(r.value) : r.basisFor(r.getFilled());
    }

    public static long realizedGrossGp(Order r)
    {
        long settled = r.getDone();
        long adjustment = sell(r) && settled > 0L ? r.cash - r.getExecution() : 0L;
        return settled <= 0L ? 0L : sell(r) ? r.cash - adjustment : Safe.abs(r.cash);
    }

    public static long trackedQtyConsumed(Order r)
    {
        long settled = r.getDone();
        return settled <= 0L ? 0L : sell(r) ? Math.min(r.getUsedQty(), settled) : settled;
    }

    public static long unknownQtyRealized(Order r)
    {
        long settled = r.getDone();
        return settled <= 0L ? 0L : Math.max(0L, settled - trackedQtyConsumed(r));
    }

    public static long knownProceedsGp(Order r)
    {
        long settled = r.getDone();
        long observed = Math.abs(r.cash);
        return settled <= 0L ? 0L : sell(r)
            ? Shares.shareOf(settled, observed, trackedQtyConsumed(r)) : observed;
    }

    public static long unknownLiquidationGp(Order r)
    {
        return r.getDone() <= 0L ? 0L : Math.max(0L, Math.abs(r.cash) - knownProceedsGp(r));
    }

    public static long grossGeReferenceGp(Order r)
    {
        long settled = r.getDone();
        return settled <= 0L || !basisKnown(r) ? -1L : r.basisFor(settled);
    }
}
