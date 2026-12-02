package com.gpmanager;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Derived Market settlement projection contract: behavioural lifecycles, exact economics, pending
 * edge separated from realized result, and fail-closed unavailability. It books nothing.
 */
public class MarketSettlementProjectionTest
{
    private static GeOffer sell(long offered, long captured, long filled, long spent,
        long settled, long settledExecution, long settledCash, long realized)
    {
        GeOffer record = new GeOffer("offer-" + offered + "-" + filled, 0,
            GeOffer.Side.SELL, 561, "Nature rune", offered, 7L, 1_000L, "session-a");
        record.setCapturedQty(captured);
        record.setFilledQty(filled);
        record.setSpentGp(spent);
        record.setSettledQty(settled);
        record.setSettledExecutionGp(settledExecution);
        record.setSettledCashGp(settledCash);
        record.setRealizedResultGp(realized);
        record.setBasisUnitPrice(6L);
        record.setBasisSource(PriceSource.GRAND_EXCHANGE);
        record.setBasisCapturedAtEpochMillis(1_000L);
        return record;
    }

    @Test
    public void pendingExecutionEdgeIsNeverRealized()
    {
        GeOffer record = sell(10, 10, 10, 70, 0, 0, 0, 0);
        record.setOfferState("SOLD");
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(MarketRows.Lifecycle.EXECUTED_UNSETTLED, row.lifecycle);
        assertEquals(0L, row.realizedResultGp);
        assertFalse(row.realized());
    }

    @Test
    public void settlementAdjustmentAndRealizedResultAreExact()
    {
        GeOffer record = sell(10, 10, 10, 70, 10, 70, 69, 9);
        record.setOfferState("SOLD");
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(MarketRows.Lifecycle.REALIZED, row.lifecycle);
        assertEquals(60L, MarketFacts.basisValueGp(record));
        assertEquals(69L, row.cashGp);
        assertEquals(-1L, row.adjustGp);
        assertEquals(9L, row.realizedResultGp);
        assertTrue(row.realized());
    }

    @Test
    public void anOldNeutralDuplicateBeforeTheRealBookingKeepsTheProvenTax()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();
        GeOffer record = lawSell("offer-a", real.id());
        record.setSettlementId(old.id());
        var row = MarketRows.rows(List.of(record), id -> id.equals(real.id()) ? real : old, null).get(0);

