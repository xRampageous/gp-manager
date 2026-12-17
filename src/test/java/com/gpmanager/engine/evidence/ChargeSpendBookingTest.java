package com.gpmanager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ChargeSpendBookingTest
{
    private static Delta observe(
        MeasuredChargeReadTracker tracker,
        Charges read)
    {
        return tracker.observe(read, "single-target", System.currentTimeMillis());
    }

    @Test
    public void booksOnlyCompleteExactBlowpipeMeasurement()
    {
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        assertEquals(Delta.Check.SEED, observe(tracker, blowpipe(100, 1_000)).result);
        Delta delta = observe(tracker, blowpipe(96, 997));

        long result = tryBook(
            delta, "Toxic blowpipe", priced(
                new Flow(12934, "Zulrah's scales", -4L, 2, -8L, Quote.GRAND_EXCHANGE),
                new Flow(ItemID.ADAMANT_DART, "Adamant dart", -3L, 100, -300L,
                    Quote.GRAND_EXCHANGE)));
        assertTrue(result > 0L);
        assertEquals(308L, result);
    }

    @Test
    public void missingExtraOrMismatchedPriceFailsClosedAsWholeRead()
    {
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        observe(tracker, blowpipe(100, 1_000));
        Delta delta = observe(tracker, blowpipe(96, 997));

        assertNoCost(tryBook(delta, "Toxic blowpipe", Collections.singletonList(
            new Flow(12934, "Zulrah's scales", -4L, 2, -8L, Quote.GRAND_EXCHANGE))));
        assertNoCost(tryBook(delta, "Toxic blowpipe", priced(
            new Flow(12934, "Zulrah's scales", -5L, 2, -10L, Quote.GRAND_EXCHANGE),
            new Flow(ItemID.ADAMANT_DART, "Adamant dart", -3L, 100, -300L,
                Quote.GRAND_EXCHANGE))));
        assertNoCost(tryBook(delta, "Toxic blowpipe", priced(
            new Flow(12934, "Zulrah's scales", -4L, 2, -8L, Quote.GRAND_EXCHANGE),
            new Flow(ItemID.ADAMANT_DART, "Adamant dart", -3L, 100, -299L,
                Quote.GRAND_EXCHANGE))));
        assertNoCost(tryBook(delta, "Toxic blowpipe", priced(
            new Flow(12934, "Zulrah's scales", -4L, 2, -8L, Quote.GRAND_EXCHANGE),
            new Flow(ItemID.ADAMANT_DART, "Adamant dart", -3L, 0, 0L,
                Quote.UNPRICED))));
    }


    @Test
    public void aggregateCostOverflowFailsClosedAtBookingBoundary()
    {
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        observe(tracker, Charges.parse(
            "Darts: Adamant dart x 4,000,000,000,000,000,000. "
                + "Scales: 4,000,000,000,000,000,000 (1.0%)."));
        Delta delta = observe(tracker, Charges.parse(
            "Darts: Adamant dart x 0. Scales: 0 (0.0%)."));

        long result = tryBook(delta, "Toxic blowpipe", priced(
            new Flow(12934, "Zulrah's scales", -4_000_000_000_000_000_000L,
                2, -8_000_000_000_000_000_000L, Quote.GRAND_EXCHANGE),
            new Flow(ItemID.ADAMANT_DART, "Adamant dart", -4_000_000_000_000_000_000L,
                2, -8_000_000_000_000_000_000L, Quote.GRAND_EXCHANGE)));

        assertNoCost(result);
    }

    @Test
    public void tridentRecipeComesFromMeasuredChargeDifferenceAndCoinsUseFaceValue()
    {
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        observe(tracker, Charges.parse("Your Trident of the seas has 10 charges."));
        Delta delta = observe(tracker,
            Charges.parse("Your Trident of the seas has 8 charges."));

        long result = tryBook(delta, "Trident of the seas", priced(
            new Flow(560, "Death rune", -2L, 100, -200L, Quote.GRAND_EXCHANGE),
            new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
            new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
            new Flow(995, "Coins", -20L, 1, -20L, Quote.FACE_VALUE)));
        assertTrue(result > 0L);
        assertEquals(450L, result);
    }

    @Test
    public void engineAddsMeasuredChargeSpendAsCountedLedgerConsumption()
    {
        Engine engine = new Engine(
            deltas -> Collections.emptyList(), new TransactionClassifier(), new GpManagerConfig() {});
        engine.ensureSession(1_000L);
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        observe(tracker, blowpipe(100, 1_000));
        Delta delta = observe(tracker, blowpipe(96, 997));

        Transaction transaction = engine.bookChargeSpend(
            delta,
            "Toxic blowpipe",
            priced(
                new Flow(12934, "Zulrah's scales", -4L, 2, -8L, Quote.GRAND_EXCHANGE),
                new Flow(ItemID.ADAMANT_DART, "Adamant dart", -3L, 100, -300L,
                    Quote.GRAND_EXCHANGE)),
            1_200L, null);

        assertNotNull(transaction);
        assertEquals(Kind.CONSUMPTION, transaction.type());
        assertTrue(transaction.counts());
        assertEquals(Verb.FIRE, transaction.action());
        assertEquals(-308L, transaction.net());
    }

    @Test
    public void manualOverrideIsAValidChargeComponentSource()
    {
        Delta delta = tridentDelta();
        long result = tryBook(delta, "Trident of the seas", priced(
            new Flow(560, "Death rune", -2L, 150, -300L, Quote.MANUAL_OVERRIDE),
            new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
            new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
            new Flow(995, "Coins", -20L, 1, -20L, Quote.FACE_VALUE)));

        assertTrue("a manual override is a valid shared-policy valuation", result > 0L);
        assertEquals(550L, result);
    }

    @Test
    public void unpricedUnknownAndRetiredSourcesFailClosed()
    {
        Delta delta = tridentDelta();
        for (Quote source : new Quote[] {
            Quote.UNPRICED, Quote.UNKNOWN, Quote.DEFERRED_CLAIM,
            Quote.CURRENCY_PROXY, Quote.HIGH_ALCHEMY})
        {
            int unit = source == Quote.UNPRICED ? 0 : 100;
            assertNoCost(tryBook(delta, "Trident of the seas", priced(
                new Flow(560, "Death rune", -2L, unit, -2L * unit, source),
                new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
                new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
                new Flow(995, "Coins", -20L, 1, -20L, Quote.FACE_VALUE))));
        }
    }

    @Test
    public void coinComponentsRequireFaceValueUnitOne()
    {
        Delta delta = tridentDelta();
        assertNoCost(tryBook(delta, "Trident of the seas", priced(
            new Flow(560, "Death rune", -2L, 100, -200L, Quote.GRAND_EXCHANGE),
            new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
            new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
            new Flow(995, "Coins", -20L, 1, -20L, Quote.GRAND_EXCHANGE))));
        assertNoCost(tryBook(delta, "Trident of the seas", priced(
            new Flow(560, "Death rune", -2L, 100, -200L, Quote.GRAND_EXCHANGE),
            new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
            new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
            new Flow(995, "Coins", -20L, 2, -40L, Quote.FACE_VALUE))));
        assertTrue(tryBook(delta, "Trident of the seas", priced(
            new Flow(560, "Death rune", -2L, 100, -200L, Quote.GRAND_EXCHANGE),
            new Flow(562, "Chaos rune", -2L, 90, -180L, Quote.GRAND_EXCHANGE),
            new Flow(554, "Fire rune", -10L, 5, -50L, Quote.GRAND_EXCHANGE),
            new Flow(995, "Coins", -20L, 1, -20L, Quote.FACE_VALUE))) > 0L);
    }

    private static Delta tridentDelta()
    {
        MeasuredChargeReadTracker tracker = new MeasuredChargeReadTracker();
        observe(tracker, Charges.parse("Your Trident of the seas has 10 charges."));
        return observe(tracker,
            Charges.parse("Your Trident of the seas has 8 charges."));
    }

    private static Charges blowpipe(long scales, long darts)
    {
        return Charges.parse(
            "Darts: Adamant dart x " + darts + ". Scales: " + scales + " (1.0%).");
    }

    private static List<Flow> priced(Flow... flows)
    {
        List<Flow> list = new ArrayList<>();
        Collections.addAll(list, flows);
        return list;
    }

    private static void assertNoCost(long cost)
    {
        assertEquals(0L, cost);
    }

    private static long tryBook(Delta delta, String weapon, List<Flow> losses)
    {
        return delta.exactCost(losses);
    }
}
