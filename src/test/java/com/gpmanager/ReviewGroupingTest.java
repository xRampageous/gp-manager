package com.gpmanager;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** A resolved Review row returns to the normal item/action row; the corrected receipt stays audited. */
public class ReviewGroupingTest
{
    private static final long NOW = ReviewFixesTest.T0 + 5_000L;

    private static Transaction add(Engine engine, long at, TransactionType type, boolean counted,
        Confidence confidence, ActionKind action, Flow flow)
    {
        var transaction = Tx.of(at, type, Context.GENERIC, "", counted, List.of(flow));
        transaction.confidence = confidence;
        if (action != null) transaction.setAction(action);
        engine.session().addTransaction(transaction, 2_000, false);
        return transaction;
    }

    private static LedgerData capture(Engine engine)
    {
        return LedgerData.capture(engine, NOW,
            new LedgerData.Entry(LedgerData.Scope.CURRENT_GRIND, null, null));
    }

    private static List<Semantics.Group> rows(LedgerData data, String name)
    {
        return Stream.concat(data.income.groups.stream(), data.cost.groups.stream())
            .filter(candidate -> name.equals(candidate.name)).collect(Collectors.toList());
    }

    private static Semantics.Group group(LedgerData data, String name)
    {
        return Stream.concat(Stream.concat(data.income.groups.stream(), data.cost.groups.stream()),
                data.market.groups.stream())
            .filter(candidate -> name.equals(candidate.name)).findFirst().orElse(null);
    }

