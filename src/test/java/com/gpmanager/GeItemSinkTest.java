package com.gpmanager;

import static net.runelite.api.GrandExchangeOfferState.*;
import static org.junit.Assert.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.ItemID;
import org.junit.After;
import org.junit.Test;

/**
 * GE tax item-sink sales never show as an offer: the sink varps are polled each tick and a sale
 * seen while the slot's real offer is EMPTY is fed to custody as one synthetic SOLD item, so the
 * existing tax and collection settlement books it once instead of failing it closed to Review.
 * Sales already showing at a fresh start baseline silently; collecting a sale re-arms its slot so
 * an identical repeat sale books again.
 */
public class GeItemSinkTest
{
    static final int BOW = ItemID.TWISTED_BOW, COINS = ItemID.COINS;
    static final long START = 1_800_000_000_000L;
    static final long GROSS = 3_000_000_000L, TAX = 5_000_000L, CASH = GROSS - TAX;
    static final java.util.function.LongSupplier REAL_CLOCK = SafeMath.clock;

    static final class SinkEngine extends Engine
    {
        final List<String> marketArms = new ArrayList<>();

        SinkEngine()
        {
            super(deltas ->
            {
                var flows = new ArrayList<Flow>();
                deltas.forEach((id, quantity) -> flows.add(new Flow(id,
                        id == COINS ? "Coins" : "Twisted bow", quantity, id == COINS ? 1 : 200,
                        quantity * (id == COINS ? 1 : 200),
                        id == COINS ? Quote.FACE_VALUE : Quote.GRAND_EXCHANGE)));
                return flows;
            }, new TransactionClassifier(), new GpManagerConfig()
            {
                @Override public int stabilizationTicks() { return 0; }
            });
        }

        @Override
        public synchronized void markContext(Context newContext, int ticks, String note)
        {
            if (newContext == Context.MARKET) marketArms.add(note == null ? "" : note);
            super.markContext(newContext, ticks, note);
        }
    }

    static final class Harness
    {
        final SinkEngine engine = new SinkEngine();
        final Slots offers = new Slots();
        final GpManagerPlugin plugin = new GpManagerPluginProbe();
        final Map<Integer, Long> inventory = new HashMap<>(Map.of(COINS, 100_000L, BOW, 2L));
        final Map<Integer, Integer> varpInts = new HashMap<>();
        final Map<Integer, Long> varpLongs = new HashMap<>();
        final long[] now = {START};
        long tickAt = START;

        Harness() throws Exception
        {
            JsonCodec.bind(new com.google.gson.Gson());
            SafeMath.clock = () -> now[0];
            engine.ensureSession(START);
            engine.setBaseline(new Snapshot(inventory));
            GpManagerPluginProbe.set(plugin, "engine", engine);
            GpManagerPluginProbe.set(plugin, "offers", offers);
            GpManagerPluginProbe.set(plugin, "valuation", new Prices(new GpManagerConfig() {},
                    id -> null, (id, active) -> 0, id -> false, Prices.Economy.UNKNOWN));
            GpManagerPluginProbe.set(plugin, "client", client());
            GpManagerPluginProbe.set(plugin, "charges", new ChargeIntake(null, null, new GpManagerConfig() {}, engine, null));
            GpManagerPluginProbe.set(plugin, "idle", new CharacterIdleTracker(null, new CharacterIdleModel()));
            GpManagerPluginProbe.set(plugin, "targets", new Interactions(null, engine, new GpManagerConfig() {}));
            GpManagerPluginProbe.set(plugin, "containers", new Snapshots(null, null));
            GpManagerPluginProbe.set(plugin, "storage", new Persistence(null, null, null, null, engine)
            {
                @Override boolean isTrackingReady() { return false; }
                @Override void onLogout() { }
            });
            for (int slot = 0; slot < 8; slot++)
                offers.observe(new Slots.Slot(slot, EMPTY, 0, 0, 0, 0, 0));
        }

        Client client()
        {
            return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                    new Class<?>[] {Client.class}, (proxy, method, args) ->
                    {
                        if ("getVarpValue".equals(method.getName()))
                            return varpInts.getOrDefault((Integer) args[0], 0);
                        if ("getVarpLongValue".equals(method.getName()))
                            return varpLongs.getOrDefault((Integer) args[0], 0L);
                        if (method.getReturnType() == boolean.class) return false;
                        if (method.getReturnType() == int.class) return 0;
                        if (method.getReturnType() == long.class) return 0L;
                        return null;
                    });
        }

