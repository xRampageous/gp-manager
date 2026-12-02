package com.gpmanager;

import com.gpmanager.GpManagerConfig.Retention;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static net.runelite.api.GrandExchangeOfferState.SELLING;
import static net.runelite.api.GrandExchangeOfferState.SOLD;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * PR1-PRE-R5C.2C.6A.1B: an unknown-basis GE sale whose ACTUAL tax is proven contributes exactly
 * that tax to Net (a Market cost) while its Result stays unknown. Exempt, unproven, pre-change and
 * corrected sales keep their existing automatic contribution, and every correction replaces the
 * tax instead of stacking on it.
 */
public class GeUnknownBasisTaxNetTest
{
    private static final int COINS = ItemID.COINS;
    private static final int VIAL = ItemID.VIAL_BLOOD;
    private static final int AMETHYST_ARROW = ItemID.AMETHYST_ARROW;
    private static final int CHICKEN = ItemID.COOKED_CHICKEN;
    private static final int RUNE = ItemID.NATURERUNE;
    private static final int CHAOS = ItemID.CHAOSRUNE;
    private static final long T0 = 1_000_000_000_000L;

    static
    {
        JsonCodec.bind(new com.google.gson.Gson());
    }

    // ── the fixtures ───────────────────────────────────────────────────────────────────────────