    @Test
    public void aResolvedGainReturnsToTheReceivedRow()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.GAIN, true, Confidence.LIKELY, null,
            new Flow(24592, "Blighted anglerfish", 1, 55, 55, PriceSource.GRAND_EXCHANGE));
        var review = add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, null,
            new Flow(24592, "Blighted anglerfish", 1, 55, 55, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.REVENUE, "Review decision: GAIN"));

        LedgerData data = capture(engine);
        Semantics.Group row = group(data, "Blighted anglerfish");
        assertNotNull("the item row remains", row);
        assertEquals("one received row, not a separate corrected row", 1,
            Stream.concat(data.income.groups.stream(), data.cost.groups.stream())
                .filter(candidate -> "Blighted anglerfish".equals(candidate.name)).count());
        assertEquals(110L, row.value);
        assertEquals(2, row.entries.size());
        assertTrue("the corrected receipt stays audited",
            data.corrected.stream().anyMatch(receipt -> review.id().equals(receipt.transaction)));
    }

    @Test
    public void anOwnerAteChoiceNamesASupplyLossWithoutAnEatAction()
    {
        var engine = ReviewFixesTest.engine();
        var review = add(engine, ReviewFixesTest.T0, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, ActionKind.SUPPLIES,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.COST, "Review decision: ATE"));

        LedgerData data = capture(engine);
        Semantics.Group row = group(data, "Blighted anglerfish");
        assertNotNull("the supply row remains", row);
        assertTrue("the owner's Ate choice names it: " + row.context, row.context.contains("Ate"));
    }

    @Test
    public void anOwnerAteChoiceNamesACorrectedGainAsAte()
    {
        var engine = ReviewFixesTest.engine();
        var row = add(engine, ReviewFixesTest.T0, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, null,
            new Flow(24592, "Blighted anglerfish", 1, 55, 55, PriceSource.GRAND_EXCHANGE));
        assertTrue(engine.correctEntries(List.of(row.id()), Correction.COST, "Ledger correction"));
        assertTrue(engine.correctEntries(List.of(row.id()), Correction.COST, "Review decision: ATE"));

        LedgerData data = capture(engine);
        Semantics.Group group = group(data, "Blighted anglerfish");
        assertNotNull("the corrected cost row remains", group);
        assertTrue("the explicit Ate choice names the corrected gain: " + group.context,
            group.context.contains("Ate"));
        assertEquals(-55L, group.value);
    }

    @Test
    public void anOwnerAteChoiceJoinsTheNormalAteRow()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.CONSUMPTION, true, Confidence.LIKELY, ActionKind.EAT,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));
        var review = add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, null,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.COST, "Review decision: ATE"));

        LedgerData data = capture(engine);
        List<Semantics.Group> rows = rows(data, "Blighted anglerfish");
        assertEquals("the corrected review joins the normal Ate row", 1, rows.size());
        Semantics.Group row = rows.get(0);
        assertEquals("Ate", row.context);
        assertEquals("Ate", row.label);
        assertEquals(-110L, row.value);
    }

    @Test
    public void anOwnerAteChoiceJoinsTheAteRowAcrossTables()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.CONSUMPTION, true, Confidence.LIKELY, ActionKind.EAT,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));
        var review = add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, null,
            new Flow(24592, "Blighted anglerfish", 1, 55, 55, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.COST, "Review decision: ATE"));

        LedgerData data = capture(engine);
        List<Semantics.Group> rows = rows(data, "Blighted anglerfish");
        assertEquals("the Loss review joins the Supplies Ate row", 1, rows.size());
        Semantics.Group row = rows.get(0);
        assertEquals("Ate", row.context);
        assertEquals("Ate", row.label);
        assertEquals(Semantics.Table.COSTS_SUPPLIES, row.table);
        assertEquals(-110L, row.value);
    }

    @Test
    public void anOwnerAteChoiceDoesNotJoinTheUsedRow()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.CONSUMPTION, true, Confidence.LIKELY, null,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));
        var review = add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, null,
            new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.COST, "Review decision: ATE"));

        LedgerData data = capture(engine);
        List<Semantics.Group> rows = rows(data, "Blighted anglerfish");
        assertEquals("the Ate choice stands alone; the Used row keeps its own row", 2, rows.size());
        assertTrue("the normal Used row stays Used", rows.stream()
            .anyMatch(candidate -> "Used".equals(candidate.context) && "Used".equals(candidate.label)));
        assertTrue("a separate Ate row exists", rows.stream()
            .anyMatch(candidate -> "Ate".equals(candidate.context) && "Ate".equals(candidate.label)));
    }

    @Test
    public void aResolvedFoodLossReturnsToTheAteRow()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.CONSUMPTION, true, Confidence.LIKELY, ActionKind.EAT,
            new Flow(24589, "Blighted manta ray", -1, 100, -100, PriceSource.GRAND_EXCHANGE));
        var review = add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.UNCERTAIN, true,
            Confidence.UNCERTAIN, ActionKind.EAT,
            new Flow(24589, "Blighted manta ray", -1, 100, -100, PriceSource.GRAND_EXCHANGE));

        assertTrue(engine.correctEntries(List.of(review.id()), Correction.COST, "Review decision: COST"));

        LedgerData data = capture(engine);
        Semantics.Group row = group(data, "Blighted manta ray");
        assertNotNull("the ate row remains", row);
        assertTrue("the row keeps its Ate action", "Ate".equals(row.context) || row.context.contains("Ate"));
        assertEquals(-200L, row.value);
        assertEquals(2, row.entries.size());
        assertTrue(data.corrected.stream().anyMatch(receipt -> review.id().equals(receipt.transaction)));
    }

    /** Owner follow-up: the award leg of an old mixed award-plus-bite booking reads Received. */
    @Test
    public void aMixedAwardAndBiteShowsTheAwardAsReceived()
    {
        var engine = ReviewFixesTest.engine();
        var booking = Tx.of(ReviewFixesTest.T0, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(24592, "Blighted anglerfish", 1, 62, 62, PriceSource.GRAND_EXCHANGE),
                new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE)));
        booking.setAction(ActionKind.EAT);
        engine.session().addTransaction(booking, 2_000, false);

        LedgerData data = capture(engine);
        Semantics.Group award = data.income.groups.stream()
            .filter(candidate -> "Blighted anglerfish".equals(candidate.name)).findFirst().orElse(null);
        assertNotNull("the award leg is a Gains row", award);
        assertEquals(Semantics.Table.GAINS, award.table);
        assertEquals(62L, award.value);
        assertEquals("Received", award.context);
        assertEquals("Received", award.label);
        assertEquals("the award receipt is one row", 1, award.entries.size());
        assertEquals("Received", award.entries.get(0).verb);
        assertEquals("Counted automatically.", award.entries.get(0).why);

        Semantics.Group bite = data.cost.groups.stream()
            .filter(candidate -> "Blighted anglerfish".equals(candidate.name)).findFirst().orElse(null);
        assertNotNull("the bite leg is a Supplies row", bite);
        assertEquals(Semantics.Table.COSTS_SUPPLIES, bite.table);
        assertEquals(-55L, bite.value);
        assertEquals("Ate", bite.context);
        assertEquals("Ate", bite.label);
        assertEquals("the bite receipt is one row", 1, bite.entries.size());
        assertEquals("Ate", bite.entries.get(0).verb);
        assertEquals("Used during this Grind.", bite.entries.get(0).why);

        assertEquals("the award and bite net together", 7L, engine.metrics(NOW).net);
        assertTrue("no Review remains", data.review.rows.isEmpty());
        assertEquals("no uncorrected review state remains", 0, data.review.total);
        assertTrue("no group is pending Review", data.income.groups.stream().noneMatch(candidate -> candidate.review)
            && data.cost.groups.stream().noneMatch(candidate -> candidate.review));
    }

    /** Owner follow-up: the old mixed award joins the normal Received award stack. */
    @Test
    public void aMixedAwardMergesWithTheNormalReceivedRow()
    {
        var engine = ReviewFixesTest.engine();
        add(engine, ReviewFixesTest.T0, TransactionType.LOOT, true, Confidence.LIKELY, null,
            new Flow(24592, "Blighted anglerfish", 1, 825, 825, PriceSource.GRAND_EXCHANGE));
        add(engine, ReviewFixesTest.T0 + 1_000L, TransactionType.LOOT, true, Confidence.LIKELY, null,
            new Flow(24592, "Blighted anglerfish", 1, 825, 825, PriceSource.GRAND_EXCHANGE));
        var booking = Tx.of(ReviewFixesTest.T0 + 2_000L, TransactionType.CONSUMPTION, Context.GENERIC, "", true,
            List.of(new Flow(24592, "Blighted anglerfish", 1, 62, 62, PriceSource.GRAND_EXCHANGE),
                new Flow(24592, "Blighted anglerfish", -1, 55, -55, PriceSource.GRAND_EXCHANGE)));
        booking.setAction(ActionKind.EAT);
        engine.session().addTransaction(booking, 2_000, false);

        LedgerData data = capture(engine);
        List<Semantics.Group> awards = data.income.groups.stream()
            .filter(candidate -> "Blighted anglerfish".equals(candidate.name)).collect(Collectors.toList());
        assertEquals("the old award merges into the normal Received stack", 1, awards.size());
        Semantics.Group award = awards.get(0);
        assertEquals("Received", award.context);
        assertEquals("Received", award.label);
        assertEquals("both normal awards and the old award", 1_712L, award.value);
        assertEquals("both normal awards and the old award are listed", 3, award.entries.size());

        List<Semantics.Group> bites = data.cost.groups.stream()
            .filter(candidate -> "Blighted anglerfish".equals(candidate.name)).collect(Collectors.toList());
        assertEquals("the Ate bite stays its own row", 1, bites.size());
        Semantics.Group bite = bites.get(0);
        assertEquals("Ate", bite.context);
        assertEquals("Ate", bite.label);
        assertEquals(-55L, bite.value);
        assertEquals(1, bite.entries.size());

        assertEquals("the three awards and the bite net together", 1_657L, engine.metrics(NOW).net);
        assertTrue("no Review remains", data.review.rows.isEmpty());
        assertEquals("no uncorrected review state remains", 0, data.review.total);
    }
}