        /** One game tick of the sink poll at the next explicit time. */
        void poll()
        {
            tickAt += 600;
            now[0] = tickAt;
            plugin.pollGeItemSink();
        }

        void settlePolls(int count)
        {
            for (int i = 0; i < count; i++) poll();
        }

        /** The sink varps for one slot: item id, 64-bit price and the legacy 32-bit price. */
        void sink(int slot, int item, long price)
        {
            varpInts.put(net.runelite.api.gameval.VarPlayerID.GE_ITEMSINK_OBJ_0 + slot * 2, item);
            varpLongs.put(net.runelite.api.gameval.VarPlayerID.GE_ITEMSINK_PRICE_LONG_0 + slot, price);
            varpInts.put(net.runelite.api.gameval.VarPlayerID.GE_ITEMSINK_PRICE_0 + slot * 2,
                    (int) Math.min(price, Integer.MAX_VALUE));
        }

        void clearSink(int slot)
        {
            sink(slot, 0, 0);
        }

        void settle(long at)
        {
            engine.markDirty();
            var snapshot = new Snapshot(inventory);
            engine.processIfDirty(snapshot, at, null);
            engine.processIfDirty(snapshot, at + 1, null);
        }

        /** The item leaves the pack and the poll reports the sink sale in the same tick window. */
        void saleAppears(int slot, long gross)
        {
            inventory.merge(BOW, -1L, Long::sum);
            sink(slot, BOW, gross);
            poll();
            settle(tickAt + 1);
        }

        /** Collect the sink coins (after tax) into the pack, as a collection-box collect does. */
        void collect(long gross)
        {
            long at = tickAt + 10_000;
            engine.noteGeCollect(at);
            inventory.merge(COINS, gross - GeTaxRule.provableTax(BOW, gross, 1), Long::sum);
            settle(at + 100);
        }

        /** A real offer transition through the plugin's own offer ledger, as in production. */
        void realOffer(int slot, GrandExchangeOfferState state, int traded, long price, long spent)
        {
            offers.observe(new Slots.Slot(slot, state, BOW, 5, traded, price, spent))
                    .ifPresent(change -> engine.noteGeOffer(change, "Twisted bow", tickAt));
        }

        void hop()
        {
            var event = new GameStateChanged();
            event.setGameState(GameState.HOPPING);
            plugin.onGameStateChanged(event);
            for (int slot = 0; slot < 8; slot++)
                offers.observe(new Slots.Slot(slot, EMPTY, 0, 0, 0, 0, 0));
            offers.finishSeed();
        }

        List<GeOffer> records(int slot)
        {
            return engine.exchange.records().stream().filter(row -> row.slot == slot)
                    .collect(java.util.stream.Collectors.toList());
        }

        List<Transaction> trades()
        {
            return engine.session().transactions().stream()
                    .filter(row -> row.type() == Kind.TRADE && row.counts())
                    .collect(java.util.stream.Collectors.toList());
        }

        long reviews()
        {
            return engine.session().transactions().stream().filter(ReviewRules::needsReview).count();
        }

        long bowFlow(Transaction row)
        {
            return row.flows().stream().filter(flow -> flow.item == BOW)
                    .mapToLong(flow -> flow.value).sum();
        }

