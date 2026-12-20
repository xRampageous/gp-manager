package com.gpmanager;

import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertNull;

/** A corrupt or ambiguous offer side can never explain an inventory movement. */
public class GeExplainingTrustTest
{
    @Test
    public void anAmbiguousSideCannotExplainAnItemLoss()
    {
        Custody ledger = ledger(Order.Side.AMBIGUOUS, Order.Trust.CONFIRMED);
        assertNull(ledger.explaining(new Flow(ItemID.ABYSSAL_WHIP, "Abyssal whip", -1L, 1_000L, -1_000L)));
    }

    @Test
    public void aNonConfirmedOfferCannotExplainACancelledGain()
    {
        Custody ledger = ledger(Order.Side.SELL, Order.Trust.AMBIGUOUS);
        ledger.records.get(0).cleared = true;
        ledger.records.get(0).state = "CANCELLED_SELL";
        assertNull(ledger.explaining(new Flow(ItemID.ABYSSAL_WHIP, "Abyssal whip", 1L, 1_000L, 1_000L)));
    }

    private static Custody ledger(Order.Side side, Order.Trust confidence)
    {
        Custody ledger = new Custody();
        ledger.now = 2_000L;
        Order record = new Order();
        record.id = "corrupt";
        record.side = side;
        record.confidence = confidence;
        record.itemId = ItemID.ABYSSAL_WHIP;
        record.filled = 1L;
        record.placed = 1_000L;
        record.seen = 1_000L;
        ledger.records.add(record);
        return ledger;
    }
}
