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
    private static Order sell(long offered, long captured, long filled, long spent,
        long settled, long settledExecution, long settledCash, long realized)
    {
        Order record = new Order("offer-" + offered + "-" + filled, 0,
            Order.Side.SELL, 561, "Nature rune", offered, 7L, 1_000L, "session-a");
        record.setCaptured(captured);
        record.setFilled(filled);
        record.setSpent(spent);
        record.setDone(settled);
        record.setExecution(settledExecution);
        record.setCash(settledCash);
        record.setGain(realized);
        record.setPrice(6L);
        record.setBasisSource(Quote.GRAND_EXCHANGE);
        record.setBasisAt(1_000L);
        return record;
    }

    @Test
    public void pendingExecutionEdgeIsNeverRealized()
    {
        Order record = sell(10, 10, 10, 70, 0, 0, 0, 0);
        record.setState("SOLD");
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(Quotes.Lifecycle.EXECUTED_UNSETTLED, row.lifecycle);
        assertEquals(0L, row.gain);
        assertFalse(row.realized());
    }

    @Test
    public void settlementAdjustmentAndRealizedResultAreExact()
    {
        Order record = sell(10, 10, 10, 70, 10, 70, 69, 9);
        record.setState("SOLD");
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(Quotes.Lifecycle.REALIZED, row.lifecycle);
        assertEquals(60L, MarketFacts.basisValueGp(record));
        assertEquals(69L, row.cashGp);
        assertEquals(-1L, row.adjustGp);
        assertEquals(9L, row.gain);
        assertTrue(row.realized());
    }

    @Test
    public void anOldNeutralDuplicateBeforeTheRealBookingKeepsTheProvenTax()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();
        Order record = lawSell("offer-a", real.id());
        record.setDeal(old.id());
        var row = Quotes.rows(List.of(record), id -> id.equals(real.id()) ? real : old, null).get(0);

        assertEquals(-2_000L, row.gain);
    }

    @Test
    public void anOldNeutralBookingSharesTheRealSalesFingerprint()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();

        assertNotEquals(real.autoNet(), old.autoNet());
        assertEquals(View.settlementFingerprint(real, 563), View.settlementFingerprint(old, 563));
    }

    @Test
    public void twoSettlementIdsForOneSaleAreListedOnceEvenWithDifferentCoverage()
    {
        Transaction real = replaySettlement();
        Transaction old = neutralReplaySettlement();
        Order record = lawSell("offer-a", real.id());
        record.setDeal(old.id());
        var row = MarketFacts.row(record);

        var captured = View.capture(List.of(real, old), List.of(row), Set.of("session-a"), null);

        assertEquals(1, captured.groups.get(0).entries.size());
    }

    private static Transaction neutralReplaySettlement()
    {
        return new Transaction(1_000L, Kind.TRADE, Context.MARKET, "", "", false,
            List.of(new Flow(563, "Law rune", -1_000L, 0L, 0L, Quote.UNPRICED),
                new Flow(995, "Coins", 117_000L, 1L, 117_000L, Quote.FACE_VALUE)),
            Confidence.CONFIRMED, "", null);
    }

    @Test
    public void identicalReplayedSettlementsShareOnePresentationFingerprint()
    {
        Transaction first = replaySettlement();
        Transaction second = replaySettlement();

        assertNotEquals(first.id(), second.id());
        assertEquals(View.settlementFingerprint(first, 563), View.settlementFingerprint(second, 563));
    }

    @Test
    public void distinctOfferRowsAreNotFoldedByEqualEconomics()
    {
        Transaction first = replaySettlement();
        Transaction second = replaySettlement();
        var rows = Quotes.rows(List.of(lawSell("offer-a", first.id()), lawSell("offer-b", second.id())),
            id -> id.equals(first.id()) ? first : second, null);

        var captured = View.capture(List.of(first, second), rows, Set.of("session-a"), null);

        assertEquals("two offers are two bookings", 2, captured.groups.get(0).entries.size());
        assertEquals(2_000L, captured.groups.get(0).quantity);
        assertEquals(-4_000L, captured.groups.get(0).value);
    }

    private static Order lawSell(String id, String deal)
    {
        Order record = new Order(id, 0, Order.Side.SELL, 563, "Law rune", 1_000, 119L,
            1_000L, "session-a");
        record.setCaptured(1_000); record.setFilled(1_000); record.setSpent(119_000);
        record.setDone(1_000); record.setExecution(119_000);
        record.setCash(117_000); record.setGain(-2_000);
        record.setState("SOLD"); record.setDeal(deal);
        return record;
    }

    private static Transaction replaySettlement()
    {
        return new Transaction(1_000L, Kind.TRADE, Context.MARKET, "", "", true,
            List.of(new Flow(563, "Law rune", -1_000L, 119L, -119_000L, Quote.GRAND_EXCHANGE),
                new Flow(995, "Coins", 117_000L, 1L, 117_000L, Quote.FACE_VALUE)),
            Confidence.CONFIRMED, "", null);
    }

    @Test
    public void duplicateSettlementIdsAreListedOnce()
    {
        Order record = sell(1_000, 1_000, 1_000, 0, 1_000, 119_000, 119_000, 0);
        record.setDeal("s1");
        record.setDeal("s1");
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(1, row.receiptIds().size());
        assertEquals("s1", row.receiptIds().get(0));
        assertTrue("the same settlement is not pushed into earlierSettlements",
            record.earlier.isEmpty());
    }

    @Test
    public void repeatedEarlierSettlementIsDeduped()
    {
        Order record = sell(1_000, 1_000, 1_000, 0, 1_000, 119_000, 119_000, 0);
        record.setDeal("s1");
        record.setDeal("s2");
        record.setDeal("s1");
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(2, row.receiptIds().size());
        assertEquals("s1", row.receiptIds().get(0));
        assertEquals("s2", row.receiptIds().get(1));
    }

    @Test
    public void partiallyRealizedCountsOnlySettledQuantity()
    {
        Order record = sell(100, 100, 100, 700, 40, 280, 280, 40);
        record.setState("SELLING");
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(Quotes.Lifecycle.PARTIALLY_REALIZED, row.lifecycle);
        assertEquals(40L, row.done);
        assertEquals(40L, row.gain);
    }

    @Test
    public void cancellingBeforeAnyFillIsCancelledReturned()
    {
        Order record = sell(100, 100, 0, 0, 0, 0, 0, 0);
        record.setState("CANCELLED_SELL");
        record.setReturned(100L);
        Quotes.Line row = MarketFacts.row(record);

        assertEquals(Quotes.Lifecycle.CANCELLED_RETURNED, row.lifecycle);
    }

    @Test
    public void ambiguousAndLegacyFailClosed()
    {
        Order ambiguous = sell(10, 10, 10, 70, 0, 0, 0, 0);
        ambiguous.setQuantityModified(true);
        assertEquals(Quotes.Lifecycle.AMBIGUOUS,
            Quotes.lifecycleOf(ambiguous));

        Order legacy = sell(10, 0, 4, 28, 0, 0, 0, 0);
        legacy.setConfidence(Order.Trust.LEGACY_UNBASED);
        assertEquals(Quotes.Lifecycle.UNAVAILABLE,
            Quotes.lifecycleOf(legacy));
        assertEquals("unknown basis is never presented as a value", -1L,
            MarketFacts.basisValueGp(legacy));
    }

    @Test
    public void anOpenOfferAfterARelogIsStillPending()
    {
        Order record = sell(10, 10, 0, 0, 0, 0, 0, 0);
        record.setState("SELLING");
        assertEquals(Quotes.Lifecycle.PENDING,
            Quotes.lifecycleOf(record));
    }

    @Test
    public void rowsAreReadOnlyAndEmptyInputsAreSafe()
    {
        assertTrue(Quotes.rows(Collections.emptyList(), null, null).isEmpty());
        assertTrue(Quotes.rows(null, null, null).isEmpty());
    }

    @Test
    public void aSaleWhoseReceiptWasCompactedIsHistoryNotReview()
    {
        Order record = sell(10, 10, 10, 70, 10, 70, 69, 9);
        record.setState("SOLD");
        record.setDeal("compacted-receipt");
        Quotes.Line row = Quotes.rows(Collections.singletonList(record), id -> null, null).get(0);
        assertTrue(row.realized());
        assertFalse("its money is already in the retained totals; nothing to decide",
            View.marketUnit(row, Collections.emptyList()).review);
    }

    @Test
    public void removingAQuarantinedMarketReviewReceiptRetiresItsReviewRow()
    {
        Transaction review = new Transaction(1_000L, Kind.UNCERTAIN, Context.MARKET, "Grand Exchange", "Market", false,
            List.of(new Flow(561, "Nature rune", -10L, 7L, -70L, Quote.GRAND_EXCHANGE),
                new Flow(995, "Coins", 70L, 1L, 70L, Quote.FACE_VALUE)),
            Confidence.UNCERTAIN, "quarantined", null);
        Order record = sell(10, 10, 10, 70, 10, 70, 70, 0);
        record.setState("SOLD");
        record.setCollectionAmbiguous(true);
        record.setDeal(review.id());
        List<Quotes.Line> rows = Quotes.rows(List.of(record),
            id -> id.equals(review.id()) ? review : null, null);
        var before = View.capture(List.of(review), rows, Set.of("session-a"), null);
        assertEquals(1, before.groups.size());
        assertTrue("the quarantined sale starts in Review", before.groups.get(0).review);

        review.applyCorrection(Correction.IGNORE, "Ledger correction");
        var after = View.capture(List.of(review), rows, Set.of("session-a"), null);
        assertTrue("removing the receipt retires the custody Review row", after.groups.isEmpty());
    }
}
