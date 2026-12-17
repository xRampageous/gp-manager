package com.gpmanager;

import java.util.Map;
import java.util.Optional;
import net.runelite.api.GrandExchangeOfferState;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** The offer ledger only screens and pairs snapshots; fill arithmetic is custody's (GeOfferBaselineTest). */
public class GeOfferLedgerTest
{
    @Test
    public void loginReplaySeedsSlotsWithoutEmittingTransitions()
    {
        Slots ledger = new Slots();
        ledger.beginSeed();

        assertFalse(ledger.observe(snapshot(0, GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0)).isPresent());
        assertFalse(ledger.observe(snapshot(1, GrandExchangeOfferState.BUYING, 4151, 10, 0, 2_000_000, 0)).isPresent());
        Slots.Slot seeded = snapshot(1, GrandExchangeOfferState.BUYING, 4151, 10, 2, 2_000_000, 3_900_000);
        assertFalse(ledger.observe(seeded).isPresent());

        ledger.finishSeed();
        Optional<Slots.Transition> transition = ledger.observe(
            snapshot(1, GrandExchangeOfferState.BUYING, 4151, 10, 3, 2_000_000, 5_850_000));
        assertTrue(transition.isPresent());
        assertSame("the seeded snapshot is the baseline", seeded, transition.get().previous);
    }

    @Test
    public void repeatedSnapshotsAreIdempotentAndFirstEmptySnapshotIsOnlyABaseline()
    {
        Slots ledger = new Slots();
        Slots.Slot empty = snapshot(0, GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0);
        assertFalse(ledger.observe(empty).isPresent());
        assertFalse(ledger.observe(empty).isPresent());
        assertFalse(ledger.observe(snapshot(0, GrandExchangeOfferState.EMPTY, 995, 1, 1, 1, 1)).isPresent());

        Slots.Slot offer = snapshot(0, GrandExchangeOfferState.SELLING, 995, 100, 0, 100, 0);
        Slots.Transition placed = ledger.observe(offer).get();
        assertEquals(GrandExchangeOfferState.EMPTY, placed.previous.state);
        assertSame(offer, placed.current);
        assertFalse(ledger.observe(offer).isPresent());

        Slots.Transition cleared = ledger.observe(empty).get();
        assertSame("a cleared slot keeps the offer it cleared", offer, cleared.previous);
    }

    @Test
    public void firstObservationHasNoPrevious()
    {
        Slots ledger = new Slots();
        Slots.Transition first = ledger.observe(
            snapshot(2, GrandExchangeOfferState.BUYING, 4151, 10, 3, 2_000_000, 5_970_000)).get();
        assertNull(first.previous);
    }

    @Test
    public void relogSeedReplacesOldBaselinesAndSuppressesTheOfferReplay()
    {
        Slots ledger = new Slots();
        ledger.observe(snapshot(3, GrandExchangeOfferState.BUYING, 4151, 10, 2, 2_000_000, 3_980_000));

        ledger.beginSeed();
        assertTrue(ledger.snapshots().isEmpty());
        assertFalse(ledger.observe(snapshot(3, GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0)).isPresent());
        assertFalse(ledger.observe(snapshot(3, GrandExchangeOfferState.BUYING, 4151, 10, 2, 2_000_000, 3_980_000)).isPresent());
        ledger.finishSeed();

        Slots.Transition progress = ledger.observe(
            snapshot(3, GrandExchangeOfferState.BUYING, 4151, 10, 5, 2_000_000, 9_950_000)).get();
        assertEquals(2, progress.previous.traded);
    }

    @Test
    public void snapshotsExposeAnImmutableSlotMapAndImmutableValues()
    {
        Slots ledger = new Slots();
        ledger.observe(snapshot(4, GrandExchangeOfferState.SELLING, 995, 100, 0, 120, 0));

        Map<Integer, Slots.Slot> snapshots = ledger.snapshots();
        assertNotNull(snapshots.get(4));
        try
        {
            snapshots.clear();
            throw new AssertionError("snapshot map should be immutable");
        }
        catch (UnsupportedOperationException expected)
        {
            // Expected: callers cannot mutate ledger state through the returned map.
        }
        assertEquals(1, ledger.snapshots().size());
    }

    private static Slots.Slot snapshot(
        int slot,
        GrandExchangeOfferState state,
        int itemId,
        int totalQuantity,
        int quantityTraded,
        int price,
        int spent)
    {
        return new Slots.Slot(
            slot, state, itemId, totalQuantity, quantityTraded, price, spent);
    }
}
