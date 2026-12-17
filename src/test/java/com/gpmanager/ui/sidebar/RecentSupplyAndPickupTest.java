package com.gpmanager;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Owner 1.5.3: ordinary pickups share one item group; the Hidden items list is the only manual hide. */
public class RecentSupplyAndPickupTest {
    static final long T0 = 1_800_000_000_000L;

    static Transaction item(Kind type, Verb action, int id, String name, long quantity, int price,
            long at) {
        Transaction row = new Transaction(at, type, type == Kind.LOOT ? Context.LOOT : Context.GENERIC,
            type == Kind.LOOT ? "Loot from Greater Nechryael" : "", "Greater Nechryael", true,
            List.of(new Flow(id, name, quantity, price, quantity * price, Quote.GRAND_EXCHANGE)),
            type == Kind.LOOT ? Confidence.CONFIRMED : Confidence.LIKELY, "Recorded pickup fixture", null);
        row.setAction(action);
        return row;
    }

    static List<Transaction> supplies() {
        Transaction potion = new Transaction(T0, Kind.CONSUMPTION, Context.GENERIC, "", "Nechryael", true,
            List.of(new Flow(2434, "Prayer potion(4)", -1L, 1000, -1000L, Quote.GRAND_EXCHANGE),
                new Flow(139, "Prayer potion(3)", 1L, 750, 750L, Quote.GRAND_EXCHANGE)),
            Confidence.CONFIRMED, "One dose", null);
        potion.setAction(Verb.DRINK);
        return List.of(potion,
            item(Kind.CONSUMPTION, Verb.EAT, 385, "Shark", -1L, 900, T0 + 1L),
            item(Kind.CONSUMPTION, Verb.FIRE, 808, "Steel dart", -2L, 10, T0 + 2L),
            item(Kind.CONSUMPTION, Verb.BURY, 526, "Bones", -1L, 100, T0 + 3L),
            item(Kind.CONSUMPTION, Verb.SUPPLIES, 1511, "Logs", -1L, 50, T0 + 4L));
    }

    /** Owner live 1.8.0: hiding belongs to the Hidden items list, not a supply-row action. */
    @Test public void noSupplyRowOffersAHideAction() {
        LivePage page = MilestoneTest.page();
        List<Live.Recent> rows = LiveProbe.recent(supplies(), null);
        assertEquals(5, rows.size());
        for (Live.Recent row : rows) {
            assertTrue(row.name, row.cost == Ledger.CostView.SUPPLIES);
            List<String> labels = page.rowOf(row).menu.stream().map(menu -> menu.label)
                .collect(java.util.stream.Collectors.toList());
            assertTrue(row.name + " offers no hide action: " + labels,
                labels.stream().noneMatch(label -> label.startsWith("Hide")));
        }
    }

    /**
     * Owner 2026-11-24: the Hidden items list drops the loot gain; the same item's spend stays
     * listed because costs are never hidden. Net and the Ledger are unchanged.
     */
    @Test public void hiddenItemsListHidesTheGainAndLeavesTheSpendListed() {
        RecentFilter filter = flow -> !ItemFilter.matches("Shark", flow.name);
        Engine engine = PresentationLifecycleTest.engine(); engine.startCustom("Fishing", T0);
        engine.session().addTransaction(item(Kind.GAIN, null, 385, "Shark", 2L, 900, T0 + 1L),
            2000, false);
        engine.session().addTransaction(item(Kind.CONSUMPTION, Verb.EAT, 385, "Shark", -1L,
            900, T0 + 2L), 2000, false);
        LiveContext context = new LiveContext(false, filter, 0L, PvpState.NONE, "", false, "", false);
        Live snapshot = Live.capture(engine, T0 + 100L, context);
        assertEquals("only the spend stays listed", 1, snapshot.recent.size());
        assertEquals("Shark", snapshot.recent.get(0).name);
        assertEquals(-900L, snapshot.recent.get(0).value);
        assertEquals(900L, snapshot.net);
        Ledger ledger = Ledger.capture(engine, T0 + 100L, Ledger.Entry.current());
        assertEquals(900L, ledger.net);
        assertEquals(1, ledger.income.groups.size());
        assertEquals(1, ledger.cost.groups.size());
    }

