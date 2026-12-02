package com.gpmanager;

import java.util.List;
import java.util.Map;
import org.junit.Test;

import static com.gpmanager.ReviewFixesTest.T0;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Owner live 2026-10-16 (recording 20261016-225409): Wilderness Agility pays its dispenser into an
 * open looting bag the client never shows, so only the pack's share was counted.
 */
public class AgilityBagRewardTest
{
    static final int ANGLERFISH = 24592;
    static final int MED_HELM = 1147;
    static final int MANTA = 24589;
    static final int TICKET = 29460;

    @Test
    public void theAwardLineNamesEveryItem()
    {
        assertEquals(Map.of("blighted anglerfish", 3L, "rune med helm", 1L, "blighted manta ray", 1L),
            GpManagerPlugin.bagAward("3 x blighted anglerfish and 1 x rune med helm, and an extra blighted manta ray"));
        assertEquals(Map.of("blighted super restore(4)", 2L, "adamant platelegs", 1L),
            GpManagerPlugin.bagAward("2 x blighted super restore(4) and 1 x adamant platelegs"));
    }

    @Test
    public void theAwardItemsAppearInTheLedgerGains()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(ANGLERFISH, 3L, MED_HELM, 1L), T0 + 1_000L);
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), T0 + 2_000L, ignored -> { });
        Transaction bag = engine.session().transactions().stream()
            .filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow();

        var captured = Semantics.capture(List.of(bag), List.of(), java.util.Set.of(), null);
        var gains = captured.groups.stream()
            .filter(group -> group.table == Semantics.Table.GAINS).collect(java.util.stream.Collectors.toList());

        assertEquals(2, gains.size());
        assertTrue(gains.stream().allMatch(group -> group.entries.size() == 1));
    }

    @Test
    public void whatThePackDidNotGetBooksAsLootIntoTheBag()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(ANGLERFISH, 3L, MED_HELM, 1L, MANTA, 1L), T0 + 1_000L);
        // The pack shows only the extra manta ray and the ticket.
        var published = new java.util.ArrayList<Transaction>();
        engine.settle(new Snapshot(Map.of(MANTA, 1L, TICKET, 1L)), T0 + 2_000L, published::add);
        List<Transaction> rows = engine.session().transactions();
        Transaction bag = rows.stream().filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow();
        assertEquals(TransactionType.LOOT, bag.type());
        assertTrue("HUD+'s tray hears about it like any other booking", published.contains(bag));
        assertEquals(2, bag.flows().size());
        assertEquals(3L, quantity(bag, ANGLERFISH));
        assertEquals(1L, quantity(bag, MED_HELM));
        assertEquals("the pack's manta ray is not counted twice", 0L, quantity(bag, MANTA));
        assertEquals("the XP-only ticket never becomes loot", 500L, engine.metrics(T0 + 3_000L).net);
    }

    @Test
    public void xpOnlyAgilityTicketsNeverBook()
    {
        Engine engine = ReviewFixesTest.engine();
        var published = new java.util.ArrayList<Transaction>();
        engine.settle(new Snapshot(Map.of(TICKET, 1L, 29480, 1L)), T0 + 1_000L, published::add);
        assertTrue("no row for either ticket", published.isEmpty());
        assertTrue(engine.session().transactions().isEmpty());
        assertEquals(0L, engine.metrics(T0 + 2_000L).net);
    }

    @Test
    public void aLateProvingSettleStillBooksTheChatProvenAward()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(ANGLERFISH, 3L, MED_HELM, 1L), T0 + 1_000L);
        // The proving settle arrives a minute later, past the six-second attribution window.
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), T0 + 61_000L, ignored -> { });
        Transaction bag = engine.session().transactions().stream()
            .filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow(
                () -> new AssertionError("a chat-proven award must never vanish"));
        assertEquals(TransactionType.LOOT, bag.type());
        assertEquals(3L, quantity(bag, ANGLERFISH));
        assertEquals(1L, quantity(bag, MED_HELM));
        assertEquals("the award books at the ordinary observed prices", 400L, bag.net());
        assertEquals(400L, engine.metrics(T0 + 62_000L).net);
    }

    @Test
    public void aLateProvingSettleCapturesTheAwardTimeForPricing()
    {
        java.util.List<long[]> captures = new java.util.ArrayList<>();
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
        };
        Engine engine = new Engine(new FlowValuator()
        {
            @Override public List<Flow> value(Map<Integer, Long> changes)
            {
                return value(changes, 0L);
            }

            @Override public List<Flow> value(Map<Integer, Long> changes, long capturedAt)
            {
                captures.add(new long[] {changes.getOrDefault(ANGLERFISH, 0L), capturedAt});
                List<Flow> flows = new java.util.ArrayList<>();
                changes.forEach((id, quantity) ->
                    flows.add(new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
                return flows;
            }
        }, new TransactionClassifier(), config);
        engine.ensureSession(T0);
        engine.setBaseline(FixtureReads.empty());
        engine.noteBagReward(Map.of(ANGLERFISH, 3L), T0 + 1_000L);
        // The proving settle arrives a minute later, past the ordinary attribution window.
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), T0 + 61_000L, ignored -> { });
        Transaction bag = engine.session().transactions().stream()
            .filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow();
        assertEquals(300L, bag.net());
        assertTrue("the missing award is valued at the chat announcement time",
            captures.stream().anyMatch(capture -> capture[0] == 3L && capture[1] == T0 + 1_000L));
        assertFalse("never at the late settle clock",
            captures.stream().anyMatch(capture -> capture[0] == 3L && capture[1] == T0 + 61_000L));
    }

    @Test
    public void aPausedProvingSettleStillBooksTheAward()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(ANGLERFISH, 3L), T0 + 1_000L);
        engine.togglePause(T0 + 1_500L);
        engine.setBaseline(FixtureReads.empty());
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), T0 + 2_000L, ignored -> { });
        Transaction bag = engine.session().transactions().stream()
            .filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow(
                () -> new AssertionError("a paused settle must not drop the award"));
        assertEquals(3L, quantity(bag, ANGLERFISH));
        assertEquals(300L, bag.net());
    }

    @Test
    public void anUnpricedLateAwardStaysInReviewInsteadOfVanishing()
    {
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
        };
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new java.util.ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(id == TICKET
                ? new Flow(id, "Ticket", quantity, 0, 0, PriceSource.UNPRICED)
                : new Flow(id, "Item " + id, quantity, 100, quantity * 100)));
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(T0);
        engine.setBaseline(FixtureReads.empty());
        engine.noteBagReward(Map.of(TICKET, 1L), T0 + 1_000L);
        engine.settle(new Snapshot(Map.of(29480, 1L)), T0 + 61_000L, ignored -> { });
        Transaction bag = engine.session().transactions().stream()
            .filter(row -> msg("bag-reward").equals(row.note())).findFirst().orElseThrow(
                () -> new AssertionError("an unpriced award must not vanish"));
        assertTrue("an unpriced award waits for the owner", ReviewRules.needsReview(bag));
        assertEquals(0L, bag.net());
        assertEquals(1, engine.getReviewRows().size());
    }

    @Test
    public void anAwardThatReachedThePackBooksNothingExtra()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(MANTA, 3L, MED_HELM, 1L), T0 + 1_000L);
        engine.settle(new Snapshot(Map.of(MANTA, 3L, MED_HELM, 1L, TICKET, 1L)), T0 + 2_000L, ignored -> { });
        assertTrue(engine.session().transactions().stream().noneMatch(row -> msg("bag-reward").equals(row.note())));
        assertEquals(400L, engine.metrics(T0 + 3_000L).net);
    }

    @Test
    public void aBiteBesideADispenserAwardKeepsItsOwnRows()
    {
        // Owner live 2026-11-24: an eaten manta ray settled with the award's unnoted anglerfish
        // and asked Review. The chat proved the anglerfish; the bite is a player action of its own.
        Engine engine = ReviewFixesTest.engine();
        engine.setBaseline(new Snapshot(Map.of(MANTA, 1L)));
        engine.noteBagReward(Map.of(ANGLERFISH, 1L, MED_HELM, 1L), T0 + 1_000L);
        engine.settle(new Snapshot(Map.of(ANGLERFISH, 1L)), T0 + 2_000L, ignored -> { });

        List<Transaction> rows = engine.session().transactions();
        assertTrue("an unrelated bite must not turn the award into Review: " + rows,
            engine.getReviewRows().isEmpty());
        Transaction gain = rows.stream().filter(row -> row.type() == TransactionType.GAIN
            && quantity(row, ANGLERFISH) == 1L).findFirst().orElseThrow(
                () -> new AssertionError("the award keeps its own gain: " + rows));
        assertTrue("the chat-proven award counts", gain.counts());
        Transaction bite = rows.stream().filter(row -> row.type() == TransactionType.CONSUMPTION
            && quantity(row, MANTA) == -1L).findFirst().orElseThrow(
                () -> new AssertionError("the bite keeps its own cost: " + rows));
        assertTrue("the bite counts as a supply", bite.counts());
        assertEquals(100L, engine.metrics(T0 + 4_000L).net);
    }

    /** The bag's dispenser additions never follow a factory reset (or another account) into risk. */
    @Test
    public void bagAdditionsClearOnReset()
    {
        Engine engine = ReviewFixesTest.engine();
        engine.noteBagReward(Map.of(ANGLERFISH, 3L), T0 + 1_000L);
        engine.settle(new Snapshot(Map.of(TICKET, 1L)), T0 + 2_000L, ignored -> { });
        assertEquals(Long.valueOf(3L), engine.bag.get(ANGLERFISH));
        engine.resetData(T0 + 3_000L);
        assertTrue(engine.bag.isEmpty());
    }

    static String msg(String key)
    {
        return GameData.msg(key);
    }

    static long quantity(Transaction row, int itemId)
    {
        return row.flows().stream().filter(flow -> flow.item == itemId).mapToLong(flow -> flow.quantity).sum();
    }
}