    @Test
    public void unknownBasisProvenTaxBooksExactlyTheTaxAndStaysUnknown()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);

        MarketRows.Row row = market.row(VIAL);
        assertEquals(4L, row.settledQty);
        assertEquals("Received is the actual after-tax cash", 33_128L, row.cashGp);
        assertEquals(33_804L, MarketFacts.realizedGrossGp(MarketFacts.record(market.engine, row)));
        assertEquals(-676L, row.adjustGp);
        assertEquals(676L, row.taxGp);
        assertEquals(8_282L, row.eachGp);
        assertEquals(MarketRows.Coverage.FULLY_UNKNOWN, row.coverage);
        assertEquals("coverage is genuinely unknown", 0L, MarketFacts.trackedQtyConsumed(MarketFacts.record(market.engine, row)));
        assertTrue("the booked state is KNOWN_COST_ONLY", row.costOnly);
        assertTrue(row.resultKnown);
        assertEquals("the booked Net contribution is exactly -tax", -676L, row.realizedResultGp);

        Transaction settlement = market.transaction(row.settlementId);
        assertNotNull(settlement);
        assertTrue("one counted MARKET settlement", settlement.counts());
        assertEquals(TransactionType.TRADE, settlement.type());
        assertEquals(Correction.AUTO, settlement.correction());
        assertEquals("automatic Net is exactly -accepted tax", -676L, settlement.net());
        assertEquals(-33_804L, flow(settlement, VIAL));
        assertEquals(33_128L, flow(settlement, COINS));
        assertNoSyntheticTaxFlow(settlement);

        assertEquals("exactly one counted settlement exists", 1, market.counted());
        assertEquals("the tax lands in the Market result", -676L,
            Accounting.marketFold(market.transactions()).net());
        assertEquals("Live/grind Net reads the same booked transaction", -676L, market.net());
        assertEquals("the row shows the collected cash", 33_128L, row.cashGp);
    }

    @Test
    public void exemptUnknownSaleStaysNetZeroWithoutATax()
    {
        Market market = new Market();
        market.prices.put(CHICKEN, 66L);
        market.sellUnknown(0, CHICKEN, 5L, 69, 315, 315);

        MarketRows.Row row = market.row(CHICKEN);
        assertEquals(MarketRows.Coverage.FULLY_UNKNOWN, row.coverage);
        assertEquals("an exempt item never proves a tax", 0L, row.taxGp);
        assertFalse(row.costOnly);
        assertEquals(0L, row.realizedResultGp);
        assertEquals(0L, market.net());
        assertEquals("an exempt sale stays uncounted", 0, market.counted());
    }

    @Test
    public void knownBasisSaleCountsTheResultWithoutASecondTax()
    {
        Market market = new Market();
        market.prices.put(RUNE, 420L);
        gain(market.engine, RUNE, 13L, 5_000L, market.now - 60_000L);
        market.sellUnknown(0, RUNE, 13L, 420, 5_460, 5_356);

        MarketRows.Row row = market.row(RUNE);
        assertEquals(MarketRows.Coverage.FULLY_KNOWN, row.coverage);
        assertEquals(104L, row.taxGp);
        assertEquals(5_000L, row.basisUsed);
        assertEquals("Result = after-tax Received - proven basis", 356L, row.realizedResultGp);
        assertFalse("a full result is never KNOWN_COST_ONLY", row.costOnly);
        assertEquals("Net = Result; no separate tax contribution", 356L,
            Accounting.marketFold(market.transactions()).net());
        assertEquals("the earlier counted gain plus the sale Result", 5_356L, market.net());
        assertNoSyntheticTaxFlow(market.transaction(row.settlementId));
    }

    @Test
    public void exemptAndKnownBasisFlowsAreUnchangedSoTheirPreviewsStayIdentical()
    {
        Market exempt = new Market();
        exempt.prices.put(CHICKEN, 66L);
        exempt.sellUnknown(0, CHICKEN, 5L, 69, 315, 315);
        Transaction exemptSettlement =
            exempt.transaction(exempt.row(CHICKEN).settlementId);
        assertEquals("the exempt booking keeps the frozen-reference flow exactly", -330L,
            flow(exemptSettlement, CHICKEN));
        assertEquals(315L, flow(exemptSettlement, COINS));
        assertFalse(exemptSettlement.counts());
        assertEquals(0L, FixtureReads.netUnder(exemptSettlement, Correction.AUTO));

        Market known = new Market();
        known.prices.put(RUNE, 420L);
        gain(known.engine, RUNE, 13L, 5_000L, known.now - 60_000L);
        known.sellUnknown(0, RUNE, 13L, 420, 5_460, 5_356);
        Transaction knownSettlement = known.transaction(known.row(RUNE).settlementId);
        assertEquals("the known-basis booking keeps its consumed-basis flow exactly", -5_000L,
            flow(knownSettlement, RUNE));
        assertEquals(5_356L, flow(knownSettlement, COINS));
        assertTrue(knownSettlement.counts());
        assertEquals(356L, FixtureReads.netUnder(knownSettlement, Correction.AUTO));
    }

    @Test
    public void agingMarketSettlementKeepsItsTypedLegsOutOfOrdinaryCategories()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);
        Transaction settlement = market.transaction(market.row(VIAL).settlementId);
        Session session = market.engine.session();

        // Retention folds the older ordinary row and keeps the Market settlement's detail.
        Transaction evicted = Tx.of(settlement.timestamp - 1L, TransactionType.LOOT, Context.LOOT,
            "evicted", true, Collections.singletonList(new Flow(995, "Coins", 0L, 1, 0L)));
        session.addTransaction(evicted, 1, false);
        assertEquals(1, session.compactBefore(settlement.timestamp, null));
        assertNull("the ordinary row is the one folded", session.lookup(evicted.id()));
        assertNotNull("a settlement keeps its detail at retention",
            session.lookup(settlement.id()));

        Transaction overdue = Tx.of(settlement.timestamp - 2L, TransactionType.LOOT, Context.LOOT,
            "overdue", true, Collections.singletonList(new Flow(995, "Coins", 3L, 1, 3L)));
        session.addTransaction(overdue, 10, false);
        assertEquals(1, FixtureReads.compactOlderThan(market.engine, 1,
            settlement.timestamp + 86_400_001L));
        assertNull("an ordinary overdue row still folds", session.lookup(overdue.id()));
        assertNotNull("the settlement survives retention", session.lookup(settlement.id()));

        Metrics metrics = session.metrics(market.now + 1_000L);
        Accounting.MarketFold fold = Accounting.marketFold(session.transactions());
        assertEquals("only the ordinary 3 gp is a visible gain", 3L,
            LiveSnapshot.visibleGains(metrics, fold));
        assertEquals("no part of the sale is an ordinary cost", 0L,
            LiveSnapshot.visibleCosts(metrics, fold));
        assertEquals("the sale stays whole in Market", -676L, fold.net());
    }

    @Test
    public void amethystArrowFixtureCountsItsTaxOnce()
    {
        Market market = new Market();
        market.prices.put(AMETHYST_ARROW, 137L);
        market.sellUnknown(0, AMETHYST_ARROW, 110L, 137, 15_070, 14_850);

        MarketRows.Row row = market.row(AMETHYST_ARROW);
        assertEquals(220L, row.taxGp);
        assertEquals(135L, row.eachGp);
        assertTrue(row.costOnly);
        assertEquals(-220L, row.realizedResultGp);
        assertEquals(-220L, market.net());
        assertEquals(1, market.counted());
    }

    // ── corrections and undo ───────────────────────────────────────────────────────────────────

    @Test
    public void correctPreviewsKeepTheFormulaWithOnlyTheAllowedFlowDifference()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);
        Transaction settlement = market.transaction(market.row(VIAL).settlementId);

        // The 804fa72 shape: an uncounted unknown-basis sale with the item flow at the frozen
        // reference (4 x 8,536) and the same observed Received cash.
        Transaction before = new Transaction(market.now - 1_000L,
            TransactionType.TRADE, Context.MARKET, "Grand Exchange", "Market", false,
            java.util.Arrays.asList(
                new Flow(VIAL, name(VIAL), -4L, 8_536, -34_144L, PriceSource.GRAND_EXCHANGE),
                new Flow(COINS, "Coins", 33_128L, 1, 33_128L, PriceSource.FACE_VALUE)),
            Confidence.CONFIRMED, "", null);

        assertEquals("804fa72 REVENUE preview", 33_128L + 34_144L, FixtureReads.netUnder(before, Correction.REVENUE));
        assertEquals("after REVENUE preview", 33_128L + 33_804L, FixtureReads.netUnder(settlement, Correction.REVENUE));
        assertEquals("the difference is exactly the §4a flow valuation",
            -(34_144L - 33_804L),
            FixtureReads.netUnder(settlement, Correction.REVENUE)
                - FixtureReads.netUnder(before, Correction.REVENUE));
        assertEquals("COST", -(33_128L + 33_804L), FixtureReads.netUnder(settlement, Correction.COST));
        assertEquals("TRANSFER is unchanged", 0L, FixtureReads.netUnder(settlement, Correction.TRANSFER));
        assertEquals("IGNORE is unchanged", 0L, FixtureReads.netUnder(settlement, Correction.IGNORE));
        assertEquals("the automatic contribution itself is -acknowledged tax",
            -676L, settlement.net());
    }

    @Test
    public void everyCorrectionReplacesTheTaxAndUndoRestoresItExactly()
    {
        for (Correction correction : new Correction[] {
            Correction.REVENUE, Correction.COST,
            Correction.TRANSFER, Correction.IGNORE})
        {
            Market market = new Market();
            market.prices.put(VIAL, 8_536L);
            market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);
            String settlementId = market.row(VIAL).settlementId;
            Transaction settlement = market.transaction(settlementId);
            long expectedAfter = FixtureReads.netUnder(settlement, correction);

            assertEquals(-676L, market.net());
            assertTrue(FixtureReads.correct(market.engine, settlementId, correction,
                "test " + correction));
            assertEquals("the correction REPLACES the automatic tax (never stacks)",
                expectedAfter, market.net());
            MarketRows.Row corrected = market.row(VIAL);
            assertNotEquals(Correction.AUTO,
                market.engine.transactionById(corrected.settlementId).correction());
            assertFalse("a corrected sale is no longer KNOWN_COST_ONLY",
                corrected.costOnly);
            assertEquals(expectedAfter, corrected.realizedResultGp);
            assertEquals("no second tax contribution appears",
                expectedAfter, Accounting.marketFold(market.transactions()).net());

            assertTrue(market.engine.undoEdit());
            assertEquals("Undo restores exactly -accepted tax", -676L, market.net());
            MarketRows.Row undone = market.row(VIAL);
            assertTrue("the automatic booked state returns", undone.costOnly);
            assertEquals(-676L, undone.realizedResultGp);
            assertEquals(Correction.AUTO, market.transaction(settlementId).correction());
        }
    }

    @Test
    public void transferAndIgnoreCorrectionsZeroTheContribution()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);
        String settlementId = market.row(VIAL).settlementId;

        assertTrue(FixtureReads.correct(market.engine, settlementId, Correction.TRANSFER, "test"));
        assertEquals(0L, market.net());
        assertTrue(market.engine.undoEdit());
        assertEquals(-676L, market.net());
    }

    // ── fail-closed tax proofs ─────────────────────────────────────────────────────────────────

    @Test
    public void expectedTaxWithNoActualGapStaysUncounted()
    {
        Market market = new Market();
        market.prices.put(RUNE, 210L);
        // The frozen reference implies 104 gp of expected tax, but the actual Received equals the
        // gross execution, so nothing is proven.
        market.sellUnknown(0, RUNE, 26L, 210, 5_460, 5_460);

        MarketRows.Row row = market.row(RUNE);
        assertEquals(0L, row.taxGp);
        assertFalse(row.costOnly);
        assertEquals(0L, row.realizedResultGp);
        assertEquals("expected/reference tax never affects Net", 0L, market.net());
    }

    @Test
    public void wrongGapFailsClosedWithoutInventingATax()
    {
        Market market = new Market();
        market.prices.put(RUNE, 100L);
        // The per-item rule says 200, but the observed gap is 300.
        market.sellUnknown(0, RUNE, 100L, 100, 10_000, 9_700, true);

        MarketRows.Row row = market.row(RUNE);
        assertEquals("the rule mismatch is not accepted", 0L, row.taxGp);
        assertFalse(row.costOnly);
        assertNotEquals(-300L, market.net());
        assertNotEquals(-200L, market.net());
        assertEquals("the existing fail-closed path keeps the unexplained gap out of Net",
            0L, market.net());
        assertEquals("nothing is counted for an unexplained gap", 0, market.counted());
    }

    @Test
    public void nonUniformExecutionHasNoProvenTax()
    {
        Market market = new Market();
        market.prices.put(RUNE, 333L);
        market.sellUnknown(0, RUNE, 3L, 333, 1_000, 990);

        MarketRows.Row row = market.row(RUNE);
        assertEquals("a gross not divisible by the quantity proves no unit price", 0L,
            row.taxGp);
        assertFalse(row.costOnly);
        assertEquals(0L, market.net());
    }

    // ── protection of the other laws ───────────────────────────────────────────────────────────

    @Test
    public void legacySyntheticTaxFlowIsNeverDoubled()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        // A pre-6A.1B legacy settlement kept its own -99502 tax flow; it stays exactly as booked.
        market.engine.session().addTransaction(new Transaction(market.now - 10_000L, TransactionType.TRADE, Context.MARKET, "Grand Exchange", "Market", true,
            java.util.Arrays.asList(
                new Flow(CHAOS, "Chaos rune", -1_000L, 100, -1_000L, PriceSource.GRAND_EXCHANGE),
                new Flow(COINS, "Coins", 980L, 1, 980L, PriceSource.FACE_VALUE),
                new Flow(CostKind.GE_TAX_ITEM_ID, "GE sell tax", -20L, 1, -20L,
                    PriceSource.FACE_VALUE)),
            Confidence.CONFIRMED, "legacy booking", null), 500, false);
        long legacyNet = -1_000L + 980L - 20L;

        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);

        assertEquals("both contributions are counted exactly once", legacyNet - 676L, market.net());
        Transaction settlement = market.transaction(market.row(VIAL).settlementId);
        assertNoSyntheticTaxFlow(settlement);
        for (Transaction transaction : market.transactions())
        {
            for (Flow itemFlow : transaction.flows())
            {
                if (itemFlow.item == CostKind.GE_TAX_ITEM_ID)
                {
                    assertEquals("the legacy tax flow is only the legacy one", -20L,
                        itemFlow.value);
                }
            }
        }
    }

    @Test
    public void partialBasisNetIsPinnedAndUntouched()
    {
        Market market = new Market();
        market.prices.put(RUNE, 100L);
        gain(market.engine, RUNE, 4L, 380L, market.now - 60_000L);
        market.sellUnknown(0, RUNE, 10L, 100, 1_000, 1_000);

        MarketRows.Row row = market.row(RUNE);
        assertEquals(MarketRows.Coverage.PARTIALLY_KNOWN, row.coverage);
        assertEquals(4L, MarketFacts.trackedQtyConsumed(MarketFacts.record(market.engine, row)));
        assertEquals(6L, MarketFacts.unknownQtyRealized(MarketFacts.record(market.engine, row)));
        assertEquals(380L, row.basisUsed);
        assertEquals(400L, MarketFacts.knownProceedsGp(MarketFacts.record(market.engine, row)));
        assertEquals(600L, MarketFacts.unknownLiquidationGp(MarketFacts.record(market.engine, row)));
        assertEquals(20L, row.realizedResultGp);
        assertFalse("partial basis is never KNOWN_COST_ONLY", row.costOnly);
        assertEquals("the known gain plus the known partial Result", 380L + 20L, market.net());
    }

    @Test
    public void trackedBasisCreatesNothingAndConsumesNothingForTheTax()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);

        assertEquals("no fake known coverage is created", 0L, EngineProbe.knownCoverageQty(market.engine, VIAL));
        assertEquals(0L, EngineProbe.knownCoverageBasisGp(market.engine, VIAL));
        Transaction settlement = market.transaction(market.row(VIAL).settlementId);
    }

    // ── persistence ────────────────────────────────────────────────────────────────────────────

    @Test
    public void provenTaxSurvivesSaveReloadAndUndoAfterReload()
    {
        Market market = new Market();
        market.prices.put(VIAL, 8_536L);
        market.sellUnknown(0, VIAL, 4L, 8_536, 33_804, 33_128);
        String settlementId = market.row(VIAL).settlementId;
        int transactions = market.transactions().size();

        SavedState state = market.engine.savedState();
        Market restored = new Market();
        restored.prices.put(VIAL, 8_536L);
        restored.engine.restore(state, market.now + 1_000L);

        assertEquals("no second booking after reload", transactions,
            restored.engine.session().transactions().size());
        MarketRows.Row row = restored.row(VIAL);
        assertEquals(settlementId, row.settlementId);
        assertTrue(row.costOnly);
        assertEquals("Result stays unknown", -676L, row.realizedResultGp);
        assertEquals(-676L, restored.engine.metrics(market.now + 2_000L).net);

        assertTrue(FixtureReads.correct(restored.engine, settlementId, Correction.REVENUE, "after reload"));
        assertEquals(33_128L + 33_804L, restored.engine.metrics(market.now + 4_000L).net);
        assertTrue(restored.engine.undoEdit());
        assertEquals(-676L, restored.engine.metrics(market.now + 6_000L).net);
        assertTrue(restored.row(VIAL).costOnly);
    }

    // ── fixtures ───────────────────────────────────────────────────────────────────────────────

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

    private static void assertNoSyntheticTaxFlow(Transaction transaction)
    {
        assertNotNull(transaction);
        for (Flow flow : transaction.flows())
        {
            assertTrue("no synthetic GE tax flow may be booked",
                flow.item != CostKind.GE_TAX_ITEM_ID);
        }
    }

    private static void gain(Engine engine, int item, long quantity, long value, long at)
    {
        engine.session().addTransaction(new Transaction(at,
            TransactionType.GAIN, Context.GENERIC, "", "Loot", true,
            Collections.singletonList(new Flow(item, name(item), quantity,
                (int) (quantity > 0L ? value / quantity : 0L), value,
                PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "", null), 500, false);
    }

    private static String name(int itemId)
    {
        switch (itemId)
        {
            case VIAL: return "Vial of blood";
            case AMETHYST_ARROW: return "Amethyst arrow";
            case CHICKEN: return "Cooked chicken";
            case RUNE: return "Nature rune";
            default: return "Item " + itemId;
        }
    }

    /** A real engine with per-item frozen references and offline GE offer observations. */
    private static final class Market
    {
        final Engine engine;
        final OfferSlots ledger = new OfferSlots();
        final Map<Integer, Long> prices = new HashMap<>();
        final Map<Integer, Long> inventory = new HashMap<>();
        long now = T0;

        Market()
        {
            engine = new Engine(deltas ->
            {
                List<Flow> flows = new ArrayList<>();
                for (Map.Entry<Integer, Long> delta : deltas.entrySet())
                {
                    int id = delta.getKey();
                    long unit = id == COINS ? 1L : prices.getOrDefault(id, 0L);
                    PriceSource source = id == COINS ? PriceSource.FACE_VALUE
                        : unit > 0L ? PriceSource.GRAND_EXCHANGE : PriceSource.UNPRICED;
                    flows.add(new Flow(id, id == COINS ? "Coins" : name(id), delta.getValue(),
                        (int) unit, delta.getValue() * unit, source));
                }
                return flows;
            }, new TransactionClassifier(), new GpManagerConfig()
            {
                @Override
                public Retention receiptRetentionDays()
                {
                    return Retention.DAYS_365;
                }
            });
            engine.startCustom("Trading", now);
            inventory.put(COINS, 1_000_000L);
        }

        /** Place a SELL offer for pre-existing (unknown-coverage) stock and collect its cash. */
        void sellUnknown(int slot, int item, long qty, long listedPrice, long gross, long received)
        {
            sellUnknown(slot, item, qty, listedPrice, gross, received, false);
        }

        /** {@code collect}: the coins arrive after a Collect click, as they do in the game. */
        void sellUnknown(int slot, int item, long qty, long listedPrice, long gross, long received,
            boolean collect)
        {
            inventory.put(item, qty);
            engine.setBaseline(new Snapshot(inventory));
            offer(slot, SELLING, item, (int) qty, 0, (int) listedPrice, 0);
            inventory.put(item, 0L);
            settle();
            offer(slot, SOLD, item, (int) qty, (int) qty, (int) listedPrice, (int) gross);
            if (collect) engine.noteGeCollect(now);
            inventory.put(COINS, inventory.getOrDefault(COINS, 0L) + received);
            settle();
        }

        void offer(int slot, GrandExchangeOfferState state, int item, int total, int traded,
            int price, int spent)
        {
            now += 5_000L;
            OfferSlots.Transition transition = ledger.observe(
                new OfferSlots.Slot(slot, state, item, total, traded, price, spent))
                .orElse(null);
            if (transition != null)
            {
                engine.noteGeOffer(transition, name(item), now);
            }
        }

        void settle()
        {
            now += 5_000L;
            engine.markDirty();
            Snapshot snapshot = new Snapshot(inventory);
            for (int i = 0; i < 3; i++)
            {
                engine.processIfDirty(snapshot, now, null);
                now += 1_000L;
            }
        }

        MarketRows.Row row(int itemId)
        {
            for (MarketRows.Row row : engine.marketRows())
            {
                if (row.itemId == itemId)
                {
                    return row;
                }
            }
            throw new AssertionError("no market row for " + itemId);
        }

        Transaction transaction(String id)
        {
            Session session = engine.session();
            return session == null ? null : session.lookup(id);
        }

        List<Transaction> transactions()
        {
            Session session = engine.session();
            return session == null ? Collections.emptyList() : session.transactions();
        }

        int counted()
        {
            int counted = 0;
            for (Transaction transaction : transactions())
            {
                if (transaction != null && transaction.counts())
                {
                    counted++;
                }
            }
            return counted;
        }

        long net()
        {
            return engine.metrics(now + 1_000L).net;
        }
    }
}
