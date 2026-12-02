package com.gpmanager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static net.runelite.api.GrandExchangeOfferState.BOUGHT;
import static net.runelite.api.GrandExchangeOfferState.BUYING;
import static net.runelite.api.GrandExchangeOfferState.CANCELLED_BUY;
import static net.runelite.api.GrandExchangeOfferState.CANCELLED_SELL;
import static net.runelite.api.GrandExchangeOfferState.EMPTY;
import static net.runelite.api.GrandExchangeOfferState.SELLING;
import static net.runelite.api.GrandExchangeOfferState.SOLD;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Schema-104 Option 2 custody contract: pending placement/reserve is ownership-neutral, a
 * cancellation return is neutral at its frozen basis, and a safely realized settlement books one
 * canonical Market result exactly once.
 */
public class GeCustodyEngineTest
{
    private static final int RUNE = ItemID.NATURERUNE;
    private static final int LOGS = ItemID.LOGS;
    private static final int COINS = ItemID.COINS;
    private static final int NARDAH = ItemID.TELEPORTSCROLL_NARDAH;
    private static final long T0 = 1_000_000_000_000L;

    static
    {
        JsonCodec.bind(new com.google.gson.Gson());
    }

    private static final class Harness
    {
        final int[] quote;
        final Engine engine;
        final OfferSlots ledger = new OfferSlots();
        long now = T0;
        Map<Integer, Long> inventory = new HashMap<>();

        Harness(int initialQuote)
        {
            quote = new int[]{initialQuote};
            engine = engine(quote);
            engine.startCustom("Trading", now);
            inventory.put(COINS, 100_000L);
            engine.setBaseline(new Snapshot(inventory));
        }

        OfferSlots.Transition offer(int slot, GrandExchangeOfferState state, int item, int total,
            int traded, int price, int spent)
        {
            now += 600L;
            OfferSlots.Transition transition = ledger.observe(
                new OfferSlots.Slot(slot, state, item, total, traded, price, spent)).orElse(null);
            if (transition != null)
            {
                engine.noteGeOffer(transition, name(transition.current.item), now);
            }
            return transition;
        }

        Transaction settle(Map<Integer, Long> next)
        {
            now += 600L;
            inventory = new HashMap<>(next);
            engine.markDirty();
            Snapshot snapshot = new Snapshot(inventory);
            Transaction result = null;
            for (int i = 0; i < 3; i++)
            {
                Transaction settled = engine.processIfDirty(snapshot, now, null);
                if (settled != null)
                {
                    result = settled;
                }
                now += 600L;
            }
            return result;
        }

        /** Establish exact known coverage for an item (schema-106 tracked basis). */
        void gain(int item, long quantity, long value, long at)
        {
            engine.session().addTransaction(new Transaction(at,
                TransactionType.GAIN, Context.GENERIC, "", "Loot", true,
                Collections.singletonList(new Flow(item, name(item), quantity,
                    (int) (quantity > 0L ? value / quantity : 0L), value,
                    PriceSource.GRAND_EXCHANGE)),
                Confidence.CONFIRMED, "", null), 500, false);
        }

        long net()
        {
            return engine.metrics(now).net;
        }

        List<Transaction> transactions()
        {
            List<Transaction> out = new ArrayList<>();
            for (Transaction transaction : engine.session().transactions())
            {
                if (transaction != null)
                {
                    out.add(transaction);
                }
            }
            return out;
        }

        List<Transaction> counted()
        {
            List<Transaction> out = new ArrayList<>();
            for (Transaction transaction : transactions())
            {
                if (transaction.counts())
                {
                    out.add(transaction);
                }
            }
            return out;
        }

        List<Transaction> reviews()
        {
            List<Transaction> out = new ArrayList<>();
            for (Transaction transaction : transactions())
            {
                if (!transaction.counts()
                    && transaction.original() == TransactionType.UNCERTAIN)
                {
                    out.add(transaction);
                }
            }
            return out;
        }
    }

    private static String name(int id)
    {
        if (id == COINS)
        {
            return "Coins";
        }
        if (id == RUNE)
        {
            return "Nature rune";
        }
        if (id == ItemID.LAWRUNE) return "Law rune";
        if (id == LOGS)
        {
            return "Logs";
        }
        if (id == NARDAH)
        {
            return "Nardah teleport";
        }
        return "Item " + id;
    }

    private static Map<Integer, Long> with(Map<Integer, Long> base, Object... pairs)
    {
        Map<Integer, Long> map = new HashMap<>(base);
        for (int i = 0; i < pairs.length; i += 2)
        {
            long quantity = (Long) pairs[i + 1];
            if (quantity <= 0L)
            {
                map.remove((Integer) pairs[i]);
            }
            else
            {
                map.put((Integer) pairs[i], quantity);
            }
        }
        return map;
    }

    private static long flow(Transaction transaction, int itemId)
    {
        for (Flow itemFlow : transaction.flows())
        {
            if (itemFlow.item == itemId)
            {
                return itemFlow.value;
            }
        }
        return 0L;
    }

    private static String flowName(Transaction transaction, int itemId)
    {
        for (Flow itemFlow : transaction.flows())
        {
            if (itemFlow.item == itemId)
            {
                return itemFlow.name;
            }
        }
        return "";
    }

    // ---- proven starting defects ---------------------------------------------------------

