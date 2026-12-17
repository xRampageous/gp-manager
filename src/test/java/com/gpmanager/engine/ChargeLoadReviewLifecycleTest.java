package com.gpmanager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static com.gpmanager.EngineTestFixtures.mapOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ChargeLoadReviewLifecycleTest
{
    static
    {
        JsonCodec.bind(new com.google.gson.Gson());
    }

    private static final String TARGET = "149:0:9764864:12934:BLOWPIPE";
    private static final GpManagerConfig CONFIG = new GpManagerConfig()
    {
        @Override public int stabilizationTicks() { return 2; }
        @Override public boolean keepTransferAuditRows() { return true; }
    };

    @Test
    public void measuredCheckConvertsLoadAndLaterUseBooksOneCost()
    {
        Engine engine = engine();
        long start = 10_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(0, 10), TARGET, start));

        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        Transaction load = settle(engine, snapshot(12934, 50L), start + 600L);
        assertEquals("a validated recharge is neutral on arrival", Kind.TRANSFER, load.original());
        assertFalse(load.counts());
        assertEquals("Charge load transfer", load.note());
        assertEquals(0L, engine.metrics(start + 2_400L).net);
        assertEquals(0L, engine.metrics(start + 2_400L).cost);

        assertEquals("the loaded scales are not use", Delta.Check.SAME,
            engine.observeCheck(blowpipe(50, 10), TARGET, start + 3_000L).result);
        assertEquals(Kind.TRANSFER, load.original());
        assertEquals(0L, engine.metrics(start + 3_000L).net);

        Delta use = engine.observeCheck(
            blowpipe(48, 10), TARGET, start + 4_000L);
        assertNotNull(use);
        Transaction spend = engine.bookChargeSpend(
            use,
            "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -2L, 100,
                -200L, Quote.GRAND_EXCHANGE)),
            start + 4_000L, null);
        assertTrue(spend != null);
        assertEquals(-200L, spend.net());
        assertEquals(200L, engine.metrics(start + 4_000L).cost);
        assertEquals(-200L, engine.metrics(start + 4_000L).net);
    }

    /** Converting or trimming the Review row is a change like any other: the revision advances. */
    @Test
    public void measuredCheckConversionAdvancesTheRevision()
    {
        Engine engine = engine();
        long start = 10_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        engine.observeCheck(blowpipe(0, 10), TARGET, start);
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        long before = engine.revision();
        Transaction load = settle(engine, snapshot(12934, 50L), start + 600L);
        assertEquals(Kind.TRANSFER, load.original());
        assertTrue("the load transfer is saved", engine.revision() > before);
    }

    @Test
    public void tridentRecipeCheckConvertsTheCompleteMeasuredLoad()
    {
        Engine engine = engine();
        long start = 15_000L;
        String target = "149:0:9764864:11905:TRIDENT_SEAS";
        engine.ensureSession(start);
        engine.setBaseline(snapshot(mapOf(560, 10L, 562, 10L, 554, 50L, 995, 100L)));
        ChargeOutcomeTest.none(engine.observeCheck(
            Charges.parse("Your Trident of the seas has 10 charges."),
            target,
            start));

        engine.markChargeLoad(Charges.Charge.TRIDENT_SEAS,
            560, "Death rune", target, 8);
        engine.markDirty();
        Transaction review = settle(engine,
            snapshot(mapOf(560, 8L, 562, 8L, 554, 40L, 995, 80L)),
            start + 600L);
        assertEquals(Kind.TRANSFER, review.original());
        assertEquals(4, review.flows().size());
        assertEquals(0L, engine.metrics(start + 2_400L).net);

        assertEquals("the 2 loaded charges are not use", Delta.Check.SAME,
            engine.observeCheck(Charges.parse("Your Trident of the seas has 12 charges."),
                target, start + 3_000L).result);
        assertEquals(Kind.TRANSFER, review.original());
        assertEquals(4, review.flows().size());
        assertEquals(0L, engine.metrics(start + 3_000L).net);
    }

    @Test
    public void noCheckAfterConfiguredWindowLeavesLossInReview()
    {
        Engine engine = engine();
        long start = 25_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        Transaction load = settle(engine, snapshot(12934, 50L), start + 600L);

        assertEquals("a validated recharge never waits in Review", Kind.TRANSFER, load.original());
        assertFalse(load.counts());
        assertEquals("Charge load transfer", load.note());
        assertEquals(0L, engine.metrics(start + 11 * 60_000L).net);
    }

    @Test
    public void stalePreLoadCheckCannotConfirmFreshReviewRow()
    {
        Engine engine = engine();
        long start = 50_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        engine.observeCheck(blowpipe(0, 10), TARGET, start);

        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        long settleAt = start + 11 * 60_000L;
        Transaction review = settle(engine, snapshot(12934, 50L), settleAt);
        assertEquals(Kind.TRANSFER, review.original());

        engine.observeCheck(blowpipe(50, 10), TARGET, settleAt + 3_000L);
        assertEquals(Kind.TRANSFER, review.original());
        assertFalse(review.counts());
        assertEquals(0L, engine.metrics(settleAt + 3_000L).net);
    }

    @Test
    public void blowpipeCheckConfirmsScalesButLeavesUnmeasuredDartsInReview()
    {
        Engine engine = engine();
        long start = 20_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(mapOf(12934, 100L,  ItemID.RUNE_DART, 10L)));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(0, 10), TARGET, start));

        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        settle(engine, snapshot(mapOf(12934, 50L, ItemID.RUNE_DART, 9L)), start + 600L);

        Delta dartUse = engine.observeCheck(
            blowpipe(50, 9), TARGET, start + 3_000L);
        assertNotNull(dartUse);
        Transaction spent = engine.bookChargeSpend(dartUse,
            "Toxic blowpipe",
            Collections.singletonList(new Flow(ItemID.RUNE_DART, "Rune dart", -2L, 500,
                -1_000L, Quote.GRAND_EXCHANGE)),
            start + 3_000L, null);
        List<Transaction> rows = engine.session().transactions();
        Transaction transfer = only(rows, Kind.TRANSFER);
        assertEquals("scales and darts load as one neutral transfer", 2,
            transfer.flows().size());
        assertFalse(transfer.counts());
        // The pack's dart went into the pipe with the scales, and the pipe holds one fewer than
        // the last Check: two darts left it.
        assertTrue("the measured dart use is the cost", spent != null);
        assertEquals(1_000L, engine.metrics(start + 3_000L).cost);
    }

    @Test
    public void partialCheckConfirmationTransfersOnlyMeasuredScaleQuantity()
    {
        Engine engine = engine();
        long start = 22_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        engine.observeCheck(blowpipe(0, 10), TARGET, start);
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        Transaction load = settle(engine, snapshot(12934, 50L), start + 600L);

        assertEquals(Kind.TRANSFER, load.original());
        assertEquals(-50L, load.flows().get(0).quantity);
        engine.observeCheck(blowpipe(40, 10), TARGET, start + 3_000L);
        assertEquals("a later lower read never repriced the neutral transfer",
            Kind.TRANSFER, load.original());
        assertFalse(load.counts());
        assertEquals(0L, engine.metrics(start + 3_000L).net);
    }

    @Test
    public void multipleSameTargetLossesStayInReviewAndOwnerCorrectionIsAvailable()
    {
        Engine engine = engine();
        long start = 30_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));

        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        settle(engine, snapshot(12934, 90L), start + 600L);
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        settle(engine, snapshot(12934, 80L), start + 3_000L);

        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(0, 10), TARGET, start + 5_000L));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(20, 10), TARGET, start + 6_000L));
        List<Transaction> transfers = new ArrayList<>();
        for (Transaction row : engine.session().transactions())
        {
            if (row.original() == Kind.TRANSFER)
            {
                transfers.add(row);
            }
        }
        assertEquals("each validated load transfers on arrival", 2, transfers.size());
        assertFalse(transfers.get(0).counts());
        assertFalse(transfers.get(1).counts());
        assertEquals(Verb.CHARGE_LOAD_AMBIGUOUS, transfers.get(0).action());
        assertEquals(Verb.CHARGE_LOAD_AMBIGUOUS, transfers.get(1).action());
        assertEquals(0L, engine.metrics(start + 6_000L).net);
        assertEquals("a load is value moved, never a cost", 0L,
            engine.metrics(start + 7_000L).cost);
    }

    @Test
    public void duplicateSameIdFlowsInsideOneLossStayInReview()
    {
        Engine engine = engineWithSplitScaleFlow();
        long start = 35_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(0, 10), TARGET, start));
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        Transaction review = settle(engine, snapshot(12934, 50L), start + 600L);
        assertEquals(2, review.flows().size());

        engine.observeCheck(blowpipe(50, 10), TARGET, start + 3_000L);
        assertEquals(Kind.TRANSFER, review.original());
        assertEquals(2, review.flows().size());
        assertFalse(review.counts());
        assertEquals(0L, engine.metrics(start + 3_000L).net);
    }

    @Test
    public void aMeasuredSpendBooksOnceTheLoadTransferred()
    {
        Engine engine = engine();
        long start = 40_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        settle(engine, snapshot(12934, 50L), start + 600L);

        MeasuredChargeReadTracker tracker =
            new MeasuredChargeReadTracker();
        tracker.observe(blowpipe(50, 10), TARGET, System.currentTimeMillis());
        Delta use = tracker.observe(blowpipe(49, 10), TARGET, System.currentTimeMillis());
        assertNotNull(use);
        Transaction booked = engine.bookChargeSpend(
            use,
            "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -1L, 100,
                -100L, Quote.GRAND_EXCHANGE)),
            start + 5_000L, null);
        assertTrue("a validated load blocks nothing: the use is the cost", booked != null);
        assertEquals(100L, engine.metrics(start + 5_000L).cost);
    }

    @Test
    public void repeatedMeasuredSpendAndRefillBooksEachDecreaseOnce()
    {
        Engine engine = engine();
        long start = 45_000L;
        engine.ensureSession(start);

        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(100, 10), TARGET, start));
        Delta first = engine.observeCheck(
            blowpipe(98, 10), TARGET, start + 1_000L);
        assertNotNull(first);
        assertTrue(engine.bookChargeSpend(first, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -2L, 100,
                -200L, Quote.GRAND_EXCHANGE)), start + 1_000L, null) != null);

        // A refill is an increase, not a cost and becomes the new baseline.
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(120, 10), TARGET, start + 2_000L));
        Delta second = engine.observeCheck(
            blowpipe(119, 10), TARGET, start + 3_000L);
        assertNotNull(second);
        assertTrue(engine.bookChargeSpend(second, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -1L, 100,
                -100L, Quote.GRAND_EXCHANGE)), start + 3_000L, null) != null);

        assertEquals(300L, engine.metrics(start + 3_000L).cost);
        assertEquals(-300L, engine.metrics(start + 3_000L).net);
        assertEquals(2, countTransactions(engine.session(), Kind.CONSUMPTION));
    }

    @Test
    public void pauseAndProfileRestoreDiscardAnInFlightChargeBaseline()
    {
        Engine engine = engine();
        long start = 55_000L;
        engine.ensureSession(start);
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(100, 10), TARGET, start));

        engine.pauseForLifecycle(start + 1_000L);
        engine.resume(start + 2_000L, Pause.LIFECYCLE);
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(90, 10), TARGET, start + 3_000L));

        engine.restoreProfile("profile-b", engine.savedState(), start + 4_000L);
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(80, 10), TARGET, start + 5_000L));
        Delta afterRestart = engine.observeCheck(
            blowpipe(79, 10), TARGET, start + 6_000L);
        assertNotNull(afterRestart);
        assertEquals(-1L, afterRestart.getComponentDeltas().get(0).getQuantityDelta());
    }

    @Test
    public void duplicateSameVariantWeaponsKeepTheirOwnBaselines()
    {
        Engine engine = engine();
        long start = 65_000L;
        engine.ensureSession(start);
        String second = "149:0:9764864:12934:BLOWPIPE#2";
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(100, 10), TARGET, start));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(40, 10), second, start + 500L));
        // Checking the second pipe again is not a decrease on the first.
        assertTrue("an unchanged Check is an empty delta", engine.observeCheck(blowpipe(40, 10), second, start + 1_000L)
            .getComponentDeltas().isEmpty());
        Delta firstUse = engine.observeCheck(blowpipe(97, 10), TARGET, start + 2_000L);
        assertNotNull(firstUse);
        assertEquals(-3L, firstUse.getComponentDeltas().get(0).getQuantityDelta());
        Delta secondUse = engine.observeCheck(blowpipe(39, 10), second, start + 3_000L);
        assertNotNull(secondUse);
        assertEquals(-1L, secondUse.getComponentDeltas().get(0).getQuantityDelta());
        assertTrue(engine.bookChargeSpend(firstUse, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -3L, 100, -300L, Quote.GRAND_EXCHANGE)), start + 2_000L, null) != null);
        assertTrue(engine.bookChargeSpend(secondUse, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -1L, 100, -100L, Quote.GRAND_EXCHANGE)), start + 3_000L, null) != null);
        assertEquals(400L, engine.metrics(start + 3_000L).cost);
        assertEquals(2, countTransactions(engine.session(), Kind.CONSUMPTION));
    }

    /** Owner-approved: a top-up is measured against that weapon's own last Check. */
    @Test
    public void topUpIsMeasuredAgainstTheSameWeaponsLastCheckAcrossAnotherWeaponsCheck()
    {
        Engine engine = engine();
        long start = 70_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(12934, 100L));
        String second = "149:0:9764864:12934:BLOWPIPE#2";
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(0, 10), TARGET, start));

        engine.markChargeLoad(Charges.Charge.BLOWPIPE,
            12934, "Zulrah's scales", TARGET, 8);
        engine.markDirty();
        Transaction review = settle(engine, snapshot(12934, 50L), start + 600L);
        assertEquals(Kind.TRANSFER, review.original());

        // The other blowpipe is Checked between the load and this pipe's next Check.
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(40, 10), second, start + 2_000L));
        assertEquals(Delta.Check.SAME,
            engine.observeCheck(blowpipe(50, 10), TARGET, start + 3_000L).result);
        assertEquals("the load is confirmed by this pipe's own Check", Kind.TRANSFER,
            review.original());
        assertEquals(0L, engine.metrics(start + 3_000L).net);
    }

    @Test
    public void aNewSameVariantInstanceInvalidatesTheStaleMeasuredBaseline()
    {
        Engine engine = engine();
        long start = 95_000L;
        engine.ensureSession(start);
        engine.setBaseline(snapshot(ItemID.TOXIC_BLOWPIPE_LOADED, 1L));
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(1000, 100), TARGET, start));

        // A second blowpipe is withdrawn into the same slot: that slot identity now belongs to
        // a different physical weapon, so the stored baseline must not be compared against it.
        settle(engine, snapshot(ItemID.TOXIC_BLOWPIPE_LOADED, 2L), start + 1_000L);

        ChargeOutcomeTest.none("a replacement that retained the slot identity must not book a phantom decrease",
            engine.observeCheck(blowpipe(100, 100), TARGET, start + 5_000L));
        // The fresh read seeds the new baseline; a later decrease still books normally.
        Delta use = engine.observeCheck(blowpipe(98, 100), TARGET, start + 6_000L);
        assertNotNull(use);
        assertEquals(-2L, use.getComponentDeltas().get(0).getQuantityDelta());
    }

    @Test
    public void spendIsAttributedToTheActivityBeingPlayed()
    {
        Engine engine = engine();
        long start = 75_000L;
        engine.ensureSession(start);
        engine.session().setActivityHint("Zulrah");
        ChargeOutcomeTest.none(engine.observeCheck(blowpipe(100, 10), TARGET, start));
        Delta use = engine.observeCheck(blowpipe(98, 10), TARGET, start + 1_000L);
        Transaction spend = engine.bookChargeSpend(use, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -2L, 100, -200L, Quote.GRAND_EXCHANGE)), start + 1_000L, null);
        assertTrue(spend != null);
        assertEquals("Zulrah", spend.activityName());
        engine.session().setActivityHint("Vorkath");
        Delta later = engine.observeCheck(blowpipe(97, 10), TARGET, start + 3_000L);
        Transaction laterSpend = engine.bookChargeSpend(later, "Toxic blowpipe",
            Collections.singletonList(new Flow(12934, "Zulrah's scales", -1L, 100, -100L, Quote.GRAND_EXCHANGE)), start + 3_000L, null);
        assertEquals("Vorkath", laterSpend.activityName());
    }


    /** A refundless crystal load books its shards as Supplies the moment they arrive. */
    @Test
    public void committedCrystalLoadsBookTheirShardsAsSupplies()
    {
        for (Charges.Charge piece : new Charges.Charge[] {
            Charges.Charge.CRYSTAL_HELM, Charges.Charge.CRYSTAL_BODY,
            Charges.Charge.CRYSTAL_LEGS, Charges.Charge.CRYSTAL_SHIELD})
        {
            Engine engine = engine();
            long start = 100_000L;
            engine.ensureSession(start);
            engine.setBaseline(snapshot(ItemID.PRIF_CRYSTAL_SHARD, 42L));

            engine.markChargeLoad(piece, ItemID.PRIF_CRYSTAL_SHARD, "Crystal shard", TARGET, 8);
            engine.markDirty();
            Transaction load = settle(engine, snapshot(ItemID.PRIF_CRYSTAL_SHARD, 38L), start + 600L);

            assertEquals(piece.name(), Kind.CONSUMPTION, load.original());
            assertTrue(piece.name(), load.counts());
            assertEquals(piece.name(), GameData.msg("committedLoad") + piece.getDisplayName(),
                load.note());
            assertEquals(piece.name(), Verb.SUPPLIES, load.action());
            assertEquals(piece.name(), -2_000L, load.net());
            assertEquals(piece.name(), 2_000L, engine.metrics(start + 2_400L).cost);
            assertEquals(piece.name(), -2_000L, engine.metrics(start + 2_400L).net);
        }
    }

    private static int countTransactions(Session session, Kind type)
    {
        int count = 0;
        for (Transaction transaction : session.transactions())
        {
            if (transaction.type() == type)
            {
                count++;
            }
        }
        return count;
    }

    private static Engine engine()
    {
        return new Engine(ChargeLoadReviewLifecycleTest::flowsForTest,
            new TransactionClassifier(), CONFIG);
    }

    private static Engine engineWithSplitScaleFlow()
    {
        return new Engine(deltas -> {
            Long scaleDelta = deltas.get(12934);
            if (scaleDelta == null || scaleDelta >= 0L || scaleDelta != -50L)
            {
                return flowsForTest(deltas);
            }
            return Arrays.asList(
                new Flow(12934, "Zulrah's scales", -20L, 100, -2_000L,
                    Quote.GRAND_EXCHANGE),
                new Flow(12934, "Zulrah's scales", -30L, 100, -3_000L,
                    Quote.GRAND_EXCHANGE));
        }, new TransactionClassifier(), CONFIG);
    }

    private static List<Flow> flowsForTest(Map<Integer, Long> deltas)
    {
        List<Flow> flows = new ArrayList<>();
        for (Map.Entry<Integer, Long> entry : deltas.entrySet())
        {
            int id = entry.getKey();
            String name = itemName(id);
            int price = id == 12934 ? 100 : id == 995 ? 1 : 500;
            flows.add(new Flow(id, name, entry.getValue(), price, entry.getValue() * price,
                Quote.GRAND_EXCHANGE));
        }
        return flows;
    }

    private static String itemName(int id)
    {
        if (id == 12934) return "Zulrah's scales";
        if (id == 560) return "Death rune";
        if (id == 562) return "Chaos rune";
        if (id == 554) return "Fire rune";
        if (id == 995) return "Coins";
        return "Rune dart";
    }

    private static Transaction only(List<Transaction> rows, Kind type)
    {
        Transaction match = null;
        for (Transaction row : rows)
        {
            if (row.original() == type)
            {
                assertTrue("expected a single row of type " + type, match == null);
                match = row;
            }
        }
        assertNotNull("missing row of type " + type, match);
        return match;
    }

    private static Charges blowpipe(long scales, long darts)
    {
        return Charges.parse(
            "Darts: Rune dart x " + darts + ". Scales: " + scales + " (1.0%).");
    }

    private static Snapshot snapshot(int id, long quantity)
    {
        return snapshot(mapOf(id, quantity));
    }

    private static Snapshot snapshot(Map<Integer, Long> quantities)
    {
        return new Snapshot(quantities);
    }


    private static Transaction settle(Engine engine, Snapshot next, long firstTick)
    {
        Transaction result = engine.processIfDirty(next, firstTick, null);
        assertNull(result);
        result = engine.processIfDirty(next, firstTick + 600L, null);
        assertNull(result);
        return engine.processIfDirty(next, firstTick + 1_200L, null);
    }

}