    @Test public void gainsOfferHideWhileLossesAndOpenOffersDoNot() {
        LivePage page = MilestoneTest.page();
        Live.Recent gain = LiveProbe.recent(List.of(
            item(Kind.GAIN, null, 385, "Shark", 1L, 900, T0)), null).get(0);
        assertTrue(page.rowOf(gain).menu.stream()
            .anyMatch(menu -> menu.label.equals("Hide from Recent & HUD")));
        Live.Recent loss = LiveProbe.recent(List.of(
            item(Kind.PK_DEATH_LOSS, null, 385, "Shark", -1L, 900, T0)), null).get(0);
        assertTrue(page.rowOf(loss).menu.stream().noneMatch(menu -> menu.label.startsWith("Hide")));
        assertTrue(page.rowOf(RecentVisibilityTest.recent(385, "Shark", true, true)).menu.stream()
            .noneMatch(menu -> menu.label.startsWith("Hide")));
    }

    @Test public void bloodRunePickupsShareOneRowAndRetainEveryReceiptAndCapturedPrice() {
        Engine engine = PresentationLifecycleTest.engine(); engine.startCustom("Nechryael", T0);
        Transaction inventory = item(Kind.GAIN, null, 565, "Blood rune", 200L, 344, T0 + 1L);
        Transaction axes = item(Kind.LOOT, null, 1359, "Rune axe", 10L, 7060, T0 + 2L);
        Transaction loot = item(Kind.LOOT, null, 565, "Blood rune", 120L, 344, T0 + 3L);
        for (Transaction row : List.of(inventory, axes, loot)) engine.session().addTransaction(row, 2000, false);
        Live live = Live.capture(engine, T0 + 100L, null);
        List<Live.Recent> runes = new ArrayList<>();
        for (Live.Recent row : live.recent) if (row.item == 565) runes.add(row);
        assertEquals("the screenshot's 200 and 120 become one row", 1, runes.size());
        assertEquals(320L, runes.get(0).quantity); assertEquals(110080L, runes.get(0).value);
        Ledger.Detail detail = Ledger.capture(engine, T0 + 100L, LivePage.entryFor(runes.get(0))).detail;
        assertNotNull(detail); assertEquals(2, detail.entries.size());
        assertTrue(detail.group.containsTransaction(inventory.id()));
        assertTrue(detail.group.containsTransaction(loot.id()));
        assertEquals(180680L, live.net);
        assertEquals("grouping only: all original rows stay booked", 3, engine.session().transactions().size());
        assertEquals("the Ledger keeps the same item grouping", 2,
            Ledger.capture(engine, T0 + 100L, Ledger.Entry.current()).income.groups.size());
    }

    @Test public void aLaterQuoteDoesNotRepriceEarlierPickups() {
        Transaction first = item(Kind.GAIN, null, 565, "Blood rune", 200L, 344, T0);
        Transaction second = item(Kind.LOOT, null, 565, "Blood rune", 120L, 345, T0 + 1L);
        List<Live.Recent> rows = LiveProbe.recent(List.of(first, second), null);
        assertEquals(1, rows.size()); assertEquals(110200L, rows.get(0).value);
    }

    @Test public void pickupGroupingRetainsCoveragePriceSourceCorrectionAndPkBoundaries() {
        Transaction first = item(Kind.GAIN, null, 565, "Blood rune", 200L, 344, T0);
        for (int fence = 0; fence < 4; fence++) {
            Transaction second = item(fence == 3 ? Kind.PK_LOOT : Kind.LOOT,
                null, 565, "Blood rune", 120L, fence == 0 ? 0 : 344, T0 + 1L);
            if (fence == 0) second.flows().get(0).priceSource = Quote.UNPRICED;
            if (fence == 1) second.flows().get(0).priceSource = Quote.MANUAL_OVERRIDE;
            if (fence == 2) second.correction = Correction.REVENUE;
            assertEquals("fence " + fence, fence == 0 ? 1 : 2, LiveProbe.recent(List.of(first, second), null).size());
            assertEquals("both receipts remain distinct in Ledger", 2,
                    SemanticProbe.capture(List.of(first, second), List.of(), "", null).groups.size());
        }
    }
}