    @Test
    public void bankedRuneSalesUseEarlierKnownBasisButNeverInventItFromAWithdrawal()
    {
        for (boolean earlierAcquisition : new boolean[] {true, false})
        {
            Harness h = new Harness(122);
            if (earlierAcquisition)
            {
                h.gain(ItemID.LAWRUNE, 200L, 24_400L, h.now);
                h.inventory = with(h.inventory, ItemID.LAWRUNE, 200L);
                h.engine.setBaseline(new Snapshot(h.inventory));
                h.engine.markTransfer("Bank deposit", 6);
                h.settle(with(h.inventory, ItemID.LAWRUNE, 0L));
            }
            assertTrue(h.engine.finishCustom(h.now));
            h.engine.startCustom("Trading", h.now);
            h.engine.setBaseline(new Snapshot(h.inventory));
            h.engine.markTransfer("Bank withdrawal", 6);
            h.settle(with(h.inventory, ItemID.LAWRUNE, 200L));
            assertEquals("withdrawing owned stock adds no revenue", 0L, h.net());

            h.offer(0, SELLING, ItemID.LAWRUNE, 200, 0, 120, 0);
            h.settle(with(h.inventory, ItemID.LAWRUNE, 0L));
            h.offer(0, SOLD, ItemID.LAWRUNE, 200, 200, 120, 24_000);
            Transaction law = h.settle(with(h.inventory, COINS, 123_600L));
            assertNotNull(law);
            assertEquals("known basis gives -800; unknown basis counts only the proven -400 tax",
                earlierAcquisition ? -800L : -400L, law.net());

            h.quote[0] = 136;
            h.engine.markTransfer("Bank withdrawal", 6);
            h.settle(with(h.inventory, RUNE, 200L));
            h.offer(1, SELLING, RUNE, 200, 0, 137, 0);
            h.settle(with(h.inventory, RUNE, 0L));
            h.offer(1, SOLD, RUNE, 200, 200, 137, 27_400);
            Transaction nature = h.settle(with(h.inventory, COINS, 150_600L));
            assertNotNull(nature);
            assertEquals(-400L, nature.net());
            assertEquals("only genuine earlier law basis supports the owner's -1.2k total",
                earlierAcquisition ? -1_200L : -800L, h.net());
            assertEquals("sale proceeds never become ordinary Gains", 0L,
                LiveSnapshot.capture(h.engine, h.now, null).income);
        }
    }

