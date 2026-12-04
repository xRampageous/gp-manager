package com.gpmanager;

import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Checkpoint 2026-12-04, follow-up A: an automatic estimated charge receipt consumed pooled
 * known basis when it was booked. When that receipt is shrunk to the measured cost, voided or
 * forfeited (including a refused pendant teleport), exactly the basis it consumed must return to
 * the pool. A receipt that consumed nothing must never create basis on release.
 *
 * <p>These tests seed a real GAIN first, so the estimate's sink actually depletes the pool; the
 * assertions read the same pooled values the sale/custody paths use.</p>
 */
public class EstimateBasisReleaseTest
{
    private static final long T0 = 1_000_000L;
    private static final int RUNE = ItemID.DEATHRUNE;
    private static final String TARGET = "slot-a";

    @Test
    public void checkShrinkReturnsTheBasisTheReceiptConsumed()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 8L, 800L, "booking the estimate consumes its exact share");

        assertNull(engine.bookChargeSpend(check(1L), "Trident of the seas",
            measured(1L), T0 + 2L, TARGET));

        assertEquals(1L, estimate.quantity(RUNE, false));
        assertPool(engine, 9L, 900L,
            "the shrunk unit returns the basis that receipt consumed");
    }

    @Test
    public void shrinkReturnsTheReceiptsOwnBasisNotTheCurrentPoolShare()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        estimate(engine, 2L, 100L, T0 + 1L);
        // The pool moves after the estimate: a current-average release would return 211 gp.
        seed(engine, 10L, 300L, T0 + 2L);
        assertPool(engine, 18L, 3_800L, "the second acquisition joins the pool");

        assertNull(engine.bookChargeSpend(check(1L), "Trident of the seas",
            measured(1L), T0 + 3L, TARGET));

        assertPool(engine, 19L, 3_900L,
            "the release is the receipt's own 100 gp, not the new pool average");
    }

    @Test
    public void voidingAnAutomaticEstimateReleasesAllConsumedBasis()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 8L, 800L, "the estimate consumed 2 runes of basis");

        engine.closeChargeWindow(TARGET);

        assertEquals(Correction.IGNORE, estimate.correction());
        assertPool(engine, 10L, 1_000L, "a void returns the whole consumed share");
    }

    @Test
    public void refusedPendantTeleportReleasesTheWholeReceipt()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 8L, 800L, "the estimate consumed 2 runes of basis");

        engine.forfeitEstimate(TARGET, estimate.id());

        assertEquals(Correction.IGNORE, estimate.correction());
        assertPool(engine, 10L, 1_000L,
            "a refused teleport spent nothing and returns the whole receipt");
    }

    @Test
    public void aRepeatedVoidNeverDoubleReleases()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        estimate(engine, 2L, 100L, T0 + 1L);

        engine.closeChargeWindow(TARGET);
        assertPool(engine, 10L, 1_000L, "the first void returns the consumed share");
        engine.closeChargeWindow(TARGET);

        assertPool(engine, 10L, 1_000L, "a repeated void has nothing left to release");
    }

    @Test
    public void exactCheckWithoutShrinkKeepsTheConsumedBasis()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);

        assertNull(engine.bookChargeSpend(check(2L), "Trident of the seas",
            measured(2L), T0 + 2L, TARGET));

        assertEquals(2L, estimate.quantity(RUNE, false));
        assertPool(engine, 8L, 800L,
            "a measured Check that matches the estimate releases nothing");
    }

    @Test
    public void manualIgnoreNeverReleasesTheReceiptsBasis()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);

        assertTrue(engine.correctEntries(Collections.singleton(estimate.id()),
            Correction.IGNORE));
        assertEquals(Correction.IGNORE, estimate.correction());
        assertPool(engine, 8L, 800L,
            "a manual removal is not an automatic settlement and releases nothing");

        engine.closeChargeWindow(TARGET);
        assertPool(engine, 8L, 800L,
            "a later automatic forfeit never touches a manually corrected row");
    }

    @Test
    public void manuallyCorrectedReceiptIsNotShrunkOrReleasedByACheck()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 10L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertTrue(FixtureReads.correct(engine, estimate.id(), Correction.COST,
            "Owner decision"));

        assertNull(engine.bookChargeSpend(check(1L), "Trident of the seas",
            measured(1L), T0 + 2L, TARGET));

        assertEquals(2L, estimate.quantity(RUNE, false));
        assertPool(engine, 8L, 800L,
            "a manual COST row is consumed, never edited or released");
    }

    @Test
    public void aReceiptThatConsumedNoBasisCannotCreateAny()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 0L, 0L, "no known basis existed to consume");

        engine.closeChargeWindow(TARGET);

        assertEquals(Correction.IGNORE, estimate.correction());
        assertPool(engine, 0L, 0L,
            "releasing a receipt that consumed nothing must invent no quantity or basis");
    }

    @Test
    public void partialCoverageReturnsOnlyTheConsumedPart()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 1L, 100L, T0);
        estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 0L, 0L, "only one known rune could be consumed");

        engine.closeChargeWindow(TARGET);

        assertPool(engine, 1L, 100L,
            "release returns the consumed rune, not the estimate's full quantity");
    }

    @Test
    public void partialCoveragePartialShrinkRemovesTheUncoveredUnitFirst()
    {
        Engine engine = engine();
        engine.ensureSession(T0);
        seed(engine, 1L, 100L, T0);
        Transaction estimate = estimate(engine, 2L, 100L, T0 + 1L);
        assertPool(engine, 0L, 0L, "only one known rune could be consumed");

        assertNull(engine.bookChargeSpend(check(1L), "Trident of the seas",
            measured(1L), T0 + 2L, TARGET));

        assertEquals(1L, estimate.quantity(RUNE, false));
        assertPool(engine, 0L, 0L,
            "the known rune was consumed first; the shrink removed the uncovered unit");
        long[] taken = estimate.basisTaken.get(RUNE);
        assertNotNull("the covered unit is still on the receipt", taken);
        assertEquals(1L, taken[0]);
        assertEquals(100L, taken[1]);
    }

    private static Transaction estimate(Engine engine, long quantity, long unit, long at)
    {
        return engine.bookEstimatedCharge(TARGET, "Trident of the seas", ActionKind.CAST,
            Collections.singletonList(flow(-quantity, unit)), at);
    }

    private static List<Flow> measured(long quantity)
    {
        return Collections.singletonList(flow(-quantity, 100L));
    }

    private static Flow flow(long quantity, long unit)
    {
        return new Flow(RUNE, "Death rune", quantity, (int) unit, quantity * unit,
            PriceSource.GRAND_EXCHANGE);
    }

    private static ChargeDelta check(long measured)
    {
        return new ChargeDelta(ChargeCheck.ChargedItem.TRIDENT_SEAS,
            Collections.singletonList(new ChargeDelta.ComponentDelta(RUNE, -measured)),
            ChargeDelta.CheckResult.SPEND);
    }

    private static void seed(Engine engine, long quantity, long unit, long at)
    {
        engine.session().addTransaction(new Transaction(at, TransactionType.GAIN,
            Context.GENERIC, "", "Loot", true,
            Collections.singletonList(new Flow(RUNE, "Death rune", quantity, (int) unit,
                quantity * unit, PriceSource.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "", null), 2_000, false);
    }

    private static void assertPool(Engine engine, long quantity, long basis, String message)
    {
        long actualQuantity = EngineProbe.availableQty(engine, RUNE),
            actualBasis = EngineProbe.availableBasisGp(engine, RUNE);
        assertEquals(message + " (quantity/basis)",
            quantity + "/" + basis, actualQuantity + "/" + actualBasis);
    }

    private static Engine engine()
    {
        return new Engine(deltas -> Collections.emptyList(),
            new TransactionClassifier(), new GpManagerConfig() {});
    }
}
