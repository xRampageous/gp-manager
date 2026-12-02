package com.gpmanager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static net.runelite.api.GrandExchangeOfferState.EMPTY;
import static net.runelite.api.GrandExchangeOfferState.SELLING;
import static net.runelite.api.GrandExchangeOfferState.SOLD;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Owner 2026-11-14: a confirmed Hardcore Worlds GE sale pays no tax, frozen per offer from the
 * world the offer was observed on. A legacy/unbound offer keeps the pre-existing rule and can only
 * be bound by a matching live offer or collection; the current world never rewrites saved history.
 * Acquired items keep their captured estimate: only the tracked share realizes on a sale.
 */
public class HardcoreWorldGeTaxTest
{
    static final int COINS = ItemID.COINS, RUNE = ItemID.NATURERUNE, CHICKEN = ItemID.COOKED_CHICKEN;
    static final long T0 = 1_000_000_000_000L, END = T0 + 3_600_000L;

    static
    {
        JsonCodec.bind(new com.google.gson.Gson());
    }

    // ── acquisition + settlement ──────────────────────────────────────────────────────────────

    @Test
    public void fullyTrackedHardcoreSaleCountsTheAcquisitionAndItsSettlementOnly()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 1L, 100_000L);
        String acquisition = h.lastId();
        h.sell(0, RUNE, 1L, 160_000, 160_000L);
        h.collect(160_000L);

        assertEquals("acquisition + only the settlement delta", 160_000L, h.net());
        assertEquals(0, h.reviews());
        Transaction settlement = h.settlement(0);
        assertEquals(60_000L, h.sum(settlement));
        assertEquals(160_000L, h.flowValue(settlement, COINS));
        assertEquals("the acquisition receipt keeps its price",
            100_000L, h.flowValue(h.transaction(acquisition), RUNE));
        assertEquals(0L, h.record(0).settledTaxGp);
        assertEquals(0L, h.row(0).taxGp);
        assertEquals(60_000L, h.row(0).realizedResultGp);
    }

    @Test
    public void aLowerHardcoreSaleRealizesItsActualShortfall()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 1L, 100_000L);
        h.sell(0, RUNE, 1L, 80_000, 80_000L);
        h.collect(80_000L);

        assertEquals(80_000L, h.net());
        assertEquals(-20_000L, h.sum(h.settlement(0)));
        assertEquals(0, h.reviews());
    }

    @Test
    public void partialHardcoreSalesReconcileOnlyTheirTrackedShareOnce()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 10L, 100_000L);
        h.place(0, RUNE, 10L, 10_000);
        h.fill(0, RUNE, 10L, 4L, 10_000, 40_000L);
        h.collect(40_000L);
        h.fill(0, RUNE, 10L, 10L, 10_000, 130_000L);
        h.collect(90_000L);

        assertEquals("40,000 back, then 90,000 - 60,000", 130_000L, h.net());
        assertEquals(2, h.settlements());
        assertEquals(0, h.reviews());
        assertEquals(0L, h.record(0).reservedQty());
        assertEquals(0L, h.record(0).reservedBasis());
    }

    @Test
    public void knownPartialAndUnknownHardcoreBasisFollowTheExistingPaths()
    {
        H known = new H(Valuation.Economy.HARDCORE);
        known.gain(RUNE, 1L, 100_000L);
        known.sell(0, RUNE, 1L, 100_000, 100_000L);
        known.collect(100_000L);
        assertEquals(100_000L, known.net());

        H partial = new H(Valuation.Economy.HARDCORE);
        partial.gain(RUNE, 4L, 40_000L);
        partial.sell(0, RUNE, 10L, 100_000, 100_000L);
        partial.collect(100_000L);
        assertEquals("only the four tracked units realize", 40_000L, partial.net());
        assertEquals(0, partial.reviews());

        H unknown = new H(Valuation.Economy.HARDCORE);
        unknown.sell(0, RUNE, 1L, 100_000, 100_000L);
        unknown.collect(100_000L);
        assertEquals("unknown basis is never invented profit or cost", 0L, unknown.net());
        assertFalse(unknown.settlement(0).counts());
        assertFalse(unknown.row(0).costOnly);
        assertEquals(0, unknown.reviews());
    }

    // ── tax rule boundaries ───────────────────────────────────────────────────────────────────

    @Test
    public void aThousandGrossPaysNoHardcoreTaxAndStillPaysNormalTax()
    {
        for (Valuation.Economy economy : new Valuation.Economy[] {
            Valuation.Economy.HARDCORE, Valuation.Economy.NORMAL})
        {
            H h = new H(economy);
            h.gain(RUNE, 1L, 1_000L);
            h.sell(0, RUNE, 1L, 1_000, 1_000L);
            h.collect(economy == Valuation.Economy.HARDCORE ? 1_000L : 980L);
            assertEquals(economy.name(), economy == Valuation.Economy.HARDCORE ? 1_000L : 980L,
                h.flowValue(h.settlement(0), COINS));
            assertEquals(economy.name(), economy == Valuation.Economy.HARDCORE ? 0L : 20L,
                h.record(0).settledTaxGp);
            assertEquals(economy.name(), economy == Valuation.Economy.HARDCORE ? 0L : -20L,
                h.sum(h.settlement(0)));
        }
    }

    @Test
    public void boundaryPricesExemptionsAndTheCapKeepHardcoreCashWhole()
    {
        long[][] cases = {{49L, 0L}, {50L, 1L}, {51L, 1L}, {300_000_000L, 5_000_000L}};
        for (long[] item : cases)
        {
            long gross = item[0], normalTax = item[1];
            H hardcore = new H(Valuation.Economy.HARDCORE);
            hardcore.sell(0, RUNE, 1L, (int) gross, gross);
            hardcore.collect(gross);
            assertEquals("Hardcore " + gross, gross, hardcore.flowValue(hardcore.settlement(0), COINS));

            H normal = new H(Valuation.Economy.NORMAL);
            normal.sell(0, RUNE, 1L, (int) gross, gross);
            normal.collect(gross - normalTax);
            assertEquals("normal " + gross, gross - normalTax,
                normal.flowValue(normal.settlement(0), COINS));
        }

        for (Valuation.Economy economy : new Valuation.Economy[] {
            Valuation.Economy.HARDCORE, Valuation.Economy.NORMAL})
        {
            H h = new H(economy);
            h.sell(0, CHICKEN, 1L, 1_000, 1_000L);
            h.collect(1_000L);
            assertEquals("an exempt item pays nothing anywhere", 1_000L,
                h.flowValue(h.settlement(0), COINS));
        }
    }

    @Test
    public void mixedPriceHardcoreFillsPayNoTaxWithoutAUniformPrice()
    {
        H hardcore = new H(Valuation.Economy.HARDCORE);
        hardcore.sell(0, RUNE, 25L, 140, 3_513L);
        hardcore.collect(3_513L);
        assertEquals(3_513L, hardcore.flowValue(hardcore.settlement(0), COINS));
        assertEquals(0L, hardcore.row(0).taxGp);

        H normal = new H(Valuation.Economy.NORMAL);
        normal.sell(0, RUNE, 25L, 140, 3_513L);
        normal.collect(3_463L);
        assertEquals(3_463L, normal.flowValue(normal.settlement(0), COINS));
        assertEquals(50L, normal.row(0).taxGp);
    }

    @Test
    public void collectAllOfTwoHardcoreSalesSettlesBothExactly()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.sell(0, RUNE, 10L, 210, 2_100L);
        h.sell(1, RUNE, 10L, 210, 2_100L);
        h.clear(0);
        h.clear(1);
        h.collect(4_200L);

        assertEquals(10L, h.record(0).settledQty);
        assertEquals(10L, h.record(1).settledQty);
        assertEquals(0, h.reviews());
    }

    // ── collection paths ─────────────────────────────────────────────────────────────────────

    @Test
    public void hardcoreCollectionBoxCashMatchesItsExactProceeds()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.sell(0, RUNE, 10L, 210, 2_100L);
        h.sell(1, RUNE, 10L, 210, 2_100L);
        h.engine.noteGeCollect(h.now + 1L);
        h.box(0, 2_100L);
        h.engine.noteGeCollect(h.now + 2L);
        h.box(0, 0L);
        h.collect(2_100L);

        assertEquals("the boxed slot's exact proceeds settle", 10L, h.record(0).settledQty);
        assertEquals(0L, h.record(1).settledQty);
        assertEquals(0, h.reviews());
    }

    @Test
    public void hardcoreSalesCollectedToTheBankKeepFullProceeds()
    {
        for (Valuation.Economy economy : new Valuation.Economy[] {
            Valuation.Economy.HARDCORE, Valuation.Economy.NORMAL})
        {
            H h = new H(economy);
            h.sell(0, RUNE, 1L, 1_000, 1_000L);
            h.bank(0);
            boolean hardcore = economy == Valuation.Economy.HARDCORE;
            assertEquals(economy.name(), hardcore ? 1_000L : 980L, h.record(0).settledCashGp);
            assertEquals(economy.name(), hardcore ? 0L : 20L, h.record(0).settledTaxGp);
            assertEquals(economy.name(), hardcore ? 0L : -20L, h.net());
            assertEquals(0, h.reviews());
        }
    }

    @Test
    public void aHardcoreCancellationReturnsUnsoldStockWithNoTax()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.place(0, RUNE, 40L, 140);
        h.fill(0, RUNE, 40L, 10L, 140, 1_400L);
        h.offer(0, GrandExchangeOfferState.CANCELLED_SELL, RUNE, 40, 10, 140, 1_400);
        h.bank(0);

        assertEquals(1_400L, h.record(0).settledCashGp);
        assertEquals(0L, h.record(0).settledTaxGp);
        assertEquals(0, h.reviews());
        assertEquals("the unsold 30 returned to ownership", 30L, h.record(0).returnedQty);
        assertEquals(0L, h.record(0).heldQty());
    }

    @Test
    public void hardcoreBuyRefundsStayNeutralAndDuplicateCallbacksBookNothing()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.offer(0, GrandExchangeOfferState.BUYING, RUNE, 10, 0, 100, 0);
        h.inventory.merge(COINS, -1_000L, Long::sum);
        h.settle();
        h.offer(0, GrandExchangeOfferState.BOUGHT, RUNE, 10, 10, 100, 900);
        h.inventory.merge(COINS, 100L, Long::sum);
        h.inventory.put(RUNE, 10L);
        h.settle();

        assertEquals("buying and its refund are neutral", 0L, h.net());
        h.offer(0, GrandExchangeOfferState.BOUGHT, RUNE, 10, 10, 100, 900);
        h.settle();
        assertEquals(0, h.reviews());
        assertEquals("a repeated terminal snapshot books nothing", 0L, h.net());
    }

    // ── persistence and identity ─────────────────────────────────────────────────────────────

    @Test
    public void restartBeforeCollectionKeepsTheFrozenHardcoreIdentity()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 1L, 100_000L);
        h.sell(0, RUNE, 1L, 160_000, 160_000L);
        SavedState state = h.engine.savedState();
        assertEquals(Valuation.Economy.HARDCORE, state.geCustody().get(0).economy);

        H restored = H.restored(state, h.now + 10_000L, Map.of(COINS, 1_000_000L));
        restored.seed(0, SOLD, RUNE, 1, 1, 160_000, 160_000);
        restored.collect(160_000L);

        assertEquals(160_000L, restored.net());
        assertEquals(160_000L, restored.flowValue(restored.settlement(0), COINS));
        assertEquals(0, restored.reviews());
    }

    @Test
    public void aLegacyPendingSaleBindsOnlyFromAMatchingConfirmedOffer()
    {
        H legacy = new H(Valuation.Economy.HARDCORE);
        legacy.legacySell(0, RUNE, 1L, 160_000, 160_000L);
        SavedState state = legacy.engine.savedState();
        assertNull(state.geCustody().get(0).economy);

        H unmatched = H.restored(state, legacy.now + 10_000L, Map.of(COINS, 1_000_000L));
        unmatched.seed(0, SOLD, RUNE, 1, 1, 160_000, 160_000, Valuation.Economy.UNKNOWN);
        assertNull("an unknown world never binds the legacy lifecycle",
            unmatched.engine.exchange.records().get(0).economy);

        H bound = H.restored(state, legacy.now + 20_000L, Map.of(COINS, 1_000_000L));
        bound.seed(0, SOLD, RUNE, 1, 1, 160_000, 160_000);
        assertEquals(Valuation.Economy.HARDCORE, bound.engine.exchange.records().get(0).economy);
        bound.collect(160_000L);
        assertEquals("the remaining execution settles at zero tax", 160_000L,
            bound.flowValue(bound.settlement(0), COINS));
        assertEquals(0L, bound.record(0).settledTaxGp);
    }

    @Test
    public void aLegacyPartiallySettledHardcoreSaleKeepsBookedTaxAndSettlesTheRestAtZero()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.legacyPlace(0, RUNE, 10L, 10_000);
        h.legacyFill(0, RUNE, 10L, 4L, 10_000, 40_000L);
        h.collect(39_200L);
        Transaction first = h.settlement(0);
        String firstJson = JsonCodec.gson().toJson(first);
        assertEquals(800L, h.record(0).settledTaxGp);

        H restored = H.restored(h.engine.savedState(), h.now + 10_000L, Map.of(COINS, 1_000_000L));
        restored.seed(0, SELLING, RUNE, 10, 4, 10_000, 40_000);
        restored.fill(0, RUNE, 10L, 10L, 10_000, 100_000L);
        restored.collect(60_000L);

        assertEquals("the already-booked portion is untouched", firstJson,
            JsonCodec.gson().toJson(restored.transaction(first.id())));
        assertEquals(60_000L, restored.flowValue(restored.settlement(0), COINS));
        assertEquals("only the remaining execution is tax-free",
            800L, restored.record(0).settledTaxGp);
    }

    @Test
    public void aConflictingOrUnknownWorldNeverRewritesASavedIdentity()
    {
        H hardcore = new H(Valuation.Economy.HARDCORE);
        hardcore.sell(0, RUNE, 1L, 1_000, 1_000L);
        SavedState hardcoreState = hardcore.engine.savedState();

        H onNormal = H.restored(hardcoreState, hardcore.now + 10_000L, Map.of(COINS, 1_000_000L));
        onNormal.seed(0, SOLD, RUNE, 1, 1, 1_000, 1_000, Valuation.Economy.NORMAL);
        assertEquals(Valuation.Economy.HARDCORE, onNormal.engine.exchange.records().get(0).economy);
        onNormal.collect(1_000L);
        assertEquals("a saved Hardcore sale keeps its zero tax", 1_000L,
            onNormal.flowValue(onNormal.settlement(0), COINS));

        H normal = new H(Valuation.Economy.NORMAL);
        normal.sell(0, RUNE, 1L, 1_000, 1_000L);
        SavedState normalState = normal.engine.savedState();
        H onHardcore = H.restored(normalState, normal.now + 10_000L, Map.of(COINS, 1_000_000L));
        onHardcore.seed(0, SOLD, RUNE, 1, 1, 1_000, 1_000, Valuation.Economy.HARDCORE);
        assertEquals(Valuation.Economy.NORMAL, onHardcore.engine.exchange.records().get(0).economy);
        onHardcore.collect(980L);
        assertEquals("a saved normal sale keeps its tax", 980L,
            onHardcore.flowValue(onHardcore.settlement(0), COINS));
        assertEquals(20L, onHardcore.record(0).settledTaxGp);

        H unknown = H.restored(H.aLegacyPending(), hardcore.now + 30_000L,
            Map.of(COINS, 1_000_000L));
        unknown.seed(0, SOLD, RUNE, 1, 1, 1_000, 1_000, Valuation.Economy.UNKNOWN);
        assertNull(unknown.engine.exchange.records().get(0).economy);
    }

    @Test
    public void slotReuseTakesTheNewWorldEconomy()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.sell(0, RUNE, 1L, 1_000, 1_000L);
        h.collect(1_000L);
        assertEquals(GeOffer.Stage.CLOSED, h.record(0).stage);
        h.clear(0);
        h.settle();

        h.economy = Valuation.Economy.NORMAL;
        h.sell(0, RUNE, 1L, 1_000, 1_000L);
        h.collect(980L);
        GeOffer reused = h.record(0);
        assertEquals(Valuation.Economy.NORMAL, reused.economy);
        assertEquals(20L, reused.settledTaxGp);
    }

    @Test
    public void copiesAdoptionAndJsonKeepOnlyConfirmedEconomies()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.sell(0, RUNE, 1L, 1_000, 1_000L);
        SavedState state = h.engine.savedState();
        assertEquals(110, state.schemaVersion);

        SavedState copy = SaveCopies.copy(state);
        assertEquals(Valuation.Economy.HARDCORE, copy.geCustody().get(0).economy);
        GeCustodyLedger adopted = new GeCustodyLedger();
        adopted.adoptFrom(h.engine.exchange);
        assertEquals(Valuation.Economy.HARDCORE, adopted.records().get(0).economy);

        String json = JsonCodec.gson().toJson(state.geCustody().get(0));
        assertTrue(json.contains("\"economy\":\"HARDCORE\""));
        assertEquals(Valuation.Economy.HARDCORE,
            JsonCodec.gson().fromJson(json, GeOffer.class).economy);
        GeOffer unknown = JsonCodec.gson().fromJson(json.replace("HARDCORE", "UNKNOWN"), GeOffer.class);
        unknown.sanitize();
        assertNull(unknown.economy);
        GeOffer absent = JsonCodec.gson().fromJson(
            json.replaceAll("\"economy\":\"HARDCORE\",?", ""), GeOffer.class);
        absent.sanitize();
        assertNull("a missing field is legacy, not inferred normal", absent.economy);
    }

    @Test
    public void aNormalWorldBatchKeepsItsExistingTaxBehavior()
    {
        H h = new H(Valuation.Economy.NORMAL);
        h.gain(RUNE, 40L, 5_480L);
        h.sell(0, RUNE, 40L, 140, 5_600L);
        h.collect(5_520L);

        assertEquals("40 x 2 gp tax, per item", 80L, h.record(0).settledTaxGp);
        assertEquals(5_520L, h.flowValue(h.settlement(0), COINS));
        assertEquals(5_480L + (5_520L - 5_480L), h.net());
        assertEquals(80L, h.row(0).taxGp);
    }

    @Test
    public void aHardcoreSaleWithNoCollectClickSettlesOnlyAtItsExactExecution()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 1L, 100_000L);
        h.sell(0, RUNE, 1L, 160_000, 160_000L);
        h.coins(160_000L);

        assertEquals(160_000L, h.net());
        assertEquals(160_000L, h.record(0).settledCashGp);
        assertEquals(0L, h.record(0).settledTaxGp);
        assertEquals(0, h.reviews());
    }

    @Test
    public void aMixedEconomyBatchWithoutACollectClickFailsClosed()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.sell(0, RUNE, 1L, 1_000, 1_000L);
        h.economy = Valuation.Economy.NORMAL;
        h.sell(1, RUNE, 1L, 1_000, 1_000L);
        // 1,960 would fit the old 2% window; a Hardcore candidate requires exact execution.
        h.coins(1_960L);

        assertEquals(0L, h.record(0).settledQty);
        assertEquals(0L, h.record(1).settledQty);
        assertTrue(h.record(0).settlementId.isEmpty());
        assertEquals(0L, h.record(0).settledTaxGp);
    }

    @Test
    public void aLegacyPendingSaleNeverInheritsAReusedSlotsEconomy()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.legacySell(0, RUNE, 1L, 1_000, 1_000L);
        h.legacyClear(0);
        GeOffer pending = h.record(0);
        assertNull(pending.economy);
        assertTrue(pending.cleared && pending.isTerminal());

        h.economy = Valuation.Economy.HARDCORE;
        h.place(0, RUNE, 1L, 2_000);
        assertNull("a different offer never freezes its world on the legacy sale", pending.economy);

        h.coins(1_000L);
        assertEquals("the legacy 2% rule still applies", 20L, pending.settledTaxGp);
    }

    @Test
    public void recentLedgerMarketAndHudAgreeWithTheCanonicalBooking()
    {
        H h = new H(Valuation.Economy.HARDCORE);
        h.gain(RUNE, 1L, 100_000L);
        h.sell(0, RUNE, 1L, 160_000, 160_000L);
        h.collect(160_000L);

        LiveSnapshot live = LiveSnapshot.capture(h.engine, h.now, LiveContext.NONE);
        assertEquals(160_000L, live.net);
        assertEquals(160_000L, LedgerData.capture(h.engine, h.now, LedgerData.Entry.current()).net);
        assertEquals(60_000L, h.row(0).realizedResultGp);
        assertTrue("the settlement appears once in Recent",
            live.recent.stream().anyMatch(row -> row.net() == 60_000L));
        HudFrame frame = new HudBuilder(new GpManagerConfig() {}, null)
            .update(live, flow -> true, h.now);
        assertEquals(Fmt.signed(live.net), frame.net);
    }

    // ── harness ───────────────────────────────────────────────────────────────────────────────

    private static final class H
    {
        final Engine engine;
        final OfferSlots slots = new OfferSlots();
        final Map<Integer, Long> inventory = new HashMap<>();
        Valuation.Economy economy;
        long now = T0;

        H(Valuation.Economy economy)
        {
            this(economy, true);
        }

        H(Valuation.Economy economy, boolean start)
        {
            this.economy = economy;
            engine = new Engine(deltas ->
            {
                List<Flow> flows = new ArrayList<>();
                deltas.forEach((id, quantity) -> flows.add(new Flow(id,
                    id == COINS ? "Coins" : name(id), quantity, id == COINS ? 1 : 100,
                    quantity * (id == COINS ? 1 : 100),
                    id == COINS ? PriceSource.FACE_VALUE : PriceSource.GRAND_EXCHANGE)));
                return flows;
            }, new TransactionClassifier(), new GpManagerConfig()
            {
                @Override public int stabilizationTicks()
                {
                    return 0;
                }
            });
            if (start)
            {
                engine.startCustom("Trading", now);
                inventory.put(COINS, 1_000_000L);
                engine.setBaseline(new Snapshot(inventory));
            }
        }

        static H restored(SavedState state, long at, Map<Integer, Long> inventory)
        {
            H h = new H(Valuation.Economy.HARDCORE, false);
            h.inventory.putAll(inventory);
            h.now = at;
            h.engine.restore(state, at);
            h.engine.resume(at, PauseReason.IDLE, PauseReason.RECOVERY);
            h.engine.setBaseline(new Snapshot(h.inventory));
            for (int index = 0; index < 20 && EngineProbe.isBaselinePriming(h.engine); index++)
                h.engine.processIfDirty(new Snapshot(h.inventory), at + index * 600L, null);
            return h;
        }

        static SavedState aLegacyPending()
        {
            H legacy = new H(Valuation.Economy.HARDCORE);
            legacy.legacySell(0, RUNE, 1L, 1_000, 1_000L);
            return legacy.engine.savedState();
        }

        void gain(int item, long quantity, long value)
        {
            engine.session().addTransaction(new Transaction(now - 10_000L,
                TransactionType.GAIN, Context.GENERIC, "", "Loot", true,
                Collections.singletonList(new Flow(item, name(item), quantity,
                    (int) (value / quantity), value, PriceSource.GRAND_EXCHANGE)),
                Confidence.CONFIRMED, "", null), 500, false);
        }

        void offer(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent)
        {
            now += 600L;
            OfferSlots.Slot snapshot = new OfferSlots.Slot(slot, state, item, total, traded,
                price, spent);
            snapshot.economy = economy;
            slots.observe(snapshot)
                .ifPresent(transition -> engine.noteGeOffer(transition,
                    transition.current.item == 0 ? "" : name(transition.current.item), now));
        }

        void legacyOffer(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent)
        {
            now += 600L;
            slots.observe(new OfferSlots.Slot(slot, state, item, total, traded, price, spent))
                .ifPresent(transition -> engine.noteGeOffer(transition, name(item), now));
        }

        void place(int slot, int item, long quantity, int price)
        {
            inventory.put(item, quantity);
            engine.setBaseline(new Snapshot(inventory));
            offer(slot, SELLING, item, (int) quantity, 0, price, 0);
            inventory.put(item, 0L);
            settle();
        }

        void legacyPlace(int slot, int item, long quantity, int price)
        {
            inventory.put(item, quantity);
            engine.setBaseline(new Snapshot(inventory));
            legacyOffer(slot, SELLING, item, (int) quantity, 0, price, 0);
            inventory.put(item, 0L);
            settle();
        }

        void fill(int slot, int item, long quantity, long traded, int price, long spent)
        {
            offer(slot, traded == quantity ? SOLD : SELLING, item, (int) quantity, (int) traded,
                price, (int) spent);
        }

        void legacyFill(int slot, int item, long quantity, long traded, int price, long spent)
        {
            legacyOffer(slot, traded == quantity ? SOLD : SELLING, item, (int) quantity, (int) traded,
                price, (int) spent);
        }

        void sell(int slot, int item, long quantity, int price, long spent)
        {
            place(slot, item, quantity, price);
            fill(slot, item, quantity, quantity, price, spent);
        }

        void legacySell(int slot, int item, long quantity, int price, long spent)
        {
            legacyPlace(slot, item, quantity, price);
            legacyFill(slot, item, quantity, quantity, price, spent);
        }

        void clear(int slot)
        {
            offer(slot, EMPTY, 0, 0, 0, 0, 0);
        }

        void legacyClear(int slot)
        {
            legacyOffer(slot, EMPTY, 0, 0, 0, 0, 0);
        }

        void collect(long cash)
        {
            engine.noteGeCollect(now + 100L);
            inventory.merge(COINS, cash, Long::sum);
            settle();
        }

        /** Coins arrive without a Collect click: only the no-Collect bounds may claim them. */
        void coins(long cash)
        {
            inventory.merge(COINS, cash, Long::sum);
            settle();
        }

        void box(int slot, long cash)
        {
            engine.noteGeBox(slot, cash == 0 ? new Item[0]
                : new Item[] {new Item(COINS, (int) cash)}, IntUnaryOperator.identity(), now + 1L);
        }

        void bank(int slot)
        {
            offer(slot, EMPTY, 0, 0, 0, 0, 0);
            now += GeCustodyLedger.BANK_COLLECT_MILLIS + 1_000L;
            engine.tickGe(now);
        }

        void seed(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent)
        {
            seed(slot, state, item, total, traded, price, spent, economy);
        }

        void seed(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent, Valuation.Economy world)
        {
            OfferSlots.Slot snapshot = new OfferSlots.Slot(slot, state, item, total, traded,
                price, spent);
            snapshot.economy = world;
            slots.beginSeed();
            slots.observe(snapshot);
            slots.finishSeed();
            engine.seedGeSlots(Map.of(slot, snapshot), now, id -> "");
        }

        void settle()
        {
            now += 600L;
            engine.markDirty();
            Snapshot snapshot = new Snapshot(new HashMap<>(inventory));
            for (int index = 0; index < 3; index++)
            {
                engine.processIfDirty(snapshot, now, null);
                now += 600L;
            }
        }

        long net()
        {
            return engine.metrics(END).net;
        }

        int reviews()
        {
            int count = 0;
            for (Transaction transaction : engine.session().transactions())
                if (ReviewRules.needsReview(transaction))
                    count++;
            return count;
        }

        int settlements()
        {
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (GeOffer record : engine.exchange.records())
                ids.addAll(java.util.Arrays.asList((record.settlementId + record.earlierSettlements)
                    .split(" ")));
            int count = 0;
            for (Transaction transaction : engine.session().transactions())
                if (ids.contains(transaction.id()))
                    count++;
            return count;
        }

        GeOffer record(int slot)
        {
            GeOffer found = null;
            for (GeOffer candidate : engine.exchange.records())
                if (candidate.slot == slot && (found == null
                    || candidate.placedAtEpochMillis >= found.placedAtEpochMillis))
                    found = candidate;
            if (found == null)
                throw new AssertionError("no offer in slot " + slot);
            return found;
        }

        MarketRows.Row row(int slot)
        {
            MarketRows.Row found = null;
            for (MarketRows.Row candidate : engine.marketRows())
                if (candidate.itemId == RUNE && (found == null
                    || candidate.timestampEpochMillis >= found.timestampEpochMillis))
                    found = candidate;
            if (found == null)
                throw new AssertionError("no market row");
            return found;
        }

        Transaction settlement(int slot)
        {
            return transaction(record(slot).settlementId);
        }

        Transaction transaction(String id)
        {
            Transaction transaction = engine.session().lookup(id);
            assertNotNull("missing receipt " + id, transaction);
            return transaction;
        }

        String lastId()
        {
            List<Transaction> rows = engine.session().transactions();
            return rows.get(rows.size() - 1).id();
        }

        long sum(Transaction transaction)
        {
            long total = 0L;
            for (Flow flow : transaction.flows())
                total += flow.value;
            return total;
        }

        long flowValue(Transaction transaction, int item)
        {
            for (Flow flow : transaction.flows())
                if (flow.item == item)
                    return flow.value;
            return 0L;
        }
    }

    static String name(int item)
    {
        return item == COINS ? "Coins" : item == CHICKEN ? "Cooked chicken" : "Item " + item;
    }
}
