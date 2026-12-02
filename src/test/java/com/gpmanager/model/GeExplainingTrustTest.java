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
        GeCustodyLedger ledger = ledger(GeOffer.Side.AMBIGUOUS, GeOffer.CustodyConfidence.CONFIRMED);
        assertNull(ledger.explaining(new Flow(ItemID.ABYSSAL_WHIP, "Abyssal whip", -1L, 1_000L, -1_000L)));
    }

    @Test
    public void aNonConfirmedOfferCannotExplainACancelledGain()
    {
        GeCustodyLedger ledger = ledger(GeOffer.Side.SELL, GeOffer.CustodyConfidence.AMBIGUOUS);
        ledger.records.get(0).cleared = true;
        ledger.records.get(0).offerState = "CANCELLED_SELL";
        assertNull(ledger.explaining(new Flow(ItemID.ABYSSAL_WHIP, "Abyssal whip", 1L, 1_000L, 1_000L)));
    }

    private static GeCustodyLedger ledger(GeOffer.Side side, GeOffer.CustodyConfidence confidence)
    {
        GeCustodyLedger ledger = new GeCustodyLedger();
        ledger.now = 2_000L;
        GeOffer record = new GeOffer();
        record.offerId = "corrupt";
        record.side = side;
        record.confidence = confidence;
        record.itemId = ItemID.ABYSSAL_WHIP;
        record.filledQty = 1L;
        record.placedAtEpochMillis = 1_000L;
        record.lastSeenAtEpochMillis = 1_000L;
        ledger.records.add(record);
        return ledger;
    }
}
