package com.gpmanager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.GrandExchangeOfferState;
import org.junit.Test;

import static net.runelite.api.GrandExchangeOfferState.BOUGHT;
import static net.runelite.api.GrandExchangeOfferState.BUYING;
import static net.runelite.api.GrandExchangeOfferState.CANCELLED_BUY;
import static net.runelite.api.GrandExchangeOfferState.CANCELLED_SELL;
import static net.runelite.api.GrandExchangeOfferState.SELLING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * C3a GE evidence ownership: the offer ledger is item/direction-scoped settlement evidence, never a
 * blanket MARKET hint. Stronger source evidence keeps its delta, terminal/cancel offer states never
 * explain a later movement, and account/profile plus destructive-reset boundaries clear the evidence.
 */
public class GeEvidenceOwnershipTest
{
    private static final int LOGS = 1519;
    private static final int SHARK = 385;
    private static final int COINS = 995;
    private static final long T0 = 1_000_000_000_000L;

    static
    {
        Json.bind(new com.google.gson.Gson());
    }

    @Test
    public void realLootKeepsItsDeltaWhenARecentBuyForTheSameItemExists()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BOUGHT, SHARK, 5, 5, 800, 4_000, now + 600L);

        engine.markLoot(quantities(SHARK, 1L), 100, "Loot from Goblin", "Goblin");
        Transaction loot = settle(engine, inventory(COINS, 100_000L, SHARK, 1L), now + 1_200L);

        assertNotNull(loot);
        assertEquals("real loot owns its delta over a recent GE buy of the same item",
            Kind.LOOT, loot.type());
        assertEquals("Loot from Goblin", loot.note());
    }

    @Test
    public void passiveProgressCannotClaimAnUnrelatedItemDelta()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 2, 800, 1_600, now + 600L);

        Transaction gain = settle(engine, inventory(COINS, 100_000L, LOGS, 1L), now + 1_200L);

        assertNotNull(gain);
        assertEquals(Kind.GAIN, gain.type());
    }

    @Test
    public void passiveProgressAloneCannotClaimTheSameItemDelta()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 2, 800, 1_600, now + 600L);

        Transaction gain = settle(engine, inventory(COINS, 100_000L, SHARK, 1L), now + 1_200L);

        assertNotNull(gain);
        assertEquals("unsettled progress cannot make a same-item gain look like a collection",
            Kind.GAIN, gain.type());
    }

    @Test
    public void shopLikeMovementAfterPassiveProgressIsNotStolenAsMarket()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 2, 800, 1_600, now + 600L);

        // A shop purchase pays coins for an item; it is not an offer settlement.
        Transaction purchase = settle(engine, inventory(COINS, 99_200L, SHARK, 1L), now + 1_200L);

        assertNotNull(purchase);
        assertEquals(Kind.UNCERTAIN, purchase.type());
    }

    @Test
    public void cancelledSellRefundCannotExplainALaterItemLoss()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L, SHARK, 5L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 1, CANCELLED_SELL, SHARK, 5, 0, 800, 0, now);

        Transaction loss = settle(engine, inventory(COINS, 100_000L, SHARK, 4L), now + 600L);

        assertNotNull(loss);
        assertEquals("a cancelled sell returns items; it cannot explain a later loss",
            Kind.CONSUMPTION, loss.type());
    }

    @Test
    public void cancelledBuyRefundCannotExplainALaterCoinLoss()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 2, CANCELLED_BUY, SHARK, 5, 0, 800, 0, now);

        Transaction loss = settle(engine, inventory(COINS, 99_000L), now + 600L);

        assertNotNull(loss);
        assertEquals("a cancelled buy refunds coins; it cannot explain a later coin loss",
            Kind.CONSUMPTION, loss.type());
    }

    @Test
    public void profileSwitchClearsRecentGeEvidence()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BOUGHT, SHARK, 5, 5, 800, 4_000, now + 600L);

        engine.restoreProfile("rsprofile.ge-audit-b", new Save(), now + 600L);
        engine.startCustom("Trading", now + 700L);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Transaction gain = settle(engine, inventory(COINS, 100_000L, SHARK, 1L), now + 1_200L);

        assertNotNull(gain);
        assertEquals("the previous owner's GE evidence must not classify the new owner's delta",
            Kind.GAIN, gain.type());
        assertTrue("the previous owner's custody lifecycles never leak across profiles",
            engine.exchange.records().isEmpty());
    }

    @Test
    public void destructiveResetClearsRecentGeEvidence()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BOUGHT, SHARK, 5, 5, 800, 4_000, now + 600L);

        engine.resetData(now + 600L);
        engine.togglePause(now + 700L);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Transaction gain = settle(engine, inventory(COINS, 100_000L, SHARK, 1L), now + 1_200L);

        assertNotNull(gain);
        assertEquals("cleared GE evidence must not reappear after a destructive reset",
            Kind.GAIN, gain.type());
        assertTrue("destructive reset clears schema-104 custody state",
            engine.exchange.records().isEmpty());
    }

    @Test
    public void recentSellPlacementClaimsTheItemLossAsOwnershipNeutralCustody()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L, SHARK, 5L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 3, SELLING, SHARK, 5, 0, 800, 0, now);

        Transaction trade = settle(engine, inventory(COINS, 100_000L, SHARK, 4L), now + 600L);

        assertNotNull(trade);
        assertEquals("a proven placement principal is custody, not finalized economics",
            Kind.TRANSFER, trade.type());
        assertEquals(Context.TRANSFER, trade.context());
        assertEquals("pending SELL custody never changes canonical Net",
            0L, engine.metrics(now + 1_200L).net);
        assertEquals(1, engine.exchange.records().size());
    }

    @Test
    public void recentBuyPlacementClaimsTheCoinLossAsOwnershipNeutralCustody()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 4, BUYING, SHARK, 5, 0, 800, 0, now);

        Transaction trade = settle(engine, inventory(COINS, 96_000L), now + 600L);

        assertNotNull(trade);
        assertEquals("an observed buy reserve is custody, not finalized economics",
            Kind.TRANSFER, trade.type());
        assertEquals(Context.TRANSFER, trade.context());
        assertEquals("pending BUY reserve never changes canonical Net",
            0L, engine.metrics(now + 1_200L).net);
    }

    @Test
    public void observationsAloneNeverBookWithoutAnInventoryMovement()
    {
        Model engine = engine();
        long now = T0;
        engine.startCustom("Trading", now);
        engine.setBaseline(new Snapshot(inventory(COINS, 100_000L)));

        Slots ledger = new Slots();
        noteGe(engine, ledger, 0, BUYING, SHARK, 5, 0, 800, 0, now);
        noteGe(engine, ledger, 0, BOUGHT, SHARK, 5, 5, 800, 4_000, now + 600L);

        assertEquals(0, engine.session().transactions().size());
        assertEquals(0L, engine.metrics(now + 1_200L).net);
    }

    private static void noteGe(
        Model engine,
        Slots ledger,
        int slot,
        GrandExchangeOfferState state,
        int itemId,
        int totalQuantity,
        int quantityTraded,
        int price,
        int spent,
        long at)
    {
        Slots.Transition transition = ledger.observe(
            new Slots.Slot(slot, state, itemId, totalQuantity, quantityTraded, price, spent))
            .orElse(null);
        if (transition != null)
        {
            engine.noteGeOffer(transition, name(itemId), at);
        }
    }

    private static Transaction settle(Model engine, Map<Integer, Long> next, long now)
    {
        engine.markDirty();
        Snapshot snapshot = new Snapshot(next);
        Transaction first = engine.processIfDirty(snapshot, now, null);
        Transaction settled = engine.processIfDirty(snapshot, now + 600L, null);
        return settled == null ? first : settled;
    }

    private static Map<Integer, Long> inventory(Object... pairs)
    {
        Map<Integer, Long> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2)
        {
            map.put((Integer) pairs[i], (Long) pairs[i + 1]);
        }
        return map;
    }

    private static Map<Integer, Long> quantities(int itemId, long quantity)
    {
        Map<Integer, Long> map = new HashMap<>();
        map.put(itemId, quantity);
        return map;
    }

    private static String name(int id)
    {
        return id == LOGS ? "Willow logs" : id == SHARK ? "Shark" : id == COINS ? "Coins" : "Item " + id;
    }

    private static int price(int id)
    {
        return id == LOGS ? 48 : id == SHARK ? 800 : id == COINS ? 1 : 0;
    }

    private static Model engine()
    {
        Settings config = new Settings()
        {
            @Override public int stabilizationTicks() { return 0; }
            @Override public boolean keepTransferAuditRows() { return true; }
        };
        return new Model(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            for (Map.Entry<Integer, Long> delta : deltas.entrySet())
            {
                int id = delta.getKey();
                flows.add(new Flow(id, name(id), delta.getValue(), price(id), delta.getValue() * price(id),
                    id == COINS ? Quote.FACE_VALUE : Quote.GRAND_EXCHANGE));
            }
            return flows;
        }, new TransactionClassifier(), config);
    }
}