        assertEquals(-2_000L, row.realizedResultGp);
    }

    @Test
    public void anOldNeutralBookingSharesTheRealSalesFingerprint()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();

        assertNotEquals(real.autoNet(), old.autoNet());
        assertEquals(Semantics.settlementFingerprint(real, 563), Semantics.settlementFingerprint(old, 563));
    }

    @Test
    public void twoSettlementIdsForOneSaleAreListedOnceEvenWithDifferentCoverage()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();
        GeOffer record = lawSell("offer-a", real.id());
        record.setSettlementId(old.id());
        var row = MarketFacts.row(record);

        var captured = Semantics.capture(List.of(real, old), List.of(row), Set.of("session-a"), null);

        assertEquals(1, captured.groups.get(0).entries.size());
    }

    private static Transaction neutralReplaySettlement()
    {
        return new Transaction(1_000L, TransactionType.TRADE, Context.MARKET, "", "", false,
            List.of(new Flow(563, "Law rune", -1_000L, 0L, 0L, PriceSource.UNPRICED),
                new Flow(995, "Coins", 117_000L, 1L, 117_000L, PriceSource.FACE_VALUE)),
            Confidence.CONFIRMED, "", null);
    }

    @Test
    public void identicalReplayedSettlementsShareOnePresentationFingerprint()
    {
        Transaction first = replaySettlement();
        Transaction second = replaySettlement();

        assertNotEquals(first.id(), second.id());
        assertEquals(Semantics.settlementFingerprint(first, 563), Semantics.settlementFingerprint(second, 563));
    }

    @Test
    public void distinctOfferRowsAreNotFoldedByEqualEconomics()
    {
        Transaction first = replaySettlement();
        Transaction second = replaySettlement();
        var rows = MarketRows.rows(List.of(lawSell("offer-a", first.id()), lawSell("offer-b", second.id())),
            id -> id.equals(first.id()) ? first : second, null);

        var captured = Semantics.capture(List.of(first, second), rows, Set.of("session-a"), null);

        assertEquals("two offers are two bookings", 2, captured.groups.get(0).entries.size());
        assertEquals(2_000L, captured.groups.get(0).quantity);
        assertEquals(-4_000L, captured.groups.get(0).value);
    }

    private static GeOffer lawSell(String offerId, String settlementId)
    {
        GeOffer record = new GeOffer(offerId, 0, GeOffer.Side.SELL, 563, "Law rune", 1_000, 119L,
            1_000L, "session-a");
        record.setCapturedQty(1_000); record.setFilledQty(1_000); record.setSpentGp(119_000);
        record.setSettledQty(1_000); record.setSettledExecutionGp(119_000);
        record.setSettledCashGp(117_000); record.setRealizedResultGp(-2_000);
        record.setOfferState("SOLD"); record.setSettlementId(settlementId);
        return record;
    }

    private static Transaction replaySettlement()
    {
        return new Transaction(1_000L, TransactionType.TRADE, Context.MARKET, "", "", true,
            List.of(new Flow(563, "Law rune", -1_000L, 119L, -119_000L, PriceSource.GRAND_EXCHANGE),
                new Flow(995, "Coins", 117_000L, 1L, 117_000L, PriceSource.FACE_VALUE)),
            Confidence.CONFIRMED, "", null);
    }

    @Test
    public void duplicateSettlementIdsAreListedOnce()
    {
        GeOffer record = sell(1_000, 1_000, 1_000, 0, 1_000, 119_000, 119_000, 0);
        record.setSettlementId("s1");
        record.setSettlementId("s1");
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(1, row.receiptIds().size());
        assertEquals("s1", row.receiptIds().get(0));
        assertTrue("the same settlement is not pushed into earlierSettlements",
            record.earlierSettlements.isEmpty());
    }

    @Test
    public void repeatedEarlierSettlementIsDeduped()
    {
        GeOffer record = sell(1_000, 1_000, 1_000, 0, 1_000, 119_000, 119_000, 0);
        record.setSettlementId("s1");
        record.setSettlementId("s2");
        record.setSettlementId("s1");
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(2, row.receiptIds().size());
        assertEquals("s1", row.receiptIds().get(0));
        assertEquals("s2", row.receiptIds().get(1));
    }

    @Test
    public void partiallyRealizedCountsOnlySettledQuantity()
    {
        GeOffer record = sell(100, 100, 100, 700, 40, 280, 280, 40);
        record.setOfferState("SELLING");
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(MarketRows.Lifecycle.PARTIALLY_REALIZED, row.lifecycle);
        assertEquals(40L, row.settledQty);
        assertEquals(40L, row.realizedResultGp);
    }

    @Test
    public void cancellingBeforeAnyFillIsCancelledReturned()
    {
        GeOffer record = sell(100, 100, 0, 0, 0, 0, 0, 0);
        record.setOfferState("CANCELLED_SELL");
        record.setReturnedQty(100L);
        MarketRows.Row row = MarketFacts.row(record);

        assertEquals(MarketRows.Lifecycle.CANCELLED_RETURNED, row.lifecycle);
    }

    @Test
    public void ambiguousAndLegacyFailClosed()
    {
        GeOffer ambiguous = sell(10, 10, 10, 70, 0, 0, 0, 0);
        ambiguous.setQuantityModified(true);
        assertEquals(MarketRows.Lifecycle.AMBIGUOUS,
            MarketRows.lifecycleOf(ambiguous));

        GeOffer legacy = sell(10, 0, 4, 28, 0, 0, 0, 0);
        legacy.setConfidence(GeOffer.CustodyConfidence.LEGACY_UNBASED);
        assertEquals(MarketRows.Lifecycle.UNAVAILABLE,
            MarketRows.lifecycleOf(legacy));
        assertEquals("unknown basis is never presented as a value", -1L,
            MarketFacts.basisValueGp(legacy));
    }

    @Test
    public void anOpenOfferAfterARelogIsStillPending()
    {
        GeOffer record = sell(10, 10, 0, 0, 0, 0, 0, 0);
        record.setOfferState("SELLING");
        assertEquals(MarketRows.Lifecycle.PENDING,
            MarketRows.lifecycleOf(record));
    }

    @Test
    public void rowsAreReadOnlyAndEmptyInputsAreSafe()
    {
        assertTrue(MarketRows.rows(Collections.emptyList(), null, null).isEmpty());
        assertTrue(MarketRows.rows(null, null, null).isEmpty());
    }

    @Test
    public void aSaleWhoseReceiptWasCompactedIsHistoryNotReview()
    {
        GeOffer record = sell(10, 10, 10, 70, 10, 70, 69, 9);
        record.setOfferState("SOLD");
        record.setSettlementId("compacted-receipt");
        MarketRows.Row row = MarketRows.rows(Collections.singletonList(record), id -> null, null).get(0);
        assertTrue(row.realized());
        assertFalse("its money is already in the retained totals; nothing to decide",
            Semantics.marketUnit(row, Collections.emptyList()).review);
    }
}