        long coinFlow(Transaction row)
        {
            return row.flows().stream().filter(flow -> flow.item == COINS)
                    .mapToLong(flow -> flow.value).sum();
        }
    }

    @After public void restoreClock()
    {
        SafeMath.clock = REAL_CLOCK;
    }

    @Test public void sinkSaleBooksOnceWithCappedTaxAndGrossStream() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        h.saleAppears(2, GROSS);
        h.poll();
        h.poll();
        assertEquals(1, h.records(2).size());
        var record = h.records(2).get(0);
        assertEquals(1, record.filledQty);
        assertEquals(GROSS, record.spentGp);
        assertEquals(GeOffer.Side.SELL, record.side);
        assertTrue("a sink sale never arms MARKET context", h.engine.marketArms.isEmpty());

        h.collect(GROSS);
        assertEquals(1, h.trades().size());
        var trade = h.trades().get(0);
        assertEquals("the counted sale carries the gross item leg", -GROSS, h.bowFlow(trade));
        assertEquals("and the after-tax cash leg", CASH, h.coinFlow(trade));
        assertEquals("net is exactly the capped tax", -TAX, trade.net());
        assertEquals(-TAX, h.engine.metrics(h.tickAt + 20_000).net);
        assertEquals(1, record.settledQty);
        assertEquals(GROSS, record.settledExecutionGp);
        assertEquals(CASH, record.settledCashGp);
        assertEquals(TAX, record.settledTaxGp);
        assertEquals(0, h.reviews());
    }

    @Test public void saleAlreadyShowingAtFreshStartBaselinesSilently() throws Exception
    {
        var h = new Harness();
        h.sink(3, BOW, GROSS);
        h.settlePolls(6);
        assertTrue("a pre-existing sink sale is not booked", h.records(3).isEmpty());
        assertEquals(0, h.trades().size());
        h.clearSink(3);
        h.poll();
        assertTrue(h.records(3).isEmpty());
        // Once baselined and cleared, a genuinely new sale in the slot books normally.
        h.saleAppears(3, GROSS);
        h.collect(GROSS);
        assertEquals(1, h.trades().size());
        assertEquals(0, h.reviews());
    }

    @Test public void collectingTheSinkSaleRearmsTheSlotForAnIdenticalSale() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        h.saleAppears(1, GROSS);
        h.collect(GROSS);
        assertEquals(1, h.trades().size());

        h.clearSink(1);
        h.poll();
        h.saleAppears(1, GROSS);
        assertEquals(2, h.records(1).size());
        assertNotEquals(h.records(1).get(0).offerId, h.records(1).get(1).offerId);
        h.collect(GROSS);
        assertEquals(2, h.trades().size());
        assertEquals(-2 * TAX, h.engine.metrics(h.tickAt + 20_000).net);
        assertEquals(0, h.reviews());
    }

    @Test public void identicalSaleAfterARelogBooksAgain() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        h.saleAppears(3, GROSS);
        h.collect(GROSS);
        assertEquals(1, h.trades().size());

        h.hop();
        h.clearSink(3);
        h.settlePolls(5);
        h.saleAppears(3, GROSS);
        h.collect(GROSS);
        assertEquals(2, h.records(3).size());
        assertEquals(2, h.trades().size());
        assertEquals(-2 * TAX, h.engine.metrics(h.tickAt + 20_000).net);
        assertEquals(0, h.reviews());
    }

    @Test public void saleLandingDuringAHopBooksOnceTheVarpsSettle() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        h.hop();
        h.sink(5, BOW, GROSS);
        h.settlePolls(5);
        h.poll();
        assertEquals(1, h.records(5).size());
        inventoryRemoveBow(h);
        h.collect(GROSS);
        h.poll();
        assertEquals(1, h.trades().size());
        assertEquals(1, h.records(5).size());
        assertEquals(0, h.reviews());
    }

    @Test public void realOfferHoldingTheSlotDefersTheSinkSale() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        h.realOffer(4, SELLING, 0, 200, 0);
        h.sink(4, BOW, GROSS);
        h.poll();
        h.poll();
        assertEquals("only the real offer's lifecycle exists", 1, h.records(4).size());
        assertEquals(SELLING.name(), h.records(4).get(0).offerState);

        h.realOffer(4, CANCELLED_SELL, 0, 200, 0);
        h.realOffer(4, EMPTY, 0, 0, 0);
        h.poll();
        var sink = h.engine.exchange.records().stream().filter(row -> row.filledQty == 1).findFirst()
                .orElseThrow(() -> new AssertionError("no filled sink record"));
        assertEquals(GROSS, sink.spentGp);
        h.collect(GROSS);
        assertEquals(1, h.trades().size());
        assertEquals(0, h.reviews());
    }

    @Test public void priceFallsBackToTheThirtyTwoBitVarpAndWaitsForItsPrice() throws Exception
    {
        var h = new Harness();
        h.settlePolls(5);
        long gross = 1_700_000_000L;
        // The item shows before any price: the sale waits pending its price.
        h.varpInts.put(net.runelite.api.gameval.VarPlayerID.GE_ITEMSINK_OBJ_0 + 12, BOW);
        h.poll();
        assertTrue(h.records(6).isEmpty());
        // Then the 32-bit price arrives while the 64-bit varp still reads zero: the fallback books.
        h.varpInts.put(net.runelite.api.gameval.VarPlayerID.GE_ITEMSINK_PRICE_0 + 12, (int) gross);
        h.poll();
        assertEquals(1, h.records(6).size());
        assertEquals(gross, h.records(6).get(0).spentGp);
        h.collect(gross);
        assertEquals(1, h.trades().size());
        assertEquals(-TAX, h.engine.metrics(h.tickAt + 20_000).net);
        assertEquals(0, h.reviews());
    }

    private static void inventoryRemoveBow(Harness h)
    {
        h.inventory.merge(BOW, -1L, Long::sum);
        h.settle(h.tickAt + 1);
    }
}