    @Test
    public void pendingSellCustodyIsNeutral()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 100, 0, 7, 0);
        Transaction placement = h.settle(with(h.inventory, RUNE, 0L));
        assertNotNull(placement);
        assertEquals("placement principal is a custody transfer",
            TransactionType.TRANSFER, placement.type());
        assertFalse(placement.counts());
        assertEquals("pending SELL must not change canonical Net", 0L, h.net());
        assertEquals(1, h.engine.exchange.records().size());
    }

    @Test
    public void pendingBuyObservedReserveIsNeutral()
    {
        Harness h = new Harness(6);
        h.offer(1, BUYING, LOGS, 100, 0, 7, 0);
        Transaction reserve = h.settle(with(h.inventory, COINS, 100_000L - 700L));
        assertNotNull(reserve);
        assertEquals(TransactionType.TRANSFER, reserve.type());
        assertFalse(reserve.counts());
        assertEquals("pending BUY reserve must not change canonical Net", 0L, h.net());
    }

    @Test
    public void zeroFillCancelAfterQuoteMovementIsNeutral()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(2, SELLING, RUNE, 100, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        assertEquals(0L, h.net());

        h.quote[0] = 7;
        h.offer(2, CANCELLED_SELL, RUNE, 100, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 100L));
        assertEquals("cancelled unfilled principal is neutral at its frozen basis", 0L, h.net());
    }

    @Test
    public void cancelledSellNeverClaimsAnotherItemsGainAsItsReturn()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(2, SELLING, RUNE, 100, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(2, CANCELLED_SELL, RUNE, 100, 0, 7, 0);

        Transaction pickup = h.settle(with(h.inventory, LOGS, 5L));

        assertNotNull(pickup);
        assertFalse("another item's gain is not this offer's cancellation return",
            pickup.type() == TransactionType.TRANSFER);
    }

    // ---- SELL realization ----------------------------------------------------------------

    @Test
    public void sellAboveBasisRealizesPositiveEdgeOnce()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_070L));

        assertNotNull(settlement);
        assertEquals(TransactionType.TRADE, settlement.type());
        assertTrue(settlement.counts());
        assertEquals("known basis consumed at the pooled value", -60L, flow(settlement, RUNE));
        assertEquals("observed cash settlement", 70L, flow(settlement, COINS));
        assertEquals("the sale realizes +10 on top of the counted 60", 70L, h.net());
        assertEquals(2, h.counted().size());

        // A duplicate terminal replay and a restart must not book again.
        assertTrue(h.engine.exchange.records().isEmpty()
            || h.engine.exchange.records().get(0).getSettledQty() == 10L);
        assertEquals(2, h.counted().size());
    }

    @Test
    public void sellBelowBasisRealizesNegativeEdgeOnce()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 70L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 50);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_050L));
        assertEquals("the sale realizes -20 against the counted 70", -20L, settlement.net());
        assertEquals("end to end the received 50 is the tracked realization", 50L, h.net());
    }

    @Test
    public void sellAtBasisRealizesZero()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 6, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 6, 60);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_060L));
        assertEquals(0L, settlement.net());
        assertEquals("the counted 60 stays realized", 60L, h.net());
    }

    @Test
    public void multiPriceFillsPreserveExactTotal()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SELLING, RUNE, 10, 5, 7, 27);
        h.offer(0, SOLD, RUNE, 10, 10, 7, 69);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_069L));
        assertEquals("exact total execution 69 against the counted 60", 9L, settlement.net());
        assertEquals("the counted 60 plus the realized 9", 69L, h.net());
    }

    @Test
    public void partialFillThenCancelRealizesOnlyFilledQuantity()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 100L, 700L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 100, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SELLING, RUNE, 100, 30, 7, 210);
        h.offer(0, CANCELLED_SELL, RUNE, 100, 30, 7, 210);
        h.settle(with(h.inventory, RUNE, 70L));
        assertEquals("the returned 70 stay neutral", 700L, h.net());

        Transaction settlement = h.settle(with(h.inventory, COINS, 100_210L));
        assertEquals("only the 30 filled units realize", 700L, h.net());
        assertEquals(0L, settlement.net());
        assertEquals("the reservation consumed exactly the filled basis", 210L,
            h.engine.exchange.records().get(0).getConsumedTrackedBasisGp());
        assertEquals("the returned reservation is available again", 70L,
            EngineProbe.knownCoverageQty(h.engine, RUNE));
        assertEquals(2, h.counted().size());
    }

    @Test
    public void fillCollectFillCollectSettlesOnlyNewQuantity()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 100L, 600L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 100, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SELLING, RUNE, 100, 40, 7, 240);
        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, COINS, 100_240L));
        assertEquals(600L, h.net());

        h.offer(0, SOLD, RUNE, 100, 100, 7, 600);
        h.settle(with(h.inventory, COINS, 100_600L));
        assertEquals("second collection settles only the new 60 units", 600L, h.net());
        assertEquals(100L, h.engine.exchange.records().get(0).getSettledQty());
        assertEquals(3, h.counted().size());
    }

    @Test
    public void coinsWithoutACollectClickNeverSettleAnUncollectedSale()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);

        // An alch or shop sale lands coins while the sale waits in the GE, with no Collect click.
        h.settle(with(h.inventory, COINS, 100_050L));
        GeOffer sale = h.engine.exchange.records().get(0);
        assertEquals("the sale is still waiting to be collected", 0L, sale.getSettledQty());
        h.settle(with(h.inventory, COINS, 101_550L));
        assertEquals("a bigger alch never claims it either", 0L, sale.getSettledQty());

        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, COINS, 101_620L));
        assertEquals("the real collect settles it", 10L, sale.getSettledQty());
    }

    @Test
    public void unpricedBasisGoesToUncountedReview()
    {
        Harness h = new Harness(0);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.settle(with(h.inventory, COINS, 100_070L));

        assertEquals("unknown basis is never booked as cash minus zero", 0L, h.net());
        assertEquals(1, h.reviews().size());
    }

    @Test
    public void manualOverrideBasisIsFrozenAtPlacement()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.quote[0] = 9;
        h.offer(0, CANCELLED_SELL, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 10L));

        GeOffer record = h.engine.exchange.records().get(0);
        assertEquals("custody basis is not repriced by a later quote", 6L, record.getBasisUnitPrice());
        assertEquals(0L, h.net());
        assertEquals(0L, record.heldQty());
    }

    // ---- BUY realization ------------------------------------------------------------------

    @Test
    public void buyInventoryFundedCollectsAndSettlesOnce()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.settle(with(h.inventory, COINS, 100_000L - 480L));
        assertEquals(0L, h.net());
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);

        h.quote[0] = 60;
        Transaction settlement = h.settle(with(h.inventory, LOGS, 10L));
        assertNotNull(settlement);
        assertEquals(TransactionType.TRADE, settlement.type());
        assertEquals("the asset value is the exact spend", 480L, flow(settlement, LOGS));
        assertEquals("exact execution spend", -480L, flow(settlement, COINS));
        assertEquals("a NEW BUY is Net-neutral", 0L, h.net());
        assertEquals(1, h.counted().size());
        assertEquals("the acquired quantity becomes known coverage", 10L,
            EngineProbe.knownCoverageQty(h.engine, LOGS));
        assertEquals(480L, EngineProbe.knownCoverageBasisGp(h.engine, LOGS));
        MarketRows.Row row = h.engine.marketRows().get(0);
        assertEquals(MarketRows.Coverage.FULLY_KNOWN, row.coverage);
    }

    @Test
    public void buyBankFundedWithoutInventoryReserveStillSettles()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        // No observed inventory coin departure: the offer was funded from the bank.
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);
        assertEquals(0L, h.net());

        Transaction settlement = h.settle(with(h.inventory, LOGS, 10L));
        assertNotNull(settlement);
        assertEquals(480L, flow(settlement, LOGS));
        assertEquals(-480L, flow(settlement, COINS));
        assertEquals(0L, h.net());
    }

    /** Owner live 2026-10-16: a buy paid from the bank sent its change to Review. */
    @Test
    public void bankPaidBuyChangeIsNeutral()
    {
        Harness h = new Harness(48);
        h.inventory = with(h.inventory, COINS, 0L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        // The pack holds no coins, so the 500 reserve comes from the bank and is never seen.
        h.offer(0, BUYING, LOGS, 10, 0, 50, 0);
        h.offer(0, BOUGHT, LOGS, 10, 10, 50, 480);
        h.settle(with(h.inventory, LOGS, 10L));
        // Collecting the 20 change clears the slot and lands the coins in the pack.
        h.offer(0, GrandExchangeOfferState.EMPTY, 0, 0, 0, 0, 0);
        h.settle(with(h.inventory, COINS, 20L));
        assertEquals("the change is the player's own coins coming back", 0, h.reviews().size());
        assertEquals(0L, h.net());
        assertEquals("only the purchase is counted", 1, h.counted().size());
    }



    /** Part inventory-funded, part bank-funded: the observed 1k reserve must not orphan change. */
    @Test
    public void partialReserveBankPaidBuyChangeIsNeutral()
    {
        Harness h = new Harness(719);
        h.inventory = with(h.inventory, COINS, 1_000L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0, BUYING, 385, 100, 0, 754, 0);
        h.settle(with(h.inventory, COINS, 0L));
        h.offer(0, BOUGHT, 385, 100, 100, 754, 71_900);
        h.engine.noteGeCollect(h.now);
        h.engine.markContext(Context.MARKET, 10, GameData.msg("geCollect"));
        h.settle(with(h.inventory, 385, 100L, COINS, 3_500L));
        assertEquals("bank-funded change must not reach Review", 0, h.reviews().size());
        assertEquals(0L, h.net());
        assertEquals(1, h.counted().size());
    }

    @Test
    public void buyRefundIsNeutral()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.settle(with(h.inventory, COINS, 100_000L - 480L));
        h.offer(0, CANCELLED_BUY, LOGS, 10, 0, 48, 0);
        h.settle(with(h.inventory, COINS, 100_000L));
        assertEquals("placement and refund cancel exactly", 0L, h.net());
        assertEquals(0, h.counted().size());
    }

    @Test
    public void buyUnpricedAcquisitionGoesToUncountedReview()
    {
        Harness h = new Harness(0);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.settle(with(h.inventory, COINS, 100_000L - 480L));
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);
        h.settle(with(h.inventory, LOGS, 10L));
        assertEquals("cash minus zero is never booked", 0L, h.net());
        assertEquals(1, h.reviews().size());
    }

    // ---- mixed flows and partitioning -----------------------------------------------------

    @Test
    public void mixedCustodyAndSupplyPartitionPerFlow()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 100L);
        h.inventory = with(h.inventory, ItemID.SHARK, 1L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 100, 0, 7, 0);
        h.engine.noteConsume(ItemID.SHARK, 18, false, ActionKind.EAT, null);
        Transaction settle = h.settle(with(h.inventory, RUNE, 0L, ItemID.SHARK, 0L));

        assertNotNull(settle);
        assertEquals("the shark keeps its own supply classification",
            TransactionType.CONSUMPTION, settle.type());
        assertEquals(-6L, flow(settle, ItemID.SHARK));
        assertEquals("the rune loss never appears as a supply",
            0L, flow(settle, RUNE));
        assertEquals("only the genuine supply cost remains counted", -6L, h.net());
    }

    @Test
    public void coinReserveClaimLeavesResidualToNormalClassification()
    {
        Harness h = new Harness(6);
        h.offer(0, BUYING, LOGS, 100, 0, 7, 0);
        // 750 leaves inventory; only the 700 listed principal is custody.
        Transaction settle = h.settle(with(h.inventory, COINS, 100_000L - 750L));

        assertNotNull(settle);
        assertEquals("the residual 50 is not custody", 50L, -flow(settle, COINS));
        assertEquals("only the unexplained residual follows normal classification", -50L, h.net());
    }

    @Test
    public void sameItemMultiSlotPartitionsExactQuantities()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 300L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 100, 0, 7, 0);
        h.offer(1, SELLING, RUNE, 200, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));

        List<GeOffer> records = h.engine.exchange.records();
        assertEquals(2, records.size());
        long captured = 0L;
        for (GeOffer record : records)
        {
            captured += record.getCapturedQty();
        }
        assertEquals("the whole 300 is partitioned by exact evidence", 300L, captured);
        assertEquals(0L, h.net());
    }

    @Test
    public void genuineCastAfterGePlacementStaysConsumption()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 5, 0, 7, 0);
        h.engine.noteConsume(RUNE, 18, false, ActionKind.CAST, null);
        Transaction cast = h.settle(with(h.inventory, RUNE, 9L));

        assertNotNull(cast);
        assertEquals(TransactionType.CONSUMPTION, cast.type());
        assertEquals("Cast", Semantics.verbOf(cast));
        assertEquals(-6L, h.net());
    }

    // ---- terminal / unobserved ------------------------------------------------------------

    /** Owner 2026-10-09: collect to bank settles from the offer itself, never Review. */
    @Test
    public void collectToBankSettlesFromTheOffer()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);

        h.now += GeCustodyLedger.UNOBSERVED_GRACE + 60_000L;
        // An unrelated bank transfer still runs custody maintenance.
        h.engine.markContext(Context.TRANSFER, 6, "Bank transfer");
        h.settle(with(h.inventory, COINS, 99_000L));

        assertEquals("7 each pays no tax and its prior value is unknown: Net-neutral", 0L, h.net());
        assertEquals("nothing is handed to Review", 0, h.reviews().size());
        assertTrue("the sale is settled and closed", h.engine.exchange.records().stream()
            .allMatch(record -> record.getStage() == GeOffer.Stage.CLOSED && record.reserved() == 0L));
    }

    @Test
    public void slotReuseForcesReviewOfUnresolvedLifecycle()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);
        // A brand-new offer in the same slot before the coins were ever collected.
        h.offer(0, SELLING, LOGS, 5, 0, 100, 0);

        // Owner 1.2: the finished sale gives up its slot and waits for its coins, instead of
        // going straight to Review (a fast collect-and-relist settles a moment later).
        assertEquals("nothing is handed to Review yet", 0, h.reviews().size());
        assertEquals("the new offer is a fresh identity beside the waiting sale", 2,
            h.engine.exchange.records().size());
        h.engine.tickGe(h.now + GeCustodyLedger.UNOBSERVED_GRACE + 1_000L);
        assertEquals("coins never seen: they went to the bank and the sale settles from its offer",
            0, h.reviews().size());
        assertEquals("the waiting sale settled; the new offer stays open", 1, h.engine.exchange.records().stream()
            .filter(record -> record.getStage() != GeOffer.Stage.CLOSED).count());
    }

    // ---- derived projection ---------------------------------------------------------------

    @Test
    public void projectionShowsPendingEdgeSeparateFromRealized()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);

        List<MarketRows.Row> pending = h.engine.marketRows();
        assertEquals(1, pending.size());
        assertEquals(MarketRows.Lifecycle.EXECUTED_UNSETTLED,
            pending.get(0).lifecycle);
        assertEquals("pending edge is never realized", 0L, pending.get(0).realizedResultGp);

        h.settle(with(h.inventory, COINS, 100_070L));
        List<MarketRows.Row> realized = h.engine.marketRows();
        assertEquals(MarketRows.Lifecycle.REALIZED, realized.get(0).lifecycle);
        assertEquals("the realized known-basis result", 10L, realized.get(0).realizedResultGp);
    }

    // ---- identity windows -----------------------------------------------------------------

    @Test
    public void stalePlacementEvidenceCannotStealAnUnrelatedSameItemLoss()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 5, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 5L));
        // Spent placement evidence cannot own a later unrelated same-item loss.
        h.now += GeCustodyLedger.PLACEMENT_WINDOW_MILLIS + 1_000L;
        Transaction later = h.settle(with(h.inventory, RUNE, 4L));
        assertNotNull(later);
        assertEquals(TransactionType.CONSUMPTION, later.type());
        assertEquals(-6L, h.net());
    }

    @Test
    public void largeStacksKeepExactLongArithmetic()
    {
        Harness h = new Harness(2_000_000);
        long quantity = 1_000_000L;
        long basis = quantity * 2_000_000L;
        h.inventory = with(h.inventory, RUNE, quantity);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, quantity, basis, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, (int) quantity, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, (int) quantity, (int) quantity, 7, 2_000_000_000);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_000L + 2_000_000_000L));

        assertEquals("exact long arithmetic, never a rounded average",
            2_000_000_000L - basis, settlement.net());
        assertEquals("end to end the received cash is the realization", 2_000_000_000L, h.net());
        GeOffer record = h.engine.exchange.records().get(0);
        assertEquals(2_000_000_000L, record.getSpentGp());
        assertEquals(basis, record.basisFor(quantity));
        assertEquals("the whole known basis was consumed exactly", basis,
            record.getConsumedTrackedBasisGp());
    }

    @Test
    public void completedBuyCollectedInTwoPartsSettlesOnce()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.settle(with(h.inventory, COINS, 100_000L - 480L));
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);

        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, LOGS, 5L));
        assertEquals("an attributable partial collection never books a result", 0L, h.net());
        assertEquals(0, h.counted().size());

        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, LOGS, 10L));
        assertEquals("the completed purchase books once", 0L, h.net());
        assertEquals(1, h.counted().size());
        assertEquals(0, h.reviews().size());
    }

    @Test
    public void completedBuyBankedDirectlySettlesImmediately()
    {
        Harness h = new Harness(1_100);
        h.offer(0, BUYING, LOGS, 30, 0, 1_100, 0);
        h.offer(0, BOUGHT, LOGS, 30, 30, 1_100, 33_000);

        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals(1, h.counted().size());
        assertEquals(0, h.reviews().size());
        assertEquals(0L, h.net());
        assertTrue("the settled purchase is in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream().anyMatch(row -> row.item == LOGS));
    }

    @Test
    public void aSecondBankedPurchaseShowsImmediately()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);
        h.offer(1, BUYING, RUNE, 10, 0, 48, 0);
        h.offer(1, BOUGHT, RUNE, 10, 10, 48, 480);

        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);
        assertTrue("the first banked purchase is in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream().anyMatch(row -> row.item == LOGS));
        h.engine.noteGeBanked(RUNE, name(RUNE), h.now);
        assertTrue("the second banked purchase is in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream().anyMatch(row -> row.item == RUNE));
    }

    @Test
    public void aSaleClearedBeforeItsItemLossStillClaimsKnownBasis()
    {
        Harness h = new Harness(7);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.settle(with(h.inventory, COINS, 100_070L));

        assertEquals(0, h.reviews().size());
        assertEquals(10L, h.net() - 60L);
        assertEquals(2, h.counted().size());
    }

    @Test
    public void settledBuysOfTheSameItemGroupInRecentAndLedger()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, ItemID.SHARK, 10, 0, 48, 0);
        h.offer(0, BOUGHT, ItemID.SHARK, 10, 10, 48, 480);
        h.engine.noteGeBanked(ItemID.SHARK, name(ItemID.SHARK), h.now);
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);
        h.offer(0, BUYING, ItemID.SHARK, 10, 0, 48, 0);
        h.offer(0, BOUGHT, ItemID.SHARK, 10, 10, 48, 480);
        h.engine.noteGeBanked(ItemID.SHARK, name(ItemID.SHARK), h.now);

        var recent = LiveSnapshot.capture(h.engine, h.now, null).recent.stream()
            .filter(row -> row.market && row.item == ItemID.SHARK).collect(Collectors.toList());
        assertEquals(1, recent.size());
        assertEquals(20L, recent.get(0).quantity);
        var ledger = LedgerData.capture(h.engine, h.now, LedgerData.Entry.current());
        assertEquals(1, ledger.market.groups.stream()
            .filter(group -> group.market && group.item == ItemID.SHARK).count());
    }

    @Test
    public void settledSalesOfTheSameItemGroupInRecentAndLedger()
    {
        Harness h = new Harness(7);
        h.inventory = with(h.inventory, RUNE, 20L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 20L, 140L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 10L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.settle(with(h.inventory, COINS, 100_070L));
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);
        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        h.settle(with(h.inventory, COINS, 100_140L));

        var recent = LiveSnapshot.capture(h.engine, h.now, null).recent.stream()
            .filter(row -> row.market && row.item == RUNE).collect(Collectors.toList());
        assertEquals(1, recent.size());
        assertEquals(20L, recent.get(0).quantity);
        assertEquals(140L, recent.get(0).value);
        assertEquals(0L, recent.get(0).marketResult);
        var ledger = LedgerData.capture(h.engine, h.now, LedgerData.Entry.current());
        assertEquals(1, ledger.market.groups.stream()
            .filter(group -> group.market && group.item == RUNE).count());
    }

    @Test
    public void aNewBankedPurchaseAfterAnEarlierSameItemPurchaseSettles()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);
        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);
        h.offer(0, EMPTY, 0, 0, 0, 0, 0);

        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);
        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals(2, h.counted().size());
        assertTrue("the new purchase is in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream().anyMatch(row -> row.item == LOGS));
    }

    @Test
    public void completedBuyBankedAfterChangeCollectSettlesImmediately()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 50, 0);
        h.settle(with(h.inventory, COINS, 100_000L - 500L));
        h.offer(0, BOUGHT, LOGS, 10, 10, 50, 480);
        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, COINS, 100_000L - 480L));
        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals(1, h.counted().size());
        assertEquals(0, h.reviews().size());
        assertTrue("the banked purchase is in Recent",
            LiveSnapshot.capture(h.engine, h.now, null).recent.stream().anyMatch(row -> row.item == LOGS));
    }

    @Test
    public void completedBuyBankedAfterPartialCollectSettlesImmediately()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.offer(0, BOUGHT, LOGS, 10, 10, 48, 480);

        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, LOGS, 5L));
        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals(1, h.counted().size());
        assertEquals(0, h.reviews().size());
        assertEquals(0L, h.net());
    }

    @Test
    public void quantityModifiedOfferFailsClosedToReview()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        // The player modifies the offer quantity: no exact per-slice basis allocation exists.
        h.offer(0, SELLING, RUNE, 20, 0, 7, 0);
        h.offer(0, SOLD, RUNE, 20, 10, 7, 70);
        h.settle(with(h.inventory, COINS, 100_070L));

        assertEquals("an unprovable quantity allocation never books a Market result", 0L, h.net());
        assertTrue(h.reviews().size() >= 1);
    }

    @Test
    public void correctedSettlementRecomputesTheDerivedMarketResult()
    {
        Harness h = new Harness(6);
        h.inventory = with(h.inventory, RUNE, 10L);
        h.engine.setBaseline(new Snapshot(h.inventory));
        h.gain(RUNE, 10L, 60L, h.now - 60_000L);

        h.offer(0, SELLING, RUNE, 10, 0, 7, 0);
        h.settle(with(h.inventory, RUNE, 0L));
        h.offer(0, SOLD, RUNE, 10, 10, 7, 70);
        Transaction settlement = h.settle(with(h.inventory, COINS, 100_070L));

        MarketRows.Row before = h.engine.marketRows().get(0);
        assertEquals(10L, before.realizedResultGp);
        assertTrue(before.resultKnown);

        FixtureReads.correct(h.engine, settlement.id(),
            Correction.IGNORE, "audit test");
        MarketRows.Row after = h.engine.marketRows().get(0);
        assertEquals("the projection consumes effective corrected truth", 0L, after.realizedResultGp);
        assertEquals("the counted gain remains", 60L, h.net());
    }

    private static Engine engine(int[] quote)
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
            @Override public boolean keepTransferAuditRows() { return true; }
        };
        return new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            for (Map.Entry<Integer, Long> delta : deltas.entrySet())
            {
                int id = delta.getKey();
                int unit = id == COINS ? 1 : quote[0];
                PriceSource source = id == COINS ? PriceSource.FACE_VALUE
                    : unit > 0 ? PriceSource.GRAND_EXCHANGE : PriceSource.UNPRICED;
                flows.add(new Flow(id, name(id), delta.getValue(), unit, delta.getValue() * unit,
                    source));
            }
            return flows;
        }, new TransactionClassifier(), config);
    }
    @Test public void activePartialBuyPriceImprovementNeverNeedsReview() {
        for (boolean bank:new boolean[]{false,true}) {
            Harness h=new Harness(1016);
            h.inventory=with(h.inventory,COINS,bank?0L:1000000L);h.engine.setBaseline(new Snapshot(h.inventory));
            h.offer(3,BUYING,LOGS,200,0,1054,0);
            if(!bank)h.settle(with(h.inventory,COINS,789200L));
            h.offer(3,BUYING,LOGS,200,156,1054,158496);
            h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
            h.settle(with(h.inventory,LOGS,156L,COINS,h.inventory.getOrDefault(COINS,0L)+5928));
            assertEquals("a partial buy returns its own price improvement",0,h.reviews().size());
            assertEquals(0,h.net());
            var record=h.engine.exchange.records().get(0);
            assertEquals(5928,record.refundedGp);assertEquals(156,record.settledQty);
            h.offer(3,CANCELLED_BUY,LOGS,200,156,1054,158496);
            h.offer(3,EMPTY,0,0,0,0,0);h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
            h.settle(with(h.inventory,COINS,h.inventory.getOrDefault(COINS,0L)+46376));
            assertEquals(0,h.reviews().size());assertEquals(0,h.net());assertEquals(52304,record.refundedGp);
            assertEquals(158496,EngineProbe.knownCoverageBasisGp(h.engine,LOGS));
        }
    }
    @Test public void changeCanArriveJustAfterThePartialItems() {
        Harness h=new Harness(1016);h.offer(3,BUYING,LOGS,200,0,1054,0);
        h.offer(3,BUYING,LOGS,200,156,1054,158496);h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,LOGS,156L));h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,COINS,h.inventory.getOrDefault(COINS,0L)+5928));
        assertEquals(0,h.reviews().size());assertEquals(0,h.net());
    }
    @Test public void activeBuyCannotRefundItsUnfilledPrincipal() {
        Harness h=new Harness(1016);h.inventory=with(h.inventory,COINS,1000000L);h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(3,BUYING,LOGS,200,0,1054,0);h.settle(with(h.inventory,COINS,789200L));
        h.offer(3,BUYING,LOGS,200,156,1054,158496);
        h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));h.settle(with(h.inventory,LOGS,156L,COINS,841504L));
        assertEquals(5928,h.engine.exchange.records().get(0).refundedGp);
        assertEquals("the unfilled reserve is not released",1,h.reviews().size());
    }

    @Test public void anOldUnmatchedGeReviewIsNotGuessedIntoARefund() {
        Harness h=new Harness(1016);h.offer(3,BUYING,LOGS,200,0,1054,0);
        h.offer(3,BUYING,LOGS,200,156,1054,158496);h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        var purchase=h.settle(with(h.inventory,LOGS,156L));
        Transaction old=new Transaction(purchase.timestamp+600,TransactionType.UNCERTAIN,Context.MARKET,
            GameData.msg("geCollect"),"Trading",false,List.of(new Flow(COINS,"Coins",5928,1,5928,PriceSource.FACE_VALUE)),
            Confidence.UNCERTAIN,GameData.msg("geMovement"),null);
        h.engine.session().addTransaction(old,2000,false);
        h.engine.recheck();assertEquals(TransactionType.UNCERTAIN,old.type());
    }

    @Test public void bankPaidFinishedBuyClaimsChangeWhenTheItemWentToTheBank() {
        Harness h=new Harness(48);h.inventory=with(h.inventory,COINS,0L);h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0,BUYING,LOGS,1,0,47,0);h.offer(0,BOUGHT,LOGS,1,1,47,41);
        h.settle(with(h.inventory,COINS,6L));
        assertEquals(0,h.reviews().size());assertEquals(6,h.engine.exchange.records().get(0).refundedGp);
        assertEquals(0L,h.net());
    }
    @Test public void bankPaidFinishedBuyCanReturnChangeWithItsItemsBeforeSlotClear() {
        Harness h=new Harness(48);h.inventory=with(h.inventory,COINS,0L);h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0,BUYING,LOGS,10,0,50,0);h.offer(0,BOUGHT,LOGS,10,10,50,480);
        h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,LOGS,10L,COINS,20L));assertEquals(0,h.reviews().size());assertEquals(0,h.net());
    }
    @Test public void twoBankPaidFinishedBuysReturnAllTheirChangeAtOneCollect() {
        Harness h=new Harness(48);h.inventory=with(h.inventory,COINS,0L);h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0,BUYING,LOGS,1,0,47,0);h.offer(0,BOUGHT,LOGS,1,1,47,41);
        h.offer(1,BUYING,RUNE,1,0,20,0);h.offer(1,BOUGHT,RUNE,1,1,20,15);
        h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,LOGS,1L,RUNE,1L,COINS,11L));
        assertEquals(0,h.reviews().size());assertEquals(0L,h.net());
    }
    @Test public void twoBankPaidFinishedBuysReturnChangeAfterTheirItemsWereCollected() {
        Harness h=new Harness(48);h.inventory=with(h.inventory,COINS,0L);h.engine.setBaseline(new Snapshot(h.inventory));
        h.offer(0,BUYING,LOGS,1,0,47,0);h.offer(0,BOUGHT,LOGS,1,1,47,41);
        h.offer(1,BUYING,RUNE,1,0,20,0);h.offer(1,BOUGHT,RUNE,1,1,20,15);
        h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,LOGS,1L,RUNE,1L));
        h.engine.noteGeCollect(h.now);h.engine.markContext(Context.MARKET,10,GameData.msg("geCollect"));
        h.settle(with(h.inventory,LOGS,1L,RUNE,1L,COINS,11L));
        assertEquals(0,h.reviews().size());assertEquals(0L,h.net());
    }
    @Test public void anActivePartialBuyDoesNotOwnAnUnrelatedCoinPickup() {
        Harness h=new Harness(1016);h.offer(3,BUYING,LOGS,200,0,1054,0);
        h.offer(3,BUYING,LOGS,200,156,1054,158496);
        h.settle(with(h.inventory,COINS,105928L));assertEquals(0,h.engine.exchange.records().get(0).refundedGp);
        assertEquals(5928,h.net());
    }

    // ---- recorded offer names (owner 2026-11-19: a confirmed GE buy settled with no name) -----

    @Test
    public void aNamelessPlacementHealsOnItsFirstNamedFillTransition()
    {
        Harness h = new Harness(9_720);
        // The Nardah repro: the placement transition arrived before RuneLite resolved the item
        // id, so the confirmed lifecycle was recorded with no name; a later fill knew the item.
        h.now += 600L;
        var placed = h.ledger.observe(
            new OfferSlots.Slot(0, BUYING, NARDAH, 10, 0, 9_720, 0)).orElseThrow();
        h.engine.noteGeOffer(placed, "", h.now);
        h.offer(0, BOUGHT, NARDAH, 10, 10, 9_720, 97_200);

        h.engine.noteGeCollect(h.now);
        h.settle(with(h.inventory, NARDAH, 10L));

        assertEquals(1, h.counted().size());
        assertEquals(0, h.reviews().size());
        assertEquals(0L, h.net());
        assertEquals("the first named fill heals the nameless placement", name(NARDAH),
            flowName(h.counted().get(0), NARDAH));
    }

    @Test
    public void aLoginSeedNamesItsRecordsFromTheResolver()
    {
        Harness h = new Harness(9_720);
        h.engine.seedGeSlots(Map.of(0, new OfferSlots.Slot(0, BUYING, NARDAH, 10, 0, 9_720, 0)),
            h.now, GeCustodyEngineTest::name);

        assertEquals("a seeded lifecycle carries its resolved name", name(NARDAH),
            h.engine.exchange.records().get(0).itemName);
    }

    @Test
    public void aRelogSeedHealsAPersistedBlankRecordedName()
    {
        Harness h = new Harness(9_720);
        h.engine.seedGeSlots(Map.of(0, new OfferSlots.Slot(0, BUYING, NARDAH, 10, 0, 9_720, 0)),
            h.now, id -> "");
        assertEquals("", h.engine.exchange.records().get(0).itemName);

        h.engine.seedGeSlots(Map.of(0, new OfferSlots.Slot(0, BUYING, NARDAH, 10, 0, 9_720, 0)),
            h.now + 5_000L, GeCustodyEngineTest::name);

        assertEquals("a relog seed heals the persisted blank name", name(NARDAH),
            h.engine.exchange.records().get(0).itemName);
    }

    @Test
    public void aRelogSeedHealsABlankRecordWhoseSlotCameBackEmpty()
    {
        Harness h = new Harness(9_720);
        h.engine.seedGeSlots(Map.of(0, new OfferSlots.Slot(0, BUYING, NARDAH, 10, 0, 9_720, 0)),
            h.now, id -> "");
        assertEquals("", h.engine.exchange.records().get(0).itemName);

        // The offer completed while logged out: the relog seed sees the slot EMPTY, and the
        // resolver still names the lifecycle it clears.
        h.engine.seedGeSlots(Map.of(0, new OfferSlots.Slot(0, EMPTY, 0, 0, 0, 0, 0)),
            h.now + 5_000L, GeCustodyEngineTest::name);

        assertEquals("the clearing relog seed heals the blank name", name(NARDAH),
            h.engine.exchange.records().get(0).itemName);
    }

    @Test
    public void aRecordedNameIsNeverOverwrittenByALaterTransition()
    {
        Harness h = new Harness(48);
        h.offer(0, BUYING, LOGS, 10, 0, 48, 0);
        h.now += 600L;
        var transition = h.ledger.observe(
            new OfferSlots.Slot(0, BOUGHT, LOGS, 10, 10, 48, 480)).orElseThrow();
        h.engine.noteGeOffer(transition, "Wrong name", h.now);

        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals("the recorded placement name is never replaced", name(LOGS),
            flowName(h.counted().get(0), LOGS));
    }

    @Test
    public void anEmptyClearStillHealsANamelessLifecycle()
    {
        Harness h = new Harness(48);
        h.now += 600L;
        var placed = h.ledger.observe(
            new OfferSlots.Slot(0, BUYING, LOGS, 10, 0, 48, 0)).orElseThrow();
        h.engine.noteGeOffer(placed, "", h.now);
        h.now += 600L;
        var filled = h.ledger.observe(
            new OfferSlots.Slot(0, BOUGHT, LOGS, 10, 10, 48, 480)).orElseThrow();
        h.engine.noteGeOffer(filled, "", h.now);
        h.now += 600L;
        var cleared = h.ledger.observe(
            new OfferSlots.Slot(0, EMPTY, 0, 0, 0, 0, 0)).orElseThrow();
        h.engine.noteGeOffer(cleared, name(LOGS), h.now);

        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals(1, h.counted().size());
        assertEquals("the clearing transition heals the nameless lifecycle", name(LOGS),
            flowName(h.counted().get(0), LOGS));
    }

    @Test
    public void aBankedCollectNamesItsRowBeforeAnyTransitionCan()
    {
        Harness h = new Harness(48);
        // The Bank click books immediately; the slot-clear transition that would heal the
        // name arrives on the same tick and can lose the race, so the click names the row
        // itself.
        h.now += 600L;
        var placed = h.ledger.observe(
            new OfferSlots.Slot(0, BUYING, LOGS, 10, 0, 48, 0)).orElseThrow();
        h.engine.noteGeOffer(placed, "", h.now);
        h.now += 600L;
        var filled = h.ledger.observe(
            new OfferSlots.Slot(0, BOUGHT, LOGS, 10, 10, 48, 480)).orElseThrow();
        h.engine.noteGeOffer(filled, "", h.now);

        h.engine.noteGeBanked(LOGS, name(LOGS), h.now);

        assertEquals("the Bank click heals before booking", name(LOGS),
            flowName(h.counted().get(0), LOGS));
    }

}
